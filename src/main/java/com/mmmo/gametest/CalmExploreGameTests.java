package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.CalmLandmarks;
import com.mmmo.world.CaveDef;
import com.mmmo.world.Continent;
import com.mmmo.world.Discoveries;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.EldaLandmarks;
import com.mmmo.world.Explore;
import com.mmmo.world.ExploreLog;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カルム荒野の洞窟 10(P4 第2章): 仕組みはエルダの洞窟と同じ。入口から部屋へ歩け、宝の台があり、天井が抜けていない。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmExploreGameTests {

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void calmCavesAreWalkable(GameTestHelper helper) {
        T.check(EldaCaves.CALM.size() == 10, "洞窟の数: " + EldaCaves.CALM.size());
        render();
        java.util.List<String> errs = new java.util.ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.CALM) {
          try {
            T.check(Continent.regionAt(c.x(), c.z()) == Continent.Region.CALM, c.id() + " の入口がカルムの外");
            CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
            T.check(def != null && !def.entries().isEmpty(), c.id() + " の表が無い");
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(c.x(), c.z()) > s.radius() + s.blend() + 8, c.id() + " の入口が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(c.x(), c.z()) > 14, c.id() + " の入口が道に近い");
            for (EldaCaves.Cave o : EldaCaves.EVERY)
                if (o != c) T.check(c.x1() < o.x0() || o.x1() < c.x0() || c.z1() < o.z0() || o.z1() < c.z0(), c.id() + " と " + o.id() + " が重なる");
            for (int[] d : new int[][] {{com.mmmo.world.WishShrineLayout.CX, com.mmmo.world.WishShrineLayout.CZ}, {com.mmmo.world.BanditFortLayout.CX, com.mmmo.world.BanditFortLayout.CZ}})
                T.check(Math.hypot(c.x() - d[0], c.z() - d[1]) > 160, c.id() + " がダンジョンに近い");
            int[] e = EldaCaves.entrance(c);
            T.check(WorldShape.open(e[0], e[1], e[2]), c.id() + " の入口に立てない: " + e[1] + " " + ExploreGameTests.colText(e[0], e[1] - 3, e[2], 9));
            for (EldaCaves.Kind k : new EldaCaves.Kind[] {EldaCaves.Kind.HALL, EldaCaves.Kind.SIDE, EldaCaves.Kind.BACK}) {
                EldaCaves.Node n = c.node(k);
                if (Paths.walk(new BlockPos(e[0], e[1], e[2]), (int) Math.floor(n.x()), (int) Math.floor(n.z()), 2) < 0) {
                    StringBuilder dbg = new StringBuilder();
                    for (EldaCaves.Node q : c.nodes()) {
                        if (q.parent() < 0) continue;
                        EldaCaves.Node pq = c.nodes().get(q.parent());
                        int sx = (int) Math.floor(pq.x()), sz = (int) Math.floor(pq.z());
                        int sy = EldaCaves.floorY(c, pq) + 1;
                        while (sy < 200 && !WorldShape.open(sx, sy, sz)) sy++;
                        dbg.append(" {").append(q.kind()).append(':').append(Paths.walk(new BlockPos(sx, sy, sz), (int) Math.floor(q.x()), (int) Math.floor(q.z()), 1)).append('}');
                    }
                    for (EldaCaves.Node q : c.nodes()) dbg.append(" [").append(q.kind()).append(' ').append(ExploreGameTests.colText((int) Math.floor(q.x()), EldaCaves.floorY(c, q) - 1, (int) Math.floor(q.z()), 7)).append(" surf=").append(WorldShape.height((int) Math.floor(q.x()), (int) Math.floor(q.z()))).append(']');
                    T.check(false, c.id() + " の入口から " + k + " へ歩いて行けない" + dbg);
                }
            }
            int[] a = EldaCaves.altar(c);
            T.check(WorldShape.blockAt(a[0], a[1] + 2, a[2]).isAir(), c.id() + " の奥の台の上が塞がっている(洞窟の宝は廃止) " + ExploreGameTests.colText(a[0], a[1] - 2, a[2], 8) + " surf=" + WorldShape.height(a[0], a[2]));
            int[] el = EldaCaves.eliteSpot(c);
            T.check(WorldShape.open(el[0], el[1], el[2]), c.id() + " の精鋭を出す所に立てない");
            int ok = 0;
            for (EldaCaves.Node room : c.nodes()) {
                if (room.kind() != EldaCaves.Kind.HALL && room.kind() != EldaCaves.Kind.SIDE) continue;
                for (int k = 0; k < 8; k++) {
                    int[] q = EldaCaves.spawnSpot(c, room, k * Math.PI / 4, 0.7);
                    if (WorldShape.open(q[0], q[1], q[2])) ok++;
                }
            }
            T.check(ok >= 8, c.id() + " の雑魚を出す所が少ない: " + ok);
            // 大部屋の上は地表まで閉じている(縦穴の洞窟は縦穴だけが開いている)
            EldaCaves.Node hall = c.node(EldaCaves.Kind.HALL);
            int fy = EldaCaves.floorY(c, hall);
            for (int dx = -6; dx <= 6; dx += 3) {
                for (int dz = -6; dz <= 6; dz += 3) {
                    int x = (int) Math.floor(hall.x()) + dx, z = (int) Math.floor(hall.z()) + dz;
                    BlockState[] col = WorldShape.column(x, z);
                    boolean roof = false;
                    for (int y = fy + 2; y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) {
                        BlockState s = col[y - WorldShape.MIN_Y];
                        if (s.is(Blocks.WATER)) T.check(false, c.id() + " の大部屋の上に水: " + x + ", " + y + ", " + z);
                        if (WorldShape.solid(s)) {
                            roof = true;
                            break;
                        }
                    }
                    T.check(roof, c.id() + " の大部屋の天井が抜けている: " + x + ", " + z);
                }
            }
          } catch (RuntimeException ex) {
            errs.add(ex.getMessage());
          }
        }
        T.check(errs.isEmpty(), String.join(" / ", errs));
        helper.succeed();
    }

    /** 宝を取ると、その洞窟の表の精鋭の強さの装備が出る(表がある)。発見地点にカルムの洞窟がカルムとして入っている。 */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void calmCavesAreDiscoveries(GameTestHelper helper) {
        for (EldaCaves.Cave c : EldaCaves.CALM) {
            boolean found = false;
            for (Discoveries.Point p : Discoveries.all()) if (p.id().equals(c.id())) found = p.region().equals(Continent.Region.CALM.id);
            T.check(found, c.id() + " が発見地点に無い(またはカルムでない)");
            T.check(EldaCaves.byId(c.id()) == c, c.id() + " を名前で引けない");
        }
        // カルムの発見地点の全部へ、一番近いカルムの転移地点から歩いて行ける
        for (Discoveries.Point dp : Discoveries.all()) {
            if (!dp.region().equals(Continent.Region.CALM.id)) continue;
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.CALM && (near == null || tp.dist(dp.x(), dp.z()) < near.dist(dp.x(), dp.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), dp.x(), dp.z(), 8) >= 0, near + " から " + dp.id() + " へ歩いて行けない");
        }
        helper.succeed();
    }

    /** カルムの発見地点(洞窟 10・名所 8)を全部見つけると、カルムの全部の報酬(レアの装備)が 1 回だけ出る。 */
    @GameTest(template = "empty")
    public static void calmDiscoveryCompletion(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "calm_explorer");
        Progression.assignClass(p, "knight");
        java.util.List<Discoveries.Point> calm = Discoveries.all().stream().filter(q -> q.region().equals(Continent.Region.CALM.id)).toList();
        T.check(calm.size() == 18, "カルムの発見地点の数: " + calm.size());
        ExploreLog log = ExploreLog.NEW;
        for (int i = 0; i < calm.size() - 1; i++) log = log.withFound(calm.get(i).id());
        p.setData(ModAttachments.EXPLORE, log);
        p.getInventory().clearContent();
        T.check(Explore.discover(p, calm.get(calm.size() - 1).id()), "最後の 1 つが記録されない");
        T.check(Explore.log(p).completed().contains(Continent.Region.CALM.id), "全部の報酬の記録が無い");
        boolean rare = false;
        for (ItemStack s : p.getInventory().items) if (Gear.slotOf(s) != null && Gear.data(s).rarity() == GearRarity.RARE) rare = true;
        T.check(rare, "レアの装備が無い");
        T.check(!Explore.log(p).completed().contains(Continent.Region.ELDA.id), "エルダの報酬まで出た");
        helper.succeed();
    }

    /** 名所 8: カルムの中で、拠点・道・洞窟・ダンジョン・ほかの名所と重ならず、形がある。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void calmLandmarksAreBuilt(GameTestHelper helper) {
        T.check(CalmLandmarks.ALL.size() == 8, "名所の数");
        java.util.List<String> errs = new java.util.ArrayList<>();
        for (CalmLandmarks.Landmark l : CalmLandmarks.ALL) {
            try {
                int x = l.x(), z = l.z(), g = CalmLandmarks.baseY(l);
                T.check(Continent.regionAt(x, z) == Continent.Region.CALM, l.id() + " がカルムの外");
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(x, z) > s.radius() + s.blend() + 10, l.id() + " が拠点 " + s.id() + " に近い");
                for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(x, z) > l.r() + 4, l.id() + " が道に重なる");
                for (EldaCaves.Cave c : EldaCaves.CALM)
                    T.check(c.x1() < x - l.r() || x + l.r() < c.x0() || c.z1() < z - l.r() || z + l.r() < c.z0(), l.id() + " が洞窟 " + c.id() + " に重なる");
                for (CalmLandmarks.Landmark o : CalmLandmarks.ALL)
                    if (o != l) T.check(Math.abs(o.x() - x) > o.r() + l.r() || Math.abs(o.z() - z) > o.r() + l.r(), l.id() + " と " + o.id() + " が重なる");
                for (int[] d : new int[][] {{com.mmmo.world.WishShrineLayout.CX, com.mmmo.world.WishShrineLayout.CZ}, {com.mmmo.world.BanditFortLayout.CX, com.mmmo.world.BanditFortLayout.CZ}})
                    T.check(Math.hypot(x - d[0], z - d[1]) > 140, l.id() + " がダンジョンに近い");
                switch (l.kind()) {
                    case ARCH -> {
                        T.check(WorldShape.solid(WorldShape.blockAt(x, g + 15, z)), "アーチの上が無い");
                        T.check(WorldShape.open(x, g + 1, z), "アーチの下をくぐれない");
                        T.check(Paths.walk(new BlockPos(x, g + 1, z - 10), x, z + 10, 1) >= 0, "アーチの下を南北に抜けられない");
                    }
                    case FACE -> {
                        T.check(WorldShape.solid(WorldShape.blockAt(x, g + 10, z)), "巨像の頭が無い");
                        T.check(WorldShape.solid(WorldShape.blockAt(x, g + 4, z + 8)), "鼻が無い");
                        T.check(WorldShape.blockAt(x + CalmLandmarks.FACE_EYE_U, g + CalmLandmarks.FACE_EYE_Y, z + 3).isAir() && WorldShape.blockAt(x + CalmLandmarks.FACE_EYE_U, g + CalmLandmarks.FACE_EYE_Y, z + 2).is(Blocks.BLACKSTONE), "目の穴が無い");
                        int gold = 0;
                        for (int dx = -10; dx <= 10; dx++) for (int dz = -8; dz <= 8; dz++) for (int y = g; y <= g + 18; y++)
                            if (WorldShape.blockAt(x + dx, y, z + dz).is(Blocks.GOLD_BLOCK)) gold++;
                        T.check(gold > 20, "冠が無い: " + gold);
                    }
                    case OASIS -> {
                        T.check(WorldShape.blockAt(x, g, z).is(Blocks.WATER), "泉の水が無い");
                        int logs = 0;
                        for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++) if (WorldShape.blockAt(x + dx, g + 3, z + dz).is(Blocks.JUNGLE_LOG)) logs++;
                        T.check(logs >= 5, "椰子が無い: " + logs);
                    }
                    case BONES -> T.check(WorldShape.blockAt(x, g + CalmLandmarks.SPINE_Y, z).is(Blocks.BONE_BLOCK), "背骨が無い");
                    case SALT_LAKE -> {
                        int water = 0;
                        for (int dx = -15; dx <= 15; dx += 3) for (int dz = -15; dz <= 15; dz += 3) if (WorldShape.blockAt(x + dx, g, z + dz).is(Blocks.WATER)) water++;
                        T.check(water > 40, "塩湖の水が少ない: " + water);
                        T.check(Paths.walk(new BlockPos(x - 24, WorldShape.standY(x - 24, z), z), x, z, 1) >= 0, "殻の道を真ん中まで歩けない");
                    }
                    case HOODOOS -> {
                        int tall = 0;
                        for (int dx = -18; dx <= 18; dx++) for (int dz = -18; dz <= 18; dz++) if (WorldShape.solid(WorldShape.blockAt(x + dx, g + 14, z + dz))) tall++;
                        T.check(tall > 10, "高い岩の柱が無い: " + tall);
                    }
                    case CRATER -> {
                        T.check(WorldShape.blockAt(x + 8, g - 2, z).isAir(), "窪みが浅い");
                        T.check(WorldShape.solid(WorldShape.blockAt(x, g - CalmLandmarks.CRATER_DEPTH + 1, z)), "星の塊が無い");
                    }
                    case AQUEDUCT -> {
                        int pu = -CalmLandmarks.AQ_HALF + 1;
                        T.check(WorldShape.solid(WorldShape.blockAt(x + pu, g + 5, z)), "柱が無い");
                        T.check(WorldShape.solid(WorldShape.blockAt(x - 20, g + CalmLandmarks.AQ_H, z)), "水路の底が無い");
                        T.check(WorldShape.open(x - CalmLandmarks.AQ_HALF + 5, WorldShape.standY(x - CalmLandmarks.AQ_HALF + 5, z), z), "弧の下をくぐれない");
                        T.check(!WorldShape.solid(WorldShape.blockAt(x, g + CalmLandmarks.AQ_H, z)), "崩れた所が無い");
                    }
                }
            } catch (RuntimeException ex) {
                errs.add(ex.getMessage());
            }
        }
        T.check(errs.isEmpty(), String.join(" / ", errs));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaCaves.Cave c : EldaCaves.CALM) {
                int g = EldaCaves.ground(c), cx = (c.x0() + c.x1()) / 2, cz = (c.z0() + c.z1()) / 2;
                int half = Math.max(c.x1() - c.x0(), c.z1() - c.z0()) / 2 + 2;
                int deep = g - 30, cut = EldaCaves.floorY(c, c.node(EldaCaves.Kind.HALL)) + 4;
                ImageIO.write(SilvaraGameTests.iso(cx, cz, half, deep, cut, false, 4), "png", new File(dir, "cave_" + c.id() + ".png"));
                ImageIO.write(SilvaraGameTests.iso(c.x(), c.z(), 18, g - 6, g + 14, false, 7), "png", new File(dir, "cave_" + c.id() + "_mouth.png"));
            }
            for (CalmLandmarks.Landmark l : CalmLandmarks.ALL) {
                int g = CalmLandmarks.baseY(l);
                ImageIO.write(SilvaraGameTests.iso(l.x(), l.z(), l.r() + 2, g - 10, g + 26, false, 6), "png", new File(dir, "landmark_" + l.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("洞窟の絵を書けない: {}", e.toString());
        }
    }
}
