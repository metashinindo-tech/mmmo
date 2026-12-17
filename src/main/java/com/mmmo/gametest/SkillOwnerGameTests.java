package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillOwners;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 専用スキルと共通スキル(依頼者の決定 2026-11-16): 持ち主、全力の人、ほかの人は威力と効果が半分。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillOwnerGameTests {

    @GameTest(template = "empty")
    public static void exclusiveSkillsHalveForOthers(GameTestHelper helper) {
        // クラスの専用: そのクラスとその上級職は全力、ほかのクラスは半分
        T.check(SkillOwners.full("knight", "", "shield_bash") && SkillOwners.full("knight", "paladin", "shield_bash"), "騎士の盾打ち");
        T.check(!SkillOwners.full("mage", "", "shield_bash") && !SkillOwners.full("mage", "sage", "shield_bash"), "魔法使いが盾打ちを全力で使えた");
        // 上級職の専用: その上級職だけ全力(同じクラスでも上級職が違えば半分)
        T.check(SkillOwners.full("knight", "paladin", "paladin_smite") && !SkillOwners.full("knight", "", "paladin_smite") && !SkillOwners.full("knight", "bastion", "paladin_smite"), "聖騎士の専用");
        // 必殺技: 上級職の必殺技を持つ全部の上級職が全力
        for (var e : com.mmmo.playerclass.JobDefs.LOADER.all().entrySet()) {
            String job = e.getKey().getPath(), ult = e.getValue().ultimate();
            if (!ult.isEmpty()) T.check(SkillOwners.full(e.getValue().base(), job, ult), job + " の必殺技が半分");
        }
        // 共通: 誰でも全力
        T.check(SkillOwners.owners("golden_storm").isEmpty() && SkillOwners.full("knight", "", "golden_storm") && SkillOwners.full("mage", "sage", "golden_storm"), "共通スキル");
        // 半分: 威力・状態の長さ・強化の長さ
        SkillDef taunt = SkillDefs.of("knight_taunt"), half = SkillOwners.scaled(taunt, SkillOwners.HALF);
        T.near(half.scale(), taunt.scale() * 0.5F, 1e-5, "威力が半分にならない");
        T.check(half.extra().duration() == Math.round(taunt.extra().duration() * 0.5F), "長さが半分にならない");
        SkillDef bash = SkillDefs.of("shield_bash");
        if (bash.status().isPresent()) T.check(SkillOwners.scaled(bash, 0.5F).status().get().ticks() == Math.round(bash.status().get().ticks() * 0.5F), "状態の長さが半分にならない");
        T.check(SkillOwners.scaled(bash, 1F) == bash, "全力で写しを作った");
        helper.succeed();
    }
}
