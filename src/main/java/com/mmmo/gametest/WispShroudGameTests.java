package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.WispShroud;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 骨纏いの鬼火(ノクトの巨獣の骸の主。2026-11-29)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WispShroudGameTests {

    /**
     * 技 10 種 + 咆哮、全部の時刻が表にある。巨獣の骸の頂の主。瘴気の息が前の相手に当たって毒を与え、瘴気が残る。
     * 消えて相手の後ろに現れる(消えている間は打たれない)。叩きつけは相手の所へ跳んで降り、後に隙がある。骸の外では縁に縛らない。
     */
    @GameTest(template = "empty", timeoutTicks = 560)
    public static void wispShroudMiasmaBlinkSlam(GameTestHelper helper) {
        WispShroud m = helper.spawn(ModEntityTypes.WISP_SHROUD.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 10.0F);
        T.check(m.moveGoal().moves().size() == 11, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(WispShroud.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        var st = DungeonDef.beastBones().stages().get(DungeonDef.beastBones().stages().size() - 1);
        T.check(st.room().equals("boss") && st.waves().get(0).get(0).mob().equals(Mmmo.id(WispShroud.ID)), "骸の頂の主でない");
        T.check(!m.confine(), "骸の外で縁に縛った");
        float max = golem.getMaxHealth();
        var mi = MoveTimings.of(WispShroud.ID, "miasma", null);
        var bl = MoveTimings.of(WispShroud.ID, "blink", null);
        var sl = MoveTimings.of(WispShroud.ID, "slam", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force("miasma"), "瘴気の息が無い");
        });
        int t1 = 2 + mi.windup() + mi.active() + 2;
        helper.runAfterDelay(t1, () -> {
            T.check(golem.getHealth() < max, "瘴気の息が当たらない");
            T.check(golem.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "毒が付かない");
            T.check(m.clouds() == 1, "瘴気が残らない: " + m.clouds());
        });
        int t2 = t1 + mi.recover() + 4;
        boolean[] seen = new boolean[4];   // 消えた・打たれない・現れた・叩きつけの後の隙
        helper.runAfterDelay(t2, () -> {
            golem.setHealth(max);
            T.check(m.moveGoal().force("blink"), "消える技が無い");
        });
        int t3 = t2 + bl.windup() + bl.active() + bl.recover() + 36;   // 出し直しの分の余裕(30)
        helper.runAfterDelay(t3, () -> T.check(m.moveGoal().force("slam"), "叩きつけが無い"));
        helper.onEachTick(() -> {
            if (helper.getTick() > t1 && golem.isAlive()) golem.setHealth(golem.getMaxHealth());   // 的が倒れると次の技を出さない(守りにすると狙われなくなるので、毎 tick 治す)
            if (helper.getTick() < t2) return;
            if (!seen[0] && helper.getTick() < t2 + 30 && (helper.getTick() - t2) % 10 == 9) {   // 技が始まらなかった時は出し直す(ほかの技の後隙と重なる時がある)
                m.forceTarget(golem);
                m.moveGoal().force("blink");
            }
            if (m.isInvisible()) seen[0] = true;
            if (m.isInvisible() && m.isInvulnerable()) seen[1] = true;
            if (seen[0] && !m.isInvisible()) seen[2] = true;
            if (helper.getTick() > t3 && m.exposed()) seen[3] = true;
        });
        helper.runAfterDelay(t3 + sl.windup() + sl.active() + sl.recover() + 60, () -> {
            T.check(seen[0] && seen[1], "消えない・消えても打たれる");
            T.check(seen[2], "現れない");
            T.check(!m.isInvisible() && !m.isInvulnerable(), "現れた後も消えたまま: " + m.isInvisible() + " / " + m.isInvulnerable());
            T.check(seen[3], "叩きつけの後に隙ができない");
            m.discard();
            helper.succeed();
        });
    }
}
