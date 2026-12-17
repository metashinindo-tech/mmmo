package com.mmmo.combat.element;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearIds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Stat;
import com.mmmo.world.Continent;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 属性(依頼者の決定 2026-11-16: Wynncraft と同じ。地・雷・水・火・風。効き方・耐性・追加効果も Wynncraft を参考に)。
 * <ul>
 *   <li>武器の傷は無属性と属性に分かれる(データ部品 mmmo:elements = 属性ごとの割合)。属性の分 × (1 + 属性の傷 % + 全属性の傷 % + 結び付いた能力値の点 × PER_POINT)</li>
 *   <li>属性の守りは固定の量(Wynncraft): 防具の素の守り(データ部品 mmmo:element_defense)の合計に、属性の守り % をその絶対値に掛けて足す(素 + |素| × %)。
 *       敵の攻撃の属性の分から守りの量を引く。マイナスの守りはその分だけ多く受ける(守りの能力値で減らない真の傷)</li>
 *   <li>敵も同じ: 敵の属性の守り(定義の elements。棲む地域の既定あり)がプラスなら属性の分から引き、マイナス(弱点)ならその属性を少しでも含む攻撃に固定の量を足す</li>
 *   <li>敵の攻撃は大半が無属性で、MOB_SHARE だけが敵の属性(Wynncraft の敵の多くは無属性の傷が主)</li>
 *   <li>弱点の巡りは Wynncraft と同じ: 地 ← 風、雷 ← 地、水 ← 雷、火 ← 水、風 ← 火</li>
 * </ul>
 * 固定の量は、敵の守り = 敵のレベルの雑魚の体力の割合、防具の素の守り = 装備のレベルの雑魚の攻撃の割合で決める。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Elements {

    public static final double PER_POINT = 0.01;
    /** 敵の攻撃のうち敵の属性の割合。 */
    public static final double MOB_SHARE = 0.3;
    /** 敵の属性の守りの既定(雑魚の体力の割合): 地域の属性は +RESIST、その弱点の属性は −WEAK。 */
    public static final double WEAK = 0.08, RESIST = 0.05;
    /** 防具の素の守り(雑魚の攻撃の割合)の幅・マイナスになる確率・レア度ごとの数(ノーマル〜ミシック)。 */
    public static final double ARMOR_MIN = 0.05, ARMOR_MAX = 0.15, ARMOR_NEGATIVE = 0.25;
    public static final int[] ARMOR_COUNT = {0, 1, 2, 3, 4, 5};
    /** レア度ごとの武器の属性の割合(ノーマル〜ミシック)、製作の地域の武器の割合。 */
    public static final float[] RARITY_SHARE = {0F, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F};
    public static final float CRAFTED_SHARE = 0.3F;
    /** 製作の地域の防具の素の守り(地域の属性。雑魚の攻撃の割合)。 */
    public static final double CRAFTED_ARMOR = 0.1;

    /** 着けている防具の素の守りの合計(属性の順)。 */
    private static final Map<UUID, double[]> RAW = new HashMap<>();

    /** 能力値の点(振り分け + 装備。Progression.applyStats から)。 */
    private static final Map<UUID, double[]> POINTS = new HashMap<>();

    private Elements() {}

    public static void refresh(ServerPlayer p, double[] pointsByStat) {
        POINTS.put(p.getUUID(), pointsByStat.clone());
        double[] raw = new double[Element.values().length];
        for (ItemStack s : p.getArmorSlots()) for (Map.Entry<Element, Float> e : armorRaw(s).entrySet()) raw[e.getKey().ordinal()] += e.getValue();
        RAW.put(p.getUUID(), raw);
    }

    /** 防具の素の守り(ジェムの分を含む。マイナスあり)。 */
    public static Map<Element, Float> armorRaw(ItemStack s) {
        Map<String, Float> m = s.get(ModDataComponents.ELEMENT_DEFENSE.get());
        Map<Element, Float> out = new EnumMap<>(Element.class);
        if (m != null) {
            for (Map.Entry<String, Float> e : m.entrySet()) {
                Element el = Element.byId(e.getKey());
                if (el != null && e.getValue() != 0) out.put(el, e.getValue());
            }
        }
        out.values().removeIf(v -> v == 0F);
        return out;
    }

    /** そのプレイヤーの属性の守りの量 = 素 + |素| × (属性の守り % + 全属性の守り %)。 */
    public static double defense(Player p, Element e) {
        double[] v = RAW.get(p.getUUID());
        double raw = v == null ? 0 : v[e.ordinal()];
        return total(raw, GearIds.value(p, e.defenseAffix()) + GearIds.value(p, com.mmmo.loot.AffixType.ELEMENTAL_DEFENSE));
    }

    /** 素 + |素| × %(Wynncraft の属性の守りの式。純関数)。 */
    public static double total(double raw, double pct) {
        return raw + Math.abs(raw) * pct;
    }

    public static double points(Player p, Stat s) {
        double[] v = POINTS.get(p.getUUID());
        return v == null ? 0 : v[s.ordinal()];
    }

    // ---- 武器の属性

    /** 武器の属性の割合(ジェムの分を含む。無ければ空)。 */
    public static Map<Element, Float> shares(ItemStack s) {
        Map<String, Float> raw = s.get(ModDataComponents.ELEMENTS.get());
        Map<Element, Float> out = new EnumMap<>(Element.class);
        float sum = 0;
        if (raw != null) {
            for (Map.Entry<String, Float> e : raw.entrySet()) {
                Element el = Element.byId(e.getKey());
                if (el == null || e.getValue() <= 0) continue;
                float v = Math.min(e.getValue(), 1F - sum);
                if (v <= 0) break;
                out.put(el, v);
                sum += v;
            }
        }
        return out;
    }

    public static ItemStack set(ItemStack s, Element e, float share) {
        Map<String, Float> m = new LinkedHashMap<>();
        m.put(e.id(), Math.max(0F, Math.min(1F, share)));
        s.set(ModDataComponents.ELEMENTS.get(), m);
        return s;
    }

    /** 地域の属性。 */
    public static Element regionElement(Continent.Region r) {
        return switch (r) {
            case RIEFE -> Element.AIR;
            case ELDA -> Element.EARTH;
            case CALM, ASHVEL -> Element.FIRE;
            case GLACIE -> Element.WATER;
            case NOCTE -> Element.THUNDER;
        };
    }

    public static Element regionAt(double x, double z) {
        return regionElement(Continent.regionAt(x, z));
    }

    /** 落とし物に属性を付ける(武器 = 属性の傷、防具 = 素の守り。属性は乱数。地域には関係しない: 依頼者の指示 2026-11-16。fixed は前の版の名残りで使わない)。 */
    public static ItemStack onDrop(ItemStack s, double x, double z, boolean fixed, RandomSource rnd) {
        if (s.getItem() instanceof com.mmmo.loot.GearArmorItem) return armorDefense(s, rnd);
        if (!(s.getItem() instanceof WeaponItem) || s.isEmpty()) return s;
        GearRarity r = Gear.data(s).rarity();
        float share = RARITY_SHARE[Math.min(r.ordinal(), RARITY_SHARE.length - 1)];
        if (share <= 0) return s;
        Element e = Element.values()[rnd.nextInt(Element.values().length)];
        return set(s, e, share);
    }

    /** 防具の素の守り: レア度の数だけ乱数の属性に、装備のレベルの雑魚の攻撃 × ARMOR_MIN〜MAX(ARMOR_NEGATIVE の確率でマイナス)。 */
    public static ItemStack armorDefense(ItemStack s, RandomSource rnd) {
        com.mmmo.loot.GearData g = Gear.data(s);
        int n = ARMOR_COUNT[Math.min(g.rarity().ordinal(), ARMOR_COUNT.length - 1)];
        if (n <= 0) return s;
        double unit = com.mmmo.core.balance.Baseline.mobAttack(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.balance.MobRole.MINION, g.level());
        java.util.List<Element> pool = new java.util.ArrayList<>(java.util.List.of(Element.values()));
        Map<String, Float> m = new LinkedHashMap<>();
        for (int k = 0; k < n && !pool.isEmpty(); k++) {
            Element e = pool.remove(rnd.nextInt(pool.size()));
            double v = unit * (ARMOR_MIN + (ARMOR_MAX - ARMOR_MIN) * rnd.nextDouble());
            m.put(e.id(), (float) (rnd.nextDouble() < ARMOR_NEGATIVE ? -v : v));
        }
        s.set(ModDataComponents.ELEMENT_DEFENSE.get(), m);
        return s;
    }

    /** 製作の地域の防具の素の守り(地域の属性)。 */
    public static ItemStack craftedArmor(ItemStack s, Element e) {
        double unit = com.mmmo.core.balance.Baseline.mobAttack(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.balance.MobRole.MINION, Gear.data(s).level());
        s.set(ModDataComponents.ELEMENT_DEFENSE.get(), Map.of(e.id(), (float) (unit * CRAFTED_ARMOR)));
        return s;
    }

    /** 製作の地域の武器の属性(アイテムの名前の頭 = 地域)。 */
    @Nullable
    public static Element craftedRegion(String itemPath) {
        if (itemPath.startsWith("riefe_")) return Element.AIR;
        if (itemPath.startsWith("elda_")) return Element.EARTH;
        if (itemPath.startsWith("calm_")) return Element.FIRE;
        if (itemPath.startsWith("glacie_")) return Element.WATER;
        if (itemPath.startsWith("nocte_")) return Element.THUNDER;
        return null;
    }

    // ---- 敵

    /** 敵の属性の守り(雑魚の体力の割合。+ = 耐性、− = 弱点)。定義が無ければ棲む地域の既定。 */
    public static double mobDefenseRatio(MmmoMob m, Element e) {
        Map<String, Float> own = m.def().elements();
        if (!own.isEmpty()) return own.getOrDefault(e.id(), 0F);
        Element home = regionAt(m.getX(), m.getZ());
        if (e == home) return RESIST;
        if (e == home.weakTo()) return -WEAK;
        return 0;
    }

    /** 敵の弱点の属性(守りがマイナスの属性。体力の札と帯の横に出す: 依頼者の指示 2026-11-17)。 */
    public static java.util.List<Element> mobWeaknesses(MmmoMob m) {
        java.util.List<Element> out = new java.util.ArrayList<>();
        for (Element e : Element.values()) if (mobDefenseRatio(m, e) < 0) out.add(e);
        return out;
    }

    /** 弱点の文(「弱点 火」。属性ごとにその色)。無ければ空。 */
    public static net.minecraft.network.chat.Component weaknessText(MmmoMob m) {
        java.util.List<Element> weak = mobWeaknesses(m);
        if (weak.isEmpty()) return net.minecraft.network.chat.Component.empty();
        net.minecraft.network.chat.MutableComponent c = net.minecraft.network.chat.Component.translatable("mmmo.hud.weakness").withColor(0xB0B0B0);
        for (Element e : weak) c.append(" ").append(net.minecraft.network.chat.Component.translatable(e.nameKey()).withColor(e.color));
        return c;
    }

    /** 敵の属性の守りの量。 */
    public static double mobDefense(MmmoMob m, Element e) {
        return mobDefenseRatio(m, e) * com.mmmo.core.balance.Baseline.mobHp(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.balance.MobRole.MINION, m.mobLevel());
    }

    /** 敵の攻撃の属性。 */
    public static Element mobAttack(MmmoMob m) {
        Element own = Element.byId(m.def().attackElement());
        return own != null ? own : regionAt(m.getX(), m.getZ());
    }

    // ---- 傷の計算(純関数)

    /**
     * プレイヤーの与える傷(純関数): 無属性の分 + Σ 属性の分。属性の分 = 傷 × 割合 × (1 + 上乗せ) から敵の守りを引く(0 未満にしない)。
     * 敵の守りがマイナス(弱点)なら、その属性を含む攻撃に |守り| を足す。
     */
    public static double outgoing(double damage, Map<Element, Float> shares, Map<Element, Double> bonus, Map<Element, Double> mobDef) {
        double neutral = 1.0, total = 0;
        for (Map.Entry<Element, Float> e : shares.entrySet()) {
            neutral -= e.getValue();
            double part = damage * e.getValue() * Math.max(0, 1 + bonus.getOrDefault(e.getKey(), 0.0));
            double def = mobDef.getOrDefault(e.getKey(), 0.0);
            total += def >= 0 ? Math.max(0, part - def) : part - def;
        }
        return damage * Math.max(0, neutral) + total;
    }

    /** 受ける傷(純関数): 属性の分(share)から守りの量を引く(0 未満にしない)。マイナスの守りは足す。 */
    public static double incoming(double damage, double share, double defense) {
        double part = damage * share;
        return damage - part + (defense >= 0 ? Math.max(0, part - defense) : part - defense);
    }

    /** そのプレイヤーの属性の傷の上乗せ(補正値 + 能力値の点)。 */
    public static double bonus(Player p, Element e) {
        return GearIds.value(p, e.damageAffix()) + GearIds.value(p, com.mmmo.loot.AffixType.ELEMENTAL_DAMAGE) + points(p, e.stat) * PER_POINT;
    }

    @Nullable
    private static MmmoMob mobOf(@Nullable Entity e) {
        if (e instanceof MmmoMob m) return m;
        return null;
    }

    /**
     * 属性の傷の割合(装備の行・属性の点)は補正として足す(依頼者の決定 2026-11-25: DamageSum)。属性の割合で重みを付けた分。
     * 敵の属性の守り(固定で引く)は決まりなので、下の onDamage(補正を掛ける前)のまま。
     */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        if (event.getSource().getEntity() instanceof ServerPlayer p && victim instanceof MmmoMob) {
            Map<Element, Float> shares = shares(p.getMainHandItem());
            double add = 0;
            for (Map.Entry<Element, Float> e : shares.entrySet()) add += e.getValue() * bonus(p, e.getKey());
            if (add != 0) com.mmmo.combat.DamageSum.out(victim, event.getSource(), add);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)   // 補正(DamageSum)を掛ける前に、属性の守りを引く(2026-11-25)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        Entity src = event.getSource().getEntity();
        // プレイヤー → 敵(手に持った武器の属性。割合の補正は onDamageBonus で足すので、ここは 0)
        if (src instanceof ServerPlayer p && victim instanceof MmmoMob mob) {
            Map<Element, Float> shares = shares(p.getMainHandItem());
            if (shares.isEmpty()) return;
            Map<Element, Double> bonus = new EnumMap<>(Element.class), def = new EnumMap<>(Element.class);
            for (Element e : shares.keySet()) {
                bonus.put(e, 0.0);
                def.put(e, mobDefense(mob, e));
            }
            event.setNewDamage((float) outgoing(event.getNewDamage(), shares, bonus, def));
            return;
        }
        // 敵 → プレイヤー(敵の属性と防具の属性の守り)
        MmmoMob mob = mobOf(src);
        if (mob != null && victim instanceof ServerPlayer p) {
            Element e = mobAttack(mob);
            event.setNewDamage((float) incoming(event.getNewDamage(), MOB_SHARE, defense(p, e)));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        POINTS.remove(event.getEntity().getUUID());
        RAW.remove(event.getEntity().getUUID());
    }
}
