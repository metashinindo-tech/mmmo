package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.skill.MagicSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import com.mmmo.skill.fx.SpellHits;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** 呪文の着弾(依頼者の指示 2026-12-08): 当たると属性の着弾の合図を送り、同じ相手には間を空ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpellHitGameTests {

    @GameTest(template = "empty")
    public static void spellHitSendsImpact(GameTestHelper helper) {
        // 魔法使いの系統の呪文のスキルは、どれも色の表にある
        for (String id : MagicSkills.ids()) {
            SkillDef def = SkillDefs.of(id);
            if (def != null && SkillDef.SPELL.equals(def.effect())) T.check(SpellHits.hasColor(id), id + " の着弾の色が無い");
        }
        T.check(SpellHits.due(0, SpellHits.GAP) && !SpellHits.due(0, SpellHits.GAP - 1), "間隔");
        var p = T.fakePlayer(helper, "spell_hit");
        var victim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 1);
        var other = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 1);
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        try {
            T.check(SpellHits.hit(helper.getLevel(), p, victim, "firebolt"), "1 回目の着弾が出ない");
            SkillFxPayload a = sent.stream().filter(q -> q.kind() == SkillFx.Kind.MIX && com.mmmo.skill.fx.BookFx.read(q.angle()) == com.mmmo.skill.fx.BookFx.Art.BLOOM).findFirst().orElse(null);
            T.check(a != null && a.color() == SpellHits.FIRE, "火炎弾の着弾の合図: " + a);
            T.check(!SpellHits.hit(helper.getLevel(), p, victim, "firebolt"), "同じ相手にすぐ 2 回目が出た");
            sent.clear();
            T.check(SpellHits.hit(helper.getLevel(), p, other, "ray_of_frost"), "別の相手には出る");
            SkillFxPayload b = sent.stream().filter(q -> q.kind() == SkillFx.Kind.MIX).findFirst().orElse(null);
            T.check(b != null && b.color() == SpellHits.ICE && !b.heavy(), "続けて当たる呪文は軽い着弾: " + b);
        } finally {
            SkillFx.spy = null;
        }
        helper.succeed();
    }
}
