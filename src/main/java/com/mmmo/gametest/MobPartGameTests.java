package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.CoinSerpent;
import com.mmmo.mob.parts.MobPart;
import com.mmmo.mob.parts.PartTable;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 部位の当たり判定(理論書 7.4。最初の 1 体は硬貨の大蛇)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MobPartGameTests {

    /** 表がある: 頭・首・胴の後ろ・腰・尾の 5 つ。部位の番号は本体の続き。範囲の中の物を集めると部位も入る。頭は前、尾は後ろ。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "mob_parts")
    public static void serpentPartsExist(GameTestHelper helper) {
        PartTable.Table t = PartTable.of(CoinSerpent.ID);
        T.check(t != null && t.parts().size() == 5, "部位の表が無い");
        CoinSerpent s = helper.spawnWithNoFreeWill(ModEntityTypes.COIN_SERPENT.get(), 4.5F, 2F, 4.5F);
        List<MobPart> ps = s.bodyParts();
        T.check(ps.size() == 5 && s.isMultipartEntity(), "部位の数: " + ps.size());
        for (int i = 0; i < ps.size(); i++) T.check(ps.get(i).getId() == s.getId() + i + 1, "部位の番号が本体の続きでない");
        helper.runAfterDelay(2, () -> {
            Vec3 fw = Vec3.directionFromRotation(0F, s.yBodyRot);
            Vec3 head = ps.get(0).position().subtract(s.position()), tail = ps.get(4).position().subtract(s.position());
            T.check(head.dot(fw) > 1.5 && tail.dot(fw) < -5, "頭が前・尾が後ろでない: " + head.dot(fw) + " / " + tail.dot(fw));
            AABB box = s.getBoundingBox().inflate(16);
            List<Entity> got = helper.getLevel().getEntities((Entity) null, box, e -> e instanceof MobPart);
            T.check(got.size() >= 5, "範囲の中の物に部位が入らない: " + got.size());
            T.check(ps.get(4).is(s) && !s.getBoundingBox().intersects(ps.get(4).getBoundingBox()), "尾の部位が本体の箱の外にない");
            s.discard();
            helper.succeed();
        });
    }

    /** どの部位を打っても本体の体力が減る。同じ tick に 2 つの部位へ当てても 1 回だけ数える(本体の無敵時間)。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "mob_parts")
    public static void serpentPartsTakeDamageOnce(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "part_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        CoinSerpent s = helper.spawnWithNoFreeWill(ModEntityTypes.COIN_SERPENT.get(), 4.5F, 2F, 4.5F);
        s.setMobLevel(50);
        s.applyStats(true);
        helper.runAfterDelay(2, () -> {
            for (MobPart part : s.bodyParts()) {
                s.invulnerableTime = 0;
                float before = s.getHealth();
                part.hurt(src, 4F);
                T.near(before - s.getHealth(), 4F, 1e-3, part.partId() + " を打っても減らない");
            }
            s.invulnerableTime = 0;
            float before = s.getHealth();
            s.bodyParts().get(0).hurt(src, 4F);
            s.bodyParts().get(4).hurt(src, 4F);
            T.near(before - s.getHealth(), 4F, 1e-3, "1 回の振りで 2 回数えた");
            s.discard();
            helper.succeed();
        });
    }

    /** 4 体とも部位がある(頭が前・尾が後ろ・尾は本体の箱の外)。どの部位を打っても本体の体力が減る。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "mob_parts")
    public static void longBossesHaveParts(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "part_hit4");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        List<com.mmmo.mob.MmmoMob> ms = List.of(helper.spawnWithNoFreeWill(ModEntityTypes.COIN_SERPENT.get(), 4.5F, 2F, 4.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.ENDLESS_PROCESSION.get(), 4.5F, 2F, 4.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.SAND_SERPENT.get(), 4.5F, 2F, 4.5F),
                helper.spawnWithNoFreeWill(ModEntityTypes.GLACIER_WORM.get(), 4.5F, 2F, 4.5F));
        for (var m : ms) {
            m.setMobLevel(60);
            m.applyStats(true);
        }
        helper.runAfterDelay(2, () -> {
            for (var m : ms) {
                List<MobPart> ps = m.bodyParts();
                T.check(ps.size() == 5, m.kindId() + " の部位の数: " + ps.size());
                Vec3 fw = Vec3.directionFromRotation(0F, m.yBodyRot);
                Vec3 head = ps.get(0).position().subtract(m.position()), tail = ps.get(4).position().subtract(m.position());
                T.check(head.dot(fw) > 1.0 && tail.dot(fw) < -3, m.kindId() + " の頭が前・尾が後ろでない: " + head.dot(fw) + " / " + tail.dot(fw));
                T.check(!m.getBoundingBox().intersects(ps.get(4).getBoundingBox()), m.kindId() + " の尾が本体の箱の中");
                for (MobPart part : ps) {
                    m.invulnerableTime = 0;
                    float before = m.getHealth();
                    part.hurt(src, 4F);
                    T.check(before - m.getHealth() > 0F, m.kindId() + " の " + part.partId() + " を打っても減らない");
                }
                m.discard();
            }
            helper.succeed();
        });
    }

    /** 技の間も部位が体に付いてくる: とぐろ(coil)の間は休めの姿と違う所にあり、尾の部位が本体から離れ過ぎない。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "mob_parts")
    public static void serpentPartsFollowMoves(GameTestHelper helper) {
        CoinSerpent s = helper.spawnWithNoFreeWill(ModEntityTypes.COIN_SERPENT.get(), 4.5F, 2F, 4.5F);
        Vec3[] rest = new Vec3[5];
        helper.runAfterDelay(2, () -> {
            for (int i = 0; i < 5; i++) rest[i] = s.bodyParts().get(i).position().subtract(s.position());
            s.playAction("coil");
        });
        helper.runAfterDelay(2 + 20, () -> {
            T.check("coil".equals(s.partAnim()), "部位が技の動きを引かない: " + s.partAnim());
            double moved = 0;
            for (int i = 0; i < 5; i++) {
                Vec3 now = s.bodyParts().get(i).position().subtract(s.position());
                moved = Math.max(moved, now.distanceTo(rest[i]));
                T.check(now.length() < 14, "部位が体から離れた: " + now.length());
            }
            T.check(moved > 0.5, "とぐろの間も部位が休めの姿のまま: " + moved);
            s.discard();
            helper.succeed();
        });
    }
}
