package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.HollowMan;
import com.mmmo.mob.kinds.QueenSpider;
import com.mmmo.mob.kinds.SaplingSentinel;
import com.mmmo.mob.kinds.ThornSpider;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** エルダ大森林の敵と狩場(P4): 狩場の置き場所と出現表、子を呼ぶ・糸玉・根・掴みかかりの技。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class EldaMobGameTests {

    /**
     * 狩場 12: 全部がエルダの陸(中心と縁がエルダ、8 割以上が海面より上)、拠点から離れ、近くの拠点から歩いて行ける。
     * 出現表があり、レベルはエルダの幅(10〜20)の中で、南東(リーフェの側)が Lv10、北(分水嶺の麓)が Lv20。
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void eldaZonesFitTheLand(GameTestHelper helper) {
        T.check(WorldLayout.ELDA_ZONES.size() == 12, "エルダの狩場の数: " + WorldLayout.ELDA_ZONES.size());
        int minLv = 99, maxLv = 0;
        for (WorldLayout.Zone z : WorldLayout.ELDA_ZONES) {
            for (int[] d : new int[][] {{0, 0}, {z.radius(), 0}, {-z.radius(), 0}, {0, z.radius()}, {0, -z.radius()}})
                T.check(Continent.regionAt(z.x() + d[0], z.z() + d[1]) == Continent.Region.ELDA, z.id() + " がエルダの外: " + d[0] + ", " + d[1]);
            int land = 0, all = 0;
            for (int dx = -z.radius(); dx <= z.radius(); dx += 6) {
                for (int dz = -z.radius(); dz <= z.radius(); dz += 6) {
                    if (dx * dx + dz * dz > z.radius() * z.radius()) continue;
                    all++;
                    if (WorldShape.standY(z.x() + dx, z.z() + dz) > WorldShape.SEA) land++;
                }
            }
            T.check(land >= all * 0.8, z.id() + " の陸が少ない: " + land + " / " + all);
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(z.x(), z.z()) > s.radius() + z.radius(), z.id() + " が拠点 " + s.id() + " に重なる");
            // 一番近いエルダの転移地点(ロードストーンの南隣の地面に立つ。傘や樹冠の下でも地面の高さ)から歩く
            com.mmmo.world.TravelPoints.Point near = null;
            for (com.mmmo.world.TravelPoints.Point tp : com.mmmo.world.TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.ELDA && (near == null || tp.dist(z.x(), z.z()) < near.dist(z.x(), z.z()))) near = tp;
            T.check(near != null, z.id() + " の近くに転移地点が無い");
            BlockPos from = new BlockPos(near.x(), near.y(), near.z() + 1);
            T.check(Paths.walk(from, z.x(), z.z(), 6) >= 0, near.id() + " から狩場 " + z.id() + " へ歩いて行けない");
            SpawnTable table = Spawner.LOADER.get(Mmmo.id(z.id()));
            T.check(table != null && !table.entries().isEmpty(), z.id() + " の出現表が無い");
            for (SpawnTable.Entry e : table.entries()) {
                minLv = Math.min(minLv, e.levelMin());
                maxLv = Math.max(maxLv, e.levelMax());
                T.check(e.levelMin() >= 10 && e.levelMax() <= 20, z.id() + " の " + e.mob() + " のレベルがエルダの外");
            }
        }
        T.check(minLv == 10 && maxLv == 20, "エルダの狩場のレベルの幅: " + minLv + "〜" + maxLv);
        int first = Spawner.LOADER.get(Mmmo.id(WorldLayout.ELDA_ZONES.get(0).id())).entries().get(0).levelMin();
        int last = Spawner.LOADER.get(Mmmo.id(WorldLayout.ELDA_ZONES.get(11).id())).entries().get(0).levelMax();
        T.check(first == 10 && last == 20, "南東が Lv10、北が Lv20: " + first + ", " + last);
        helper.succeed();
    }

    /** 女王蜘蛛は棘蜘蛛を 2 匹呼ぶ。子はレベルが下がり、報酬を出さない印が付き、同じ相手を狙う。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void queenSummonsBrood(GameTestHelper helper) {
        QueenSpider q = helper.spawn(ModEntityTypes.QUEEN_SPIDER.get(), 4.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 10.5F);
        q.setMobLevel(18);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(golem);
            T.check(q.moveGoal().force("summon"), "子を呼ぶ技が無い");
        });
        helper.succeedWhen(() -> {
            List<ThornSpider> brood = helper.getLevel().getEntitiesOfClass(ThornSpider.class, q.getBoundingBox().inflate(8));
            if (brood.size() < QueenSpider.BROOD) throw new GameTestAssertException("まだ子が出ない: " + brood.size());
            for (ThornSpider s : brood) {
                T.check(s.summoned(), "子に報酬なしの印が無い");
                T.check(s.mobLevel() == 18 - QueenSpider.SPAWN_LEVEL_DROP, "子のレベル: " + s.mobLevel());
                T.check(s.getTarget() == golem, "子が同じ相手を狙わない");
            }
        });
    }

    /** 棘蜘蛛の糸玉は当てた相手を遅くする(弾の当たりの処理)。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void spiderWebSlows(GameTestHelper helper) {
        ThornSpider s = helper.spawn(ModEntityTypes.THORN_SPIDER.get(), 2.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 9.5F);
        helper.runAfterDelay(2, () -> {
            s.forceTarget(golem);
            T.check(s.moveGoal().force("web"), "糸玉が無い");
        });
        helper.succeedWhen(() -> {
            if (!golem.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) throw new GameTestAssertException("糸玉で遅くならない");
        });
    }

    /** 若木の番兵の根: 印の所へ、溜めと遅れの後に突き上がり、スタンする。虚ろ人の掴みかかり: 掴まれるとスタンする。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void rootsAndGrabStun(GameTestHelper helper) {
        SaplingSentinel tree = helper.spawn(ModEntityTypes.SAPLING_SENTINEL.get(), 2.5F, 2F, 2.5F);
        IronGolem g1 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 9.5F);
        HollowMan hollow = helper.spawn(ModEntityTypes.HOLLOW_MAN.get(), 10.5F, 2F, 2.5F);
        IronGolem g2 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 10.5F, 2F, 5.5F);
        long[] rootAt = {-1};
        helper.runAfterDelay(2, () -> {
            // 隣の試験の物が入ると狙いや当たりが変わるので、この試験の 4 体以外は外す(2026-11-26: 試験の並びが変わって隣と重なった)
            for (net.minecraft.world.entity.Entity e : helper.getLevel().getEntities((net.minecraft.world.entity.Entity) null, hollow.getBoundingBox().inflate(16),
                    e -> e != tree && e != g1 && e != hollow && e != g2 && !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            tree.forceTarget(g1);
            hollow.forceTarget(g2);
            T.check(tree.moveGoal().force("roots") && hollow.moveGoal().force("grab"), "根・掴みかかりが無い");
        });
        helper.onEachTick(() -> {
            if (rootAt[0] < 0 && g1.hasEffect(ModEffects.STUN)) rootAt[0] = helper.getTick();
        });
        helper.succeedWhen(() -> {
            if (rootAt[0] < 0) throw new GameTestAssertException("根でスタンしない");
            // 溜め 24 + 遅れ 6 より前には当たらない(force の次の tick から数える)
            T.check(rootAt[0] >= 2 + 24 + SaplingSentinel.ROOT_DELAY, "根が早すぎる: " + rootAt[0]);
            if (!g2.hasEffect(ModEffects.STUN)) throw new GameTestAssertException("掴みかかりでスタンしない");
        });
    }
}
