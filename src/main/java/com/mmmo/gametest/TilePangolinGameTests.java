package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.TilePangolin;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 瓦鱗の大穿山甲(カルムのダンジョンの中ボス。2026-11-28)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TilePangolinGameTests {

    /** 技 8 種 + 咆哮、全部の時刻が表にある。祭殿の回廊と砦の中庭の最後の波に出る(拳は居ない)。立ち上がりの叩きつけが前の円に当たり、後に隙がある。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void tilePangolinRears(GameTestHelper helper) {
        TilePangolin m = helper.spawn(ModEntityTypes.TILE_PANGOLIN.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.5F);
        T.check(m.moveGoal().moves().size() == 9, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(TilePangolin.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        for (DungeonDef d : new DungeonDef[] {DungeonDef.wishShrine(), DungeonDef.banditFort()}) {
            var w = d.stages().get(1).waves();
            T.check(w.get(w.size() - 1).get(0).mob().equals(Mmmo.id(TilePangolin.ID)), "大穿山甲が中ボスの波に居ない");
            for (var st : d.stages()) for (var wave : st.waves()) for (var g : wave) T.check(!g.mob().getPath().equals("fist_twin"), "カルムに拳が残っている");
        }
        float max = golem.getMaxHealth();
        int windup = MoveTimings.of(TilePangolin.ID, "rear", null).windup(), active = MoveTimings.of(TilePangolin.ID, "rear", null).active();
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            m.setYRot(0F);
            m.yBodyRot = 0F;
            T.check(m.moveGoal().force("rear"), "立ち上がりが無い");
        });
        helper.runAfterDelay(2 + windup + active + 4, () -> {
            T.check(golem.getHealth() < max, "叩きつけが当たらない");
            T.check(m.exposed(), "叩きつけの後に隙が無い");
            m.discard();
            helper.succeed();
        });
    }
}
