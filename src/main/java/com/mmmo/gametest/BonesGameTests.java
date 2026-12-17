package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.BonesLayout;
import com.mmmo.world.BonesClimb;
import com.mmmo.world.BonesShape;
import com.mmmo.world.Continent;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ノクトの立ち上がった巨獣の骸(上へ登るダンジョンの 3 つ目。docs/notes/p4-climb.md)の形。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BonesGameTests {

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int cx = BonesLayout.CX, cz = BonesLayout.CZ;
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, BonesLayout.G() - 2, BonesLayout.G() + 146, false, 3), "png", new File(dir, "beast_bones_world_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, BonesLayout.G() - 2, BonesLayout.G() + 146, true, 3), "png", new File(dir, "beast_bones_world_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("骸の絵を書けない: {}", e.toString());
        }
    }

    /** 世界の列から: 立てる所(足元が中身、体の 2 つが空き)。 */
    private static boolean passable(BlockState s) {
        return s.isAir() || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.CHAIN) || s.is(Blocks.DEAD_BUSH);
    }

    /**
     * 沼の板の道から、口を全部開けた形で歩いて(1 段上がる・3 段まで降りる・平らに 2 つまで跳ぶ。見えない足場は乗れる)、広間 0〜3・闘技場・宝の間へ
     * 着けるか。部屋の床と口の床の高さが揃っているか。場所がノクトで、町・狩場・道と重ならないか。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void beastBonesIsClimbable(GameTestHelper helper) {
        render();
        Mmmo.LOGGER.info("巨獣の骸の地面の高さ G = {}(もとの地面 {})", BonesLayout.G(), WorldShape.height(BonesLayout.CX, BonesLayout.CZ));
        short[] g = BonesShape.grid();
        int sx = BonesShape.SX, sz = BonesShape.SZ, ny = BonesShape.NY, b = BonesShape.BELOW;
        boolean[] pass = new boolean[g.length];
        for (int n = 0; n < g.length; n++) pass[n] = passable(BonesLayout.state(g[n]));
        for (int j = 0; j < b; j++) for (int k = 0; k < sz; k++) for (int i = 0; i < sx; i++) pass[BonesShape.idx(i, j, k)] = false;
        int[] start = {BonesShape.NX + 8, b + 1, BonesShape.NZ + 26};
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(start);
        seen.add(key(start));
        int[][] d4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int[] p = q.poll();
            int i = p[0], j = p[1], k = p[2];
            for (int[] d : d4) {
                for (int len = 1; len <= 3; len++) {
                    int ni = i + d[0] * len, nk = k + d[1] * len;
                    if (len > 1) {
                        // 跳ぶ: 間が空いていること
                        int mi = i + d[0] * (len - 1), mk = k + d[1] * (len - 1);
                        if (!BonesShape.in(mi, j + 2, mk) || !pass[BonesShape.idx(mi, j, mk)] || !pass[BonesShape.idx(mi, j + 1, mk)]
                                || !pass[BonesShape.idx(mi, j + 2, mk)] || stand(pass, mi, j, mk)) break;
                    }
                    int[] dys = len == 1 ? new int[] {1, 0, -1, -2, -3} : new int[] {0, -1};
                    for (int dy : dys) {
                        int nj = j + dy;
                        if (dy == 1 && (!BonesShape.in(i, j + 2, k) || !pass[BonesShape.idx(i, j + 2, k)])) continue;
                        if (stand(pass, ni, nj, nk)) {
                            int[] n = {ni, nj, nk};
                            if (seen.add(key(n))) q.add(n);
                            break;
                        }
                        if (dy <= 0 && BonesShape.in(ni, nj, nk) && !pass[BonesShape.idx(ni, nj, nk)]) break;
                    }
                }
            }
        }
        for (BonesShape.Room r : BonesShape.ROOMS) {
            int[] at = {r.u() + BonesShape.NX, r.y() + 1 + b, r.v() + BonesShape.NZ};
            if (r.id().equals("boss")) at[2] = r.v() + 3 + BonesShape.NZ;
            if (r.id().startsWith("hall")) at[0] = r.u() + 2 + BonesShape.NX;   // 真ん中は床の模様の氷の上でなく脇の石
            T.check(seen.contains(key(at)), "骸の部屋へ歩いて行けない: " + r.id() + " (" + r.u() + ", " + r.y() + ", " + r.v() + ")");
        }
        for (BonesShape.Door d : BonesShape.DOORS) {
            boolean match = false;
            for (BonesShape.Room r : BonesShape.ROOMS) if (r.y() == d.y()) match = true;
            T.check(match, "口の床が部屋の床と揃わない: " + d.id());
        }
        // 場所: 四隅がノクト、町・狩場から離れ、道が通らない
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int x = BonesLayout.CX + su * (BonesShape.NX + BonesLayout.BLEND), z = BonesLayout.CZ + sv * (BonesShape.NZ + BonesLayout.BLEND);
            T.check(Continent.regionAt(x, z) == Continent.Region.NOCTE, "骸の隅がノクトの外: " + x + ", " + z);
        }
        for (WorldLayout.Site s : WorldLayout.SITES)
            T.check(s.dist(BonesLayout.CX, BonesLayout.CZ) > s.radius() + s.blend() + 80, "骸が町に近い: " + s.id());
        for (WorldLayout.Zone zn : WorldLayout.ZONES)
            T.check(Math.hypot(zn.x() - BonesLayout.CX, zn.z() - BonesLayout.CZ) > zn.radius() + 80, "骸が狩場に近い: " + zn.id());
        for (int x = BonesLayout.CX - 60; x <= BonesLayout.CX + 60; x += 2) for (int z = BonesLayout.CZ - 64; z <= BonesLayout.CZ + 64; z += 2)
            T.check(!WorldLayout.onRoad(x, z), "骸に道が通る: " + x + ", " + z);
        // 世界の列に書かれている(台座の広間の床と、闘技場の床)
        var h0 = BonesShape.ROOMS.get(0);
        T.check(!WorldShape.blockAt(BonesLayout.CX + h0.u(), BonesLayout.G(), BonesLayout.CZ + h0.v()).isAir(), "広間の床が無い");
        T.check(WorldShape.blockAt(BonesLayout.CX + h0.u() + 2, BonesLayout.G() + 2, BonesLayout.CZ + h0.v()).isAir(), "広間が空いていない");
        T.check(BonesLayout.G() + BonesShape.NY - BonesShape.BELOW < WorldShape.MIN_Y + WorldShape.HEIGHT, "角の先が世界の天井を越える");
        BonesShape.Room boss = null;
        for (BonesShape.Room r : BonesShape.ROOMS) if (r.id().equals("boss")) boss = r;
        T.check(boss != null && !WorldShape.blockAt(BonesLayout.CX + boss.u(), BonesLayout.G() + boss.y(), BonesLayout.CZ + boss.v() + 3).isAir(),
                "闘技場の床が無い");
        helper.succeed();
    }

    private static boolean stand(boolean[] pass, int i, int j, int k) {
        return BonesShape.in(i, j - 1, k) && BonesShape.in(i, j + 1, k) && !pass[BonesShape.idx(i, j - 1, k)] && pass[BonesShape.idx(i, j, k)]
                && pass[BonesShape.idx(i, j + 1, k)];
    }

    private static long key(int[] p) {
        return ((long) p[0] << 40) | ((long) p[1] << 20) | p[2];
    }

    /**
     * ダンジョンとしての形: 段は 5 つ(骨盤と胸の籠の中の広間 4 つと頭骨の上の闘技場)、部屋と口が間取りにあり、封印の高さが口の床。
     * 登り: 踊り場を通った後に下へ落ちると、地面に着く前に踊り場へ戻す。見えない足場があり、時々灯る。瘴気は階ごとに上がって引き、広間の中は届かない。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void beastBonesRunsAndCatchesFalls(GameTestHelper helper) {
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.BEAST_BONES;
        T.check(com.mmmo.world.Dungeons.byId("beast_bones") == site, "ダンジョンの一覧に無い");
        var def = site.def();
        T.check(def.stages().size() == 5, "段の数: " + def.stages().size());
        T.check(BonesLayout.entrance().getY() == BonesLayout.G() + 1, "入口の高さ");
        for (var st : def.stages()) {
            T.check(site.plan().room(st.room()) != null, "部屋が無い: " + st.room());
            T.check(site.plan().corridor(st.enter()) != null && site.plan().corridor(st.exit()) != null, "口が無い: " + st.enter() + " / " + st.exit());
            for (var w : st.waves()) for (var g : w)
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(g.mob()), "敵が居ない: " + g.mob());
        }
        T.check(site.plan().room("reward") != null, "宝の間が無い");
        var seal = com.mmmo.world.DungeonRun.sealBlocks(site, "hall2_in");
        T.check(!seal.isEmpty() && seal.get(0).getY() == BonesLayout.G() + BonesShape.Y[2] + 1, "封印の高さ: " + (seal.isEmpty() ? "無し" : seal.get(0).getY()));
        T.check(site.roomFloor("boss") == BonesLayout.G() + BonesShape.Y[4], "闘技場の床の高さ");
        T.check(com.mmmo.world.DungeonKeys.IDS.contains("beast_bones") && com.mmmo.core.registry.ModItems.DUNGEON_KEYS.containsKey("beast_bones"), "鍵が無い");
        var h0 = BonesShape.ROOMS.get(0);
        T.check(site.inside(BonesLayout.CX + h0.u(), BonesLayout.G() + 1, BonesLayout.CZ + h0.v()), "広間 0 が中でない");
        T.check(!site.inside(BonesLayout.CX + 40, BonesLayout.G() + 2, BonesLayout.CZ + 45), "外の沼の上が中になっている");
        // 踊り場で覚えて、落ちたら戻す
        var p = T.fakePlayer(helper, "bones_climber");
        java.util.List<net.minecraft.core.BlockPos> cps = BonesClimb.checkpoints();
        T.check(cps.size() >= 8, "踊り場が少ない: " + cps.size());
        net.minecraft.core.BlockPos turn = cps.get(1);
        p.setPos(turn.getX() + 0.5, turn.getY(), turn.getZ() + 0.5);
        T.check(BonesClimb.remember(p) == 1, "折り返しの踊り場を覚えない");
        p.setPos(turn.getX() + 0.5, turn.getY() - 12, turn.getZ() + 0.5);
        p.setOnGround(false);
        p.fallDistance = 12;
        T.check(BonesClimb.check(p) == BonesClimb.RETURNED, "落ちても戻さない");
        T.check(Math.abs(p.getY() - turn.getY()) < 0.01 && p.fallDistance == 0, "踊り場へ戻っていない: " + p.getY());
        p.setPos(turn.getX() + 0.5, turn.getY() - 3, turn.getZ() + 0.5);
        p.fallDistance = 1;
        T.check(BonesClimb.check(p) == BonesClimb.NONE, "降りただけで戻した");
        BonesClimb.forget(p);
        // 見えない足場: 世界に見えない壁として置かれ、周期の初めだけ灯る
        var gh = BonesClimb.ghosts();
        T.check(gh.size() >= 20, "見えない足場が少ない: " + gh.size());
        T.check(WorldShape.blockAt(gh.get(0).getX(), gh.get(0).getY(), gh.get(0).getZ()).is(Blocks.BARRIER), "見えない足場が置かれていない");
        boolean shown = false, hidden = false;
        for (long t = 0; t < BonesClimb.GHOST_PERIOD; t++) {
            shown |= BonesClimb.ghostShown(t);
            hidden |= !BonesClimb.ghostShown(t);
        }
        T.check(shown && hidden, "見えない足場の灯りの周期がおかしい");
        // 瘴気: 0 から MIASMA_RISE まで上がって引く。広間の中は部屋、外の足場は部屋でない
        double lo = 99, hi = -1;
        for (long t = 0; t < BonesClimb.MIASMA_PERIOD; t++) {
            double m = BonesClimb.miasma(t, 1);
            lo = Math.min(lo, m);
            hi = Math.max(hi, m);
        }
        T.check(lo < 0.5 && hi > BonesShape.MIASMA_RISE - 0.5, "瘴気の上り下りがおかしい: " + lo + " 〜 " + hi);
        var h1 = BonesShape.ROOMS.get(1);
        T.check(BonesClimb.inRoom(BonesLayout.CX + h1.u() + 0.5, BonesLayout.G() + h1.y() + 1, BonesLayout.CZ + h1.v() + 0.5), "広間 1 が部屋でない");
        T.check(!BonesClimb.inRoom(turn.getX() + 0.5, turn.getY(), turn.getZ() + 0.5), "折り返しの踊り場が部屋になっている");
        T.check(BonesClimb.tier(BonesShape.Y[2] + 3) == 2 && BonesClimb.tier(BonesShape.Y[4] + 1) == -1, "階の数え方");
        helper.succeed();
    }
}
