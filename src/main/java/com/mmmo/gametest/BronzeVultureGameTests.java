package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.BronzeVulture;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 緑青浴びの大髭鷲(カルムの倒れかけた巨像の主。2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BronzeVultureGameTests {

    /**
     * 技 9 種 + 咆哮、全部の時刻が表にある。巨像の闘技場の主。刃の羽が前の相手に当たり、床に 3 本残る。
     * 塊落としは舞い上がって降り(浮いたままにならない)、降りた後に隙がある。巨像の外では冠の縁に縛らない。
     */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void bronzeVultureBladesAndDrop(GameTestHelper helper) {
        BronzeVulture m = helper.spawn(ModEntityTypes.BRONZE_VULTURE.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 9.0F);
        T.check(m.moveGoal().moves().size() == 10, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(BronzeVulture.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        var st = DungeonDef.colossus().stages().get(DungeonDef.colossus().stages().size() - 1);
        T.check(st.room().equals("boss") && st.waves().get(0).get(0).mob().equals(Mmmo.id(BronzeVulture.ID)), "巨像の闘技場の主でない");
        T.check(!m.confine(), "巨像の外で冠に縛った");
        float max = golem.getMaxHealth();
        var bl = MoveTimings.of(BronzeVulture.ID, "blades", null);
        var dr = MoveTimings.of(BronzeVulture.ID, "drop", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            m.setYRot(0F);
            m.yBodyRot = 0F;
            T.check(m.moveGoal().force("blades"), "刃の羽が無い");
        });
        int t1 = 2 + bl.windup() + bl.active() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(golem.getHealth() < max, "刃の羽が当たらない");
            T.check(m.marks() == 3, "床に残った刃の羽: " + m.marks());
        });
        int t2 = t1 + bl.recover() + 4;
        String[] diag = {"技が終わらない"};
        boolean[] seen = new boolean[4];   // 舞い上がった・降りた後に隙・技が終わった・終わった時に地に降りていた
        helper.runAfterDelay(t2, () -> T.check(m.moveGoal().force("drop"), "塊落としが無い"));
        helper.onEachTick(() -> {
            if (helper.getTick() < t2) return;
            var cur = m.moveGoal().current();
            if (cur != null && cur.id.equals("drop") && m.isNoGravity()) seen[0] = true;
            if (seen[0] && m.exposed() && !m.isNoGravity()) seen[1] = true;
            if (seen[1] && !seen[2] && (cur == null || !cur.id.equals("drop"))) {
                seen[2] = true;
                // 続けて舞い上がる技(急降下)を始めていることがあるので、その時は数えない
                seen[3] = !m.isNoGravity() || (cur != null && cur.id.equals("dive"));
                diag[0] = "次の技 " + (cur == null ? "無し" : cur.id) + "、浮き " + m.isNoGravity() + "、地 " + m.onGround();
            }
        });
        helper.runAfterDelay(t2 + dr.windup() + dr.active() + dr.recover() + 240, () -> {   // 技の始まりが遅れることがあるので長めに待つ
            T.check(seen[0], "塊落としで舞い上がらない");
            T.check(seen[1], "塊落としの後に降りて隙ができない");
            T.check(seen[2] && seen[3], "塊落としの後も浮いたまま: " + diag[0]);
            m.discard();
            helper.succeed();
        });
    }
}
