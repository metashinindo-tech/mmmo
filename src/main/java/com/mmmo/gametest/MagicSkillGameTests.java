package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.loot.GearIds;
import com.mmmo.skill.MagicSkills;
import com.mmmo.skill.SkillDefs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 魔法スキル(魔法使いの系統)の「スキルの傷 %」は 2 倍(依頼者の決定 2026-11-21)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MagicSkillGameTests {

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void magicSkillsDoubleSpellPct(GameTestHelper helper) {
        var ids = MagicSkills.ids();
        // 魔法使い・大魔導師・賢者のスキルと必殺技は魔法スキル。他のクラスは違う
        for (String id : new String[] {"firebolt", "icicle", "lightning", "arcane_burst", "sage_light", "sage_ward", "starburst", "archmage_ultimate", "sage_ultimate"})
            T.check(ids.contains(id), id + " が魔法スキルに無い: " + ids);
        for (String id : new String[] {"shield_bash", "triple_shot", "spear_pierce", "shadow_step", "dual_cross", "hunter_volley", ""})
            T.check(!MagicSkills.isMagic(id), id + " が魔法スキルになっている");
        T.check(!MagicSkills.isMagic(null), "null が魔法スキル");
        for (String id : ids) T.check(SkillDefs.of(id) != null, id + " のスキルが無い");
        // 倍率: プラスの時だけ 2 倍(マイナスはそのまま)
        T.near(MagicSkills.MAGIC_SPELL_PCT, 2.0, 1e-9, "倍率");
        T.near(MagicSkills.spellPct(0.2, true), 0.4, 1e-9, "魔法スキル");
        T.near(MagicSkills.spellPct(0.2, false), 0.2, 1e-9, "魔法でないスキル");
        T.near(MagicSkills.spellPct(-0.1, true), -0.1, 1e-9, "マイナスは 2 倍にしない");
        // 傷: 100 の傷、スキルの傷 +20% → 魔法スキル 140、他 120
        T.near(GearIds.scaled(100, 0, MagicSkills.spellPct(0.2, true)), 140, 1e-6, "魔法スキルの傷");
        T.near(GearIds.scaled(100, 0, MagicSkills.spellPct(0.2, false)), 120, 1e-6, "他のスキルの傷");
        helper.succeed();
    }
}
