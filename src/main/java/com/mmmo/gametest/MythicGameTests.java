package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.Mythic;
import com.mmmo.playerclass.ClassDefs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** レジェンドの割合(1.2%。2026-11-15)とミシック(武器だけ・尖った性能・固有の能力のフラグ・ふつうの抽選に出ない)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MythicGameTests {

    @GameTest(template = "empty")
    public static void mythicGearIsSharp(GameTestHelper helper) {
        var drops = Baseline.data().growth().drops();
        double total = 0;
        for (GearRarity r : GearRarity.values()) total += drops.weight(r);
        T.near(drops.weight(GearRarity.LEGEND) / total, 0.012, 0.0002, "レジェンドの割合");
        T.check(drops.weight(GearRarity.MYTHIC) == 0, "ミシックがふつうの抽選に入っている");
        RandomSource rnd = RandomSource.create(11);
        for (int i = 0; i < 20000; i++) T.check(GearGen.rollRarity(Baseline.data(), rnd) != GearRarity.MYTHIC, "ふつうの抽選でミシックが出た");
        for (String job : new String[] {ClassDefs.KNIGHT, ClassDefs.ARCHER, ClassDefs.MAGE, ClassDefs.WARRIOR, ClassDefs.ASSASSIN}) {
            ItemStack s = Mythic.create(Baseline.data(), job, 30, rnd);
            GearData g = Gear.data(s);
            T.check(g.rarity() == GearRarity.MYTHIC && Gear.unidentified(s), job + ": レア度か未鑑定");
            T.check(BuiltInRegistries.ITEM.getKey(s.getItem()).equals(ClassDefs.of(job).weapon()), job + " の武器でない: " + s.getItem());
            Mythic.Power p = s.get(ModDataComponents.MYTHIC_POWER.get());
            T.check(p != null && p.job().equals(job) && p.amount() > 0, job + " の固有の能力: " + p);
            T.check(Mythic.scale(s, job, p.boost()) == 1F, "固有の能力がもう効いている(フラグだけのはず)");
            long neg = g.affixes().stream().filter(GearData.Affix::negative).count();
            T.check(g.affixes().size() == Baseline.data().growth().affix().lineCount(GearRarity.MYTHIC) + Mythic.NEGATIVES && neg == Mythic.NEGATIVES, job + " の行: " + g.affixes());
            for (GearData.Affix a : g.affixes())
                if (a.type().scale() != com.mmmo.loot.AffixType.Scale.TIER) T.check(a.roll() >= (a.negative() ? Mythic.NEG_MIN : Mythic.POS_MIN), "尖っていない行: " + a);
            T.check(g.bonus() > Baseline.rarityBonusMax(Baseline.data(), GearRarity.LEGEND), "主の数値がレジェンドより低い");
            T.check(Mythic.jobOf(s.getItem()).equals(job), "武器の職: " + Mythic.jobOf(s.getItem()));
        }
        helper.succeed();
    }
}
