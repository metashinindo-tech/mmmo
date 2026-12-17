package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * カルム荒野のダンジョン 1 つ目「願いの大祭殿」(P4。Lv30。純関数。間取り A「階段井戸を下る」: 依頼者の決定 2026-11-14)。
 * 灰の王が民の願いを集めた大祭殿の跡。発掘の野営セルカの掘り場の北の門 → 前庭(器の番人の像の並ぶ、空の開いた掘り下げ)→
 * 階段井戸(インドのチャンド・バオリの形: 四角い穴の壁を、幅 3 の段の輪で 5 段、5 ずつ下る。輪と輪は東西の折り返しの階段。
 * 段の壁は菱の格子の模様)→ 井戸の底(涸れた水盤と割れた大きな器)→ 多柱室(砂の積もった柱の林。天井の穴から光、穴の上は鉄格子)→
 * 器の回廊(壁の龕に器と硬貨)→ 願いの井戸の間 = 主の間(半径 22 の丸天井。真ん中に涸れた井戸の紋)→ 宝の間(金の床と金の器)。
 * 前庭と階段井戸は空が開き、多柱室から奥は地下(床 FLOOR)。u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/wish_shrine.json。
 */
public final class WishShrineLayout {

    public static final String ID = "wish_shrine";
    /** 階段井戸の中心。前庭は南、地下の部屋は北。 */
    public static final int CX = -1500, CZ = -3982;
    /** 地上(井戸の縁)・前庭の床(セルカの掘り場の床)・底の床(地下の部屋の床)。 */
    public static final int TOP = 68, COURT_FLOOR = 62, FLOOR = 37;
    /** 段の深さと数、輪の幅、井戸の縁の半分の幅(チェビシェフ距離)。 */
    public static final int STEP = 5, TIERS = 5, RING = 3, RIM = 22;
    /** 輪 i(0〜4)の内側の境(この距離から外が輪 i)。底は BOTTOM 以内。 */
    public static final int BOTTOM = RIM - RING * TIERS;
    /** 折り返しの階段の幅(v の半分)。 */
    public static final int FLIGHT_HALF = 2;
    /** 前庭(u の半分の幅、v の範囲)。門はセルカの掘り場の北の面(v = GATE_V)。 */
    public static final int COURT_HALF = 9, COURT_V0 = RIM + 2, COURT_V1 = 46, GATE_V = 47;
    /** 通路の空き、混ぜる幅。 */
    public static final int CORRIDOR_AIR = 4, BLEND = 10;
    /** 多柱室の光の穴(u, v の中心。2×2)。 */
    public static final int[][] SHAFTS = {{-9, -24}, {8, -24}, {-9, -38}, {8, -38}};

    private static final int SEED = WorldShape.SEED + 3300;

    /**
     * 器の回廊・主の間・宝の間の真ん中の v(アスレを足した時に北へ 24 ずらした: 2026-11-27。前は −64・−105・−136)。
     * アスレ(依頼者の指示 2026-11-27。カルムの祭殿は沈む砂の柱): 多柱室と器の回廊の間。真ん中の v・半分の幅・半分の長さ・穴の深さ・天井までの空き。進むのは北。
     * 柱(南の縁からの距離 a、横 l)。全部 1 マスの砂の柱で、上面は床 +1。乗っていると沈み、降りると戻る。入口の段(a ≤ 1)と出口の段(a ≥ 17)は床の高さ。
     */
    public static final int GALLERY_V = -88, BOSS_V = -129, REWARD_V = -160;
    public static final int PK_V = -58, PK_HW = 6, PK_HD = 9, PK_PIT = 6, PK_AIR = 7, PK_DY = 1;
    public static final int[][] PK_PILLARS = {{3, 0}, {5, 1}, {7, -1}, {9, 0}, {11, 1}, {13, -1}, {15, 0}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 17;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX, CZ + 35, COURT_HALF, 11, 6),
            new Room("hall", Kind.HALL, CX, CZ - 31, 16, 14, 9),
            new Room("parkour", Kind.PARKOUR, CX, CZ + PK_V, PK_HW, PK_HD, PK_AIR),
            new Room("gallery", Kind.HALL, CX, CZ + GALLERY_V, 6, 12, 7),
            new Room("boss", Kind.BOSS, CX, CZ + BOSS_V, 22, 22, 20),
            new Room("reward", Kind.REWARD, CX, CZ + REWARD_V, 5, 4, 6)),
            List.of(
            new Corridor("to_hall", CX, CZ - 8, CX, CZ - 16),
            new Corridor("to_gallery", CX, CZ - 46, CX, CZ + PK_V + PK_HD + 1),
            new Corridor("to_gallery_b", CX, CZ + PK_V - PK_HD - 1, CX, CZ + GALLERY_V + 12 + 1),
            new Corridor("to_boss", CX, CZ + GALLERY_V - 13, CX, CZ + BOSS_V + 23),
            new Corridor("to_reward", CX, CZ + BOSS_V - 23, CX, CZ + REWARD_V + 5)));

    /** 描く範囲。 */
    public static final int X0 = CX - RIM - 1 - BLEND - 2, X1 = CX + RIM + 1 + BLEND + 2, Z0 = CZ + REWARD_V - 10, Z1 = CZ + GATE_V - 1;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), SANDSTONE = Blocks.SANDSTONE.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(),
            SMOOTH = Blocks.SMOOTH_SANDSTONE.defaultBlockState(), CUT = Blocks.CUT_SANDSTONE.defaultBlockState(), CHISELED = Blocks.CHISELED_SANDSTONE.defaultBlockState(),
            RED = Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(), CUT_RED = Blocks.CUT_RED_SANDSTONE.defaultBlockState(), CHISELED_RED = Blocks.CHISELED_RED_SANDSTONE.defaultBlockState(),
            TERRACOTTA = Blocks.TERRACOTTA.defaultBlockState(), ORANGE_TC = Blocks.ORANGE_TERRACOTTA.defaultBlockState(), BROWN_TC = Blocks.BROWN_TERRACOTTA.defaultBlockState(),
            GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), RAW_GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState(), MUD = Blocks.PACKED_MUD.defaultBlockState(),
            BLACKSTONE = Blocks.POLISHED_BLACKSTONE.defaultBlockState(), BLACK_BRICKS = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
            LIGHT = Blocks.SHROOMLIGHT.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(),
            LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), BARS = Blocks.IRON_BARS.defaultBlockState(),
            PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState(), WALL = Blocks.SANDSTONE_WALL.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            DEAD_BUSH = Blocks.DEAD_BUSH.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SANDSTONE, Blocks.SAND, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE,
            Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.CHISELED_RED_SANDSTONE, Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
            Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.PACKED_MUD, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.SHROOMLIGHT,
            Blocks.LANTERN, Blocks.IRON_BARS, Blocks.QUARTZ_PILLAR, Blocks.SANDSTONE_WALL, Blocks.STONE, Blocks.DEAD_BUSH);

    private WishShrineLayout() {}

    public static boolean covers(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /** 輪 i の床の高さ(i = TIERS は底)。 */
    public static int tierFloor(int i) {
        return COURT_FLOOR - STEP * i;
    }

    /** 井戸の中心からのチェビシェフ距離。 */
    static int cheb(int u, int v) {
        return Math.max(Math.abs(u), Math.abs(v));
    }

    /** 井戸の中の輪の番号(0〜4)、底は TIERS、井戸の外は −1。 */
    public static int tier(int u, int v) {
        int c = cheb(u, v);
        if (c > RIM) return -1;
        if (c <= BOTTOM) return TIERS;
        return Math.min(TIERS - 1, (RIM - c) / RING);
    }

    /** 輪 i の内側の境(この距離以上が輪 i)。 */
    static int innerEdge(int i) {
        return RIM - RING * (i + 1) + 1;
    }

    /** 進行の「中」(階段井戸・前庭を除く部屋・通路。井戸の縁より下)。 */
    public static boolean inside(int x, double y, int z) {
        if (!covers(x, z) || y > TOP + 2) return false;
        int u = x - CX, v = z - CZ;
        if (tier(u, v) >= 0) return true;
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return true;
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return true;
        return false;
    }

    /** 入口の外(セルカの掘り場の底、門の前)。 */
    public static int[] entrance() {
        return new int[] {CX, COURT_FLOOR + 1, CZ + GATE_V + 5};
    }

    /** 折り返しの階段: 輪 i から下の輪 i + 1(底は TIERS)へ。東西の両側、v は ±FLIGHT_HALF。段の上は輪 i の側に沿って、
     *  偶数の輪は北(v = −FLIGHT_HALF)、奇数の輪は南が上。段 j の上面 = 輪 i の床 − 1 − j。下の輪の幅いっぱい(3)を使う。
     *  @return 段の上面の高さ(段でなければ Integer.MIN_VALUE) */
    public static int flight(int u, int v) {
        if (Math.abs(v) > FLIGHT_HALF) return Integer.MIN_VALUE;
        int t = tier(u, v);
        if (t <= 0 || Math.abs(u) < Math.abs(v)) return Integer.MIN_VALUE;
        int i = t - 1;
        // 下の輪(t)の外側 RING 列だけ(底は外側の 3 列)
        int c = cheb(u, v), outer = innerEdge(i) - 1;
        if (c < outer - RING + 1) return Integer.MIN_VALUE;
        int top = i % 2 == 0 ? -FLIGHT_HALF : FLIGHT_HALF;
        int j = Math.abs(v - top);
        return tierFloor(i) - 1 - j;
    }

    // ---- 部屋の中と壁

    @Nullable
    static String interior(int x, int z) {
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return r.id();
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        return null;
    }

    private static double rectDist(double u, double v, double u0, double u1, double v0, double v1) {
        double du = Math.max(u0 - u, u - u1), dv = Math.max(v0 - v, v - v1);
        return Math.hypot(Math.max(du, 0), Math.max(dv, 0)) + Math.min(Math.max(du, dv), 0);
    }

    /** 地下の部屋か通路の壁(2 マス以内)。 */
    static boolean nearUnder(int x, int z, double within) {
        for (Room r : PLAN.rooms()) {
            if (r.kind() == Kind.ENTRY) continue;
            double d = r.kind() == Kind.BOSS ? Math.hypot(x - r.x(), z - r.z()) - r.hw() : rectDist(x, z, r.x() - r.hw(), r.x() + r.hw(), r.z() - r.hd(), r.z() + r.hd());
            if (d > 0 && d < within) return true;
        }
        for (Corridor c : PLAN.corridors()) {
            double d = rectDist(x, z, Math.min(c.x0(), c.x1()) - 1, Math.max(c.x0(), c.x1()) + 1, Math.min(c.z0(), c.z1()) - 1, Math.max(c.z0(), c.z1()) + 1);
            if (d > 0 && d < within) return true;
        }
        return false;
    }

    /** 部屋の天井までの空き。 */
    static int air(String id, int u, int v) {
        return switch (id) {
            case "hall" -> 9;
            case "gallery" -> 7;
            case "parkour" -> PK_AIR;
            case "boss" -> {
                double d = Math.hypot(u, v - BOSS_V);
                yield (int) Math.round(20 - d * d / 30.0);
            }
            case "reward" -> 6;
            default -> CORRIDOR_AIR;
        };
    }

    // ---- 描く

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static int rnd(int u, int v, int k, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + k), n);
    }

    /** 古い砂岩(砂岩・切り石・なめらか)。 */
    private static BlockState oldStone(int u, int y, int v) {
        int r = Math.floorMod(Noise.hash(u * 7 + y, v * 3 - y, SEED + 5), 10);
        return r < 4 ? SANDSTONE : r < 7 ? CUT : SMOOTH;
    }

    /** 地面を top まで(上は空気)。 */
    private static void ground(BlockState[] col, int h, int top) {
        for (int y = Math.min(h, top) - 6; y < top; y++) set(col, y, y < top - 3 ? SANDSTONE : SAND);
        set(col, top, SAND);
        for (int y = top + 1; y <= Math.max(h, top) + 30; y++) set(col, y, AIR);
    }

    /** 列 (x, z) に大祭殿を描く。h は地面の一番上。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ, c = cheb(u, v);
        // 地上: 井戸の周りと前庭の周りは TOP へならす(外へ BLEND で混ぜる)
        boolean court = Math.abs(u) <= COURT_HALF + 1 && v >= COURT_V0 - 1 && v <= COURT_V1;
        double d = Math.max(0, c - RIM - 1);
        if (v >= 0) d = Math.min(d, Math.max(0, Math.abs(u) - COURT_HALF - 1));
        boolean level = d <= BLEND;
        if (level) {
            double s = Math.min(1, d / BLEND);
            int top = (int) Math.round(TOP + (h - TOP) * s * s);
            ground(col, h, top);
            h = top;
        }
        if (court) {
            court(u, v, col);
            return true;
        }
        int t = tier(u, v);
        String in = interior(x, z);
        if (t >= 0) {
            well(u, v, t, col);
            // 井戸の下を通る地下の通路と多柱室(輪の床より下だけ)
            if (in != null) room(in, u, v, col, h, tierFloor(t) - 1);
            return true;
        }
        if (c == RIM + 1) {
            // 井戸の外壁(輪 0 の床から縁まで、菱の格子)と欄干
            for (int y = COURT_FLOOR + 1; y <= TOP; y++) {
                int k = y - COURT_FLOOR, along = Math.abs(u) >= Math.abs(v) ? v : u;
                set(col, y, Math.floorMod(along + k, 4) == 0 || Math.floorMod(along - k, 4) == 0 ? CUT_RED : SMOOTH);
            }
            set(col, TOP + 1, WALL);
            if (Math.floorMod(u + v, 8) == 0) set(col, TOP + 2, LANTERN);
            if (in != null) room(in, u, v, col, h, COURT_FLOOR - 1);
            return true;
        }
        // 北の縁の上の東屋(4 本の柱と平らな屋根)
        if (v <= -RIM - 2 && v >= -RIM - 8 && Math.abs(u) <= 6) {
            pavilion(u, v, col);
        }
        // 地下の部屋の周り 4 マスの水は砂岩に(天井や壁の外の地下水が入らない)
        if (in != null || nearUnder(x, z, 4.5)) {
            for (int y = FLOOR - PK_PIT - 2; y <= FLOOR + 30; y++) if (y - WorldShape.MIN_Y >= 0 && y - WorldShape.MIN_Y < col.length && col[y - WorldShape.MIN_Y].is(Blocks.WATER)) set(col, y, SANDSTONE);
        }
        // 地下の部屋
        if (in != null) {
            room(in, u, v, col, h, Integer.MAX_VALUE);
            return true;
        }
        if (nearUnder(x, z, 2.5)) {
            boolean pit = Math.abs(u) <= PK_HW + 3 && Math.abs(v - PK_V) <= PK_HD + 3;   // アスレの穴の周りは穴の底まで壁
            for (int y = pit ? FLOOR - PK_PIT - 2 : FLOOR - 1; y <= FLOOR + 22 && y < h - 1; y++) set(col, y, y <= FLOOR || y > FLOOR + 21 ? SANDSTONE : oldStone(u, y, v));
            return true;
        }
        return level;
    }

    /** 前庭: 掘り下げた空の開いた庭。両脇の壁、器の番人の像(柱の上の器と火)の 2 列。 */
    private static void court(int u, int v, BlockState[] col) {
        int f = COURT_FLOOR;
        for (int y = f - 4; y < f; y++) set(col, y, SANDSTONE);
        for (int y = f + 1; y <= TOP + 30; y++) set(col, y, AIR);
        set(col, f, Math.abs(u) <= 2 ? CUT_RED : (Math.floorMod(u + v, 2) == 0 ? SMOOTH : CUT));
        if (Math.abs(u) == COURT_HALF + 1) {
            for (int y = f + 1; y <= TOP; y++) set(col, y, (y - f) % 4 == 0 ? CUT_RED : oldStone(u, y, v));
            set(col, TOP + 1, WALL);
            return;
        }
        // 井戸の縁との境は開ける
        // 像: u = ±6、v = 28, 34, 40
        if (Math.abs(u) == 6 && (v == 28 || v == 34 || v == 40)) {
            set(col, f + 1, CHISELED);
            for (int y = f + 2; y <= f + 4; y++) set(col, y, PILLAR);
            set(col, f + 5, TERRACOTTA);
            set(col, f + 6, ORANGE_TC);
            set(col, f + 7, LIGHT);
            return;
        }
        if (Math.abs(u) == 5 && (v == 28 || v == 34 || v == 40)) set(col, f + 1, SMOOTH);
        if (rnd(u, v, 11, 23) == 0 && Math.abs(u) >= 3) set(col, f + 1, SAND);
    }

    /** 階段井戸の列: 輪の床、段の壁(菱の格子)、折り返しの階段、底の水盤と割れた器、北の地下への門。 */
    private static void well(int u, int v, int t, BlockState[] col) {
        int c = cheb(u, v);
        int floor = tierFloor(t);
        int stair = flight(u, v);
        int top = stair != Integer.MIN_VALUE ? stair : floor;
        for (int y = FLOOR - 4; y <= top; y++) set(col, y, SANDSTONE);
        for (int y = top + 1; y <= TOP + 30; y++) set(col, y, AIR);
        // 外壁(縁から輪 0 の床まで)は井戸の外の列が描く。輪の段の壁: 輪の内側の端の列は、下の輪の床から自分の床まで見える
        if (t < TIERS && c == innerEdge(t) && stair == Integer.MIN_VALUE) {
            int lower = tierFloor(t + 1);
            int along = Math.abs(u) >= Math.abs(v) ? v : u;
            for (int y = lower + 1; y <= floor; y++) {
                int k = y - lower;
                boolean lattice = Math.floorMod(along + k, 4) == 0 || Math.floorMod(along - k, 4) == 0;
                set(col, y, lattice ? CUT_RED : (k == STEP ? CUT : SMOOTH));
            }
            // 北の壁の龕(小さな器)
            if (v < 0 && Math.abs(v) >= Math.abs(u) && Math.floorMod(u, 6) == 3) {
                set(col, lower + 2, AIR);
                set(col, lower + 3, AIR);
                set(col, lower + 1, TERRACOTTA);
            }
        }
        if (stair != Integer.MIN_VALUE) {
            set(col, top, Blocks.CUT_SANDSTONE.defaultBlockState());
            return;
        }
        // 床(輪の一番外の列は切り石の縁)
        boolean edge = t < TIERS && c == RIM - RING * t;
        set(col, floor, edge ? CUT : (Math.floorMod(u + v, 2) == 0 ? SMOOTH : SANDSTONE));
        if (t < TIERS) {
            // 輪の外側の角の灯り
            if (c == RIM - RING * t && Math.abs(u) == Math.abs(v)) set(col, floor + 1, LANTERN);
            return;
        }
        // 底: 涸れた水盤(1 段下がる)と、真ん中の割れた大きな器
        if (c <= 3) {
            set(col, floor - 1, MUD);
            set(col, floor, c == 3 ? CUT_RED : AIR);
            // 割れた大きな器の破片(水盤の底)と、こぼれた金
            int pot = Math.floorMod(Noise.hash(u, v, SEED + 31), 5);
            if (c <= 1 && pot < 3) set(col, floor, pot == 0 ? ORANGE_TC : TERRACOTTA);
            if (u == 1 && v == -1) set(col, floor, GOLD);
            return;
        }
        if (rnd(u, v, 33, 17) == 0) set(col, floor + 1, DEAD_BUSH);
    }

    /** 北の縁の上の東屋(柱 4 本、平らな屋根、真ん中に紋)。 */
    private static void pavilion(int u, int v, BlockState[] col) {
        boolean post = (Math.abs(u) == 6) && (v == -RIM - 2 || v == -RIM - 8);
        set(col, TOP, CUT);
        if (post) for (int y = TOP + 1; y <= TOP + 5; y++) set(col, y, PILLAR);
        set(col, TOP + 6, Math.abs(u) == 6 || v == -RIM - 2 || v == -RIM - 8 ? CUT_RED : RED);
        if (u == 0 && v == -RIM - 5) set(col, TOP + 7, CHISELED_RED);
    }

    /** 地下の部屋か通路。cap より上は描かない(井戸の輪の床の下を通る所)。 */
    private static void room(String id, int u, int v, BlockState[] col, int h, int cap) {
        if (id.equals("parkour")) {
            parkour(u, v, col);
            return;
        }
        int a = air(id, u, v);
        set(col, FLOOR - 1, SANDSTONE);
        set(col, FLOOR, floorBlock(id, u, v));
        for (int y = FLOOR + 1; y <= Math.min(FLOOR + a, cap); y++) set(col, y, AIR);
        if (FLOOR + a + 1 <= cap) set(col, FLOOR + a + 1, ceiling(id, u, v));
        for (int y = FLOOR + a + 2; y <= Math.min(FLOOR + a + 3, cap); y++) set(col, y, SANDSTONE);
        switch (id) {
            case "hall" -> hall(u, v, col, h);
            case "gallery" -> gallery(u, v, col);
            case "boss" -> boss(u, v, col);
            case "reward" -> reward(u, v, col);
            default -> {
                if (id.startsWith("to_") && Math.floorMod(v, 4) == 0 && Math.abs(u) == 1) set(col, FLOOR + CORRIDOR_AIR, LANTERN_HANG);
            }
        }
    }

    private static BlockState floorBlock(String id, int u, int v) {
        return switch (id) {
            case "hall" -> Math.floorMod(u + v, 2) == 0 ? SMOOTH : SANDSTONE;
            case "gallery" -> Math.abs(u) <= 1 ? CUT_RED : SMOOTH;
            case "boss" -> {
                double d = Math.hypot(u, v - BOSS_V);
                if (d <= 3) yield BLACKSTONE;
                if (d <= 3.9) yield GOLD;
                if (Math.floorMod((int) Math.round(d), 5) == 0) yield CUT_RED;
                yield Math.floorMod(u + v, 2) == 0 ? SMOOTH : CUT;
            }
            case "reward" -> GOLD;
            default -> CUT;
        };
    }

    private static BlockState ceiling(String id, int u, int v) {
        if (id.equals("boss")) {
            double d = Math.hypot(u, v - BOSS_V);
            int ang = (int) Math.round(Math.toDegrees(Math.atan2(v - BOSS_V, u)));
            if (d > 4 && d < 18 && Math.floorMod(ang, 30) < 3 && Math.floorMod((int) d, 4) == 0) return LIGHT;
            return d < 3 ? CHISELED : SMOOTH;
        }
        if (id.equals("gallery") && u == 0 && Math.floorMod(v, 5) == 0) return LIGHT;
        if (id.equals("reward") && u == 0 && v == REWARD_V) return LIGHT;
        return SMOOTH;
    }

    /** 多柱室: 2×2 の柱の林(真ん中の通りは開ける)、砂の吹き溜まり、天井の光の穴(上は鉄格子)。 */
    private static void hall(int u, int v, BlockState[] col, int h) {
        int[] us = {-12, -6, 5, 11}, vs = {-21, -27, -33, -39};
        for (int pu : us) for (int pv : vs) {
            if ((u == pu || u == pu + 1) && (v == pv || v == pv - 1)) {
                for (int y = FLOOR + 1; y <= FLOOR + 9; y++) set(col, y, y == FLOOR + 1 || y == FLOOR + 9 ? CHISELED : PILLAR);
                return;
            }
        }
        for (int[] s : SHAFTS) {
            if ((u == s[0] || u == s[0] + 1) && (v == s[1] || v == s[1] - 1)) {
                for (int y = FLOOR + 10; y < h; y++) set(col, y, AIR);
                set(col, h, BARS);
                set(col, FLOOR, SAND);
                return;
            }
        }
        // 壁際の砂の吹き溜まり(床 +1 の砂。湧きの場所を少し減らすだけ)
        if ((Math.abs(u) >= 15 || v >= -18) && rnd(u, v, 41, 3) == 0) set(col, FLOOR + 1, SAND);
    }

    /** 器の回廊: 両の壁の龕に器と硬貨、灯り。 */
    private static void gallery(int u, int v, BlockState[] col) {
        if (Math.abs(u) == 6 && Math.floorMod(v, 3) == 0) {
            set(col, FLOOR + 1, TERRACOTTA);
            set(col, FLOOR + 2, rnd(u, v, 51, 3) == 0 ? GOLD : ORANGE_TC);
            if (Math.floorMod(v, 6) == 0) set(col, FLOOR + 3, RAW_GOLD);
        }
        if (Math.abs(u) == 5 && Math.floorMod(v, 6) == 3) set(col, FLOOR + 1, LANTERN);
    }

    /** 主の間: 壁際の柱 12 本、真ん中の涸れた井戸の紋(床と同じ高さ)。 */
    private static void boss(int u, int v, BlockState[] col) {
        double d = Math.hypot(u, v - BOSS_V);
        int ang = (int) Math.round(Math.toDegrees(Math.atan2(v - BOSS_V, u)));
        if (d >= 20.3 && d <= 21.3 && Math.floorMod(ang + 15, 30) < 4) {
            int a = air("boss", u, v);
            for (int y = FLOOR + 1; y <= FLOOR + a; y++) set(col, y, y == FLOOR + 1 ? CHISELED : PILLAR);
        }
    }

    // ---- アスレ

    /** アスレの南の縁からの距離。 */
    private static int pkA(int v) {
        return PK_V + PK_HD - v;
    }

    /** アスレの足場({床からの高さ, 沈む柱なら 1})。足場でなければ null。 */
    @Nullable
    public static int[] parkourStep(int x, int z) {
        int u = x - CX, v = z - CZ, a = pkA(v);
        if (Math.abs(u) > PK_HW || a < 0 || a > 2 * PK_HD) return null;
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) return new int[] {0, 0};
        for (int[] p : PK_PILLARS) if (a == p[0] && u == p[1]) return new int[] {PK_DY, 1};
        return null;
    }

    /** アスレの入口(南の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX, FLOOR + 1, CZ + PK_V + PK_HD);
    }

    /** 沈む砂の柱の上面(沈んでいない時)。 */
    public static List<net.minecraft.core.BlockPos> pillars() {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] p : PK_PILLARS) out.add(new net.minecraft.core.BlockPos(CX + p[1], FLOOR + PK_DY, CZ + PK_V + PK_HD - p[0]));
        return out;
    }

    /** アスレの列: 砂の穴の底(枯れ草と骨)、砂岩の柱に砂の上面、入口と出口の段、天井の灯り。 */
    private static void parkour(int u, int v, BlockState[] col) {
        int bottom = FLOOR - PK_PIT, top = FLOOR + PK_AIR;
        for (int y = bottom - 3; y < bottom; y++) set(col, y, SANDSTONE);
        set(col, bottom, SAND);
        for (int y = bottom + 1; y <= top; y++) set(col, y, AIR);
        if (rnd(u, v, 61, 9) == 0) set(col, bottom + 1, DEAD_BUSH);
        set(col, top + 1, SMOOTH);
        for (int y = top + 2; y <= top + 3; y++) set(col, y, SANDSTONE);
        int[] st = parkourStep(CX + u, CZ + v);
        if (st != null) {
            int t = FLOOR + st[0];
            for (int y = bottom + 1; y < t; y++) set(col, y, st[1] == 1 ? SANDSTONE : oldStone(u, y, v));
            set(col, t, st[1] == 1 ? SAND : CUT);
        }
        if (Math.floorMod(pkA(v), 4) == 1 && Math.abs(u) == 3) set(col, top, LANTERN_HANG);
    }

    /** 宝の間: 金の床、奥に金の器。 */
    private static void reward(int u, int v, BlockState[] col) {
        if (v == REWARD_V - 3 && Math.abs(u) % 2 == 0 && Math.abs(u) <= 4) {
            set(col, FLOOR + 1, TERRACOTTA);
            set(col, FLOOR + 2, GOLD);
        }
    }
}
