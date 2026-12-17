package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.GoldenChicken;
import com.mmmo.playerclass.Progression;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 金の鶏: 打たれると 3 秒で爆ぜる。爆ぜる前に倒すと経験値が大量、爆ぜても打った人へ少し。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GoldenChickenGameTests {

    /** 導火の長さは、動きの表(mob_moves)の溜めと同じ。 */
    @GameTest(template = "empty")
    public static void goldenChickenFuseMatchesTable(GameTestHelper helper) {
        MoveTiming t = MoveTimings.of(GoldenChicken.ID, "burst", null);
        T.check(t != null && t.windup() == GoldenChicken.FUSE, "導火 " + GoldenChicken.FUSE + " と表の溜め " + (t == null ? "無し" : t.windup()) + " が違う");
        helper.succeed();
    }

    /** 打つと導火が点き、爆ぜる前に倒すと KILL_EXP 体分の経験値。 */
    @GameTest(template = "empty")
    public static void goldenChickenKillBeforeBurst(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "gold_killer");
        Progression.setLevel(p, 1);
        GoldenChicken c = helper.spawnWithNoFreeWill(ModEntityTypes.GOLDEN_CHICKEN.get(), 3.5F, 2F, 3.5F);
        c.setMobLevel(1);
        c.hurt(helper.getLevel().damageSources().playerAttack(p), 1F);
        T.check(c.fuse() == GoldenChicken.FUSE, "打っても導火が点かない: " + c.fuse());
        long expect = Math.round(Baseline.mobExp(c.def().role(), 1) * GoldenChicken.KILL_EXP * Baseline.rewardFactor(1, 1));
        c.hurt(helper.getLevel().damageSources().playerAttack(p), 10000F);
        T.check(!c.isAlive(), "倒れない");
        T.check(totalExp(p) == expect, "経験値の累計: " + totalExp(p) + " (期待 " + expect + ")");
        helper.succeed();
    }

    /** 導火が尽きると爆ぜて周りを打ち、打った人へ BURST_EXP 体分の経験値を渡して消える。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void goldenChickenBurstsAfterFuse(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "gold_igniter");
        Progression.setLevel(p, 1);
        GoldenChicken c = helper.spawnWithNoFreeWill(ModEntityTypes.GOLDEN_CHICKEN.get(), 3.5F, 2F, 3.5F);
        c.setMobLevel(1);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5.0F, 2F, 3.5F);
        float golemHp = golem.getHealth();
        long expect = Math.round(Baseline.mobExp(c.def().role(), 1) * GoldenChicken.BURST_EXP * Baseline.rewardFactor(1, 1));
        c.hurt(helper.getLevel().damageSources().playerAttack(p), 1F);
        T.check(c.isAlive() && c.fuse() > 0, "導火が点かない");
        helper.runAfterDelay(GoldenChicken.FUSE - 5, () -> T.check(!c.isRemoved(), "導火より早く爆ぜた"));
        helper.succeedWhen(() -> {
            if (!c.isRemoved()) throw new GameTestAssertException("まだ爆ぜない");
            T.check(golem.getHealth() < golemHp, "爆発が周りを打たない");
            T.check(totalExp(p) == expect, "経験値の累計: " + totalExp(p) + " (期待 " + expect + ")");
        });
    }

    /** レベル 1 から数えた経験値の累計(大量の経験値でレベルが上がっても比べられる)。 */
    private static long totalExp(ServerPlayer p) {
        long sum = Progression.get(p).exp();
        for (int lv = 1; lv < Progression.get(p).level(); lv++) sum += Baseline.expToNext(lv);
        return sum;
    }
}
