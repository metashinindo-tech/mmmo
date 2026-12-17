package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.PeatWalker;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ノクト湿地の敵と狩場(P4): 狩場の置き場所と出現表、敵 8 種の登録、泥炭の屍人の起き上がり。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctMobGameTests {

    /** 狩場 8: 全部がノクトの陸、拠点から離れ、近い転移地点から歩いて行け、出現表のレベルが 40〜49 の幅。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void noctZonesFitTheLand(GameTestHelper helper) {
        T.check(WorldLayout.NOCT_ZONES.size() == 8, "ノクトの狩場の数: " + WorldLayout.NOCT_ZONES.size());
        int minLv = 99, maxLv = 0;
        for (WorldLayout.Zone z : WorldLayout.NOCT_ZONES) {
            for (int[] d : new int[][] {{0, 0}, {z.radius(), 0}, {-z.radius(), 0}, {0, z.radius()}, {0, -z.radius()}})
                T.check(Continent.regionAt(z.x() + d[0], z.z() + d[1]) == Continent.Region.NOCTE, z.id() + " がノクトの外: " + d[0] + ", " + d[1]);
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
            T.check(Math.hypot(com.mmmo.world.DeadCityLayout.CX - z.x(), com.mmmo.world.DeadCityLayout.CZ - z.z()) > 120, z.id() + " が死者の都に近い");
            com.mmmo.world.TravelPoints.Point near = null;
            for (com.mmmo.world.TravelPoints.Point tp : com.mmmo.world.TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.NOCTE && (near == null || tp.dist(z.x(), z.z()) < near.dist(z.x(), z.z()))) near = tp;
            T.check(near != null, z.id() + " の近くに転移地点が無い");
            BlockPos from = new BlockPos(near.x(), near.y(), near.z() + 1);
            T.check(Paths.walk(from, z.x(), z.z(), 6) >= 0, near.id() + " から狩場 " + z.id() + " へ歩いて行けない");
            SpawnTable table = Spawner.LOADER.get(Mmmo.id(z.id()));
            T.check(table != null && !table.entries().isEmpty(), z.id() + " の出現表が無い");
            for (SpawnTable.Entry e : table.entries()) {
                minLv = Math.min(minLv, e.levelMin());
                maxLv = Math.max(maxLv, e.levelMax());
                T.check(e.levelMin() >= 40 && e.levelMax() <= 49, z.id() + " の " + e.mob() + " のレベルがノクトの外");
            }
        }
        T.check(minLv == 40 && maxLv == 49, "ノクトの狩場のレベルの幅: " + minLv + "〜" + maxLv);
        helper.succeed();
    }

    /** 敵 8 種が出せて、定義(レベル・役)が決めた通りで、泥炭の屍人は体力が尽きる一撃を 1 度だけ受け流して起き上がる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void noctMobsAndPeatRise(GameTestHelper helper) {
        Object[][] want = {{ModEntityTypes.COFFIN_TURTLE.get(), 40}, {ModEntityTypes.LANTERN_HERON.get(), 41}, {ModEntityTypes.COIN_LOACH.get(), 43},
                {ModEntityTypes.EYE_TOAD.get(), 44}, {ModEntityTypes.WEED_EMBRACER.get(), 45}, {ModEntityTypes.ROTTEN_BOATMAN.get(), 46},
                {ModEntityTypes.PEAT_WALKER.get(), 47}, {ModEntityTypes.PUPPET_SPIDER.get(), 48}};
        for (Object[] w : want) {
            var mob = helper.spawn((net.minecraft.world.entity.EntityType<? extends com.mmmo.mob.MmmoMob>) w[0], 2.5F, 2F, 2.5F);
            T.check(mob.def().level() == (int) w[1], mob.kindId() + " のレベル: " + mob.def().level());
            mob.discard();
        }
        PeatWalker p = helper.spawn(ModEntityTypes.PEAT_WALKER.get(), 3.5F, 2F, 2.5F);
        p.setMobLevel(47);
        p.applyStats(true);
        float max = p.getMaxHealth();
        T.check(!p.risen(), "最初から起き上がり済み");
        p.hurt(helper.getLevel().damageSources().generic(), max * 3);
        T.check(!p.isDeadOrDying() && p.risen(), "1 度目の致命傷で起き上がらない");
        T.check(Math.abs(p.getHealth() - max * PeatWalker.RISE_RATIO) < 1F, "起き上がりの体力: " + p.getHealth());
        p.invulnerableTime = 0;
        p.hurt(helper.getLevel().damageSources().generic(), max * 3);
        T.check(p.isDeadOrDying(), "2 度目の致命傷で倒れない");
        helper.succeed();
    }
}
