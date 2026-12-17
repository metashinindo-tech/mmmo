package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.GearIds;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 装備の補正値(Wynncraft 式): 付き方(数・重なり・マイナス・個体差の幅・★)と効き目。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GearIdGameTests {

    /** レア度の数(+ 確率で 1)、同じ種類は 1 つ、マイナスは上限まで・マイナスになれる種類だけ、個体差はプラス 30〜130%・マイナス 70〜130%。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void idsRollLikeWynncraft(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Affix a = d.growth().affix();
        RandomSource rnd = RandomSource.create(7);
        boolean sawNegative = false, sawExtra = false;
        for (int group = 0; group < 3; group++) {
            for (GearRarity rarity : GearRarity.values()) {
                for (int k = 0; k < 60; k++) {
                    GearData g = GearGen.roll(d, 15, rarity, group, rnd);
                    long negs = g.affixes().stream().filter(GearData.Affix::negative).count();
                    int n = GearGen.lines(a, rarity, group), size = (int) (g.affixes().size() - negs);   // 良い行の数(マイナスは別。2026-11-16)
                    T.check(size >= n && size <= (n == 0 ? 0 : n + 1), rarity + " の数: " + size);
                    T.check(rarity.ordinal() >= GearRarity.RARE.ordinal() || negs == 0, "レア未満にマイナス: " + g.affixes());
                    if (size > n) sawExtra = true;
                    T.check(g.affixes().stream().map(GearData.Affix::type).distinct().count() == g.affixes().size(), "同じ種類が重なった: " + g.affixes());
                    long neg = g.affixes().stream().filter(GearData.Affix::negative).count();
                    T.check(neg <= a.negativeMax(), "マイナスが多すぎる: " + neg);
                    for (GearData.Affix x : g.affixes()) {
                        T.check(a.id(x.type().id()).weight(group) > 0, "出ない部位に出た: " + x.type() + " " + group);
                        if (x.negative()) {
                            sawNegative = true;
                            T.check(a.id(x.type().id()).negative(), "マイナスになれない種類がマイナス: " + x.type());
                            T.check(x.roll() >= Baseline.ID_NEG_MIN - 1e-6 && x.roll() <= Baseline.ID_NEG_MAX + 1e-6, "マイナスの幅: " + x.roll());
                            T.check(Gear.affixValue(d, g, x) < 0, "マイナスの行の値が負でない");
                        } else {
                            T.check(x.roll() >= Baseline.ID_POS_MIN - 1e-6 && x.roll() <= Baseline.ID_POS_MAX + 1e-6, "プラスの幅: " + x.roll());
                            T.check(Gear.affixValue(d, g, x) > 0, "プラスの行の値が正でない: " + x.type());
                        }
                    }
                }
            }
        }
        T.check(sawNegative && sawExtra, "マイナスか、1 つ多い行が一度も出ない");
        // 属性の傷・属性の守りは追加効果に付かない(2026-11-28)
        for (AffixType t : AffixType.values()) T.check(t.element() == (t.getSerializedName().matches("(earth|thunder|water|fire|air|elemental)_(damage|defense)")) && (!t.element() || !com.mmmo.loot.GearGen.allowed(t, 0) && !com.mmmo.loot.GearGen.allowed(t, 1)), t + " の属性の行");
        // 出来の %(2026-11-28。Wynncraft の付与値の %): 良い行は範囲の下 0%・上 100%、マイナスは小さいほど良い
        AffixType at = AffixType.values()[0];
        T.check(Gear.rollPercent(new GearData.Affix(at, (float) Baseline.ID_POS_MIN, false)) == 0 && Gear.rollPercent(new GearData.Affix(at, (float) Baseline.ID_POS_MAX, false)) == 100
                && Gear.rollPercent(new GearData.Affix(at, -0.2F, false)) == 50, "良い行の %");
        T.check(Gear.rollPercent(new GearData.Affix(at, (float) Baseline.ID_NEG_MAX, true)) == 0 && Gear.rollPercent(new GearData.Affix(at, (float) Baseline.ID_NEG_MIN, true)) == 100
                && Gear.rollPercent(new GearData.Affix(at, 5F, false)) == 100 && Gear.rollPercent(new GearData.Affix(at, Float.NaN, false)) == 0, "マイナスの行と範囲外の %");
        // 全部の種類に表示の文と基準値
        for (AffixType t : AffixType.values()) T.check(Gear.affixValue(d, t, 15, 0) > 0, t + " の基準値が 0");
        helper.succeed();
    }

    private static ItemStack sword(List<GearData.Affix> ids) {
        ItemStack s = new ItemStack(ModItems.SWORD.get());
        s.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.LEGEND, 0F, List.of(), ids, GearData.MAX_DURABILITY));
        return s;
    }

    /** 着けると効く: 移動速度・スキルのマナ消費・経験値と落とし物・傷の式・回復・爆発。マイナスは逆に効く。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void idsTakeEffect(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = T.fakePlayer(helper, "ider");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        double speed0 = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword(List.of(
                new GearData.Affix(AffixType.WALK_SPEED, 0F), new GearData.Affix(AffixType.SPELL_COST_1, 0F), new GearData.Affix(AffixType.SPELL_COST_2, 0F, true),
                new GearData.Affix(AffixType.XP_BONUS, 0F), new GearData.Affix(AffixType.LOOT_BONUS, 0F), new GearData.Affix(AffixType.HP_REGEN, 0F),
                new GearData.Affix(AffixType.MANA_REGEN, 0F), new GearData.Affix(AffixType.EXPLODING, 0F))));
        Progression.applyStats(p, false);
        BaselineData.Affix a = d.growth().affix();
        double rm = a.rarityMultOf(GearRarity.LEGEND);   // 良い行のレア度の倍率(2026-11-22)。マイナスの行には掛からない
        T.near(GearIds.value(p, AffixType.WALK_SPEED), a.id("walk_speed").base() * rm, 1e-6, "移動速度の値");
        T.check(p.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed0, "移動速度が上がらない");
        // スキルのマナは枠を区別しない(2026-11-15): 全部の行を足して、どの枠にも効く
        double cut = a.id("spell_cost_1").base() * rm - a.id("spell_cost_2").base();
        for (int k = 0; k < 4; k++) T.near(GearIds.spellCost(p, k, 100F, 0), 100 * (1 - cut), 1e-3, "枠 " + (k + 1) + " のマナ消費");
        // 減らす量はパッシブなどと足し合わせ、合計 75% で止まる(2026-11-25)
        T.near(GearIds.spellCost(p, 0, 100F, 5.0), 100 * (1 - GearIds.SPELL_COST_CUT_MAX), 1e-3, "マナ消費の減りの上限");
        T.near(GearIds.costCut(-5.0), GearIds.PCT_FLOOR, 1e-9, "マナ消費の増えの下限");
        T.near(GearIds.xpScale(p), 1 + a.id("xp_bonus").base() * rm, 1e-6, "経験値の倍率");
        T.near(GearIds.lootScale(p), 1 + a.id("loot_bonus").base() * rm, 1e-6, "落とし物の倍率");
        T.near(GearIds.scaled(100, 10, 0.1), 121, 1e-6, "傷の式");
        // 回復
        p.setHealth(p.getMaxHealth() * 0.5F);
        float h0 = p.getHealth();
        GearIds.regen(p);
        T.check(p.getHealth() > h0, "体力が回復しない");
        // 体力の回復がマイナスでも減らない(依頼者の指示 2026-11-16)
        try {
            var f = GearIds.class.getDeclaredField("VALUES");
            f.setAccessible(true);
            @SuppressWarnings("unchecked") var map = (java.util.Map<java.util.UUID, double[]>) f.get(null);
            double[] saved = map.get(p.getUUID());
            double[] neg = saved == null ? new double[AffixType.values().length] : saved.clone();
            neg[AffixType.HP_REGEN.ordinal()] = -5;
            map.put(p.getUUID(), neg);
            float h1 = p.getHealth();
            GearIds.regen(p);
            T.check(p.getHealth() >= h1, "体力の回復のマイナスで減った");
            if (saved == null) map.remove(p.getUUID());
            else map.put(p.getUUID(), saved);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        // 爆発: 倒れた敵の周りの敵に傷
        Zombie dead = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5F, 2F, 2.5F);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3.5F, 2F, 2.5F);
        float n0 = near.getHealth();
        GearIds.explode(p, dead);
        T.check(near.getHealth() < n0, "爆発で周りの敵に傷が入らない");
        // 外すと消える
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Progression.applyStats(p, false);
        T.check(GearIds.value(p, AffixType.WALK_SPEED) == 0 && Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed0) < 1e-9, "外しても残る");
        helper.succeed();
    }
    /**
     * 攻撃速度の段階: 武器の基本の段階は今の通常の段の一巡の速さに一番近い段階。補正値は個体差なしの ±1 段で、
     * 着けると能力値に入り、通常攻撃の再生の速さが 1 段ごとに表の倍率だけ変わる(両端で止まる)。
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void attackSpeedTiers(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        Object[][] weapons = {{ModItems.SWORD.get(), com.mmmo.combat.weapon.WeaponTypes.SWORD_COMBO}, {ModItems.STAFF.get(), com.mmmo.combat.weapon.WeaponTypes.STAFF_COMBO},
                {ModItems.SPEAR.get(), com.mmmo.combat.weapon.WeaponTypes.SPEAR_COMBO}, {ModItems.DAGGER.get(), com.mmmo.combat.weapon.WeaponTypes.DAGGER_COMBO},
                {ModItems.BOW.get(), com.mmmo.combat.weapon.WeaponTypes.BOW_COMBO}};
        for (Object[] w : weapons) {
            String[] combo = (String[]) w[1];
            double cycle = 0;
            for (String m : combo) cycle += com.mmmo.combat.motion.MotionTiming.get(m).realRecovery();
            ItemStack stack = new ItemStack((net.minecraft.world.item.Item) w[0]);
            var want = com.mmmo.combat.weapon.AttackSpeed.nearest(combo.length / cycle);
            T.check(com.mmmo.combat.weapon.AttackSpeed.base(stack) == want, stack + " の基本の段階: " + com.mmmo.combat.weapon.AttackSpeed.base(stack) + "(一巡の速さでは " + want + ")");
            T.near(com.mmmo.combat.weapon.AttackSpeed.play(stack, 0), 1.0, 1e-6, stack + " の基本の段階の速さ");
        }
        // 補正値: 個体差あり(2026-11-15)・マイナスあり
        T.near(Gear.affixValue(d, AffixType.ATTACK_SPEED, 20, 0.3), 1.3, 1e-6, "段の値");
        RandomSource rnd = RandomSource.create(3);
        boolean saw = false;
        boolean varied = false;
        for (int k = 0; k < 400; k++)
            for (GearData.Affix a : GearGen.roll(d, 15, GearRarity.LEGEND, 0, rnd).affixes())
                if (a.type() == AffixType.ATTACK_SPEED) {
                    saw = true;
                    varied |= a.roll() != 0F;   // 段にも個体差(2026-11-15)
                }
        T.check(saw && varied, "攻撃速度の補正値が出ないか、個体差が無い");
        // 着けると効く: 剣 +2 段 = 1.25 倍、短剣(とても速い)+2 段 = 極めて速いで止まる、槍 −1 段 = 0.9 倍
        ServerPlayer p = T.fakePlayer(helper, "speeder");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        GearData.Affix up = new GearData.Affix(AffixType.ATTACK_SPEED, 0F), down = new GearData.Affix(AffixType.ATTACK_SPEED, 0F, true);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, armor(List.of(up)));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword(List.of(up)));
        Progression.applyStats(p, false);
        T.check(com.mmmo.combat.weapon.AttackSpeed.bonus(p) == 2, "段の合計: " + com.mmmo.combat.weapon.AttackSpeed.bonus(p));
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(p), 1.25, 1e-6, "剣 +2 段の速さ");
        ItemStack dagger = new ItemStack(ModItems.DAGGER.get());
        dagger.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.LEGEND, 0F, List.of(), List.of(up), GearData.MAX_DURABILITY));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, dagger);
        Progression.applyStats(p, false);
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(p), 1.12, 1e-6, "短剣 +2 段の速さ(極めて速いで止まる)");
        ItemStack spear = new ItemStack(ModItems.SPEAR.get());
        spear.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.LEGEND, 0F, List.of(), List.of(down, down), GearData.MAX_DURABILITY));
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, spear);
        Progression.applyStats(p, false);
        T.check(com.mmmo.combat.weapon.AttackSpeed.bonus(p) == -2, "マイナスの段の合計: " + com.mmmo.combat.weapon.AttackSpeed.bonus(p));
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(p), 0.8, 1e-6, "槍 −2 段の速さ");
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(new ItemStack(ModItems.SWORD.get()), -9), 0.7, 1e-6, "下の端");
        // 端数の段は表の間を取る: 剣 +0.5 段 = 1.06 倍
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(new ItemStack(ModItems.SWORD.get()), 0.5), 1.06, 1e-6, "剣 +0.5 段の速さ");
        GearData.Affix half = new GearData.Affix(AffixType.ATTACK_SPEED, -0.5F);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword(List.of(half)));
        Progression.applyStats(p, false);
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(p), 1.06, 1e-6, "個体差 0.5 倍の段を着けた剣の速さ");
        helper.succeed();
    }

    private static ItemStack armor(List<GearData.Affix> ids) {
        ItemStack s = new ItemStack(ModItems.HELM.get());
        s.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.LEGEND, 0F, List.of(), ids, GearData.MAX_DURABILITY));
        return s;
    }
}
