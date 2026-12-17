package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.craft.MaterialDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 銀行(依頼者の指示 2026-11-15: 倉庫の枠の拡張と素材専用の倉庫。Wynncraft の銀行に倣う)。銀行員との会話(行い bank)で画面(client/ui/BankScreen)を開く。
 * 倉庫: 1 頁目は今までの 54 枠。頁を買い足すと 2 頁目から使える(最大 StoragePages.MAX)。画面はバニラのチェスト(6 段)。
 * 素材倉庫: 買うと使える。生産の素材をアイテムと★ごとに数で預かる(枠の限りは無い)。並べ替え・絞り込み・名前探しは画面(ui/MaterialList)。
 * 値段は基準のレベル PRICE_LEVEL の 1 レベル分の稼ぎ × 倍率(Estate と同じ決まり。私の判断の初期値)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Bank {

    /** 値段の基準のレベル、頁を買う倍率(2 頁目・3 頁目…)、素材倉庫の倍率。 */
    public static final int PRICE_LEVEL = 20;
    public static final double[] PAGE_PRICE = {1, 2, 4, 8};
    public static final double MATS_PRICE = 3;
    /** 画面を開いてから合図を受け付ける長さ(tick)。銀行員から離れた所で使わせない。 */
    public static final long SESSION_TICKS = 20L * 60 * 5;

    private static final Map<UUID, Long> OPENED = new HashMap<>();

    private Bank() {}

    public static long pagePrice(int bought) {
        if (bought < 0 || bought >= StoragePages.MAX) return -1;
        return Math.max(1L, Math.round(Baseline.levelIncome(Baseline.data(), PRICE_LEVEL) * PAGE_PRICE[bought]));
    }

    public static long matsPrice() {
        return Math.max(1L, Math.round(Baseline.levelIncome(Baseline.data(), PRICE_LEVEL) * MATS_PRICE));
    }

    public static StoragePages pages(ServerPlayer p) {
        return p.getData(ModAttachments.STORAGE_PAGES);
    }

    public static MaterialBank mats(ServerPlayer p) {
        return p.getData(ModAttachments.MATERIAL_BANK);
    }

    /** 画面を開く(銀行員の会話から)。 */
    public static void open(ServerPlayer p) {
        openAt(p, p.serverLevel().getGameTime());
        send(p);
    }

    /** 開いた時刻を決めて受付を始める(open の中身。時間切れの確かめにも使う)。 */
    public static void openAt(ServerPlayer p, long gameTime) {
        OPENED.put(p.getUUID(), gameTime);
    }

    public static BankStatePayload state(ServerPlayer p) {
        StoragePages pg = pages(p);
        MaterialBank mb = mats(p);
        List<BankStatePayload.Mat> list = new ArrayList<>();
        for (MaterialBank.Entry e : mb.entries()) {
            ItemStack s = MaterialBank.stackOf(mb, e.item(), e.tier(), 1);
            MaterialDef d = MaterialBank.defOf(s);
            String role = d == null ? "" : d.role().getSerializedName();
            String effect = d == null ? "" : d.affix().map(a -> "affix:" + a.id()).orElse(d.buff().map(b -> "buff:" + b.getSerializedName()).orElse(""));
            list.add(new BankStatePayload.Mat(e.item(), e.tier(), e.count(), role, effect));
        }
        return new BankStatePayload(1 + pg.bought(), pagePrice(pg.bought()), mb.owned(), matsPrice(), list);
    }

    private static void send(ServerPlayer p) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, state(p));
    }

    public static boolean inSession(ServerPlayer p) {
        Long at = OPENED.get(p.getUUID());
        return at != null && p.serverLevel().getGameTime() - at <= SESSION_TICKS;
    }

    /** 開いたまま受付の時間が切れたか(開いていない時は false)。 */
    public static boolean expired(ServerPlayer p) {
        return OPENED.containsKey(p.getUUID()) && !inSession(p);
    }

    /** 合図の受け口。 */
    public static void act(ServerPlayer p, BankActionPayload a) {
        if (!inSession(p)) {
            // 開いたまま時間が切れた時は、黙って捨てずに知らせる(2026-12-09。前は押しても何も起きなかった)
            if (expired(p)) p.displayClientMessage(Component.translatable("mmmo.bank.expired"), true);
            return;
        }
        switch (a.kind()) {
            case BankActionPayload.OPEN_PAGE -> openPage(p, a.index());
            case BankActionPayload.BUY_PAGE -> buyPage(p);
            case BankActionPayload.BUY_MATS -> buyMats(p);
            case BankActionPayload.DEPOSIT_ALL -> depositAll(p);
            case BankActionPayload.WITHDRAW -> withdraw(p, a.item(), a.tier(), a.index());
            default -> {
            }
        }
    }

    /** 頁 k(0 = 1 頁目)の倉庫を開く。買っていない頁は開かない。 */
    public static boolean openPage(ServerPlayer p, int k) {
        Container c = k == 0 ? p.getData(ModAttachments.STORAGE) : k - 1 < pages(p).bought() ? pages(p).page(k - 1) : null;
        if (c == null) return false;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.sixRows(id, inv, c), Component.translatable("mmmo.bank.page_title", k + 1)));
        return true;
    }

    public static boolean buyPage(ServerPlayer p) {
        StoragePages pg = pages(p);
        long price = pagePrice(pg.bought());
        if (price < 0 || !Money.spend(p, price)) {
            p.displayClientMessage(Component.translatable(price < 0 ? "mmmo.bank.page_max" : "mmmo.bank.poor", price), true);
            return false;
        }
        pg.setBought(pg.bought() + 1);
        p.setData(ModAttachments.STORAGE_PAGES, pg);
        p.sendSystemMessage(Component.translatable("mmmo.bank.page_bought", 1 + pg.bought(), price));
        send(p);
        return true;
    }

    public static boolean buyMats(ServerPlayer p) {
        MaterialBank mb = mats(p);
        if (mb.owned()) return false;
        long price = matsPrice();
        if (!Money.spend(p, price)) {
            p.displayClientMessage(Component.translatable("mmmo.bank.poor", price), true);
            return false;
        }
        p.setData(ModAttachments.MATERIAL_BANK, mb.withOwned());
        p.sendSystemMessage(Component.translatable("mmmo.bank.mats_bought", price));
        send(p);
        return true;
    }

    /** 持ち物の素材を全部預ける。預けた数を返す。 */
    public static int depositAll(ServerPlayer p) {
        MaterialBank mb = mats(p);
        if (!mb.owned()) return 0;
        long before = mb.entries().stream().mapToLong(MaterialBank.Entry::count).sum();
        MaterialBank after = MaterialBank.depositAll(mb, p.getInventory());
        p.setData(ModAttachments.MATERIAL_BANK, after);
        int n = (int) (after.entries().stream().mapToLong(MaterialBank.Entry::count).sum() - before);
        if (n > 0) {
            p.displayClientMessage(Component.translatable("mmmo.bank.deposited", n), true);
            com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.BANK_DEPOSIT);
        }
        send(p);
        return n;
    }

    /** item の★ tier を want 個(1 重なりまで)取り出す。持ち物に入らなければ取り出さない。取り出した数を返す。 */
    public static int withdraw(ServerPlayer p, String item, int tier, int want) {
        MaterialBank mb = mats(p);
        if (!mb.owned()) return 0;
        ItemStack s = MaterialBank.stackOf(mb, item, tier, Math.max(1, want));
        if (s.isEmpty()) return 0;
        int n = s.getCount();
        if (!p.getInventory().add(s) && s.getCount() == n) {
            p.displayClientMessage(Component.translatable("mmmo.shop.full"), true);
            return 0;
        }
        int took = n - s.getCount();
        p.setData(ModAttachments.MATERIAL_BANK, mb.plus(item, tier, -took));
        if (took > 0) com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.BANK_WITHDRAW);
        send(p);
        return took;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPENED.remove(event.getEntity().getUUID());
    }
}
