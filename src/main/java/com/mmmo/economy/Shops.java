package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.loot.Enhance;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearEvents;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 店(買う・売る・修理・強化・カードの付け外し)。会話の行い shop:&lt;名前&gt; で開く。画面は合図(ShopActionPayload)を送るだけで、値段・所持金・持ち物の判定は全部ここ。
 * 開いた場所から RANGE より離れたら、合図は受け付けない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Shops {

    public static final RpgJsonLoader<ShopDef> LOADER = new RpgJsonLoader<>("shops", ShopDef.CODEC, Map.of());

    /** 開いた場所から離れられる距離。 */
    public static final double RANGE = 8.0;

    private record Open(ResourceLocation shop, Vec3 at) {}

    /** 店を開いているプレイヤー(メモリだけ)。 */
    private static final Map<UUID, Open> OPEN = new HashMap<>();

    private Shops() {}

    /** 店を開く。定義が無ければ false。 */
    public static boolean open(ServerPlayer p, String id) {
        ResourceLocation key = Mmmo.id(id);
        ShopDef def = def(key);
        if (def == null) {
            Mmmo.LOGGER.error("店 {} の定義が無い", id);
            return false;
        }
        // 襲撃に失敗した町は、しばらく店が閉まる(情勢イベント)
        if (com.mmmo.world.event.WorldEvents.shopsClosed(p)) {
            p.displayClientMessage(Component.translatable("mmmo.event.shop_closed"), true);
            return false;
        }
        OPEN.put(p.getUUID(), new Open(key, p.position()));
        send(p, key, def);
        return true;
    }

    /** その場で組む店(露天商。名前 → 品。JSON の店より後に探す)。 */
    private static final Map<ResourceLocation, ShopDef> DYNAMIC = new HashMap<>();

    /** その場で組む店を置く(同じ名前は置き換え)。 */
    public static void putDynamic(ResourceLocation key, ShopDef def) {
        DYNAMIC.put(key, def);
    }

    @javax.annotation.Nullable
    public static ShopDef def(ResourceLocation key) {
        ShopDef d = LOADER.get(key);
        // 地域の鍛冶屋と雑貨屋は製作のレシピ書も売る(craft/RecipeBooks)
        // 雑貨屋は矢の束も売る(combat/shot/Arrows。2026-11-22)
        ShopDef out = d != null ? com.mmmo.pouch.Pouches.withPouches(key, com.mmmo.combat.shot.Arrows.withArrows(key, com.mmmo.craft.RecipeBooks.withBooks(key, d))) : DYNAMIC.get(key);
        return out == null ? null : withoutBoardBooks(out);
    }

    /** スキルボードへ移したパッシブの書は売らない(2026-12-06)。 */
    private static ShopDef withoutBoardBooks(ShopDef d) {
        boolean any = false;
        for (ShopDef.Entry e : d.items()) if (isBoardBook(e)) any = true;
        if (!any) return d;
        java.util.List<ShopDef.Entry> keep = new java.util.ArrayList<>();
        for (ShopDef.Entry e : d.items()) if (!isBoardBook(e)) keep.add(e);
        return new ShopDef(java.util.List.copyOf(keep), d.sell(), d.repair(), d.enhance(), d.identify());
    }

    private static boolean isBoardBook(ShopDef.Entry e) {
        return com.mmmo.core.registry.ModItems.PASSIVE_BOOK.getId().equals(e.item()) && com.mmmo.skillboard.SkillBoard.isBoardPassive(e.skill());
    }

    /** 今開いている店の名前(無ければ null)。 */
    @javax.annotation.Nullable
    public static ResourceLocation openShop(ServerPlayer p) {
        Open o = OPEN.get(p.getUUID());
        return o == null ? null : o.shop();
    }

    public static void close(ServerPlayer p) {
        OPEN.remove(p.getUUID());
    }

    /** 今開いている店(離れていたら閉じて null)。 */
    private static ShopDef current(ServerPlayer p) {
        Open o = OPEN.get(p.getUUID());
        if (o == null) return null;
        ShopDef def = def(o.shop());
        if (def == null || p.position().distanceTo(o.at()) > RANGE) {
            OPEN.remove(p.getUUID());
            return null;
        }
        return def;
    }

    /** 画面からの合図。 */
    public static void act(ServerPlayer p, int kind, int index) {
        if (kind == ShopActionPayload.CLOSE) {
            close(p);
            return;
        }
        ShopDef def = current(p);
        if (def == null) return;
        switch (kind) {
            case ShopActionPayload.BUY -> buy(p, def, index);
            case ShopActionPayload.SELL -> sell(p, def, index);
            case ShopActionPayload.REPAIR -> repair(p, def);
            case ShopActionPayload.IDENTIFY -> identify(p, def, index);
            // カードを付ける仕組み(2026-11-20)と強化(2026-11-21)は無くした(依頼者の指示)。ENHANCE・CARD_ATTACH・CARD_REMOVE は受け取っても何もしない
            default -> { }
        }
        send(p, OPEN.get(p.getUUID()).shop(), def);
    }

    /** 売り物の値段(装備でない物・登録の無い物は -1)。 */
    public static long price(BaselineData d, ShopDef.Entry e) {
        if (com.mmmo.core.registry.ModItems.PASSIVE_BOOK.getId().equals(e.item())) return com.mmmo.passive.Passives.bookPrice(d, e.skill(), e.level());   // パッシブの書(2026-11-16)
        if (e.isBook()) return com.mmmo.skill.SkillDefs.of(e.skill()) == null ? -1L : Baseline.bookPrice(d, e.level());
        if (com.mmmo.craft.RecipeBooks.BOOK.equals(e.item())) return Math.max(1L, Math.round(Baseline.bookPrice(d, e.level()) * com.mmmo.craft.RecipeBooks.PRICE));
        if (ShopDef.Entry.STONE.equals(e.item())) return Baseline.stonePrice(d, e.level());
        if (ShopDef.Entry.PACK.equals(e.item())) return Baseline.packPrice(d, e.level());
        if (e.isScroll()) return Baseline.scrollPrice(d, e.level());
        if (com.mmmo.combat.shot.Arrows.ARROW.equals(e.item())) return com.mmmo.combat.shot.Arrows.bundlePrice(d, e.level());   // 矢の束(2026-11-22)
        if (com.mmmo.pouch.Pouches.tierOf(e.item()) >= 0) return com.mmmo.pouch.Pouches.price(d, com.mmmo.pouch.Pouches.tierOf(e.item()));   // ポーチ(2026-12-07)
        if (ShopDef.Entry.WHISTLE.equals(e.item())) return Baseline.mountPrice(d, e.level());
        if (BuiltInRegistries.ITEM.get(e.item()) instanceof com.mmmo.mount.WyvernBoostItem) return Math.round(Baseline.mountPrice(d, e.level()) * com.mmmo.mount.Wyverns.BOOST_PRICE);   // ワイバーンの強化の品(2026-11-22)
        if (com.mmmo.fishing.Tackle.is(e.item())) return com.mmmo.fishing.Tackle.price(d, e.item(), e.level());   // 釣具(MOD が無ければ並べない。2026-12-13)
        if (e.isMaterial()) return Baseline.materialPrice(d, e.level());
        if (e.isDecor()) return Baseline.decorPrice(d, e.level());
        if (e.isBrew()) return Baseline.potionPrice(d, e.level()) * (TownServices.specialBrew(e.item().getPath(), e.level()) != null ? TownServices.specialPrice(e.item().getPath()) : 1);
        GearSlot slot = Gear.slotOf(new ItemStack(BuiltInRegistries.ITEM.get(e.item())));
        return slot == null ? -1L : Baseline.gearPrice(d, slot, e.level());
    }

    /** 買う。買えたら true。 */
    public static boolean buy(ServerPlayer p, ShopDef def, int index) {
        if (index < 0 || index >= def.items().size()) return false;
        ShopDef.Entry e = def.items().get(index);
        // ギルドのランクで割引
        long price = Math.round(com.mmmo.guild.Guild.discounted(p, price(Baseline.data(), e)) * com.mmmo.passive.Passives.buyScale(p));   // 値切り(パッシブ)
        Item item = BuiltInRegistries.ITEM.get(e.item());
        if (price < 0 || p.getInventory().getFreeSlot() < 0) {
            if (price >= 0) p.displayClientMessage(Component.translatable("mmmo.shop.full"), true);
            return false;
        }
        if (!Money.spend(p, price)) {
            p.displayClientMessage(Component.translatable("mmmo.shop.poor"), true);
            return false;
        }
        p.getInventory().add(ShopDef.goods(e.item(), e.level(), e.skill(), e.target()));
        // 露天商の品は一点もの(売れたら他の人の店からも消える)
        ResourceLocation shop = openShop(p);
        if (shop != null) com.mmmo.economy.Peddlers.onBought(p, shop, index);
        return true;
    }

    /** 持ち物の枠 slot の装備を鑑定できるか(未鑑定の装備)。 */
    public static boolean identifiable(ServerPlayer p, int slot) {
        Inventory inv = p.getInventory();
        return slot >= 0 && slot < inv.items.size() && Gear.unidentified(inv.items.get(slot));
    }

    /** 鑑定する(未鑑定の印を外し、補正値が見えて効くようになる)。できたら true。 */
    public static boolean identify(ServerPlayer p, ShopDef def, int slot) {
        if (!def.identify() || !identifiable(p, slot)) return false;
        ItemStack stack = p.getInventory().items.get(slot);
        if (!Money.spend(p, Gear.identifyCost(Baseline.data(), stack))) {
            p.displayClientMessage(Component.translatable("mmmo.shop.poor"), true);
            return false;
        }
        Gear.identify(stack);
        p.displayClientMessage(Component.translatable("mmmo.shop.identified", stack.getHoverName()), true);
        if (Gear.data(stack).rarity() == com.mmmo.core.balance.GearRarity.MYTHIC) com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.MYTHIC, 1);   // 称号(2026-11-25)
        if (Gear.revealGrade(Gear.data(stack).rarity()) > 0)
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.mmmo.economy.IdentifyRevealPayload(stack.copy()));   // レア以上の演出
        Progression.applyStats(p, false);
        return true;
    }

    /** 持ち物の枠 slot の装備を売れるか(着けている物・利き手の物・装備でない物・デザリアの武器は売れない)。 */
    public static boolean sellable(ServerPlayer p, int slot) {
        Inventory inv = p.getInventory();
        return slot >= 0 && slot < inv.items.size() && slot != inv.selected && Gear.isGear(inv.items.get(slot)) && !com.mmmo.desaria.Desarias.isArms(inv.items.get(slot));
    }

    /** 売る。売れたら true。 */
    public static boolean sell(ServerPlayer p, ShopDef def, int slot) {
        if (!def.sell() || !sellable(p, slot)) return false;
        ItemStack stack = p.getInventory().items.get(slot);
        long price = Math.round(Gear.sellPrice(Baseline.data(), stack) * com.mmmo.passive.Passives.sellScale(p));   // 商いの目(パッシブ)
        p.getInventory().items.set(slot, ItemStack.EMPTY);
        Money.add(p, price);
        return true;
    }

    /** 持っている装備の全部(持ち物・防具枠・利き手でない手・装飾品)。 */
    private static List<ItemStack> allGear(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : p.getInventory().items) if (Gear.isGear(s)) out.add(s);
        for (ItemStack s : p.getInventory().offhand) if (Gear.isGear(s)) out.add(s);
        for (ItemStack s : GearEvents.worn(p)) if (Gear.isGear(s)) out.add(s);
        return out;
    }

    /** 持っている装備を全部直す費用。 */
    public static long repairCost(ServerPlayer p) {
        long sum = 0;
        for (ItemStack s : allGear(p)) sum += Gear.repairCost(Baseline.data(), s);
        return sum;
    }

    /** 全部直す。直したら true。 */
    public static boolean repair(ServerPlayer p, ShopDef def) {
        if (!def.repair()) return false;
        long cost = repairCost(p);
        if (cost <= 0) return false;
        if (!Money.spend(p, cost)) {
            p.displayClientMessage(Component.translatable("mmmo.shop.poor"), true);
            return false;
        }
        for (ItemStack s : allGear(p)) Gear.repair(s);
        Progression.applyStats(p, false);
        Progression.sync(p);
        return true;
    }

    private static void send(ServerPlayer p, ResourceLocation key, ShopDef def) {
        send(p, key, def, ShopStatePayload.RESULT_NONE);
    }

    private static void send(ServerPlayer p, ResourceLocation key, ShopDef def, int result) {
        if (p.connection == null) return;
        BaselineData d = Baseline.data();
        List<ShopStatePayload.Buy> buys = new ArrayList<>();
        for (ShopDef.Entry e : def.items()) buys.add(new ShopStatePayload.Buy(e.item().toString(), e.level(), com.mmmo.guild.Guild.discounted(p, price(d, e)), e.skill(), e.target()));
        List<ShopStatePayload.Sell> sells = new ArrayList<>();
        if (def.sell()) {
            for (int slot = 0; slot < p.getInventory().items.size(); slot++) {
                if (sellable(p, slot)) sells.add(new ShopStatePayload.Sell(slot, Gear.sellPrice(d, p.getInventory().items.get(slot))));
            }
        }
        Money.sync(p);
        List<ShopStatePayload.Enhance> enhances = new ArrayList<>();
        // 強化は無くした(依頼者の指示 2026-11-21)。通信の形は前のまま、強化の一覧は空で送る
        List<ShopStatePayload.CardSlot> cards = new ArrayList<>();   // カードを付ける仕組みは無くした(2026-11-20)。通信の形は前のまま空で送る
        List<ShopStatePayload.Sell> identifies = new ArrayList<>();
        if (def.identify()) {
            for (int slot = 0; slot < p.getInventory().items.size(); slot++) {
                if (identifiable(p, slot)) identifies.add(new ShopStatePayload.Sell(slot, Gear.identifyCost(d, p.getInventory().items.get(slot))));
            }
        }
        PacketDistributor.sendToPlayer(p, new ShopStatePayload(key.getPath(), buys, sells, def.repair() ? repairCost(p) : -1L, def.sell(), def.enhance(), enhances, cards, result,
                def.identify(), identifies));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPEN.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        OPEN.clear();
    }
}
