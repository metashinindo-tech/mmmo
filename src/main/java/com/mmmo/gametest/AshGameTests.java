package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.AshLayout;
import com.mmmo.world.AshClimb;
import com.mmmo.world.AshShape;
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

/** 灰都の浮き島の連なり(上へ登るダンジョンの 5 つ目。docs/notes/p4-climb.md)の形。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshGameTests {

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int cx = AshLayout.CX, cz = AshLayout.CZ;
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, AshLayout.G() - 2, AshLayout.G() + 140, false, 3), "png", new File(dir, "sky_isles_world_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 60, AshLayout.G() - 2, AshLayout.G() + 140, true, 3), "png", new File(dir, "sky_isles_world_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("浮き島の絵を書けない: {}", e.toString());
        }
    }

    /** 世界の列から: 立てる所(足元が中身、体の 2 つが空き)。 */
    private static boolean passable(BlockState s) {
        return s.isAir() || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.CHAIN) || s.is(Blocks.DEAD_BUSH);
    }

    /**
     * 土手道の岸の端から、口を全部開けた形で歩いて(1 段上がる・3 段まで降りる・平らに 2 つまで跳ぶ。崩れる所は崩れる前の形)、広間 0〜3・闘技場・宝の間へ
     * 着けるか。部屋の床と口の床の高さが揃っているか。場所が灰都で、町・狩場・道と重ならないか。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void skyIslesIsClimbable(GameTestHelper helper) {
        render();
        Mmmo.LOGGER.info("浮き島の連なりの地面の高さ G = {}(もとの地面 {})", AshLayout.G(), WorldShape.height(AshLayout.CX, AshLayout.CZ));
        short[] g = AshShape.grid();
        int sx = AshShape.SX, sz = AshShape.SZ, ny = AshShape.NY, b = AshShape.BELOW;
        boolean[] pass = new boolean[g.length];
        for (int n = 0; n < g.length; n++) pass[n] = passable(AshLayout.state(g[n]));
        for (int j = 0; j < b; j++) for (int k = 0; k < sz; k++) for (int i = 0; i < sx; i++) pass[AshShape.idx(i, j, k)] = false;
        AshShape.Checkpoint ground = AshShape.CHECKPOINTS.get(0);
        int[] start = {AshShape.NX + ground.u(), b + 1, AshShape.NZ + ground.v()};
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
                        if (!AshShape.in(mi, j + 2, mk) || !pass[AshShape.idx(mi, j, mk)] || !pass[AshShape.idx(mi, j + 1, mk)]
                                || !pass[AshShape.idx(mi, j + 2, mk)] || stand(pass, mi, j, mk)) break;
                    }
                    int[] dys = len == 1 ? new int[] {1, 0, -1, -2, -3} : new int[] {0, -1};
                    for (int dy : dys) {
                        int nj = j + dy;
                        if (dy == 1 && (!AshShape.in(i, j + 2, k) || !pass[AshShape.idx(i, j + 2, k)])) continue;
                        if (stand(pass, ni, nj, nk)) {
                            int[] n = {ni, nj, nk};
                            if (seen.add(key(n))) q.add(n);
                            break;
                        }
                        if (dy <= 0 && AshShape.in(ni, nj, nk) && !pass[AshShape.idx(ni, nj, nk)]) break;
                    }
                }
            }
        }
        for (AshShape.Room r : AshShape.ROOMS) {
            int[] at = {r.u() + AshShape.NX, r.y() + 1 + b, r.v() + AshShape.NZ};
            if (r.id().equals("boss")) at[2] = r.v() + 3 + AshShape.NZ;
            if (r.id().startsWith("hall")) at[0] = r.u() + 2 + AshShape.NX;   // 真ん中は床の模様の氷の上でなく脇の石
            T.check(seen.contains(key(at)), "浮き島の部屋へ歩いて行けない: " + r.id() + " (" + r.u() + ", " + r.y() + ", " + r.v() + ")");
        }
        for (AshShape.Door d : AshShape.DOORS) {
            boolean match = false;
            for (AshShape.Room r : AshShape.ROOMS) if (r.y() == d.y()) match = true;
            T.check(match, "口の床が部屋の床と揃わない: " + d.id());
        }
        // 場所: 四隅が灰都、町・狩場から離れ、道が通らない
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int x = AshLayout.CX + su * (AshShape.NX + AshLayout.BLEND), z = AshLayout.CZ + sv * (AshShape.NZ + AshLayout.BLEND);
            T.check(Continent.regionAt(x, z) == Continent.Region.ASHVEL, "浮き島の隅が灰都の外: " + x + ", " + z);
        }
        for (WorldLayout.Site s : WorldLayout.SITES)
            T.check(s.dist(AshLayout.CX, AshLayout.CZ) > s.radius() + s.blend() + 80, "浮き島が町に近い: " + s.id());
        for (WorldLayout.Zone zn : WorldLayout.ZONES)
            T.check(Math.hypot(zn.x() - AshLayout.CX, zn.z() - AshLayout.CZ) > zn.radius() + 80, "浮き島が狩場に近い: " + zn.id());
        for (int x = AshLayout.CX - 70; x <= AshLayout.CX + 70; x += 2) for (int z = AshLayout.CZ - 78; z <= AshLayout.CZ + 78; z += 2)
            T.check(!WorldLayout.onRoad(x, z), "浮き島に道が通る: " + x + ", " + z);
        // 世界の列に書かれている(台座の広間の床と、闘技場の床)
        var h0 = AshShape.ROOMS.get(0);
        T.check(!WorldShape.blockAt(AshLayout.CX + h0.u() + 2, AshLayout.G(), AshLayout.CZ + h0.v()).isAir(), "広間の床が無い");
        T.check(WorldShape.blockAt(AshLayout.CX + h0.u() + 2, AshLayout.G() + 2, AshLayout.CZ + h0.v()).isAir(), "広間が空いていない");
        T.check(AshLayout.G() + AshShape.NY - AshShape.BELOW < WorldShape.MIN_Y + WorldShape.HEIGHT, "四阿の屋根が世界の天井を越える");
        AshShape.Room boss = null;
        for (AshShape.Room r : AshShape.ROOMS) if (r.id().equals("boss")) boss = r;
        T.check(boss != null && !WorldShape.blockAt(AshLayout.CX + boss.u(), AshLayout.G() + boss.y(), AshLayout.CZ + boss.v() + 3).isAir(),
                "闘技場の床が無い");
        helper.succeed();
    }

    private static boolean stand(boolean[] pass, int i, int j, int k) {
        return AshShape.in(i, j - 1, k) && AshShape.in(i, j + 1, k) && !pass[AshShape.idx(i, j - 1, k)] && pass[AshShape.idx(i, j, k)]
                && pass[AshShape.idx(i, j + 1, k)];
    }

    private static long key(int[] p) {
        return ((long) p[0] << 40) | ((long) p[1] << 20) | p[2];
    }

    /**
     * ダンジョンとしての形: 段は 5 つ(島の上の宮殿の間 4 つと一番上の島の闘技場)、部屋と口が間取りにあり、封印の高さが口の床。
     * 登り: 踊り場を通った後に下へ落ちると、海に着く前に踊り場へ戻す。崩れる所は乗ると列ごと崩れる予約が入る。灰の風は知らせの後に吹き、吹かない間もある。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void skyIslesRunsAndCatchesFalls(GameTestHelper helper) {
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.SKY_ISLES;
        T.check(com.mmmo.world.Dungeons.byId("sky_isles") == site, "ダンジョンの一覧に無い");
        var def = site.def();
        T.check(def.stages().size() == 5, "段の数: " + def.stages().size());
        T.check(AshLayout.entrance().getY() == AshLayout.G() + 1, "入口の高さ");
        for (var st : def.stages()) {
            T.check(site.plan().room(st.room()) != null, "部屋が無い: " + st.room());
            T.check(site.plan().corridor(st.enter()) != null && site.plan().corridor(st.exit()) != null, "口が無い: " + st.enter() + " / " + st.exit());
            for (var w : st.waves()) for (var g : w)
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(g.mob()), "敵が居ない: " + g.mob());
        }
        T.check(site.plan().room("reward") != null, "宝の間が無い");
        var seal = com.mmmo.world.DungeonRun.sealBlocks(site, "hall2_in");
        T.check(!seal.isEmpty() && seal.get(0).getY() == AshLayout.G() + AshShape.Y[2] + 1, "封印の高さ: " + (seal.isEmpty() ? "無し" : seal.get(0).getY()));
        T.check(site.roomFloor("boss") == AshLayout.G() + AshShape.Y[4], "闘技場の床の高さ");
        T.check(com.mmmo.world.DungeonKeys.IDS.contains("sky_isles") && com.mmmo.core.registry.ModItems.DUNGEON_KEYS.containsKey("sky_isles"), "鍵が無い");
        var h0 = AshShape.ROOMS.get(0);
        T.check(site.inside(AshLayout.CX + h0.u(), AshLayout.G() + 1, AshLayout.CZ + h0.v()), "広間 0 が中でない");
        T.check(!site.inside(AshLayout.CX - 50, AshLayout.G() + 2, AshLayout.CZ + 50), "外の海の上が中になっている");
        var p = T.fakePlayer(helper, "isle_climber");
        java.util.List<net.minecraft.core.BlockPos> cps = AshClimb.checkpoints();
        T.check(cps.size() >= 8, "踊り場が少ない: " + cps.size());
        net.minecraft.core.BlockPos turn = cps.get(1);
        p.setPos(turn.getX() + 0.5, turn.getY(), turn.getZ() + 0.5);
        T.check(AshClimb.remember(p) == 1, "浮き岩の踊り場を覚えない");
        p.setPos(turn.getX() + 0.5, turn.getY() - 12, turn.getZ() + 0.5);
        p.setOnGround(false);
        p.fallDistance = 12;
        T.check(AshClimb.check(p) == AshClimb.RETURNED, "落ちても戻さない");
        T.check(Math.abs(p.getY() - turn.getY()) < 0.01 && p.fallDistance == 0, "踊り場へ戻っていない: " + p.getY());
        p.setPos(turn.getX() + 0.5, turn.getY() - 3, turn.getZ() + 0.5);
        p.fallDistance = 1;
        T.check(AshClimb.check(p) == AshClimb.NONE, "降りただけで戻した");
        AshClimb.forget(p);
        // 崩れる所: 世界にひびの入った煉瓦で置かれ、乗ると同じ列の 2 マスが崩れる予約に入る(2 度目は入らない)
        var cr = AshClimb.crumbles();
        T.check(cr.size() >= 30, "崩れる所が少ない: " + cr.size());
        // 斜めに曲がる所は 2 マスの片方が次の列と重なることがあるので、2 マスとも持つ列で確かめる
        var first = cr.keySet().stream().filter(k -> cr.values().stream().filter(v -> v.equals(cr.get(k))).count() >= 2).findFirst().orElse(cr.keySet().iterator().next());
        T.check(WorldShape.blockAt(first.getX(), first.getY(), first.getZ()).is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), "崩れる所が置かれていない");
        T.check(AshClimb.step(first, 1000) && AshClimb.crumbling(first), "乗っても崩れない");
        long row = cr.entrySet().stream().filter(e -> e.getValue().equals(cr.get(first)) && AshClimb.crumbling(e.getKey())).count();
        T.check(row >= 2, "列ごと崩れない: " + row);
        T.check(!AshClimb.step(first, 1001), "崩れている所をまた予約した");
        // 灰の風: 吹く区切りがあり、知らせの後に吹き、吹かない間もある
        T.check(AshClimb.gusts().size() >= 60, "風の吹く回廊が少ない: " + AshClimb.gusts().size());
        boolean warned = false, blew = false, calm = false;
        for (long t = 0; t < AshClimb.GUST_PERIOD; t++) {
            warned |= AshClimb.gustWarning(t, "b");
            blew |= AshClimb.gustBlowing(t, "b");
            calm |= !AshClimb.gustWarning(t, "b") && !AshClimb.gustBlowing(t, "b");
            T.check(!(AshClimb.gustWarning(t, "b") && AshClimb.gustBlowing(t, "b")), "知らせと風が重なる");
        }
        T.check(warned && blew && calm, "灰の風の周期がおかしい");
        helper.succeed();
    }
}
