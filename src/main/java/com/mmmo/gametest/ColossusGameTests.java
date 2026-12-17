package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Architecture;
import com.mmmo.world.ColossusLayout;
import com.mmmo.world.ColossusShape;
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

/** カルムの倒れかけた巨像(上へ登るダンジョンの 1 つ目。docs/notes/p4-climb.md)の形。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ColossusGameTests {

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int cx = ColossusLayout.CX + 4, cz = ColossusLayout.CZ;
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 62, ColossusLayout.G - 2, ColossusLayout.G + 132, false, 3), "png", new File(dir, "colossus_world_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 62, ColossusLayout.G - 2, ColossusLayout.G + 132, true, 3), "png", new File(dir, "colossus_world_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("巨像の絵を書けない: {}", e.toString());
        }
    }

    /** 世界の列から: 立てる所(足元が中身、体の 2 つが空き)。 */
    private static boolean passable(BlockState s) {
        return s.isAir() || s.is(Blocks.LANTERN) || s.is(Blocks.CHAIN) || s.is(Blocks.DEAD_BUSH);
    }

    /**
     * 台座の広間から、口を全部開けた形で歩いて(1 段上がる・3 段まで降りる・平らに 2 つまで跳ぶ)、腰の間・胸の間・頭の間・闘技場・宝の間へ
     * 着けるか。部屋の床と口の床の高さが揃っているか。場所がカルムで、町・狩場・道と重ならないか。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void colossusIsClimbable(GameTestHelper helper) {
        render();
        short[] g = ColossusShape.grid();
        int sx = ColossusShape.SX, sz = ColossusShape.SZ, ny = ColossusShape.NY, b = ColossusShape.BELOW;
        boolean[] pass = new boolean[g.length];
        for (int n = 0; n < g.length; n++) pass[n] = passable(ColossusLayout.state(g[n]));
        for (int j = 0; j < b; j++) for (int k = 0; k < sz; k++) for (int i = 0; i < sx; i++) pass[ColossusShape.idx(i, j, k)] = false;
        int[] start = {ColossusShape.NX, b + 1, ColossusShape.NZ};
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
                        if (!ColossusShape.in(mi, j + 2, mk) || !pass[ColossusShape.idx(mi, j, mk)] || !pass[ColossusShape.idx(mi, j + 1, mk)]
                                || !pass[ColossusShape.idx(mi, j + 2, mk)] || stand(pass, mi, j, mk)) break;
                    }
                    int[] dys = len == 1 ? new int[] {1, 0, -1, -2, -3} : new int[] {0, -1};
                    for (int dy : dys) {
                        int nj = j + dy;
                        if (dy == 1 && (!ColossusShape.in(i, j + 2, k) || !pass[ColossusShape.idx(i, j + 2, k)])) continue;
                        if (stand(pass, ni, nj, nk)) {
                            int[] n = {ni, nj, nk};
                            if (seen.add(key(n))) q.add(n);
                            break;
                        }
                        if (dy <= 0 && ColossusShape.in(ni, nj, nk) && !pass[ColossusShape.idx(ni, nj, nk)]) break;
                    }
                }
            }
        }
        for (Architecture.Room r : Architecture.ROOMS) {
            int[] at = {r.u() + ColossusShape.NX, r.y() + 1 + b, r.v() + ColossusShape.NZ};
            if (r.id().equals("boss")) at[2] = r.v() + 3 + ColossusShape.NZ;
            T.check(seen.contains(key(at)), "巨像の部屋へ歩いて行けない: " + r.id() + " (" + r.u() + ", " + r.y() + ", " + r.v() + ")");
        }
        for (Architecture.Door d : Architecture.DOORS) {
            boolean match = false;
            for (Architecture.Room r : Architecture.ROOMS) if (r.y() == d.y()) match = true;
            T.check(match, "口の床が部屋の床と揃わない: " + d.id());
        }
        // 場所: 四隅がカルム、町・狩場から離れ、道が通らない
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int x = ColossusLayout.CX + su * (ColossusShape.NX + ColossusLayout.BLEND), z = ColossusLayout.CZ + sv * (ColossusShape.NZ + ColossusLayout.BLEND);
            T.check(Continent.regionAt(x, z) == Continent.Region.CALM, "巨像の隅がカルムの外: " + x + ", " + z);
        }
        for (WorldLayout.Site s : WorldLayout.SITES)
            T.check(s.dist(ColossusLayout.CX, ColossusLayout.CZ) > s.radius() + s.blend() + 80, "巨像が町に近い: " + s.id());
        for (WorldLayout.Zone zn : WorldLayout.ZONES)
            T.check(Math.hypot(zn.x() - ColossusLayout.CX, zn.z() - ColossusLayout.CZ) > zn.radius() + 80, "巨像が狩場に近い: " + zn.id());
        for (int x = ColossusLayout.CX - 70; x <= ColossusLayout.CX + 70; x += 2) for (int z = ColossusLayout.CZ - 62; z <= ColossusLayout.CZ + 62; z += 2)
            T.check(!WorldLayout.onRoad(x, z), "巨像に道が通る: " + x + ", " + z);
        // 世界の列に書かれている(台座の広間の床と、闘技場の床)
        T.check(!WorldShape.blockAt(ColossusLayout.CX, ColossusLayout.G, ColossusLayout.CZ).isAir(), "広間の床が無い");
        T.check(WorldShape.blockAt(ColossusLayout.CX, ColossusLayout.G + 2, ColossusLayout.CZ).isAir(), "広間が空いていない");
        Architecture.Room boss = null;
        for (Architecture.Room r : Architecture.ROOMS) if (r.id().equals("boss")) boss = r;
        T.check(boss != null && !WorldShape.blockAt(ColossusLayout.CX + boss.u(), ColossusLayout.G + boss.y(), ColossusLayout.CZ + boss.v() + 3).isAir(),
                "闘技場の床が無い");
        helper.succeed();
    }

    private static boolean stand(boolean[] pass, int i, int j, int k) {
        return ColossusShape.in(i, j - 1, k) && ColossusShape.in(i, j + 1, k) && !pass[ColossusShape.idx(i, j - 1, k)] && pass[ColossusShape.idx(i, j, k)]
                && pass[ColossusShape.idx(i, j + 1, k)];
    }

    private static long key(int[] p) {
        return ((long) p[0] << 40) | ((long) p[1] << 20) | p[2];
    }

    /**
     * ダンジョンとしての形: 段は 5 つ(台座の広間・腰・胸・頭・冠の闘技場)、部屋と口が間取りにあり、封印の高さが口の床、部屋に入ったかは高さでも見る。
     * 登り: 踊り場を通った後に下へ落ちると、地面に着く前に踊り場へ戻す。砂の流れる段があり、予兆の後に流れる。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void colossusRunsAndCatchesFalls(GameTestHelper helper) {
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.COLOSSUS;
        T.check(com.mmmo.world.Dungeons.byId("colossus") == site, "ダンジョンの一覧に無い");
        var def = site.def();
        T.check(def.stages().size() == 5, "段の数: " + def.stages().size());
        for (var st : def.stages()) {
            T.check(site.plan().room(st.room()) != null, "部屋が無い: " + st.room());
            T.check(site.plan().corridor(st.enter()) != null && site.plan().corridor(st.exit()) != null, "口が無い: " + st.enter() + " / " + st.exit());
            for (var w : st.waves()) for (var g : w)
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(g.mob()), "敵が居ない: " + g.mob());
        }
        T.check(site.plan().room("reward") != null, "宝の間が無い");
        // 封印は口の床の上(胸の間の入口は地面から 79 段の上)
        var seal = com.mmmo.world.DungeonRun.sealBlocks(site, "chest_in");
        T.check(!seal.isEmpty() && seal.get(0).getY() == ColossusLayout.G + Architecture.CHEST_Y + 1, "封印の高さ: " + (seal.isEmpty() ? "無し" : seal.get(0).getY()));
        T.check(site.roomFloor("boss") == ColossusLayout.G + Architecture.ARENA_Y, "闘技場の床の高さ");
        T.check(com.mmmo.world.DungeonKeys.IDS.contains("colossus") && com.mmmo.core.registry.ModItems.DUNGEON_KEYS.containsKey("colossus"), "鍵が無い");
        // 中か: 台座の広間・像のまわりの高い所は中、周りの砂の上は外
        T.check(site.inside(ColossusLayout.CX, ColossusLayout.G + 1, ColossusLayout.CZ), "広間が中でない");
        T.check(!site.inside(ColossusLayout.CX + 40, ColossusLayout.G + 2, ColossusLayout.CZ + 40), "外の砂の上が中になっている");
        // 踊り場で覚えて、落ちたら戻す
        var p = T.fakePlayer(helper, "colossus_climber");
        java.util.List<net.minecraft.core.BlockPos> cps = com.mmmo.world.ColossusClimb.checkpoints();
        T.check(cps.size() >= 3, "踊り場が少ない: " + cps.size());
        net.minecraft.core.BlockPos knee = cps.get(1);
        p.setPos(knee.getX() + 0.5, knee.getY(), knee.getZ() + 0.5);
        T.check(com.mmmo.world.ColossusClimb.remember(p) == 1, "膝の踊り場を覚えない");
        p.setPos(knee.getX() + 0.5, knee.getY() - 12, knee.getZ() + 0.5);
        p.setOnGround(false);
        p.fallDistance = 12;
        T.check(com.mmmo.world.ColossusClimb.check(p) == com.mmmo.world.ColossusClimb.RETURNED, "落ちても戻さない");
        T.check(Math.abs(p.getY() - knee.getY()) < 0.01 && p.fallDistance == 0, "踊り場へ戻っていない: " + p.getY());
        // 少し降りただけ(落ちていない)なら戻さない
        p.setPos(knee.getX() + 0.5, knee.getY() - 3, knee.getZ() + 0.5);
        p.fallDistance = 1;
        T.check(com.mmmo.world.ColossusClimb.check(p) == com.mmmo.world.ColossusClimb.NONE, "降りただけで戻した");
        com.mmmo.world.ColossusClimb.forget(p);
        // 砂の流れ: 段があり、予兆の後に流れ、流れない間もある
        var sl = com.mmmo.world.ColossusClimb.slides();
        T.check(sl.size() >= 10, "砂の流れる段が少ない: " + sl.size());
        boolean warned = false, flowed = false, calm = false;
        for (long t = 0; t < com.mmmo.world.ColossusClimb.PERIOD; t++) {
            warned |= com.mmmo.world.ColossusClimb.warning(t, "b");
            flowed |= com.mmmo.world.ColossusClimb.flowing(t, "b");
            calm |= !com.mmmo.world.ColossusClimb.warning(t, "b") && !com.mmmo.world.ColossusClimb.flowing(t, "b");
            T.check(!(com.mmmo.world.ColossusClimb.warning(t, "b") && com.mmmo.world.ColossusClimb.flowing(t, "b")), "予兆と流れが重なる");
        }
        T.check(warned && flowed && calm, "砂の流れの周期がおかしい");
        helper.succeed();
    }
}
