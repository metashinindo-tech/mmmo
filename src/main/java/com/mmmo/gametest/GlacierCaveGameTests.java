package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.CaveDef;
import com.mmmo.world.Continent;
import com.mmmo.world.Discoveries;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Explore;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** グラシエ山脈の洞窟 10(P4。仕組みはエルダの洞窟と同じ)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierCaveGameTests {

    /**
     * 10 個がグラシエの中で、拠点・道・ほかの洞窟・狩場から離れ、入口から大部屋・脇・奥へ歩ける。宝の台に金の板、精鋭と雑魚を出す所に立てる、
     * 大部屋の天井が地表へ抜けず上に水が無い。表(敵・精鋭)があり、レベルはグラシエの幅。発見の一覧に入り、地域はグラシエ。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void glacieCavesAreWalkable(GameTestHelper helper) {
        T.check(EldaCaves.GLACIE.size() == 10, "洞窟の数: " + EldaCaves.GLACIE.size());
        List<String> errs = new ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.GLACIE) {
            try {
                for (EldaCaves.Node n : c.nodes())
                    T.check(Continent.regionAt((int) n.x(), (int) n.z()) == Continent.Region.GLACIE, c.id() + " の " + n.kind() + " がグラシエの外");
                CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
                T.check(def != null && !def.entries().isEmpty(), c.id() + " の表が無い");
                for (var e : def.entries()) T.check(e.levelMin() >= 30 && e.levelMax() <= 40, c.id() + " のレベルがグラシエの外");
                for (WorldLayout.Site s : WorldLayout.SITES)
                    T.check(s.dist(c.x(), c.z()) > s.radius() + s.blend() + 8, c.id() + " の入口が拠点 " + s.id() + " に近い");
                for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(c.x(), c.z()) > 14, c.id() + " の入口が道に近い");
                for (EldaCaves.Cave o : EldaCaves.EVERY)
                    if (o != c) T.check(c.x1() < o.x0() || o.x1() < c.x0() || c.z1() < o.z0() || o.z1() < c.z0(), c.id() + " と " + o.id() + " が重なる");
                for (WorldLayout.Zone z : WorldLayout.ZONES)
                    for (EldaCaves.Node n : c.nodes()) T.check(Math.hypot(n.x() - z.x(), n.z() - z.z()) > z.radius(), c.id() + " が狩場 " + z.id() + " に入る");
                int[] e = EldaCaves.entrance(c);
                T.check(WorldShape.open(e[0], e[1], e[2]), c.id() + " の入口に立てない: " + e[1]);
                for (EldaCaves.Kind k : new EldaCaves.Kind[] {EldaCaves.Kind.HALL, EldaCaves.Kind.SIDE, EldaCaves.Kind.BACK}) {
                    EldaCaves.Node n = c.node(k);
                    T.check(Paths.walk(new BlockPos(e[0], e[1], e[2]), (int) Math.floor(n.x()), (int) Math.floor(n.z()), 2) >= 0, c.id() + " の入口から " + k + " へ歩けない");
                }
                int[] a = EldaCaves.altar(c);
                T.check(WorldShape.blockAt(a[0], a[1] + 2, a[2]).isAir(), c.id() + " の奥の台の上が塞がっている(洞窟の宝は廃止)");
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
                com.mmmo.world.TravelPoints.Point near = null;
                for (com.mmmo.world.TravelPoints.Point tp : com.mmmo.world.TravelPoints.PLAZAS)
                    if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.GLACIE && (near == null || tp.dist(c.x(), c.z()) < near.dist(c.x(), c.z()))) near = tp;
                T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), c.x(), c.z(), 8) >= 0, near + " から " + c.id() + " へ歩けない");
                T.check(Discoveries.all().stream().anyMatch(p -> p.id().equals(c.id()) && p.region().equals(Continent.Region.GLACIE.id)), c.id() + " が発見の一覧に無い");
            } catch (RuntimeException ex) {
                errs.add(ex.getMessage());
            }
        }
        T.check(errs.isEmpty(), String.join(" / ", errs));
        helper.succeed();
    }
}
