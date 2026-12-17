package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.RootboundBear;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 根纏いの大熊(エルダのダンジョンの中ボス。2026-11-27)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RootboundBearGameTests {

    /** 技 8 種 + 咆哮、全部の時刻が表にある。根の洞の広間 2 と神殿の水路の間の最後の波に出る。立ち上がりの打ち下ろしが前の円に当たり、後に隙がある。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void rootboundBearRears(GameTestHelper helper) {
        RootboundBear m = helper.spawn(ModEntityTypes.ROOTBOUND_BEAR.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.5F);
        T.check(m.moveGoal().moves().size() == 9, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(RootboundBear.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        for (DungeonDef d : new DungeonDef[] {DungeonDef.rootHollow(), DungeonDef.overgrownTemple()}) {
            boolean found = false;
            for (DungeonDef.Stage st : d.stages()) {
                var w = st.waves();
                if (w.get(w.size() - 1).get(0).mob().equals(Mmmo.id(RootboundBear.ID))) found = true;
            }
            T.check(found, "大熊が波に居ない");
        }
        float max = golem.getMaxHealth();
        int windup = MoveTimings.of(RootboundBear.ID, "rear", null).windup(), active = MoveTimings.of(RootboundBear.ID, "rear", null).active();
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            m.setYRot(0F);
            m.yBodyRot = 0F;
            T.check(m.moveGoal().force("rear"), "立ち上がりが無い");
        });
        helper.runAfterDelay(2 + windup + active + 4, () -> {
            T.check(golem.getHealth() < max, "打ち下ろしが当たらない");
            T.check(m.exposed(), "打ち下ろしの後に隙が無い");
            m.discard();
            helper.succeed();
        });
    }
}
