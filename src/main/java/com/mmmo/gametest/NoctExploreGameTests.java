package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.loot.Gear;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.CaveDef;
import com.mmmo.world.Continent;
import com.mmmo.world.Discoveries;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Explore;
import com.mmmo.world.ExploreLog;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ノクト湿地の洞窟 10(P4 第4章。依頼者の決定 2026-11-14: 主題は案 A「弔いと澱」): 仕組みはエルダの洞窟と同じ。入口から部屋へ歩け、宝の台があり、天井が抜けていない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctExploreGameTests {

    @GameTest(template = "empty", timeoutTicks = 4000, batch = "noct_explore")
    public static void noctCavesAreWalkable(GameTestHelper helper) {
        T.check(EldaCaves.NOCT.size() == 10, "洞窟の数: " + EldaCaves.NOCT.size());
        render();
        java.util.List<String> errs = new java.util.ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.NOCT) {
          try {
            T.check(Continent.regionAt(c.x(), c.z()) == Continent.Region.NOCTE, c.id() + " の入口がノクトの外");
            CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
            T.check(def != null && !def.entries().isEmpty(), c.id() + " の表が無い");
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(c.x(), c.z()) > s.radius() + s.blend() + 8, c.id() + " の入口が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(c.x(), c.z()) > 14, c.id() + " の入口が道に近い");
            for (EldaCaves.Cave o : EldaCaves.EVERY)
                if (o != c) T.check(c.x1() < o.x0() || o.x1() < c.x0() || c.z1() < o.z0() || o.z1() < c.z0(), c.id() + " と " + o.id() + " が重なる");
            T.check(Math.hypot((c.x0() + c.x1()) / 2.0 - com.mmmo.world.DeadCityLayout.CX, (c.z0() + c.z1()) / 2.0 - com.mmmo.world.DeadCityLayout.CZ) > 160, c.id() + " がダンジョンに近い");
            for (WorldLayout.Zone zn : WorldLayout.NOCT_ZONES) {
                double qx = Math.max(c.x0(), Math.min(zn.x(), c.x1())), qz = Math.max(c.z0(), Math.min(zn.z(), c.z1()));
                T.check(Math.hypot(qx - zn.x(), qz - zn.z()) > 70, c.id() + " が狩場 " + zn.id() + " に重なる");
            }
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

    @GameTest(template = "empty", timeoutTicks = 4000, batch = "noct_explore")
    public static void noctCavesAreDiscoveries(GameTestHelper helper) {
        for (EldaCaves.Cave c : EldaCaves.NOCT) {
            boolean found = false;
            for (Discoveries.Point p : Discoveries.all()) if (p.id().equals(c.id())) found = p.region().equals(Continent.Region.NOCTE.id);
            T.check(found, c.id() + " が発見地点に無い(またはノクトでない)");
            T.check(EldaCaves.byId(c.id()) == c, c.id() + " を名前で引けない");
        }
        // ノクトの発見地点の全部へ、一番近いノクトの転移地点から歩いて行ける
        for (Discoveries.Point dp : Discoveries.all()) {
            if (!dp.region().equals(Continent.Region.NOCTE.id)) continue;
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.NOCTE && (near == null || tp.dist(dp.x(), dp.z()) < near.dist(dp.x(), dp.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), dp.x(), dp.z(), 8) >= 0, near + " から " + dp.id() + " へ歩いて行けない");
        }
        helper.succeed();
    }

    /** ノクトの名所 8: ノクトの中で、拠点・道・狩場・洞窟・祭壇から離れ、形がある。水の上の名所は岸から板の道が届く。 */
    @GameTest(template = "empty", timeoutTicks = 3000, batch = "noct_explore")
    public static void noctLandmarksAreBuilt(GameTestHelper helper) {
        renderLandmarks();
        T.check(com.mmmo.world.NoctLandmarks.ALL.size() == 8, "名所の数");
        for (com.mmmo.world.NoctLandmarks.Landmark l : com.mmmo.world.NoctLandmarks.ALL) {
            T.check(Continent.regionAt(l.x(), l.z()) == Continent.Region.NOCTE, l.id() + " がノクトの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(l.x(), l.z()) > s.radius() + l.r(), l.id() + " が拠点 " + s.id() + " に重なる");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(l.x(), l.z()) > l.r() + 4, l.id() + " が道に重なる");
            for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(l.x() - z.x(), l.z() - z.z()) > z.radius() + l.r(), l.id() + " が狩場 " + z.id() + " に重なる");
            for (EldaCaves.Cave c : EldaCaves.EVERY)
                T.check(l.x() + l.r() < c.x0() || c.x1() < l.x() - l.r() || l.z() + l.r() < c.z0() || c.z1() < l.z() - l.r(), l.id() + " が洞窟 " + c.id() + " に重なる");
            for (com.mmmo.world.EldaAltars.Altar a : com.mmmo.world.EldaAltars.EVERY)
                T.check(Math.hypot(l.x() - a.x(), l.z() - a.z()) > l.r() + a.r() + 6, l.id() + " が祭壇 " + a.id() + " に近い");
            if (l.wet()) {
                int[] e = com.mmmo.world.NoctLandmarks.walkEnd(l);
                T.check(Math.hypot(e[0] - l.x(), e[1] - l.z()) <= com.mmmo.world.NoctLandmarks.WALK_MAX + 3, l.id() + " の岸が遠い");
                T.check(WorldShape.height(e[0], e[1]) > WorldShape.SEA, l.id() + " の板の道の端が陸でない");
            }
        }
        java.util.Map<String, com.mmmo.world.NoctLandmarks.Landmark> by = new java.util.HashMap<>();
        for (com.mmmo.world.NoctLandmarks.Landmark l : com.mmmo.world.NoctLandmarks.ALL) by.put(l.id(), l);
        com.mmmo.world.NoctLandmarks.Landmark t = by.get("coin_tree");
        int g = com.mmmo.world.NoctLandmarks.baseY(t);
        int coins = 0;
        for (int y = g; y <= g + 8; y++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (WorldShape.blockAt(t.x() + dx, y, t.z() + dz).is(Blocks.GILDED_BLACKSTONE)) coins++;
        T.check(coins >= 15, "硬貨の木の硬貨: " + coins);
        com.mmmo.world.NoctLandmarks.Landmark sp = by.get("drowned_spire");
        int top = WorldShape.SEA - 3 + com.mmmo.world.NoctLandmarks.SPIRE_H;
        int cu = (int) Math.round(com.mmmo.world.NoctLandmarks.spireShift(com.mmmo.world.NoctLandmarks.SPIRE_H));
        T.check(WorldShape.blockAt(sp.x() + cu, top + 2, sp.z()).is(Blocks.POLISHED_BLACKSTONE_WALL), "尖塔の十字が無い");
        com.mmmo.world.NoctLandmarks.Landmark hd = by.get("giant_hand");
        int bones = 0;
        for (int y = 0; y <= 20; y++) for (int dx = -6; dx <= 8; dx++) for (int dz = -8; dz <= 4; dz++) if (WorldShape.blockAt(hd.x() + dx, com.mmmo.world.NoctLandmarks.baseY(hd) + y, hd.z() + dz).is(Blocks.BONE_BLOCK)) bones++;
        T.check(bones >= 60, "巨人の手の骨: " + bones);
        com.mmmo.world.NoctLandmarks.Landmark lh = by.get("ferry_lighthouse");
        boolean lamp = false;
        for (int y = WorldShape.SEA; y <= WorldShape.SEA + 26; y++) lamp |= WorldShape.blockAt(lh.x(), y, lh.z()).is(Blocks.SOUL_LANTERN);
        T.check(lamp, "灯台の灯りが無い");
        com.mmmo.world.NoctLandmarks.Landmark cw = by.get("misty_causeway");
        T.check(WorldShape.blockAt(cw.x() + 10, WorldShape.SEA + 1, cw.z()).isSolid() && !WorldShape.blockAt(cw.x() + 1, WorldShape.SEA + 1, cw.z()).isSolid(), "土手道と崩れた所");
        helper.succeed();
    }

    private static void renderLandmarks() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (com.mmmo.world.NoctLandmarks.Landmark l : com.mmmo.world.NoctLandmarks.ALL) {
                int g = com.mmmo.world.NoctLandmarks.baseY(l);
                javax.imageio.ImageIO.write(SilvaraGameTests.iso(l.x(), l.z(), l.r() + 2, g - 6, g + 30, false, 6), "png", new java.io.File(dir, "landmark_" + l.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("名所の絵を書けない: {}", e.toString());
        }
    }

    @GameTest(template = "empty", batch = "noct_explore")
    public static void noctDiscoveryCompletion(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "noct_explorer");
        Progression.assignClass(p, "knight");
        java.util.List<Discoveries.Point> noct = Discoveries.all().stream().filter(q -> q.region().equals(Continent.Region.NOCTE.id)).toList();
        T.check(noct.size() == 18, "ノクトの発見地点の数(洞窟 10 + 名所 8): " + noct.size());
        ExploreLog log = ExploreLog.NEW;
        for (int i = 0; i < noct.size() - 1; i++) log = log.withFound(noct.get(i).id());
        p.setData(ModAttachments.EXPLORE, log);
        p.getInventory().clearContent();
        T.check(Explore.discover(p, noct.get(noct.size() - 1).id()), "最後の 1 つが記録されない");
        T.check(Explore.log(p).completed().contains(Continent.Region.NOCTE.id), "全部の報酬の記録が無い");
        boolean rare = false;
        for (ItemStack s : p.getInventory().items) if (Gear.slotOf(s) != null && Gear.data(s).rarity() == GearRarity.RARE) rare = true;
        T.check(rare, "レアの装備が無い");
        T.check(!Explore.log(p).completed().contains(Continent.Region.ELDA.id), "エルダの報酬まで出た");
        helper.succeed();
    }


    /** 絵(-Dmmmo.preview の時だけ): 洞窟ごとに、大部屋の床の 4 上で切った全体と、入口。 */
    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaCaves.Cave c : EldaCaves.NOCT) {
                int g = EldaCaves.ground(c), cx = (c.x0() + c.x1()) / 2, cz = (c.z0() + c.z1()) / 2;
                int half = Math.max(c.x1() - c.x0(), c.z1() - c.z0()) / 2 + 2;
                int deep = g - 30, cut = EldaCaves.floorY(c, c.node(EldaCaves.Kind.HALL)) + 4;
                javax.imageio.ImageIO.write(SilvaraGameTests.iso(cx, cz, half, deep, cut, false, 4), "png", new java.io.File(dir, "cave_" + c.id() + ".png"));
                javax.imageio.ImageIO.write(SilvaraGameTests.iso(c.x(), c.z(), 18, g - 6, g + 14, false, 7), "png", new java.io.File(dir, "cave_" + c.id() + "_mouth.png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("洞窟の絵を書けない: {}", e.toString());
        }
    }
}
