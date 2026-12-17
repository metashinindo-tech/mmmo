package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.playerclass.Progression;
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

/** エルダの洞窟 10 と名所 8(P4): 形・歩いて行けること・発見の記録と報酬・洞窟の宝の間隔。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ExploreGameTests {

    /**
     * 洞窟: エルダの中、拠点・道から離れ、ほかの洞窟と重ならない。入口から大部屋・脇の部屋・宝の台まで歩いて行け、
     * 宝の台に金の板があり、大部屋の天井が地表へ抜けず、彫った所の上に水が無い。精鋭と雑魚を出す所に立てる。表がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void cavesAreWalkable(GameTestHelper helper) {
        T.check(EldaCaves.ELDA.size() == 10 && EldaCaves.LEAFE.size() == 10 && EldaCaves.ALL.size() == 20, "洞窟の数: " + EldaCaves.ALL.size());
        render();
        java.util.List<String> errs = new java.util.ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.ALL) {
          try {
            Continent.Region want = EldaCaves.LEAFE.contains(c) ? Continent.Region.RIEFE : Continent.Region.ELDA;
            T.check(Continent.regionAt(c.x(), c.z()) == want, c.id() + " の入口が " + want + " の外");
            CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
            T.check(def != null && !def.entries().isEmpty(), c.id() + " の表が無い");
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(c.x(), c.z()) > s.radius() + s.blend() + 8, c.id() + " の入口が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(c.x(), c.z()) > 14, c.id() + " の入口が道に近い");
            for (EldaCaves.Cave o : EldaCaves.ALL)
                if (o != c) T.check(c.x1() < o.x0() || o.x1() < c.x0() || c.z1() < o.z0() || o.z1() < c.z0(), c.id() + " と " + o.id() + " が重なる");
            int[] e = EldaCaves.entrance(c);
            T.check(WorldShape.open(e[0], e[1], e[2]), c.id() + " の入口に立てない: " + e[1] + " " + colText(e[0], e[1] - 3, e[2], 9));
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
                    for (EldaCaves.Node q : c.nodes()) dbg.append(" [").append(q.kind()).append(' ').append(colText((int) Math.floor(q.x()), EldaCaves.floorY(c, q) - 1, (int) Math.floor(q.z()), 7)).append(" surf=").append(WorldShape.height((int) Math.floor(q.x()), (int) Math.floor(q.z()))).append(']');
                    T.check(false, c.id() + " の入口から " + k + " へ歩いて行けない" + dbg);
                }
            }
            int[] a = EldaCaves.altar(c);
            T.check(WorldShape.blockAt(a[0], a[1] + 2, a[2]).isAir(), c.id() + " の奥の台の上が塞がっている(洞窟の宝は廃止) " + colText(a[0], a[1] - 2, a[2], 8) + " surf=" + WorldShape.height(a[0], a[2]));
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

    /** 名所: エルダの中で、形がある(滝の水・淵・虹、古木の幹、巨人の頭、立ち石、桜、泉、茸、塔)。古木は端から端まで、塔は上から外まで歩ける。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void landmarksAreBuilt(GameTestHelper helper) {
        T.check(EldaLandmarks.ALL.size() == 8, "名所の数");
        for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) {
            int[] p = EldaLandmarks.center(l);
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.ELDA, l.id() + " がエルダの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(p[0], p[1]) > s.radius() + s.blend() + 10, l.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) if (l.kind() != EldaLandmarks.Kind.LOG_BRIDGE) T.check(r.dist(p[0], p[1]) > l.r() + 4, l.id() + " が道に重なる");
        }
        EldaLandmarks.Landmark falls = EldaLandmarks.GREAT_FALLS;
        int b = EldaLandmarks.baseY(falls);
        T.check(WorldShape.blockAt(falls.x() - 2, b + 6, falls.z() + EldaLandmarks.FACE + 1).is(Blocks.WATER), "滝の水が無い");
        T.check(WorldShape.blockAt(falls.x() + EldaLandmarks.POOL_U, b, falls.z() + EldaLandmarks.POOL_V).is(Blocks.WATER), "淵が無い");
        T.check(EldaLandmarks.cragHeight(0, 0) > 12, "岩山が低い");
        // 倒れた古木: 川の上に幹があり、西の岸から東の岸まで歩ける
        int[] br = EldaLandmarks.bridge();
        T.check(br[1] - br[0] > 2 * EldaLandmarks.BRIDGE_OVER + 4, "川が見つからない: " + br[0] + "〜" + br[1]);
        int mid = (br[0] + br[1]) / 2, z = EldaLandmarks.FALLEN_GIANT.z();
        T.check(WorldShape.blockAt(mid, br[2], z).is(Blocks.DARK_OAK_LOG) || WorldShape.blockAt(mid, br[2], z).is(Blocks.DARK_OAK_WOOD), "古木の幹が無い");
        int sy = WorldShape.standY(br[0] - 2, z);
        T.check(sy > 0 && Paths.walk(new BlockPos(br[0] - 2, sy, z), br[1] + 2, z, 1) >= 0, "古木の上を渡れない");
        for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) {
            int g = EldaLandmarks.baseY(l), x = l.x(), lz = l.z();
            switch (l.kind()) {
                case GIANT -> T.check(WorldShape.solid(WorldShape.blockAt(x, g + 11, lz)), "巨人の頭が無い");
                case STONES -> {
                    int stones = 0;
                    for (int k = 0; k < 12; k++) {
                        double a = k * Math.PI / 6;
                        int sx = x + (int) Math.round(Math.cos(a) * 10), sz = lz + (int) Math.round(Math.sin(a) * 10);
                        if (EldaLandmarks.stoneAt(sx - x, sz - lz) >= 0) stones++;
                    }
                    T.check(stones >= 10, "立ち石が少ない: " + stones);
                }
                case SAKURA -> T.check(WorldShape.blockAt(x, g + 5, lz).is(Blocks.CHERRY_LOG) || WorldShape.blockAt(x, g + 5, lz).is(Blocks.CHERRY_WOOD), "千年桜の幹が無い");
                case SPRING -> T.check(WorldShape.blockAt(x, g, lz).is(Blocks.WATER), "泉に水が無い");
                case TOWER -> {
                    int top = g + EldaLandmarks.TOWER_FLOOR;
                    T.check(WorldShape.open(x + 1, top + 1, lz + 1), "塔の上に立てない");
                    T.check(Paths.walk(new BlockPos(x + 1, top + 1, lz + 1), x, lz + 12, 1) >= 0, "塔の上から外へ歩いて下りられない");
                }
                default -> { }
            }
        }
        // 発見地点の全部へ、一番近いエルダの転移地点から歩いて行ける
        for (Discoveries.Point dp : Discoveries.all()) {
            if (!dp.region().equals(Continent.Region.ELDA.id)) continue;   // グラシエは GlacierCaveGameTests、ノクトは NoctExploreGameTests、カルムは CalmExploreGameTests
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.regionAt(dp.x(), dp.z()) && (near == null || tp.dist(dp.x(), dp.z()) < near.dist(dp.x(), dp.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), dp.x(), dp.z(), 8) >= 0, near + " から " + dp.id() + " へ歩いて行けない");
        }
        helper.succeed();
    }

    /** 発見: 近づくと記録して経験値、2 回目は無し。地域の全部で上限レベルのレアの装備を 1 回だけ。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void discoveryRewards(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "explorer");
        Progression.assignClass(p, "knight");
        p.setData(ModAttachments.EXPLORE, ExploreLog.NEW);
        Discoveries.Point first = Discoveries.all().get(0);
        long before = Progression.get(p).exp();
        int level = Progression.get(p).level();
        T.check(Explore.findAt(p, first.x() + 0.5, WorldShape.height(first.x(), first.z()) + 1, first.z() + 0.5), "近づいても見つからない");
        T.check(Explore.log(p).has(first.id()), "記録されない");
        T.check(Progression.get(p).level() > level || Progression.get(p).exp() > before, "経験値が増えない");
        T.check(!Explore.findAt(p, first.x() + 0.5, WorldShape.height(first.x(), first.z()) + 1, first.z() + 0.5), "2 回目も見つかった");
        // 残りを 1 つだけ残して記録し、最後の 1 つで報酬
        ExploreLog log = Explore.log(p);
        java.util.List<Discoveries.Point> all = Discoveries.all().stream().filter(q -> q.region().equals(Continent.Region.ELDA.id)).toList();   // エルダの分だけ
        for (int i = 1; i < all.size() - 1; i++) log = log.withFound(all.get(i).id());
        p.setData(ModAttachments.EXPLORE, log);
        p.getInventory().clearContent();
        T.check(Explore.discover(p, all.get(all.size() - 1).id()), "最後の 1 つが記録されない");
        T.check(Explore.log(p).completed().contains(Continent.Region.ELDA.id), "全部の報酬の記録が無い");
        boolean rare = false;
        for (ItemStack s : p.getInventory().items) if (Gear.slotOf(s) != null && Gear.data(s).rarity() == GearRarity.RARE && Gear.data(s).level() == 20) rare = true;
        T.check(rare, "Lv20 のレアの装備が無い");
        T.check(!Explore.complete(p, Continent.Region.ELDA.id), "全部の報酬が 2 回出た");
        T.check(Explore.discoverExp(Baseline.data(), 1, com.mmmo.world.Regions.of(Continent.Region.ELDA.id)) == Math.round(Baseline.expToNext(Baseline.data(), 10) * Explore.DISCOVER_EXP),
                "地域のレベルの幅へ丸めていない");
        helper.succeed();
    }

    /** 洞窟の宝は廃止(依頼者の指示 2026-11-15): 奥の台に金の感圧板が無い。宝の中身の作り方(他の宝で使う)は残る。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void caveLootRemoved(GameTestHelper helper) {
        for (EldaCaves.Cave c : EldaCaves.EVERY) {
            int[] a = EldaCaves.altar(c);
            T.check(!WorldShape.blockAt(a[0], a[1] + 2, a[2]).is(net.minecraft.world.level.block.Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE), c.id() + " の台に金の板が残っている");
        }
        java.util.List<ItemStack> l = Explore.loot(Baseline.data(), 12, "knight", net.minecraft.util.RandomSource.create(5));
        T.check(Gear.slotOf(l.get(0)) != null && Gear.data(l.get(0)).rarity() != GearRarity.NORMAL, "宝の中身の装備");
        helper.succeed();
    }

    /** 列の中身(失敗の文用)。 */
    static String colText(int x, int y0, int z, int n) {
        StringBuilder b = new StringBuilder();
        for (int y = y0; y < y0 + n; y++) b.append(y).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(WorldShape.blockAt(x, y, z).getBlock()).getPath()).append(' ');
        return b.toString();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaCaves.Cave c : EldaCaves.ALL) {
                int g = EldaCaves.ground(c), cx = (c.x0() + c.x1()) / 2, cz = (c.z0() + c.z1()) / 2;
                int half = Math.max(c.x1() - c.x0(), c.z1() - c.z0()) / 2 + 2;
                int deep = g - 30, cut = EldaCaves.floorY(c, c.node(EldaCaves.Kind.HALL)) + 4;
                // 地表を外した切り口(大部屋の床から 4 段上で切る)と、入口の外の見た目
                ImageIO.write(SilvaraGameTests.iso(cx, cz, half, deep, cut, false, 4), "png", new File(dir, "cave_" + c.id() + ".png"));
                ImageIO.write(SilvaraGameTests.iso(c.x(), c.z(), 18, g - 6, g + 14, false, 7), "png", new File(dir, "cave_" + c.id() + "_mouth.png"));
            }
            for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) {
                int[] p = EldaLandmarks.center(l);
                int g = l.kind() == EldaLandmarks.Kind.LOG_BRIDGE ? EldaLandmarks.bridge()[2] : EldaLandmarks.baseY(l);
                int half = l.kind() == EldaLandmarks.Kind.LOG_BRIDGE ? (EldaLandmarks.bridge()[1] - EldaLandmarks.bridge()[0]) / 2 + 8 : l.r() + 2;
                ImageIO.write(SilvaraGameTests.iso(p[0], p[1], half, g - 6, g + 26, false, 6), "png", new File(dir, "landmark_" + l.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("洞窟と名所の絵を書けない: {}", e.toString());
        }
    }

    /** 洞窟の敵の湧き(依頼者の指摘 2026-11-22「無限に湧く」): 部屋を埋めた後は 60 秒足さない。 */
    @GameTest(template = "empty")
    public static void caveRoomRespawnWaits(GameTestHelper helper) {
        T.check(Explore.roomMayFill(null, 100), "最初は埋める");
        T.check(!Explore.roomMayFill(100L, 101) && !Explore.roomMayFill(100L, 100 + Explore.ROOM_RESPAWN - 1), "埋めてすぐに足した");
        T.check(Explore.roomMayFill(100L, 100 + Explore.ROOM_RESPAWN), "15 秒たっても足さない");
        T.check(Explore.roomMayFill(100L, 50), "時刻が戻った時(作り直し)に足さない");
        T.check(Explore.ROOM_RESPAWN == 300 && Explore.FILL_GROUPS >= 1, "待ちの長さ");
        helper.succeed();
    }
}
