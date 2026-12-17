package com.mmmo.economy.market;

import com.mmmo.Mmmo;
import com.mmmo.economy.Money;
import com.mmmo.economy.trade.Trade;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 交易場(依頼者の指示 2026-11-15「出品したらログインしているプレイヤー全員がアクセスできる、Wynncraft のような物」。Wynncraft の Trade Market に倣う)。
 * <ul>
 *   <li>入り方: 交易場の係との会話(行い market)。係と話してから SESSION_TICKS の間だけ使える(依頼者の決定 2026-11-20: 係は最初の町の取引所と各大都市。
 *       銀行員の画面からは開けない)</li>
 *   <li>出品: 持ち物の 1 山を値段を付けて出す(1 人 MAX_LISTINGS 件まで)。出した物は交易場が預かる。取り下げると戻る</li>
 *   <li>買う: 全員の出品が見える(名前で探す・値段と新しさで並べる)。買うと物が届き、売った人へ代金の 9 割(税 1 割 = Trade.TAX)</li>
 *   <li>売った人が抜けていたら、代金は交易場が預かり、次に入った時(ログインか交易場を開いた時)に渡す</li>
 * </ul>
 * 記録はサーバーの保存(SavedData mmmo_market)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Market extends SavedData {

    public static final String NAME = "mmmo_market";
    public static final int VERSION = 1, MAX_LISTINGS = 8;
    public static final long MAX_PRICE = 1_000_000_000L;
    /** 画面に送る件数の上限(新しい順)。 */
    public static final int SEND_LIMIT = 300;
    /** 係と話してから使える長さ(tick。銀行と同じ 5 分)。 */
    public static final long SESSION_TICKS = 20L * 60 * 5;
    /** 受付の時間が切れた時に画面へ出す文。 */
    public static final String EXPIRED = "mmmo.market.expired";
    private static final Map<UUID, Long> OPENED = new HashMap<>();

    /** 出品 1 件。 */
    public record Listing(long id, UUID seller, String sellerName, ItemStack stack, long price, long created) {}

    private final Map<Long, Listing> listings = new LinkedHashMap<>();
    /** 売れた代金で、まだ渡していない分。 */
    private final Map<UUID, Long> proceeds = new HashMap<>();
    private long nextId = 1;

    public static Market get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Market::new, Market::load, null), NAME);
    }

    public List<Listing> all() {
        return List.copyOf(listings.values());
    }

    public int countOf(UUID seller) {
        int n = 0;
        for (Listing l : listings.values()) if (l.seller().equals(seller)) n++;
        return n;
    }

    @Nullable
    public Listing listing(long id) {
        return listings.get(id);
    }

    // ---- 操作(結果の文のキーを返す。成功は ".ok" で終わる)

    /** 持ち物の枠 slot の物を price で出品する。 */
    public static String list(ServerPlayer p, int slot, long price) {
        Market m = get(p.server);
        var inv = p.getInventory();
        if (slot < 0 || slot >= inv.items.size()) return "mmmo.market.bad";
        ItemStack s = inv.items.get(slot);
        if (s.isEmpty() || !Trade.tradable(s)) return "mmmo.market.untradable";
        if (price < 1 || price > MAX_PRICE) return "mmmo.market.bad_price";
        if (m.countOf(p.getUUID()) >= MAX_LISTINGS) return "mmmo.market.limit";
        ItemStack taken = inv.removeItemNoUpdate(slot);
        inv.setChanged();
        long id = m.nextId++;
        m.listings.put(id, new Listing(id, p.getUUID(), p.getGameProfile().getName(), taken, price, p.serverLevel().getGameTime()));
        m.setDirty();
        return "mmmo.market.listed.ok";
    }

    /** 出品を取り下げる(自分の物だけ)。物は持ち物へ戻る。 */
    public static String cancel(ServerPlayer p, long id) {
        Market m = get(p.server);
        Listing l = m.listings.get(id);
        if (l == null) return "mmmo.market.gone";
        if (!l.seller().equals(p.getUUID())) return "mmmo.market.bad";
        m.listings.remove(id);
        m.setDirty();
        give(p, l.stack().copy());
        return "mmmo.market.cancelled.ok";
    }

    /** 買う。 */
    public static String buy(ServerPlayer p, long id) {
        Market m = get(p.server);
        Listing l = m.listings.get(id);
        if (l == null) return "mmmo.market.gone";
        if (l.seller().equals(p.getUUID())) return "mmmo.market.own";
        if (p.getInventory().getFreeSlot() < 0) return "mmmo.market.full";
        if (!Money.spend(p, l.price())) return "mmmo.market.poor";
        m.listings.remove(id);
        give(p, l.stack().copy());
        long got = Trade.afterTax(l.price());
        ServerPlayer seller = p.server.getPlayerList().getPlayer(l.seller());
        if (seller != null) {
            Money.add(seller, got);
            seller.sendSystemMessage(Component.translatable("mmmo.market.sold", l.stack().getHoverName(), got, l.price() - got));
        } else {
            m.proceeds.merge(l.seller(), got, Long::sum);
        }
        m.setDirty();
        return "mmmo.market.bought.ok";
    }

    /** 預かっている代金を渡す。 */
    public static void collect(ServerPlayer p) {
        Market m = get(p.server);
        Long got = m.proceeds.remove(p.getUUID());
        if (got == null || got <= 0) return;
        Money.add(p, got);
        m.setDirty();
        p.sendSystemMessage(Component.translatable("mmmo.market.collected", got));
    }

    private static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s) && !s.isEmpty()) {
            ItemEntity e = p.drop(s, false);
            if (e != null) e.setTarget(p.getUUID());
        }
    }

    // ---- 画面

    /** 画面を開く(交易場の係との会話から)。 */
    public static void open(ServerPlayer p) {
        openAt(p, p.serverLevel().getGameTime());
        collect(p);
        send(p, "");
    }

    /** 開いた時刻を決めて受付を始める(open の中身。時間切れの確かめにも使う)。 */
    public static void openAt(ServerPlayer p, long gameTime) {
        OPENED.put(p.getUUID(), gameTime);
    }

    public static void send(ServerPlayer p, String result) {
        if (p.connection == null) return;
        Market m = get(p.server);
        List<MarketStatePayload.Entry> out = new ArrayList<>();
        List<Listing> all = new ArrayList<>(m.listings.values());
        // 自分の出品は必ず送る。ほかは新しい順に SEND_LIMIT 件まで
        for (Listing l : all) if (l.seller().equals(p.getUUID())) out.add(entry(l, true));
        for (int k = all.size() - 1; k >= 0 && out.size() < SEND_LIMIT; k--) {
            Listing l = all.get(k);
            if (!l.seller().equals(p.getUUID())) out.add(entry(l, false));
        }
        PacketDistributor.sendToPlayer(p, new MarketStatePayload(List.copyOf(out), MAX_LISTINGS, result));
    }

    private static MarketStatePayload.Entry entry(Listing l, boolean mine) {
        return new MarketStatePayload.Entry(l.id(), l.stack().copy(), l.price(), l.sellerName(), mine, l.created());
    }

    /** 合図の受け口。 */
    public static void act(ServerPlayer p, MarketActionPayload a) {
        if (!inSession(p)) {
            // 開いたまま時間が切れた時は、黙って捨てずに画面へ知らせる(2026-12-09。前は押しても何も起きなかった)
            if (expired(p)) send(p, EXPIRED);
            return;
        }
        String r = switch (a.kind()) {
            case MarketActionPayload.OPEN -> "";
            case MarketActionPayload.LIST -> list(p, a.slot(), a.price());
            case MarketActionPayload.BUY -> buy(p, a.id());
            case MarketActionPayload.CANCEL -> cancel(p, a.id());
            default -> "";
        };
        if (a.kind() == MarketActionPayload.OPEN) collect(p);
        send(p, r);
    }

    public static boolean inSession(ServerPlayer p) {
        Long at = OPENED.get(p.getUUID());
        return at != null && p.serverLevel().getGameTime() - at <= SESSION_TICKS;
    }

    /** 開いたまま受付の時間が切れたか(開いていない時は false)。 */
    public static boolean expired(ServerPlayer p) {
        return OPENED.containsKey(p.getUUID()) && !inSession(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPENED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) collect(p);
    }

    // ---- 保存

    public static Market load(CompoundTag tag, HolderLookup.Provider registries) {
        Market out = new Market();
        out.nextId = Math.max(1, tag.getLong("next"));
        ListTag list = tag.getList("listings", Tag.TAG_COMPOUND);
        for (int k = 0; k < list.size(); k++) {
            CompoundTag t = list.getCompound(k);
            try {
                ItemStack s = ItemStack.parseOptional(registries, t.getCompound("item"));
                if (s.isEmpty()) continue;
                long id = t.getLong("id");
                out.listings.put(id, new Listing(id, t.getUUID("seller"), t.getString("name"), s, t.getLong("price"), t.getLong("created")));
                out.nextId = Math.max(out.nextId, id + 1);
            } catch (RuntimeException e) {
                Mmmo.LOGGER.error("交易場の出品 {} 件目を読めない: {}", k, e.toString());
            }
        }
        ListTag pr = tag.getList("proceeds", Tag.TAG_COMPOUND);
        for (int k = 0; k < pr.size(); k++) out.proceeds.put(pr.getCompound(k).getUUID("id"), pr.getCompound(k).getLong("money"));
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        tag.putLong("next", nextId);
        ListTag list = new ListTag();
        for (Listing l : listings.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("id", l.id());
            t.putUUID("seller", l.seller());
            t.putString("name", l.sellerName());
            t.put("item", l.stack().save(registries));
            t.putLong("price", l.price());
            t.putLong("created", l.created());
            list.add(t);
        }
        tag.put("listings", list);
        ListTag pr = new ListTag();
        proceeds.forEach((id, money) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putLong("money", money);
            pr.add(t);
        });
        tag.put("proceeds", pr);
        return tag;
    }
}
