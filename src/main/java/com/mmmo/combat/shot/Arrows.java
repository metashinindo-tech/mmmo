package com.mmmo.combat.shot;

import com.mmmo.skill.SkillDef;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 弓の矢(依頼者の決定 2026-11-20: 撃った本数だけ持ち物の矢が減る。矢が無いと撃てない)。
 * 矢 = 持ち物の矢(タグ minecraft:arrows)。クリエイティブは減らない。
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.mmmo.Mmmo.MOD_ID)
public final class Arrows {

    /**
     * 矢の入手(依頼者の決定 2026-11-22: 最初に 2 スタック貰える + 買える)。最初の矢 = 1 人 1 回、入った時に STARTER_STACKS × 64 本。
     * 売り場 = 全部の雑貨屋(店の名前に general を含む店)に 64 本の束を足す(withArrows)。束の値段 = その店の品の一番低いレベルの薬 1 つの値段 × BUNDLE_PRICE。
     */
    public static final int STARTER_STACKS = 2, BUNDLE = 64;
    public static final double BUNDLE_PRICE = 1.0;
    public static final net.minecraft.resources.ResourceLocation ARROW = net.minecraft.resources.ResourceLocation.withDefaultNamespace("arrow");

    @net.neoforged.bus.api.SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) starter(p);
    }

    /** 最初の矢を渡す(まだなら)。渡したら true。 */
    public static boolean starter(ServerPlayer p) {
        if (p.getData(com.mmmo.core.registry.ModAttachments.ARROW_KIT)) return false;
        p.setData(com.mmmo.core.registry.ModAttachments.ARROW_KIT, true);
        for (int i = 0; i < STARTER_STACKS; i++) {
            ItemStack s = new ItemStack(net.minecraft.world.item.Items.ARROW, BUNDLE);
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
        return true;
    }

    /** 雑貨屋なら、矢の束を売り物に足す。 */
    public static com.mmmo.economy.ShopDef withArrows(net.minecraft.resources.ResourceLocation shop, com.mmmo.economy.ShopDef def) {
        if (!shop.getPath().contains("general")) return def;
        for (com.mmmo.economy.ShopDef.Entry e : def.items()) if (ARROW.equals(e.item())) return def;
        int level = Integer.MAX_VALUE;
        for (com.mmmo.economy.ShopDef.Entry e : def.items()) level = Math.min(level, e.level());
        java.util.List<com.mmmo.economy.ShopDef.Entry> items = new java.util.ArrayList<>(def.items());
        items.add(new com.mmmo.economy.ShopDef.Entry(ARROW, level == Integer.MAX_VALUE ? 1 : Math.max(1, level), "", ""));
        return new com.mmmo.economy.ShopDef(java.util.List.copyOf(items), def.sell(), def.repair(), def.enhance(), def.identify());
    }

    /** 矢の束の値段。 */
    public static long bundlePrice(com.mmmo.core.balance.BaselineData d, int level) {
        return Math.max(1L, Math.round(com.mmmo.core.balance.Baseline.potionPrice(d, level) * BUNDLE_PRICE));
    }

    /** 矢を使わない弓のスキル(札を投げる)。 */
    public static final Set<String> ARROWLESS = Set.of("ace_card");
    /** 矢を撃たない弓のスキル(罠・場)。 */
    public static final Set<String> NO_SHOT = Set.of("hunter_trap", "hunter_ultimate");
    /** 弓でしか使えないスキル(依頼者の指示 2026-11-20)。 */
    public static final Set<String> BOW_ONLY = Set.of("leap_shot", "hunter_volley");   // 散らし射ち(2026-11-25)
    /** 空へ射上げる 1 本だけの範囲の技。 */
    public static final Set<String> SKY_SHOT = Set.of("arrow_rain");
    /** 「矢が無い」を出す間(tick)。 */
    public static final int WARN_TICKS = 40;

    /** 今撃つ矢を数えない(札など。SkillEffects が囲む)。 */
    public static final ThreadLocal<Boolean> FREE = ThreadLocal.withInitial(() -> false);
    private static final Map<ServerPlayer, Long> WARNED = new WeakHashMap<>();

    private Arrows() {}

    /** 模擬のプレイヤー(テスト・他の MOD の機械)も数えるか(矢の GameTest だけ true にする)。 */
    public static boolean strictFake;

    public static boolean free(LivingEntity e) {
        if (!(e instanceof ServerPlayer p) || p.getAbilities().instabuild || FREE.get()) return true;
        return p instanceof net.neoforged.neoforge.common.util.FakePlayer && !strictFake;
    }

    public static int count(ServerPlayer p) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(ItemTags.ARROWS)) n += s.getCount();
        for (ItemStack s : p.getInventory().offhand) if (s.is(ItemTags.ARROWS)) n += s.getCount();
        return n + com.mmmo.pouch.PouchStore.inPouches(p, s -> s.is(ItemTags.ARROWS));   // ポーチの中の矢も撃てる(依頼者 2026-12-07)
    }

    public static boolean has(LivingEntity e, int n) {
        return n <= 0 || free(e) || count((ServerPlayer) e) >= n;
    }

    /** n 本減らす。足りなければ何もせず false。 */
    public static boolean take(LivingEntity e, int n) {
        if (n <= 0 || free(e)) return true;
        ServerPlayer p = (ServerPlayer) e;
        if (count(p) < n) return false;
        return com.mmmo.pouch.PouchStore.take(p, s -> s.is(ItemTags.ARROWS), n);   // 持ち物 → ポーチの順(2026-12-07)
    }

    /** 「矢が無い」(続けて出さない)。 */
    public static void warn(LivingEntity e) {
        if (!(e instanceof ServerPlayer p)) return;
        long now = p.serverLevel().getGameTime();
        Long last = WARNED.get(p);
        if (last != null && now - last < WARN_TICKS) return;
        WARNED.put(p, now);
        p.displayClientMessage(Component.translatable("mmmo.no_arrows"), true);
    }

    /** そのスキルで撃つ矢の本数(弓を持っていなければ 0)。hits = 動きの連撃の数。 */
    public static int need(LivingEntity e, String id, SkillDef def, int hits) {
        if (!MagicBolt.isBow(e) || id == null || ARROWLESS.contains(id) || NO_SHOT.contains(id)) return 0;
        if (SKY_SHOT.contains(id)) return 1;
        return switch (def.effect()) {
            case SkillDef.PROJECTILE -> Math.max(1, Math.max(def.extra().count(), hits));
            case "trick" -> Math.max(1, def.extra().count());
            default -> 0;
        };
    }
}
