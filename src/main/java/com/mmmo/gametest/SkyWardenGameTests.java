package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.SkyWarden;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灰都の空守り(灰都の浮き島の連なりの主。2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkyWardenGameTests {

    /**
     * 技 10 種 + 咆哮、全部の時刻が表にある。浮き島の一番上の島の主。竜巻が相手の所に当たって残り、中の相手を引き込む。
     * 急降下は相手の所へ舞い上がって落ち、後に隙がある。浮き島の外では縁に縛らない。
     */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void skyWardenTornadoDive(GameTestHelper helper) {
        SkyWarden m = helper.spawn(ModEntityTypes.SKY_WARDEN.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 12.0F);
        T.check(m.moveGoal().moves().size() == 11, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(SkyWarden.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        var st = DungeonDef.skyIsles().stages().get(DungeonDef.skyIsles().stages().size() - 1);
        T.check(st.room().equals("boss") && st.waves().get(0).get(0).mob().equals(Mmmo.id(SkyWarden.ID)), "浮き島の頂の主でない");
        T.check(!m.confine(), "浮き島の外で縁に縛った");
        float max = golem.getMaxHealth();
        var tn = MoveTimings.of(SkyWarden.ID, "tornado", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force("tornado"), "竜巻が無い");
        });
        int t1 = 2 + tn.windup() + tn.active() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(golem.getHealth() < max, "竜巻が当たらない");
            T.check(m.tornadoes() == 1, "竜巻が残らない: " + m.tornadoes());
            golem.setHealth(max);
        });
        int t2 = t1 + tn.recover() + 4;
        boolean[] ran = {false};
        boolean[] seen = new boolean[2];   // 跳んだ・落ちた後の隙
        helper.onEachTick(() -> {
            if (helper.getTick() > t1 && golem.isAlive()) golem.setHealth(golem.getMaxHealth());   // 的が倒れると次の技を出さない(守りにすると狙われなくなるので、毎 tick 治す)
            if (helper.getTick() < t2) return;
            var now = m.moveGoal().current();
            if (!ran[0] && helper.getTick() % 10 == 0) {
                m.forceTarget(golem);
                m.moveGoal().force("dive");
            }
            if (now != null && now.id.equals("dive")) ran[0] = true;
            if (now != null && now.id.equals("dive") && !m.onGround()) seen[0] = true;
            if (seen[0] && m.exposed()) seen[1] = true;
        });
        helper.runAfterDelay(t2 + 300, () -> {
            T.check(seen[0], "急降下で舞い上がらない(技が出た " + ran[0] + ")");
            T.check(seen[1], "急降下の後に隙ができない");
            m.discard();
            helper.succeed();
        });
    }
}
