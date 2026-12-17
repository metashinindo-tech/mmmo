package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.GearIds;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** バランスの調整(2026-11-15)。固定の傷の秒あたりがどの武器でも同じ、レア度の主の数値が 1 つ下のレア度の平均を下回らない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BalanceGameTests {

    /** 固定の傷(melee_raw): 1 撃 = 値 × 1 撃の重さ。コンボを一巡した秒あたりの量は、どの武器でも値と同じ。 */
    @GameTest(template = "empty")
    public static void meleeRawIsEvenPerSecond(GameTestHelper helper) {
        Item[] items = {ModItems.SWORD.get(), ModItems.SPEAR.get(), ModItems.DAGGER.get(), ModItems.BOW.get(), ModItems.STAFF.get()};
        String[][] combos = {WeaponTypes.SWORD_COMBO, WeaponTypes.SPEAR_COMBO, WeaponTypes.DAGGER_COMBO, WeaponTypes.BOW_COMBO, WeaponTypes.STAFF_COMBO};
        double value = 10.0;
        for (int i = 0; i < items.length; i++) {
            double cycle = 0;
            for (String c : combos[i]) cycle += MotionTiming.get(c).realRecovery();
            double perSecond = value * GearIds.hitSeconds(new ItemStack(items[i])) * combos[i].length / cycle;
            T.near(perSecond, value, 1e-6, items[i] + " の固定の傷の秒あたり");
        }
        T.check(GearIds.hitSeconds(new ItemStack(ModItems.DAGGER.get())) < GearIds.hitSeconds(new ItemStack(ModItems.SPEAR.get())), "短剣の 1 撃が槍より重い");
        helper.succeed();
    }

    /** 交換屋の尖った装備: 決まった追加効果、プラスは基準の 1.5〜2 倍、マイナスは 1〜1.5 倍、エピックの主の数値。 */
    @GameTest(template = "empty")
    public static void exchangeGearIsSharp(GameTestHelper helper) {
        RandomSource rnd = RandomSource.create(9);
        T.check(com.mmmo.world.DungeonKeys.SHARP.keySet().containsAll(com.mmmo.world.DungeonKeys.IDS), "尖った装備の決まりが無いダンジョン");
        for (var e : com.mmmo.world.DungeonKeys.SHARP.entrySet()) {
            var sh = e.getValue();
            GearData g = com.mmmo.world.DungeonKeys.sharpGear(Baseline.data(), 30, sh.weaponPlus(), sh.weaponMinus(), rnd);
            T.check(g.rarity() == GearRarity.EPIC && g.bonus() == (float) Baseline.rarityBonusMax(Baseline.data(), GearRarity.EPIC), e.getKey() + " の主の数値");
            T.check(g.affixes().size() == 5 && g.affixes().stream().filter(GearData.Affix::negative).count() == 2, e.getKey() + " の行: " + g.affixes());
            for (GearData.Affix a : g.affixes()) {
                if (a.type().scale() == com.mmmo.loot.AffixType.Scale.TIER) continue;
                if (a.negative()) T.between(a.roll(), 0, 0.5 + 1e-6, e.getKey() + " のマイナスの幅");
                else T.between(a.roll(), 0.5 - 1e-6, 1.0 + 1e-6, e.getKey() + " のプラスの幅");
            }
        }
        helper.succeed();
    }

    /** レア度の主の数値((1 + 上がり幅) × (1 + 個体差))は、1 つ下のレア度の平均を下回らない。 */
    @GameTest(template = "empty")
    public static void rarityDoesNotOverlap(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(5);
        GearRarity[] rs = {GearRarity.NORMAL, GearRarity.UNCOMMON, GearRarity.RARE, GearRarity.EPIC, GearRarity.LEGEND};
        double prevMean = 0;
        for (GearRarity r : rs) {
            double sum = 0, min = Double.MAX_VALUE;
            int n = 2000;
            for (int k = 0; k < n; k++) {
                GearData g = Gear.data(GearGen.create(d, ModItems.SWORD.get(), 30, r, rnd));
                double q = (1 + g.bonus()) * (1 + g.roll(GearData.Main.ATTACK));
                sum += q;
                min = Math.min(min, q);
            }
            T.check(min >= prevMean, r + " の一番低い値 " + min + " が 1 つ下の平均 " + prevMean + " を下回る");
            prevMean = sum / n;
        }
        helper.succeed();
    }
}
