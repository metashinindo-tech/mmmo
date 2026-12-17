package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.FrostKoi;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 凍て鯉の登り竜(グラシエの凍った大滝の主。2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FrostKoiGameTests {

    /**
     * 技 9 種 + 咆哮、全部の時刻が表にある。凍った大滝の頂の主。凍る息が前の相手に当たり、凍った線が残る。
     * 滝登りの跳ねは相手の所へ跳んで降り、後に隙がある。巨像の外では泉の縁に縛らない。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void frostKoiBeamAndLeap(GameTestHelper helper) {
        FrostKoi m = helper.spawn(ModEntityTypes.FROST_KOI.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 10.0F);
        T.check(m.moveGoal().moves().size() == 10, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(FrostKoi.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        var st = DungeonDef.frozenFalls().stages().get(DungeonDef.frozenFalls().stages().size() - 1);
        T.check(st.room().equals("boss") && st.waves().get(0).get(0).mob().equals(Mmmo.id(FrostKoi.ID)), "大滝の頂の主でない");
        T.check(!m.confine(), "大滝の外で泉に縛った");
        float max = golem.getMaxHealth();
        var bm = MoveTimings.of(FrostKoi.ID, "beam", null);
        var lp = MoveTimings.of(FrostKoi.ID, "leap", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            m.setYRot(0F);
            m.yBodyRot = 0F;
            T.check(m.moveGoal().force("beam"), "凍る息が無い");
        });
        int t1 = 2 + bm.windup() + bm.active() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(golem.getHealth() < max, "凍る息が当たらない");
            T.check(m.frostLines() == 1, "凍った線が残らない: " + m.frostLines());
            golem.setHealth(max);
        });
        int t2 = t1 + bm.recover() + 4;
        boolean[] seen = new boolean[2];   // 跳んだ・降りて隙
        helper.runAfterDelay(t2, () -> T.check(m.moveGoal().force("leap"), "跳ねが無い"));
        helper.onEachTick(() -> {
            if (helper.getTick() > t1 && golem.isAlive()) golem.setHealth(golem.getMaxHealth());   // 的が倒れると次の技を出さない(守りにすると狙われなくなるので、毎 tick 治す)
            if (helper.getTick() < t2) return;
            var cur = m.moveGoal().current();
            if (cur != null && cur.id.equals("leap") && !m.onGround()) seen[0] = true;
            if (seen[0] && m.exposed()) seen[1] = true;
        });
        helper.runAfterDelay(t2 + lp.windup() + lp.active() + lp.recover() + 60, () -> {
            T.check(seen[0], "跳ねで跳ばない");
            T.check(seen[1], "跳ねの後に隙ができない");
            m.discard();
            helper.succeed();
        });
    }
}
