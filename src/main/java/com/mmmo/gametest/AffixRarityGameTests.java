package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 付与のレア度の倍率(依頼者の決定 2026-11-22「強め」): 良い行だけに掛かり、マイナスの行と攻撃速度の段(ミシック以外)は変わらない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AffixRarityGameTests {

    private static double value(GearRarity r, AffixType t, boolean neg) {
        var d = Baseline.data();
        GearData g = GearData.of(40, r, 0F, List.of(0F, 0F, 0F), List.of(new GearData.Affix(t, 0F, neg)), GearData.MAX_DURABILITY);
        return Gear.affixValue(d, g, g.affixes().get(0));
    }

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void affixRarityMultiplier(GameTestHelper helper) {
        double[] want = {1.0, 1.0, 1.4, 1.8, 2.5, 3.5};
        double base = value(GearRarity.NORMAL, AffixType.SPELL_PCT, false);
        for (GearRarity r : GearRarity.values()) {
            T.near(value(r, AffixType.SPELL_PCT, false) / base, want[r.ordinal()], 1e-6, "良い行の倍率: " + r);
            T.near(value(r, AffixType.SPELL_PCT, true), -base, 1e-9, "マイナスの行が変わった: " + r);
            T.near(value(r, AffixType.ATTACK_SPEED, false) / value(GearRarity.NORMAL, AffixType.ATTACK_SPEED, false),
                    r == GearRarity.MYTHIC ? Gear.MYTHIC_AFFIX : 1.0, 1e-6, "攻撃速度の段: " + r);
        }
        helper.succeed();
    }
}
