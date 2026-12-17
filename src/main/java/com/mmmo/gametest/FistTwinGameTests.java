package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.FistTwin;
import com.mmmo.skill.summon.FistPose;
import com.mmmo.world.DungeonDef;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 双つの巨き拳(ダンジョンの中ボス。2026-11-26): 溜めを引き伸ばす時刻の純関数・2 体が組む・両方で叩きつけて地面にめり込む・片方が倒れると残りが自分で動く。ダンジョンの中ボスは地域ごとの 1 体に置き換えた(2026-11-28)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FistTwinGameTests {

    @GameTest(template = "empty", batch = "fist_twin", timeoutTicks = 20)
    public static void fistTwinTiming(GameTestHelper helper) {
        for (FistPose.Move m : new FistPose.Move[] {FistPose.Move.JAB, FistPose.Move.SWEEP, FistPose.Move.SLAM, FistPose.Move.LUNGE}) {
            // 溜めの終わり = FistPose の溜めの終わり、当たり = FistPose の当たり
            T.check(Math.abs(FistTwin.poseTime(m, FistTwin.wind(m)) - FistTwin.anticipation(m)) < 1e-9, m + " の溜めの終わり");
            T.check(Math.abs(FistTwin.poseTime(m, FistTwin.windup(m)) - m.hit) < 1e-9, m + " の当たりの時刻");
            T.check(FistTwin.windup(m) > m.hit, m + " の予兆が召喚士より長くない");
        }
        // 叩きつけは地面で STUCK だけ止まり、その後に戻る
        int hold = FistTwin.windup(FistPose.Move.SLAM) + 5;
        T.check(FistTwin.poseTime(FistPose.Move.SLAM, hold) == FistTwin.SLAM_HOLD_AT && FistTwin.poseTime(FistPose.Move.SLAM, hold + 10) == FistTwin.SLAM_HOLD_AT, "叩きつけで止まらない");
        T.check(FistTwin.poseTime(FistPose.Move.SLAM, FistTwin.windup(FistPose.Move.SLAM) + FistTwin.recover(FistPose.Move.SLAM)) >= FistPose.Move.SLAM.length, "叩きつけの後に戻らない");
        // ダンジョンの中ボスは地域ごとの 1 体に置き換えた(2026-11-28。拳はどのダンジョンにも出ない)
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "fist_twin", timeoutTicks = 200)
    public static void fistTwinPairSlam(GameTestHelper helper) {
        FistTwin a = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 3.5F, 2F, 3.5F);
        FistTwin b = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 6.5F, 2F, 3.5F);
        a.setMobLevel(30);
        b.setMobLevel(30);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5F, 2F, 8.5F);
        helper.runAfterDelay(3, () -> {
            T.check(a.slot() != b.slot() && a.partner(helper.getLevel()) == b && b.partner(helper.getLevel()) == a, "組まない");
            FistTwin right = a.slot() == 1 ? a : b, left = right == a ? b : a;
            T.check(right.anchor().distanceTo(left.anchor()) < 0.5, "足元が揃わない: " + right.anchor().distanceTo(left.anchor()));   // 左は右に 1 tick 遅れて付く
            right.forceTarget(golem);
            left.forceTarget(golem);
            float hp = golem.getHealth();
            T.check(right.moveGoal().force("slam"), "叩きつけが無い");
            helper.runAfterDelay(FistTwin.windup(FistPose.Move.SLAM) + 4, () -> {
                T.check(left.move() == FistPose.Move.SLAM && left.stuck(), "左が一緒に叩きつけない: " + left.move());
                T.check(golem.getHealth() < hp, "叩きつけが当たらない");
                T.check(right.stuck(), "地面にめり込まない");
                // 片方が倒れると、残りが自分で足元を動かす(右になる)
                left.kill();
                helper.runAfterDelay(3, () -> {
                    T.check(right.partner(helper.getLevel()) == null && right.slot() == 1, "残りが自分で動かない");
                    helper.succeed();
                });
            });
        });
    }

    /** 点検(2026-11-26): ダンジョンの部屋で出た拳は、足元が部屋の外へ出ず、部屋の外の相手を追わず打たない(壁を抜けて外を打っていた)。 */
    @GameTest(template = "empty", batch = "fist_twin", timeoutTicks = 200)
    public static void fistTwinStaysInRoom(GameTestHelper helper) {
        FistTwin a = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 3.5F, 2F, 3.5F);
        FistTwin b = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 6.5F, 2F, 3.5F);
        a.setMobLevel(30);
        b.setMobLevel(30);
        net.minecraft.core.BlockPos c = helper.absolutePos(new net.minecraft.core.BlockPos(5, 2, 3));
        com.mmmo.world.DungeonLayout.Room room = new com.mmmo.world.DungeonLayout.Room("test", com.mmmo.world.DungeonLayout.Kind.HALL, c.getX(), c.getZ(), 3, 2, 4);
        a.confine(room);
        b.confine(room);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5F, 2F, 12.5F);
        float hp = golem.getHealth();
        helper.runAfterDelay(3, () -> {
            T.check(!a.inRoom(golem), "部屋の外が中と出る");
            FistTwin right = a.slot() == 1 ? a : b, left = right == a ? b : a;
            right.forceTarget(golem);
            left.forceTarget(golem);
            // 無理に飛びかからせても、部屋の外の相手には当たらない
            T.check(right.moveGoal().force("lunge"), "飛びかかりが無い");
            helper.runAfterDelay(80, () -> {
                for (FistTwin f : new FistTwin[] {right, left}) {
                    Vec3 an = f.anchor();
                    T.check(Math.abs(an.x - (c.getX() + 0.5)) <= 3 - FistTwin.ROOM_MARGIN + 1e-6 && Math.abs(an.z - (c.getZ() + 0.5)) <= 2 - FistTwin.ROOM_MARGIN + 1e-6,
                            "足元が部屋の外へ出た: " + an);
                }
                T.check(golem.getHealth() == hp, "部屋の外の相手に当たった");
                helper.succeed();
            });
        });
    }

    /** 足した技(2026-11-27): 技の数・時刻の表・連打は左右交互・掴み投げは掴んで持ち上げ、別のプレイヤーが拳を殴ると放す。 */
    @GameTest(template = "empty", batch = "fist_twin", timeoutTicks = 200)
    public static void fistTwinNewMoves(GameTestHelper helper) {
        FistTwin a = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 3.5F, 2F, 3.5F);
        FistTwin b = helper.spawn(ModEntityTypes.FIST_TWIN.get(), 6.5F, 2F, 3.5F);
        a.setMobLevel(30);
        b.setMobLevel(30);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5F, 2F, 7.5F);
        helper.runAfterDelay(3, () -> {
            FistTwin right = a.slot() == 1 ? a : b, left = right == a ? b : a;
            T.check(right.moveGoal().moves().size() == 8, "技の数: " + right.moveGoal().moves().size());
            for (var mv : right.moveGoal().moves())
                T.check(com.mmmo.mob.ai.MoveTimings.of(FistTwin.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
            right.forceTarget(golem);
            left.forceTarget(golem);
            // 連打: 1 発目は右の突き、次は左
            T.check(right.moveGoal().force("barrage"), "連打が無い");
            helper.runAfterDelay(FistTwin.windup(FistPose.Move.JAB) + FistTwin.BARRAGE_EVERY + 1, () -> {
                T.check(left.move() == FistPose.Move.RAPID, "連打の 2 発目が左でない: " + left.move());
            });
            // 掴み投げ: 掴んで持ち上げ、別のプレイヤーが拳を殴ると放す
            helper.runAfterDelay(60, () -> {
                golem.discard();
                IronGolem g2 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 5F, 0F, 7F);   // 連打で倒れているかもしれないので新しく(床の上に出す: 落ちる間に狙うと上へ外れる)
                double y0 = g2.getY();
                right.forceTarget(g2);
                left.forceTarget(g2);
                T.check(right.moveGoal().force("grab"), "掴み投げが無い");
                helper.runAfterDelay(FistTwin.windup(FistPose.Move.GRAB) + 8, () -> {
                    T.check(g2.getUUID().equals(right.grabbed()), "掴まない");
                    T.check(g2.getY() > y0 + 1.0, "持ち上げない: " + (g2.getY() - y0));
                    net.minecraft.server.level.ServerPlayer friend = T.fakePlayer(helper, "fist_twin_friend");
                    right.invulnerableTime = 0;
                    right.hurt(helper.getLevel().damageSources().playerAttack(friend), 1F);
                    T.check(right.grabbed() == null, "仲間が殴っても放さない");
                    helper.succeed();
                });
            });
        });
    }
}
