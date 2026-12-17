package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.TreeLayout;
import com.mmmo.world.TreeClimb;
import com.mmmo.world.TreeShape;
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

/** エルダの千年樹の洞(上へ登るダンジョンの 4 つ目。docs/notes/p4-climb.md)の形。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TreeGameTests {

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int cx = TreeLayout.CX, cz = TreeLayout.CZ;
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, TreeLayout.G() - 2, TreeLayout.G() + 160, false, 3), "png", new File(dir, "elder_hollow_world_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, TreeLayout.G() - 2, TreeLayout.G() + 160, true, 3), "png", new File(dir, "elder_hollow_world_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("千年樹の絵を書けない: {}", e.toString());
        }
    }

    /** 世界の列から: 立てる所(足元が中身、体の 2 つが空き)。 */
    private static boolean passable(BlockState s) {
        return s.isAir() || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.CHAIN) || s.is(Blocks.DEAD_BUSH);
    }

    /**
     * 根の門の先から、口を全部開けた形で歩いて(1 段上がる・3 段まで降りる・平らに 2 つまで跳ぶ。蔓の橋は伸びた形)、洞の間 0〜3・闘技場・宝の間へ
     * 着けるか。部屋の床と口の床の高さが揃っているか。場所がエルダで、町・狩場・道と重ならないか。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void elderHollowIsClimbable(GameTestHelper helper) {
        render();
        Mmmo.LOGGER.info("千年樹の洞の地面の高さ G = {}(もとの地面 {})", TreeLayout.G(), WorldShape.height(TreeLayout.CX, TreeLayout.CZ));
        short[] g = TreeShape.grid();
        int sx = TreeShape.SX, sz = TreeShape.SZ, ny = TreeShape.NY, b = TreeShape.BELOW;
        boolean[] pass = new boolean[g.length];
        for (int n = 0; n < g.length; n++) pass[n] = passable(TreeLayout.state(g[n]));
        for (int j = 0; j < b; j++) for (int k = 0; k < sz; k++) for (int i = 0; i < sx; i++) pass[TreeShape.idx(i, j, k)] = false;
        TreeShape.Checkpoint ground = TreeShape.CHECKPOINTS.get(0);
        int[] start = {TreeShape.NX + ground.u(), b + 1, TreeShape.NZ + ground.v()};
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
                        if (!TreeShape.in(mi, j + 2, mk) || !pass[TreeShape.idx(mi, j, mk)] || !pass[TreeShape.idx(mi, j + 1, mk)]
                                || !pass[TreeShape.idx(mi, j + 2, mk)] || stand(pass, mi, j, mk)) break;
                    }
                    int[] dys = len == 1 ? new int[] {1, 0, -1, -2, -3} : new int[] {0, -1};
                    for (int dy : dys) {
                        int nj = j + dy;
                        if (dy == 1 && (!TreeShape.in(i, j + 2, k) || !pass[TreeShape.idx(i, j + 2, k)])) continue;
                        if (stand(pass, ni, nj, nk)) {
                            int[] n = {ni, nj, nk};
                            if (seen.add(key(n))) q.add(n);
                            break;
                        }
                        if (dy <= 0 && TreeShape.in(ni, nj, nk) && !pass[TreeShape.idx(ni, nj, nk)]) break;
                    }
                }
            }
        }
        for (TreeShape.Room r : TreeShape.ROOMS) {
            int[] at = {r.u() + TreeShape.NX, r.y() + 1 + b, r.v() + TreeShape.NZ};
            if (r.id().equals("boss")) at[2] = r.v() + 3 + TreeShape.NZ;
            if (r.id().startsWith("hall")) at[0] = r.u() + 2 + TreeShape.NX;   // 真ん中は床の模様の氷の上でなく脇の石
            T.check(seen.contains(key(at)), "千年樹の部屋へ歩いて行けない: " + r.id() + " (" + r.u() + ", " + r.y() + ", " + r.v() + ")");
        }
        for (TreeShape.Door d : TreeShape.DOORS) {
            boolean match = false;
            for (TreeShape.Room r : TreeShape.ROOMS) if (r.y() == d.y()) match = true;
            T.check(match, "口の床が部屋の床と揃わない: " + d.id());
        }
        // 場所: 四隅がエルダ、町・狩場から離れ、道が通らない
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int x = TreeLayout.CX + su * (TreeShape.NX + TreeLayout.BLEND), z = TreeLayout.CZ + sv * (TreeShape.NZ + TreeLayout.BLEND);
            T.check(Continent.regionAt(x, z) == Continent.Region.ELDA, "千年樹の隅がエルダの外: " + x + ", " + z);
        }
        for (WorldLayout.Site s : WorldLayout.SITES)
            T.check(s.dist(TreeLayout.CX, TreeLayout.CZ) > s.radius() + s.blend() + 80, "千年樹が町に近い: " + s.id());
        for (WorldLayout.Zone zn : WorldLayout.ZONES)
            T.check(Math.hypot(zn.x() - TreeLayout.CX, zn.z() - TreeLayout.CZ) > zn.radius() + 80, "千年樹が狩場に近い: " + zn.id());
        for (int x = TreeLayout.CX - 68; x <= TreeLayout.CX + 68; x += 2) for (int z = TreeLayout.CZ - 68; z <= TreeLayout.CZ + 68; z += 2)
            T.check(!WorldLayout.onRoad(x, z), "千年樹に道が通る: " + x + ", " + z);
        // 世界の列に書かれている(台座の広間の床と、闘技場の床)
        var h0 = TreeShape.ROOMS.get(0);
        T.check(!WorldShape.blockAt(TreeLayout.CX + h0.u(), TreeLayout.G(), TreeLayout.CZ + h0.v()).isAir(), "広間の床が無い");
        T.check(WorldShape.blockAt(TreeLayout.CX + h0.u() + 2, TreeLayout.G() + 2, TreeLayout.CZ + h0.v()).isAir(), "広間が空いていない");
        T.check(TreeLayout.G() + TreeShape.NY - TreeShape.BELOW < WorldShape.MIN_Y + WorldShape.HEIGHT, "樹冠が世界の天井を越える");
        TreeShape.Room boss = null;
        for (TreeShape.Room r : TreeShape.ROOMS) if (r.id().equals("boss")) boss = r;
        T.check(boss != null && !WorldShape.blockAt(TreeLayout.CX + boss.u(), TreeLayout.G() + boss.y(), TreeLayout.CZ + boss.v() + 3).isAir(),
                "闘技場の床が無い");
        helper.succeed();
    }

    private static boolean stand(boolean[] pass, int i, int j, int k) {
        return TreeShape.in(i, j - 1, k) && TreeShape.in(i, j + 1, k) && !pass[TreeShape.idx(i, j - 1, k)] && pass[TreeShape.idx(i, j, k)]
                && pass[TreeShape.idx(i, j + 1, k)];
    }

    private static long key(int[] p) {
        return ((long) p[0] << 40) | ((long) p[1] << 20) | p[2];
    }

    /**
     * ダンジョンとしての形: 段は 5 つ(幹の中の洞の間 4 つと頂の受け皿の闘技場)、部屋と口が間取りにあり、封印の高さが口の床。
     * 登り: 踊り場を通った後に下へ落ちると、地面に着く前に踊り場へ戻す。蔓の橋は根元から伸び、萎れてから先から縮み、無い間もある。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void elderHollowRunsAndCatchesFalls(GameTestHelper helper) {
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.ELDER_HOLLOW;
        T.check(com.mmmo.world.Dungeons.byId("elder_hollow") == site, "ダンジョンの一覧に無い");
        var def = site.def();
        T.check(def.stages().size() == 5, "段の数: " + def.stages().size());
        T.check(TreeLayout.entrance().getY() == TreeLayout.G() + 1, "入口の高さ");
        for (var st : def.stages()) {
            T.check(site.plan().room(st.room()) != null, "部屋が無い: " + st.room());
            T.check(site.plan().corridor(st.enter()) != null && site.plan().corridor(st.exit()) != null, "口が無い: " + st.enter() + " / " + st.exit());
            for (var w : st.waves()) for (var g : w)
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(g.mob()), "敵が居ない: " + g.mob());
        }
        T.check(site.plan().room("reward") != null, "宝の間が無い");
        var seal = com.mmmo.world.DungeonRun.sealBlocks(site, "hall2_in");
        T.check(!seal.isEmpty() && seal.get(0).getY() == TreeLayout.G() + TreeShape.Y[2] + 1, "封印の高さ: " + (seal.isEmpty() ? "無し" : seal.get(0).getY()));
        T.check(site.roomFloor("boss") == TreeLayout.G() + TreeShape.Y[4], "闘技場の床の高さ");
        T.check(com.mmmo.world.DungeonKeys.IDS.contains("elder_hollow") && com.mmmo.core.registry.ModItems.DUNGEON_KEYS.containsKey("elder_hollow"), "鍵が無い");
        var h0 = TreeShape.ROOMS.get(0);
        T.check(site.inside(TreeLayout.CX + h0.u(), TreeLayout.G() + 1, TreeLayout.CZ + h0.v()), "洞の間 0 が中でない");
        T.check(!site.inside(TreeLayout.CX + 45, TreeLayout.G() + 2, TreeLayout.CZ + 45), "外の森の床が中になっている");
        var p = T.fakePlayer(helper, "tree_climber");
        java.util.List<net.minecraft.core.BlockPos> cps = TreeClimb.checkpoints();
        T.check(cps.size() >= 8, "踊り場が少ない: " + cps.size());
        net.minecraft.core.BlockPos turn = cps.get(1);
        p.setPos(turn.getX() + 0.5, turn.getY(), turn.getZ() + 0.5);
        T.check(TreeClimb.remember(p) == 1, "折り返しの踊り場を覚えない");
        p.setPos(turn.getX() + 0.5, turn.getY() - 12, turn.getZ() + 0.5);
        p.setOnGround(false);
        p.fallDistance = 12;
        T.check(TreeClimb.check(p) == TreeClimb.RETURNED, "落ちても戻さない");
        T.check(Math.abs(p.getY() - turn.getY()) < 0.01 && p.fallDistance == 0, "踊り場へ戻っていない: " + p.getY());
        p.setPos(turn.getX() + 0.5, turn.getY() - 3, turn.getZ() + 0.5);
        p.fallDistance = 1;
        T.check(TreeClimb.check(p) == TreeClimb.NONE, "降りただけで戻した");
        TreeClimb.forget(p);
        // 蔓の橋: 世界には伸びた形で置かれ、周期の中で 伸びる → 萎れる → 縮む → 無い
        var vs = TreeClimb.vines();
        T.check(vs.size() >= 40, "蔓の橋が少ない: " + vs.size());
        T.check(WorldShape.blockAt(vs.get(0).pos().getX(), vs.get(0).pos().getY(), vs.get(0).pos().getZ()).is(Blocks.MANGROVE_ROOTS), "蔓の橋が置かれていない");
        var v0 = vs.get(0);
        boolean on = false, warn = false, off = false, growing = false, shrinking = false;
        for (long t = 0; t < TreeClimb.VINE_PERIOD; t++) {
            int s0 = TreeClimb.state(t, v0.run(), 0, v0.length()), s1 = TreeClimb.state(t, v0.run(), v0.length() - 1, v0.length());
            on |= s0 == TreeClimb.ON;
            warn |= s0 == TreeClimb.WARN;
            off |= s0 == TreeClimb.OFF;
            growing |= s0 == TreeClimb.ON && s1 == TreeClimb.OFF;
            shrinking |= s0 == TreeClimb.WARN && s1 == TreeClimb.OFF;
        }
        T.check(on && warn && off, "蔓の周期がおかしい");
        T.check(growing && shrinking, "蔓が根元から伸びて先から縮まない");
        helper.succeed();
    }
}
