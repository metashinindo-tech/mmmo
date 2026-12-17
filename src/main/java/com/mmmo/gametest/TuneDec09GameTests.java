package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.DamageSum;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.GearIds;
import com.mmmo.skill.SkillDefs;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 調整(依頼者の指示 2026-12-09「盗み消して、吸収の調整、…スキルの威力を上げるスキルの効果を上げる、影の帳 60 秒に、縛り罠のクールタイム 20 秒」)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TuneDec09GameTests {

    /** 盗みは付かない・前の装備の行は外れる。吸収は半分で、合計は毎秒 最大の 2% まで。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void stealingGoneAndStealCapped(GameTestHelper helper) {
        var d = Baseline.data();
        for (int g = 0; g < 3; g++) T.check(!GearGen.allowed(AffixType.STEALING, g), "盗みが付く(分類 " + g + ")");
        RandomSource rnd = RandomSource.create(9);
        for (int k = 0; k < 300; k++) for (GearData.Affix a : GearGen.roll(d, 40, GearRarity.LEGEND, k % 3, rnd).affixes())
            T.check(a.type() != AffixType.STEALING, "乱数の行に盗みが出た");
        GearData old = new GearData(40, GearRarity.RARE, 0F, List.of(0F, 0F, 0F, 0F),
                List.of(new GearData.Affix(AffixType.STEALING, 0.2F), new GearData.Affix(AffixType.STRENGTH, 0.1F)), GearData.MAX_DURABILITY, 0, 0, Optional.empty());
        T.check(old.affixes().size() == 1 && old.affixes().get(0).type() == AffixType.STRENGTH, "前の装備の盗みの行が残る");
        T.near(d.growth().affix().id("life_steal").base(), 0.003, 1e-9, "ライフスティールの量");
        T.near(d.growth().affix().id("mana_steal").base(), 0.005, 1e-9, "マナスティールの量");
        // 上限: 最大 1000 なら 1 秒で 20、0.5 秒で 10。少ない量はそのまま
        T.near(GearIds.stealCapped(500, 1000, 1.0), 20, 1e-9, "1 秒の上限");
        T.near(GearIds.stealCapped(500, 1000, 0.5), 10, 1e-9, "0.5 秒の上限");
        T.near(GearIds.stealCapped(500, 1000, 5.0), 20, 1e-9, "間が空いても 1 秒分まで");
        T.near(GearIds.stealCapped(3, 1000, 0.5), 3, 1e-9, "上限より少ない量");
        helper.succeed();
    }

    /** 「スキル 与える傷 +X%」はスキルの倍率に比例する(400% の技に +25% で 500%)。ほかの補正は足し算のまま。奥義にも同じ割合。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void skillPowerScalesWithSkill(GameTestHelper helper) {
        T.near(DamageSum.factor(4.0, 0, 0.25, 0, false), 1.25, 1e-9, "400% の技に スキル +25%");
        T.near(DamageSum.factor(1.0, 0, 0.25, 0, false), 1.25, 1e-9, "倍率 100% に スキル +25%");
        T.near(DamageSum.factor(4.0, 0.5, 0.25, 0, false), (4.0 + 0.5 + 1.0) / 4.0, 1e-9, "ほかの補正 +50% は足し算のまま");
        T.near(DamageSum.factor(4.0, 0, -0.2, 0, false), 0.8, 1e-9, "スキル −20%(器用貧乏)");
        T.near(DamageSum.factor(6.0, 0, 0.25, 0, true), DamageSum.ULTIMATE_POWER * 1.25, 1e-9, "奥義に スキル +25%");
        T.near(DamageSum.factor(4.0, 0.5, 0, 0, false), DamageSum.factor(4.0, 0.5, 0), 1e-9, "スキルだけの補正が無い時は前と同じ");
        // 影の帳 60 秒・縛り罠 20 秒
        T.check(SkillDefs.of("shadow_veil").cooldown() == 1200, "影の帳のクールタイム");
        T.check(SkillDefs.of("hunter_trap").cooldown() == 400, "縛り罠のクールタイム");
        helper.succeed();
    }

    /** 上級職の試練は Lv30 に合う敵(カルムの奥とグラシエの入口)。Lv51 以上の敵は装備を落としやすく、ボスは 3 つ。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void trialsAtLevelAndAshvelGear(GameTestHelper helper) {
        int trials = 0;
        for (var e : com.mmmo.quest.QuestDefs.LOADER.all().entrySet()) {
            if (!e.getKey().getPath().startsWith("trial_")) continue;
            trials++;
            for (var o : e.getValue().objectives()) {
                if (!o.type().equals("kill")) continue;
                var mob = com.mmmo.mob.MobDefs.of(net.minecraft.resources.ResourceLocation.parse(o.target()).getPath());
                T.check(mob != null && mob.level() >= 22 && mob.level() <= 36, e.getKey().getPath() + " の相手 " + o.target() + " が Lv30 に合わない");
            }
        }
        T.check(trials == 17, "試練の数 " + trials);
        var d = Baseline.data();
        var minion = com.mmmo.core.balance.MobRole.MINION;
        T.check(com.mmmo.loot.AshvelGear.scale(minion, 50) == 1.0 && com.mmmo.loot.AshvelGear.pieces(com.mmmo.core.balance.MobRole.BOSS, 50) == 1, "Lv50 までが変わった");
        T.check(com.mmmo.loot.AshvelGear.pieces(com.mmmo.core.balance.MobRole.BOSS, 58) == com.mmmo.loot.AshvelGear.BOSS_PIECES, "Lv58 のボスの数");
        RandomSource rnd = RandomSource.create(51);
        int low = 0, high = 0, n = 4000;
        for (int k = 0; k < n; k++) {
            if (!GearGen.drop(d, minion, 50, "knight", com.mmmo.loot.AshvelGear.scale(minion, 50), rnd).isEmpty()) low++;
            if (!GearGen.drop(d, minion, 55, "knight", com.mmmo.loot.AshvelGear.scale(minion, 55), rnd).isEmpty()) high++;
        }
        T.check(low > n * 0.06 && low < n * 0.10, "Lv50 の雑魚の落とす割合 " + low);
        T.check(high > n * 0.21 && high < n * 0.27, "Lv55 の雑魚の落とす割合 " + high);
        helper.succeed();
    }
}
