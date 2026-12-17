package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.fx.Pull;
import com.mmmo.mob.kinds.GrudgeWhale;
import com.mmmo.mob.prop.IceProp;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 恨みの鯨のレイドの大技(2026-11-25。渦潮・銛の綱)と、レイドの大技の時刻の表。
 * 技の時刻は動きの名前で表から引かれるので、レイドの大技は自分の名前の動きと時刻を持つ(今ある動きの名前を借りると、溜めがその動きの物になる: 咆哮は溜め 0)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WhaleRaidGameTests {

    private WhaleRaidGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void whaleVortexAndRope(GameTestHelper helper) {
        // 大技の時刻(表): 溜めが 0 になっていない
        T.check(MoveTimings.of("grudge_whale", "raid_vortex", null).windup() == 36 && MoveTimings.of("grudge_whale", "raid_vortex", null).active() == 110
                && MoveTimings.of("grudge_whale", "raid_rope", null).windup() == 30, "鯨の大技の時刻");
        T.check(MoveTimings.of("frost_wyvern", "raid_cage", null).windup() == 34 && MoveTimings.of("frost_wyvern", "raid_star", null).windup() == 50
                && MoveTimings.of("crater_dragon", "raid_meteor", null).windup() == 60, "飛竜と竜の大技の時刻(溜め)");
        // 引き寄せ(純関数): 半径の外と芯は 0、宙は弱く、出だしは立ち上がる
        T.check(Pull.accel(30, 22, 0.07, true, 40) == 0 && Pull.accel(0.5, 22, 0.07, true, 40) == 0, "引き寄せの範囲");
        T.near(Pull.accel(10, 22, 0.07, true, 40), 0.07, 1e-9, "引き寄せの強さ(地面)");
        T.near(Pull.accel(10, 22, 0.07, false, 40), 0.07 * Pull.AIR_SCALE, 1e-9, "引き寄せの強さ(宙)");
        T.check(Pull.accel(10, 22, 0.07, true, 2) < Pull.accel(10, 22, 0.07, true, 8), "引き寄せの立ち上がり");
        T.near(GrudgeWhale.hdist(new net.minecraft.world.phys.Vec3(0, 5, 0), new net.minecraft.world.phys.Vec3(3, 9, 4)), 5.0, 1e-9, "水平の距離");
        T.check(GrudgeWhale.ropeCount(0) == 0 && GrudgeWhale.ropeCount(1) == 1 && GrudgeWhale.ropeCount(2) == 1 && GrudgeWhale.ropeCount(6) == 2 && GrudgeWhale.ropeCount(12) == 4, "綱でつなぐ人数");
        ServerLevel level = helper.getLevel();
        GrudgeWhale w = helper.spawnWithNoFreeWill(ModEntityTypes.GRUDGE_WHALE.get(), 3.5F, 2F, 3.5F);
        w.startRaid(3);
        T.check(w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_vortex")) && w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_rope")), "レイドの大技が無い");
        ServerPlayer a = T.fakePlayer(helper, "whale_raid_a"), b = T.fakePlayer(helper, "whale_raid_b");
        a.moveTo(w.getX() + 9, w.getY(), w.getZ(), 0F, 0F);
        b.moveTo(w.getX() + 6, w.getY(), w.getZ() + 3, 0F, 0F);
        var ds = level.damageSources();
        // 綱: つなぐ → 結び目は鯨と人の真ん中 → 仲間が切ると外れる
        IceProp rope = w.tether(level, a);
        T.check(rope != null && rope.isAlive() && rope.kind() == IceProp.ROPE && a.getUUID().equals(rope.held()) && rope.endA() == w.getId() && rope.endB() == a.getId()
                && w.ropeCountNow() == 1, "綱でつながらない");
        T.near(rope.getMaxHealth(), w.getMaxHealth() * GrudgeWhale.ROPE_HP / 3, w.getMaxHealth() * 1e-4, "綱の体力");
        T.near(rope.getX(), (w.getX() + a.getX()) * 0.5, 1e-6, "結び目の場所");
        T.check(IceProp.cageOf(a) == null, "綱を檻と数えた");
        a.moveTo(w.getX() + 13, w.getY(), w.getZ(), 0F, 0F);
        w.tickRaidRopes(level);
        T.near(rope.getX(), (w.getX() + a.getX()) * 0.5, 1e-6, "結び目が付いて来ない");
        T.check(!rope.hurt(ds.mobAttack(w), 5F), "敵の技で綱が減る");
        rope.hurt(ds.playerAttack(b), 1.0E6F);
        T.check(!rope.isAlive() && w.ropeCountNow() == 0, "綱を切っても外れない");
        // 綱: 時間切れで巻き取られて消える
        IceProp late = w.tether(level, a);
        late.tickCount = GrudgeWhale.ROPE_LIFE;
        w.tickRaidRopes(level);
        T.check(late.isRemoved() && w.ropeCountNow() == 0, "時間切れの綱が残る");
        w.discard();
        helper.succeed();
    }
}
