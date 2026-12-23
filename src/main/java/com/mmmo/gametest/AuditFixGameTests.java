package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.GoblinChief;
import com.mmmo.mob.kinds.MeadowSlime;
import com.mmmo.mob.status.Statuses;
import com.mmmo.skill.Tricks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 総点検 第 9 回(2026-12-23)で直した所。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AuditFixGameTests {

    private static void bossHits(GameTestHelper helper, EntityType<? extends AltarBoss> type, String move) {
        AltarBoss m = helper.spawn(type, 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 12.5F);
        boolean[] hit = {false};
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force(move), move + " が無い");
        });
        helper.onEachTick(() -> {
            var cur = m.moveGoal().current();
            if (cur != null && cur.id.equals(move) && golem.getHealth() < golem.getMaxHealth()) hit[0] = true;
            golem.setHealth(golem.getMaxHealth());
            if (hit[0]) {
                m.discard();
                helper.succeed();
            }
        });
    }

    /** 跳んで落ちる大技は、技の間に着いて当たる(前は着く前に発動が終わり、誰にも当たらなかった)。 */
    @GameTest(template = "empty", timeoutTicks = 160, batch = "audit_leap_1")
    public static void koiLeapHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.FROST_KOI.get(), "leap");
    }

    @GameTest(template = "empty", timeoutTicks = 160, batch = "audit_leap_2")
    public static void weaverDropHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.CANOPY_WEAVER.get(), "drop");
    }

    @GameTest(template = "empty", timeoutTicks = 160, batch = "audit_leap_3")
    public static void skyWardenDiveHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.SKY_WARDEN.get(), "dive");
    }

    @GameTest(template = "empty", timeoutTicks = 160, batch = "audit_leap_4")
    public static void shroudSlamHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.WISP_SHROUD.get(), "slam");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "audit_leap_5")
    public static void vultureDiveHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.BRONZE_VULTURE.get(), "dive");
    }

    /** 投石は、落ちる時刻に当たる。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "audit_leap_6")
    public static void apeHurlHits(GameTestHelper helper) {
        bossHits(helper, ModEntityTypes.ICE_APE_KING.get(), "hurl");
    }

    /** 突進は、見せた帯の背中側と横の相手を打たない。円の印は当たりと同じく大きさの倍率が掛かる。 */
    @GameTest(template = "empty", batch = "audit_lane")
    public static void chargeSparesBehind(GameTestHelper helper) {
        GoblinChief m = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN_CHIEF.get(), 3.5F, 2F, 5.5F);
        IronGolem front = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.5F), back = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 3.0F);
        List<Area> lane = List.of(Area.line(m.position(), 0F, 10, 1.5));
        var all = Moves.foes(m, m.position(), 3);
        var in = Moves.lane(m, lane, m.position(), 3);
        T.check(all.contains(front) && all.contains(back), "周りの相手が見つからない: " + all.size());
        T.check(in.contains(front) && !in.contains(back), "帯の背中側の相手を打つ");
        T.check(Moves.lane(m, List.of(), m.position(), 3).size() == all.size(), "帯の無い技が変わった");
        MeadowSlime s = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 1.5F, 2F, 1.5F);
        Moves.marker(s, s.position(), 2, 10);
        T.near(com.mmmo.mob.fx.Telegraphs.lastOf(s.getId()).area().a(), 2 * s.sizeScale(), 1e-3, "円の印の大きさ");
        helper.succeed();
    }

    /** 突進の帯は、本当に走って当たる先までの長さ(前は走る距離の約 2 倍)。先の端の少し手前は当たり、端の外は当たらない。 */
    private static void laneMatchesRun(GameTestHelper helper, EntityType<? extends AltarBoss> type, String move) {
        // 隣の試験の壁に当たらないよう、上空に細長い床を作って走らせる
        var level = helper.getLevel();
        BlockPos o = helper.absolutePos(new BlockPos(3, 40, 3));
        Iterable<BlockPos> floor = BlockPos.betweenClosed(o.offset(-4, 0, -4), o.offset(4, 0, 30));
        for (BlockPos b : floor) level.setBlock(b, Blocks.STONE.defaultBlockState(), 2);
        Vec3 start = Vec3.atBottomCenterOf(o.above());
        AltarBoss m = helper.spawn(type, 3.5F, 2F, 3.5F);
        IronGolem in = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 6.5F), out = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 6.5F);
        m.setPos(start);
        in.setPos(start.add(0, 0, 10));
        out.setPos(start.add(0, 0, 28));
        double[] len = {0};
        int[] left = {3};
        helper.runAfterDelay(2, () -> {
            m.forceTarget(in);
            T.check(m.moveGoal().force(move), move + " が無い");
        });
        helper.onEachTick(() -> {
            var cur = m.moveGoal().current();
            if (len[0] == 0) {
                if (cur == null || !cur.id.equals(move) || m.areas().isEmpty()) return;
                Area a = m.areas().get(0);
                len[0] = a.a() * m.sizeScale() * m.areaScale();
                Vec3 d = Vec3.directionFromRotation(0F, a.yaw());
                in.setPos(a.origin().add(d.scale(len[0] - 1.0)));
                out.setPos(a.origin().add(d.scale(len[0] + 2.0)));
                return;
            }
            String s = "帯 " + len[0] + "・走った " + m.position().subtract(start);
            T.check(out.getHealth() >= out.getMaxHealth(), "帯の先の外で当たった: " + s + " " + out.getLastDamageSource());
            if (in.getHealth() < in.getMaxHealth() ? --left[0] > 0 : cur != null && cur.id.equals(move)) return;   // 当たった後に続く別の範囲(持ち味の余波)は数えない
            T.check(in.getHealth() < in.getMaxHealth(), "帯の先の端で当たらない: " + s);
            for (BlockPos b : floor) level.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
            m.discard();
            in.discard();
            out.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "audit_run_1")
    public static void goblinRushLane(GameTestHelper helper) {
        laneMatchesRun(helper, ModEntityTypes.GOBLIN_CHIEF.get(), "rush");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "audit_run_2")
    public static void wolfRushLane(GameTestHelper helper) {
        laneMatchesRun(helper, ModEntityTypes.PLAINS_WOLF_LORD.get(), "rush");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "audit_run_3")
    public static void banditLungeLane(GameTestHelper helper) {
        laneMatchesRun(helper, ModEntityTypes.BANDIT_LORD.get(), "lunge");
    }

    /** 毒の場: 掛け直しても、傷の入る刻み(残り 25 の倍数)を通る。 */
    @GameTest(template = "empty", batch = "audit_poison", timeoutTicks = 100)
    public static void poisonFieldTicks(GameTestHelper helper) {
        var v = helper.spawnWithNoFreeWill(EntityType.VILLAGER, 2.5F, 2F, 2.5F);
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 0) Statuses.keepPoison(v, 60);
        });
        helper.runAfterDelay(70, () -> {
            T.check(v.hasEffect(MobEffects.POISON) && v.getHealth() < v.getMaxHealth(), "毒の場の中で傷が入らない: " + v.getHealth());
            helper.succeed();
        });
    }

    /** 跳んで撃つ技は、視線が水平でも前の敵を狙う。後ろの敵は狙わない。 */
    @GameTest(template = "empty", batch = "audit_ahead")
    public static void leapShotAimsAhead(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "audit_ahead");
        p.moveTo(helper.absoluteVec(new Vec3(3.5, 6, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        var g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 5.0F);
        T.check(Tricks.ahead(helper.getLevel(), p) == g, "前の足元の敵を狙わない");
        p.setYRot(180F);
        T.check(Tricks.ahead(helper.getLevel(), p) != g, "後ろの敵を狙う");
        helper.succeed();
    }
}
