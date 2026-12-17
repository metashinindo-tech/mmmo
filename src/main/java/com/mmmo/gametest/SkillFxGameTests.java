package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** スキルのエフェクト(依頼者の指示 2026-11-16): 全部のアクティブスキルが、形に合ったエフェクトを送る。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillFxGameTests {

    @GameTest(template = "empty")
    public static void everySkillSendsFx(GameTestHelper helper) {
        var caster = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 1);
        List<SkillFxPayload> sent = new ArrayList<>();
        List<com.mmmo.skill.fx.SkillShowPayload> shows = new ArrayList<>();
        SkillFx.spy = sent::add;
        SkillFx.showSpy = shows::add;
        try {
            // 2026-11-20: どのスキルも、スキルごとの自作の演出(ID つき)を送る
            for (var e : SkillDefs.LOADER.all().entrySet()) {
                shows.clear();
                SkillFx.play(helper.getLevel(), caster, e.getValue());
                T.check(shows.size() == 1 && shows.get(0).skill().equals(e.getKey().getPath()), e.getKey() + " の演出が無い");
            }
            // 連撃の技は当たりの時刻を持つ
            shows.clear();
            SkillFx.play(helper.getLevel(), caster, SkillDefs.of("dual_flurry"));
            T.check(shows.get(0).hits().length == 5, "乱舞の演出の連撃の時刻");
            // ID の分からない形(前の形): 扇は弧、全周は衝撃、矢の雨は空から
            sent.clear();
            SkillFx.playGeneric(helper.getLevel(), caster, SkillDefs.of("arrow_rain"));
            T.check(sent.stream().anyMatch(p -> p.kind() == SkillFx.Kind.STARFALL), "矢の雨が空から降らない");
            sent.clear();
            SkillFx.playGeneric(helper.getLevel(), caster, SkillDefs.of("knight_taunt"));
            T.check(sent.stream().anyMatch(p -> p.kind() == SkillFx.Kind.TAUNT), "挑発の印が無い");
        } finally {
            SkillFx.spy = null;
            SkillFx.showSpy = null;
        }
        helper.succeed();
    }
}
