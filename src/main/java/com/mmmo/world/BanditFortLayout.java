package com.mmmo.world;

import com.mmmo.world.DungeonLayout.Corridor;
import com.mmmo.world.DungeonLayout.Kind;
import com.mmmo.world.DungeonLayout.Plan;
import com.mmmo.world.DungeonLayout.Room;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * カルム荒野のダンジョン 2 つ目「盗賊の砦」(P4。Lv26。純関数。間取り A「卓状台地の上の砦」: 依頼者の決定 2026-11-14)。
 * 赤い卓状台地(周りの地面より RISE 高い平らな頂)の上に、モロッコのクサル(日干し煉瓦の要塞村: 四角い城壁と角の塔、細い路地、
 * 中庭)を盗賊が占拠した砦。麓の見張り台 → 崖沿いの坂(二折れ。1 マスに 0.5 上る)→ 頂の前の段(入口)→ 南の門 →
 * 路地(家の塊のあいだの幅 3 の路地。真ん中の通りは幅 5。小さな広場の外階段から屋根へ上がり、屋根と屋根を板の橋で渡れる)→ 内壁の門 → 中庭(盗品の山、周りに倉)→ 首領の塔 = 主の間(丸い塔の中の広間)→ 宝の倉。
 * 床は全部、台地の頂(floorY)。u = x − CX(東が +)、v = z − CZ(南が +)。進行は DungeonRun、定義は rpg/dungeons/bandit_fort.json。
 */
public final class BanditFortLayout {

    public static final String ID = "bandit_fort";
    public static final int CX = -1850, CZ = -3250;
    /** 台地の高さ(周りの地面から)、城壁の高さ、塔の高さ(床から)、通路の空き、混ぜる幅。 */
    public static final int RISE = 20, WALL_H = 8, CORNER_H = 12, TOWER_H = 18, CORRIDOR_AIR = 4, BLEND = 6;
    /** 台地の頂の範囲(u, v)と角の丸み。 */
    public static final int MESA_U = 36, MESA_V0 = -92, MESA_V1 = 41, MESA_ROUND = 8;
    /** 城壁(外の線 |u| = WALL_U、v = WALL_S(南)〜 WALL_N(北))。 */
    public static final int WALL_U = 30, WALL_S = 30, WALL_N = -24;
    /** 首領の塔の中心(v)と、中の半径・壁の外の半径(アスレを足した時に塔と宝の倉を北へ 24 ずらした: 2026-11-27。前は −36)。 */
    public static final int TOWER_V = -60, TOWER_IN = 13, SHIFT = 24;
    /**
     * アスレ(依頼者の指示 2026-11-27。カルムの盗賊の砦は火の罠): 城壁の北の門と首領の塔の間の台地の裂け目。真ん中の v・半分の幅・半分の長さ・裂け目の深さ。進むのは北。
     * 足場(南の縁からの距離 a0〜a1、横 l、床からの高さ dy)。入口の段(a ≤ 1)と出口の段(a ≥ 15)は床の高さ。
     * 火の噴き口(距離 a、横 l0〜l1、組 0・1): 足場の間の裂け目の底。2 組が交互に火柱を上げる。
     */
    public static final int PK_V = -34, PK_HW = 10, PK_HD = 8, PK_PIT = 8;
    public static final int[][] PK_STEPS = {{3, 4, 0, 0}, {6, 6, 1, 1}, {8, 9, -1, 1}, {11, 11, 0, 2}, {13, 13, 1, 1}};
    public static final int[][] PK_JETS = {{5, 0, 1, 0}, {10, -1, 0, 1}, {14, 0, 1, 0}};
    public static final int PK_ENTRY_A = 1, PK_EXIT_A = 15;
    public static final double TOWER_OUT = 15.5;
    /** 坂: 下の段(v 46〜48、u 28 → 6 で 0 → 11 上る)、折り返し(u 1〜6)、上の段(v 42〜44、u 6 → 24 で 11 → 20 上る)。 */
    public static final int RAMP_A_V0 = 46, RAMP_A_V1 = 48, RAMP_B_V0 = 42, RAMP_B_V1 = 44, RAMP_TURN_U0 = 1, RAMP_TURN_U1 = 6, RAMP_TOP_U = 24, RAMP_FOOT_U = 28;

    private static final int SEED = WorldShape.SEED + 3500;

    public static final Plan PLAN = new Plan(List.of(
            new Room("entry", Kind.ENTRY, CX + 6, CZ + 35, 20, 5, 6),
            new Room("alleys", Kind.HALL, CX, CZ + 14, 27, 12, 8),
            new Room("yard", Kind.HALL, CX, CZ - 12, 15, 7, 12),
            new Room("parkour", Kind.PARKOUR, CX, CZ + PK_V, PK_HW, PK_HD, 12),
            new Room("boss", Kind.BOSS, CX, CZ + TOWER_V, TOWER_IN, TOWER_IN, 12),
            new Room("reward", Kind.REWARD, CX, CZ - 59 - SHIFT, 4, 4, 5)),
            List.of(
            new Corridor("to_alleys", CX, CZ + 32, CX, CZ + 27),
            new Corridor("to_yard", CX, CZ + 2, CX, CZ - 3),
            new Corridor("to_boss", CX, CZ - 20, CX, CZ + PK_V + PK_HD + 1),
            new Corridor("to_arena", CX, CZ + PK_V - PK_HD - 1, CX, CZ - 24 - SHIFT),
            new Corridor("to_reward", CX, CZ - 50 - SHIFT, CX, CZ - 54 - SHIFT)));

    /** 路地の家の塊(u の範囲 × v の範囲)。 */
    static final int[][] HOUSE_U = {{-26, -21}, {-17, -12}, {-8, -3}, {3, 8}, {12, 17}, {21, 26}};
    static final int[][] HOUSE_V = {{4, 9}, {13, 17}, {21, 26}};

    /** 描く範囲。 */
    public static final int X0 = CX - MESA_U - BLEND - 4, X1 = CX + MESA_U + BLEND + 8, Z0 = CZ + MESA_V0 - BLEND - 4, Z1 = CZ + 56 + BLEND;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), MUD = Blocks.PACKED_MUD.defaultBlockState(), MUD_BRICKS = Blocks.MUD_BRICKS.defaultBlockState(),
            MUD_WALL = Blocks.MUD_BRICK_WALL.defaultBlockState(), TC = Blocks.TERRACOTTA.defaultBlockState(), RED_TC = Blocks.RED_TERRACOTTA.defaultBlockState(),
            ORANGE_TC = Blocks.ORANGE_TERRACOTTA.defaultBlockState(), BROWN_TC = Blocks.BROWN_TERRACOTTA.defaultBlockState(), YELLOW_TC = Blocks.YELLOW_TERRACOTTA.defaultBlockState(),
            WHITE_TC = Blocks.WHITE_TERRACOTTA.defaultBlockState(), RED_SAND = Blocks.RED_SAND.defaultBlockState(), RED_SANDSTONE = Blocks.RED_SANDSTONE.defaultBlockState(),
            SMOOTH_RED = Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(), CUT_RED = Blocks.CUT_RED_SANDSTONE.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(),
            PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState(), LOG = Blocks.DARK_OAK_LOG.defaultBlockState(), FENCE = Blocks.DARK_OAK_FENCE.defaultBlockState(),
            SPRUCE = Blocks.SPRUCE_PLANKS.defaultBlockState(), RED_WOOL = Blocks.RED_WOOL.defaultBlockState(), ORANGE_WOOL = Blocks.ORANGE_WOOL.defaultBlockState(),
            YELLOW_WOOL = Blocks.YELLOW_WOOL.defaultBlockState(), RED_CARPET = Blocks.RED_CARPET.defaultBlockState(), HAY = Blocks.HAY_BLOCK.defaultBlockState(),
            GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), RAW_GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(),
            LANTERN_HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), DARK = Blocks.BLACK_TERRACOTTA.defaultBlockState(),
            CAMPFIRE_LOG = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            STAIR_N = Blocks.RED_SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH),
            BARRIER = Blocks.BARRIER.defaultBlockState();

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.MUD_BRICK_WALL, Blocks.TERRACOTTA, Blocks.RED_TERRACOTTA,
            Blocks.ORANGE_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.RED_SAND, Blocks.RED_SANDSTONE,
            Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.SAND, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_PLANKS,
            Blocks.RED_WOOL, Blocks.ORANGE_WOOL, Blocks.YELLOW_WOOL, Blocks.RED_CARPET, Blocks.HAY_BLOCK, Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.LANTERN,
            Blocks.BLACK_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.STONE, Blocks.RED_SANDSTONE_STAIRS, Blocks.BARRIER, Blocks.MAGMA_BLOCK);

    private BanditFortLayout() {}

    private static final class Ground {
        /** 周りの地面(坂の下の高さ)。 */
        static final int G = WorldShape.height(CX + RAMP_FOOT_U + 2, CZ + 47);
    }

    public static int ground() {
        return Ground.G;
    }

    /** 床(台地の頂)のブロックの高さ。 */
    public static int floorY() {
        return Ground.G + RISE;
    }

    public static boolean covers(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /** 進行の「中」(城壁の中・塔・宝の倉。床より上)。 */
    public static boolean inside(int x, double y, int z) {
        if (!covers(x, z) || y < floorY() || y > floorY() + 30) return false;
        int u = x - CX, v = z - CZ;
        if (Math.abs(u) <= WALL_U && v <= WALL_S - 2 && v >= WALL_N) return true;
        for (Room r : PLAN.rooms()) if (r.kind() != Kind.ENTRY && r.contains(x, z)) return true;
        for (Corridor c : PLAN.corridors()) if (!c.id().equals("to_alleys") && c.contains(x, z)) return true;
        return false;
    }

    /** 入口の外(頂の前の段、門の南)。 */
    public static int[] entrance() {
        return new int[] {CX, floorY() + 1, CZ + 36};
    }

    /** 坂の下(道の終わり)。 */
    public static int[] approach() {
        return new int[] {CX + RAMP_FOOT_U + 3, ground() + 1, CZ + 47};
    }

    /** 木を生やさない所。 */
    public static boolean clearOfTrees(double x, double z) {
        return x >= X0 - 4 && x <= X1 + 4 && z >= Z0 - 4 && z <= Z1 + 4;
    }

    // ---- 形

    private static double rectDist(double u, double v, double u0, double u1, double v0, double v1) {
        double du = Math.max(u0 - u, u - u1), dv = Math.max(v0 - v, v - v1);
        return Math.hypot(Math.max(du, 0), Math.max(dv, 0)) + Math.min(Math.max(du, dv), 0);
    }

    /** 台地の距離(負 = 頂の中。角を丸め、縁を少しゆらす)。 */
    static double sdMesa(int u, int v) {
        double r = MESA_ROUND;
        double d = rectDist(u, v, -MESA_U + r, MESA_U - r, MESA_V0 + r, MESA_V1 - r) - r;
        return d + 1.2 * Noise.fbm((CX + u) / 7.0, (CZ + v) / 7.0, 2, SEED + 1);
    }

    /** 坂の上面の高さ(坂でなければ Integer.MIN_VALUE)。 */
    public static int ramp(int u, int v) {
        int g = ground();
        if (v >= RAMP_A_V0 && v <= RAMP_A_V1 && u > RAMP_TURN_U1 && u <= RAMP_FOOT_U + 4)
            return g + Math.max(0, Math.min(11, (RAMP_FOOT_U - u + 1) / 2));
        if (v >= RAMP_B_V0 && v <= RAMP_A_V1 && u >= RAMP_TURN_U0 && u <= RAMP_TURN_U1) return g + 11;
        if (v >= RAMP_B_V0 && v <= RAMP_B_V1 && u > RAMP_TURN_U1 && u <= RAMP_TOP_U)
            return g + Math.min(RISE, 11 + (u - RAMP_TURN_U1 + 1) / 2);
        // 上の段の頂: 頂へ渡る(v 41〜44、u 20〜26)
        if (v >= MESA_V1 - 1 && v <= RAMP_B_V1 && u > RAMP_TOP_U - 4 && u <= RAMP_TOP_U + 2) return g + RISE;
        return Integer.MIN_VALUE;
    }

    @Nullable
    static String interior(int x, int z) {
        // 通路を先に(門の通り抜けは、部屋の端と重なっても開ける)
        for (Corridor c : PLAN.corridors()) if (c.contains(x, z)) return c.id();
        for (Room r : PLAN.rooms()) if (r.contains(x, z)) return r.id();
        return null;
    }

    static boolean house(int u, int v) {
        return houseIndex(u, v) >= 0;
    }

    /** 路地の家の塊の番号(無ければ −1)。いくつかの塊は抜いて小さな広場にする。 */
    static int houseIndex(int u, int v) {
        for (int i = 0; i < HOUSE_U.length; i++) for (int j = 0; j < HOUSE_V.length; j++) {
            int[] hu = HOUSE_U[i], hv = HOUSE_V[j];
            if (u < hu[0] || u > hu[1] || v < hv[0] || v > hv[1]) continue;
            int k = i * 3 + j;
            if (k == 4 || k == 13) return -1;          // 抜いた塊(小さな広場)
            return k;
        }
        return -1;
    }

    // ---- 屋根の道(配置案 A。小さな広場の外階段 → 屋根 → 板の橋。城壁と内壁の上へは渡れない)

    /** 家の塊 k の屋根の高さ(床から)。 */
    public static int roofHeight(int k) {
        return 5 + Math.floorMod(Noise.hash(k, 7, SEED + 21), 4);
    }

    private static boolean houseAt(int i, int j) {
        int k = i * 3 + j;
        return i >= 0 && i < HOUSE_U.length && j >= 0 && j < HOUSE_V.length && k != 4 && k != 13;
    }

    /** 屋根 a と屋根 b の間の n マスの橋の、t 番目(1〜n)の高さ。 */
    private static int span(int ha, int hb, int t, int n) {
        return ha + (int) Math.round((hb - ha) * (double) t / (n + 1));
    }

    /**
     * 屋根の道の板の高さ(床から。無ければ −1)。東西の橋 = 同じ並びの隣の家へ(幅 2)、南北の橋 = 同じ列の隣の家へ(幅 2)、
     * 外階段 = 小さな広場の端から北の家の屋根へ(1 マスに 1 上り、路地の上をまたぐ)。
     */
    public static int roofPath(int u, int v) {
        // 東西の橋
        for (int j = 0; j < HOUSE_V.length; j++) {
            int v0 = HOUSE_V[j][0] + 2;
            if (v != v0 && v != v0 + 1) continue;
            for (int i = 0; i + 1 < HOUSE_U.length; i++) {
                int a = HOUSE_U[i][1], b = HOUSE_U[i + 1][0];
                if (u <= a || u >= b || !houseAt(i, j) || !houseAt(i + 1, j)) continue;
                return span(roofHeight(i * 3 + j), roofHeight((i + 1) * 3 + j), u - a, b - a - 1);
            }
        }
        // 南北の橋
        for (int i = 0; i < HOUSE_U.length; i++) {
            int u0 = (HOUSE_U[i][0] + HOUSE_U[i][1]) / 2;
            if (u != u0 && u != u0 + 1) continue;
            for (int j = 0; j + 1 < HOUSE_V.length; j++) {
                int a = HOUSE_V[j][1], b = HOUSE_V[j + 1][0];
                if (v <= a || v >= b || !houseAt(i, j) || !houseAt(i, j + 1)) continue;
                return span(roofHeight(i * 3 + j), roofHeight(i * 3 + j + 1), v - a, b - a - 1);
            }
        }
        // 外階段(広場の西の端・東の端。v 17 から北へ 1 ずつ上り、北の家の屋根の高さで止まる)
        for (int i : new int[] {1, 4}) {
            int u0 = i == 1 ? HOUSE_U[i][0] : HOUSE_U[i][1] - 1;
            if (u != u0 && u != u0 + 1) continue;
            if (v > HOUSE_V[1][1] || v <= HOUSE_V[0][1]) continue;
            return Math.min(HOUSE_V[1][1] - v + 1, roofHeight(i * 3));
        }
        return -1;
    }

    /** 外階段の下が詰まっている所(広場の中。路地の上は板だけ)。 */
    private static boolean stairMass(int v) {
        return v >= HOUSE_V[1][0] && v <= HOUSE_V[1][1];
    }

    /** 屋根の縁で、橋か外階段が掛かる所(胸壁を置かない)。 */
    private static boolean roofLanding(int u, int v) {
        return roofPath(u - 1, v) >= 0 || roofPath(u + 1, v) >= 0 || roofPath(u, v - 1) >= 0 || roofPath(u, v + 1) >= 0;
    }

    /** 屋根の道の上がり口(西の広場の外階段の下。x, 立つ高さ, z)と、屋根の上の点(一番南東の家の屋根)。 */
    public static int[] roofStairFoot() {
        return new int[] {CX + HOUSE_U[1][0], floorY() + 1, CZ + HOUSE_V[1][1] + 1};
    }

    static double towerDist(int u, int v) {
        return Math.hypot(u, v - TOWER_V);
    }

    // ---- 描く

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static int rnd(int u, int v, int k, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + k), n);
    }

    /** 崖の縞(高さで色を変える)。 */
    private static BlockState strata(int y) {
        return switch (Math.floorMod(y, 9)) {
            case 0, 1 -> RED_TC;
            case 2 -> ORANGE_TC;
            case 3, 4 -> TC;
            case 5 -> YELLOW_TC;
            case 6 -> BROWN_TC;
            default -> RED_SANDSTONE;
        };
    }

    /** 日干し煉瓦の壁の材(煉瓦と固めた泥)。 */
    private static BlockState mud(int u, int y, int v) {
        return Math.floorMod(Noise.hash(u * 5 + y, v * 3, SEED + 9), 5) == 0 ? MUD : MUD_BRICKS;
    }

    /** 列 (x, z) に砦を描く。h は地面の一番上。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ, g = ground(), f = floorY();
        double d = sdMesa(u, v);
        int rp = ramp(u, v);
        // 麓をならす(台地と坂の周り)
        boolean nearRamp = u >= RAMP_TURN_U0 - BLEND && u <= RAMP_FOOT_U + 4 + BLEND && v >= RAMP_B_V0 - 1 && v <= RAMP_A_V1 + BLEND;
        if (d > BLEND && !nearRamp && !lookout(u, v)) return false;
        int base = h;
        if (d > 0 || nearRamp) {
            double s = Math.min(1, Math.max(0, Math.max(d, 0) - 1) / BLEND);
            if (nearRamp) s = Math.min(s, 0);
            base = (int) Math.round(g + (h - g) * s);
            for (int y = Math.min(h, base) - 5; y <= base; y++) set(col, y, y < base - 2 ? STONE : (y == base ? RED_SAND : RED_SANDSTONE));
            for (int y = base + 1; y <= Math.max(h, base) + 30; y++) set(col, y, AIR);
        }
        if (d <= 0 && rp == Integer.MIN_VALUE) {
            // 台地: 頂まで崖の縞
            for (int y = Math.min(h, g) - 5; y < f; y++) set(col, y, y < g - 3 ? STONE : strata(y));
            set(col, f, d > -1.5 ? strata(f) : (rnd(u, v, 3, 7) == 0 ? RED_SAND : MUD));
            for (int y = f + 1; y <= f + 40; y++) set(col, y, AIR);
            plateau(x, z, u, v, col, f);
            return true;
        }
        if (rp != Integer.MIN_VALUE) {
            rampColumn(u, v, rp, col, base);
            return true;
        }
        // 下の段と上の段の間の仕切り(上の段の手すりを兼ねる)
        if (v == RAMP_B_V1 + 1 && u > RAMP_TURN_U1 && u <= RAMP_TOP_U) {
            int top = ramp(u, RAMP_B_V1) + 1;
            for (int y = base - 3; y <= top; y++) set(col, y, mud(u, y, v));
            for (int y = top + 1; y <= top + 6; y++) set(col, y, AIR);
            return true;
        }
        if (lookout(u, v)) lookoutColumn(u, v, col, base);
        return true;
    }

    /** 坂の列: 下から坂の上面まで煉瓦で積み、外側に手すり。 */
    private static void rampColumn(int u, int v, int top, BlockState[] col, int base) {
        for (int y = base - 3; y < top; y++) set(col, y, mud(u, y, v));
        set(col, top, CUT_RED);
        for (int y = top + 1; y <= top + 6; y++) set(col, y, AIR);
        boolean outerA = v == RAMP_A_V1 && u > RAMP_TURN_U1, outerTurn = (u == RAMP_TURN_U0) && v >= RAMP_B_V0 && v <= RAMP_A_V1;
        boolean sideB = v == RAMP_B_V1 && u > RAMP_TURN_U1 && u <= RAMP_TOP_U && top > ground() + 11;
        if ((outerA || outerTurn) && Math.floorMod(u + v, 2) == 0) set(col, top + 1, MUD_WALL);
        if (sideB) set(col, top + 1, MUD_WALL);
        if ((outerA || outerTurn) && Math.floorMod(u, 8) == 0) set(col, top + 2, LANTERN);
    }

    /** 麓の見張り台(坂の下の東。5×5、高さ 10、上に旗)。 */
    static boolean lookout(int u, int v) {
        return u >= RAMP_FOOT_U + 6 && u <= RAMP_FOOT_U + 10 && v >= 50 && v <= 54;
    }

    private static void lookoutColumn(int u, int v, BlockState[] col, int base) {
        int du = u - (RAMP_FOOT_U + 8), dv = v - 52;
        boolean edge = Math.abs(du) == 2 || Math.abs(dv) == 2;
        for (int y = base + 1; y <= base + 9; y++) set(col, y, edge ? mud(u, y, v) : (y == base + 9 ? SPRUCE : AIR));
        if (edge && Math.floorMod(du + dv, 2) == 0) set(col, base + 10, MUD_WALL);
        if (du == 0 && dv == 0) {
            for (int y = base + 10; y <= base + 13; y++) set(col, y, FENCE);
            set(col, base + 14, RED_WOOL);
        }
        if (edge && Math.abs(du) <= 1 && dv == -2) for (int y = base + 5; y <= base + 6; y++) set(col, y, AIR);
    }

    /** 台地の上の物: 城壁・角の塔・門・路地の家・内壁・中庭と倉・首領の塔・宝の倉。 */
    private static void plateau(int x, int z, int u, int v, BlockState[] col, int f) {
        String in = interior(x, z);
        double td = towerDist(u, v);
        // 首領の塔
        if (td <= TOWER_OUT) {
            tower(u, v, td, col, f, in);
            return;
        }
        // アスレ(台地の裂け目)
        if (Math.abs(u) <= PK_HW && Math.abs(v - PK_V) <= PK_HD) {
            parkour(u, v, col, f);
            return;
        }
        // 宝の倉(塔の北)
        if (Math.abs(u) <= 6 && v <= -53 - SHIFT && v >= -65 - SHIFT) {
            vault(u, v, col, f, in);
            return;
        }
        // 城壁(厚さ 2)と角の塔
        boolean inWallBox = Math.abs(u) <= WALL_U && v <= WALL_S && v >= WALL_N - 1;
        boolean wall = inWallBox && (Math.abs(u) >= WALL_U - 1 || v >= WALL_S - 1 || v <= WALL_N);
        boolean corner = Math.abs(Math.abs(u) - WALL_U) <= 3 && (Math.abs(v - WALL_S) <= 3 || Math.abs(v - WALL_N) <= 3);
        if (corner && Math.abs(u) <= WALL_U + 2) {
            int top = f + CORNER_H;
            for (int y = f + 1; y <= top; y++) set(col, y, mud(u, y, v));
            boolean rim = Math.abs(Math.abs(u) - WALL_U) == 3 || Math.abs(v - WALL_S) == 3 || Math.abs(v - WALL_N) == 3;
            if (rim && Math.floorMod(u + v, 2) == 0) set(col, top + 1, MUD_BRICKS);
            if (Math.abs(u) == WALL_U && (v == WALL_S || v == WALL_N)) for (int y = f + 6; y <= f + 7; y++) set(col, y, DARK);
            return;
        }
        if (wall) {
            boolean gate = in != null && in.startsWith("to_");
            for (int y = f + 1; y <= f + WALL_H; y++) set(col, y, gate && y <= f + CORRIDOR_AIR ? AIR : mud(u, y, v));
            if (Math.floorMod(u + v, 2) == 0) set(col, f + WALL_H + 1, MUD_BRICKS);
            for (int y = f + WALL_H + 2; y <= f + WALL_H + 7; y++) set(col, y, BARRIER);     // 屋根から城壁の上へ渡らせない
            // 門の上の飾り(赤い布と硬貨)
            if (gate && v >= WALL_S - 1) {
                set(col, f + CORRIDOR_AIR + 1, CUT_RED);
                if (u == 0) set(col, f + CORRIDOR_AIR + 2, GOLD);
            }
            if (!gate && Math.floorMod(u, 6) == 0 && v >= WALL_S - 1) set(col, f + 5, DARK);
            return;
        }
        if (!inWallBox) {
            // 前の段(入口): 煉瓦の床、灯り
            if (v > WALL_S && Math.abs(u) <= 24) set(col, f, Math.abs(u) <= 2 ? CUT_RED : MUD);
            if (v == WALL_S + 2 && Math.abs(u) % 6 == 3) set(col, f + 1, LANTERN);
            return;
        }
        // 内壁(路地と中庭の間)
        if (v >= -1 && v <= 0) {
            boolean gate = in != null && in.startsWith("to_");
            for (int y = f + 1; y <= f + 6; y++) set(col, y, gate && y <= f + CORRIDOR_AIR ? AIR : mud(u, y, v));
            if (Math.floorMod(u, 2) == 0) set(col, f + 7, MUD_BRICKS);
            for (int y = f + 8; y <= f + 13; y++) set(col, y, BARRIER);                       // 屋根から内壁を越えさせない(封印を飛ばさない)
            return;
        }
        if (v >= 1) {
            alleys(u, v, col, f);
            return;
        }
        yard(u, v, col, f);
    }

    /** 路地: 家の塊(2〜3 階の日干し煉瓦。窓・平らな屋根の胸壁・日除けの布)、抜いた塊は小さな広場(焚き火の跡)。 */
    private static void alleys(int u, int v, BlockState[] col, int f) {
        int k = houseIndex(u, v);
        if (k >= 0) {
            int[] hu = HOUSE_U[k / 3], hv = HOUSE_V[k % 3];
            int hgt = roofHeight(k);
            boolean edge = u == hu[0] || u == hu[1] || v == hv[0] || v == hv[1];
            for (int y = f + 1; y <= f + hgt; y++) {
                boolean window = edge && (y - f) % 3 == 2 && Math.floorMod(u + v, 3) == 0;
                set(col, y, window ? DARK : (k % 2 == 0 ? mud(u, y, v) : ((y - f) % 4 == 0 ? WHITE_TC : TC)));
            }
            if (edge && Math.floorMod(u + v, 2) == 0 && !roofLanding(u, v)) set(col, f + hgt + 1, MUD_WALL);
            // 戸口(下の段の真ん中)と日除けの布
            int midU = (hu[0] + hu[1]) / 2;
            if ((v == hv[1] || v == hv[0]) && (u == midU || u == midU + 1)) {
                set(col, f + 1, PLANKS);
                set(col, f + 2, PLANKS);
            }
            return;
        }
        // 路地の床: 土と砂、真ん中の通りは煉瓦
        set(col, f, Math.abs(u) <= 2 ? CUT_RED : (rnd(u, v, 5, 5) == 0 ? RED_SAND : MUD));
        // 路地の上の日除けの布(家と家の間)
        if (Math.abs(u) > 2 && house(u - 3, v) && house(u + 3, v) && Math.floorMod(v, 4) == 0) set(col, f + 5, rnd(u, v, 7, 2) == 0 ? ORANGE_WOOL : RED_WOOL);
        // 抜いた塊の広場: 焚き火の跡
        int px = 0, pv = 0;
        if (u >= HOUSE_U[1][0] && u <= HOUSE_U[1][1] && v >= HOUSE_V[1][0] && v <= HOUSE_V[1][1]) { px = (HOUSE_U[1][0] + HOUSE_U[1][1]) / 2; pv = (HOUSE_V[1][0] + HOUSE_V[1][1]) / 2; }
        if (u >= HOUSE_U[4][0] && u <= HOUSE_U[4][1] && v >= HOUSE_V[1][0] && v <= HOUSE_V[1][1]) { px = (HOUSE_U[4][0] + HOUSE_U[4][1]) / 2; pv = (HOUSE_V[1][0] + HOUSE_V[1][1]) / 2; }
        if (px != 0 && u == px && v == pv) set(col, f + 1, CAMPFIRE_LOG);
        if (Math.abs(u) == 2 && Math.floorMod(v, 6) == 1) set(col, f + 1, LANTERN);
        // 屋根の道: 板の橋と外階段
        int rp = roofPath(u, v);
        if (rp >= 0) {
            if (stairMass(v)) for (int y = f + 1; y < f + rp; y++) set(col, y, mud(u, y, v));
            set(col, f + rp, stairMass(v) ? CUT_RED : SPRUCE);
            for (int y = f + rp + 1; y <= f + rp + 4; y++) set(col, y, AIR);
        }
    }

    /** 中庭: 盗品の山(干し草・金・布の束)、周りの倉(二階建て、中庭へ開いたアーチ)。 */
    private static void yard(int u, int v, BlockState[] col, int f) {
        int au = Math.abs(u);
        if (au >= 17) {
            // 倉(東西の二階建て。中庭の側はアーチ)
            boolean face = au == 17;
            for (int y = f + 1; y <= f + 9; y++) {
                boolean arch = face && y <= f + 4 && Math.floorMod(v, 5) != 0;
                set(col, y, arch ? AIR : mud(u, y, v));
            }
            if (Math.floorMod(v, 2) == 0) set(col, f + 10, MUD_WALL);
            if (face && Math.floorMod(v, 5) == 2) set(col, f + 4, LANTERN_HANG);
            if (au > 17 && au < 28) {
                // 倉の中の盗品(床と天井の間を空ける)
                for (int y = f + 1; y <= f + 4; y++) set(col, y, AIR);
                set(col, f + 5, PLANKS);
                if (au >= 25 && rnd(u, v, 31, 3) != 0) set(col, f + 1, rnd(u, v, 32, 3) == 0 ? GOLD : HAY);
            }
            return;
        }
        set(col, f, (u + v) % 2 == 0 ? CUT_RED : SMOOTH_RED);
        if (au >= 13 && au <= 15) {
            // 盗品の山
            int pile = rnd(u, v, 33, 6);
            if (pile <= 1) set(col, f + 1, HAY);
            else if (pile == 2) set(col, f + 1, GOLD);
            else if (pile == 3) set(col, f + 1, RAW_GOLD);
            else if (pile == 4) set(col, f + 1, YELLOW_WOOL);
            if (pile <= 2 && au == 15 && rnd(u, v, 34, 2) == 0) set(col, f + 2, pile == 2 ? RAW_GOLD : HAY);
        }
        if (au == 0 && v == -12) set(col, f + 1, CAMPFIRE_LOG);
    }

    /** 首領の塔: 丸い壁(厚さ 2.5、高さ TOWER_H、上に胸壁)、中は広間(天井の梁、赤い敷物、北に玉座)。 */
    private static void tower(int u, int v, double td, BlockState[] col, int f, @Nullable String in) {
        boolean door = in != null && in.startsWith("to_");
        if (td > TOWER_IN) {
            for (int y = f + 1; y <= f + TOWER_H; y++) set(col, y, door && y <= f + CORRIDOR_AIR ? AIR : mud(u, y, v));
            int ang = (int) Math.round(Math.toDegrees(Math.atan2(v - TOWER_V, u)));
            if (td > TOWER_OUT - 1 && Math.floorMod(ang, 20) < 10) set(col, f + TOWER_H + 1, MUD_BRICKS);
            if (Math.floorMod(ang, 45) < 6 && td > TOWER_OUT - 1) for (int y = f + 7; y <= f + 8; y++) set(col, y, DARK);
            if (door && v > TOWER_V) set(col, f + CORRIDOR_AIR + 1, CUT_RED);
            return;
        }
        set(col, f, PLANKS);
        for (int y = f + 1; y <= f + 12; y++) set(col, y, AIR);
        set(col, f + 13, Math.floorMod(u, 4) == 0 ? LOG : PLANKS);
        for (int y = f + 14; y <= f + TOWER_H; y++) set(col, y, mud(u, y, v));
        if (Math.abs(u) <= 1 && v > TOWER_V - 10) set(col, f + 1, RED_CARPET);
        // 玉座(北)
        int dv = v - (TOWER_V - 10);
        if (Math.abs(u) <= 2 && dv >= -2 && dv <= 0) {
            set(col, f + 1, GOLD);
            if (dv == -2) for (int y = f + 2; y <= f + 4; y++) set(col, y, Math.abs(u) == 2 ? GOLD : RED_WOOL);
            if (dv == -1 && Math.abs(u) == 2) set(col, f + 2, GOLD);
            if (dv == 0 && u == 0) set(col, f + 1, STAIR_N);
        }
        // 壁に垂れる赤い布、梁から吊るす灯り
        if (td > TOWER_IN - 1 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(v - TOWER_V, u))), 40) < 5)
            for (int y = f + 4; y <= f + 10; y++) set(col, y, RED_WOOL);
        if (td < 9 && Math.floorMod(u, 6) == 0 && Math.floorMod(v, 6) == 0) set(col, f + 12, LANTERN_HANG);
    }

    /** 宝の倉: 煉瓦の小屋、金の床、奥に金と硬貨の山。 */
    private static void vault(int u, int v, BlockState[] col, int f, @Nullable String in) {
        boolean edge = Math.abs(u) == 6 || v == -53 - SHIFT || v == -65 - SHIFT;
        boolean door = in != null && in.startsWith("to_");
        if (edge) {
            for (int y = f + 1; y <= f + 7; y++) set(col, y, door && y <= f + CORRIDOR_AIR ? AIR : mud(u, y, v));
            if (Math.floorMod(u + v, 2) == 0) set(col, f + 8, MUD_WALL);
            return;
        }
        set(col, f, GOLD);
        for (int y = f + 1; y <= f + 6; y++) set(col, y, AIR);
        set(col, f + 7, SPRUCE);
        if (v <= -63 - SHIFT && Math.abs(u) <= 4) {
            set(col, f + 1, rnd(u, v, 41, 2) == 0 ? RAW_GOLD : GOLD);
            if (Math.abs(u) <= 2) set(col, f + 2, RAW_GOLD);
        }
        if (u == 0 && v == -59 - SHIFT) set(col, f + 6, LANTERN_HANG);
    }

    // ---- アスレ

    /** アスレの南の縁からの距離。 */
    private static int pkA(int v) {
        return PK_V + PK_HD - v;
    }

    /** アスレの足場(床からの高さ)。足場でなければ Integer.MIN_VALUE。 */
    public static int parkourStep(int x, int z) {
        int u = x - CX, v = z - CZ, a = pkA(v);
        if (Math.abs(u) > PK_HW || a < 0 || a > 2 * PK_HD) return Integer.MIN_VALUE;
        if (a <= PK_ENTRY_A || a >= PK_EXIT_A) return 0;
        for (int[] st : PK_STEPS) if (a >= st[0] && a <= st[1] && u == st[2]) return st[3];
        return Integer.MIN_VALUE;
    }

    /** 火の噴き口の組(噴き口でなければ -1)。 */
    public static int jetGroup(int x, int z) {
        int u = x - CX, a = pkA(z - CZ);
        for (int[] j : PK_JETS) if (a == j[0] && u >= j[1] && u <= j[2]) return j[3];
        return -1;
    }

    /** アスレの入口(南の段の真ん中)。 */
    public static net.minecraft.core.BlockPos parkourStart() {
        return new net.minecraft.core.BlockPos(CX, floorY() + 1, CZ + PK_V + PK_HD);
    }

    /** 火の噴き口の場所(組 g、裂け目の底)。 */
    public static List<net.minecraft.core.BlockPos> jets(int g) {
        List<net.minecraft.core.BlockPos> out = new java.util.ArrayList<>();
        for (int[] j : PK_JETS)
            if (j[3] == g) for (int u = j[1]; u <= j[2]; u++) out.add(new net.minecraft.core.BlockPos(CX + u, floorY() - PK_PIT, CZ + PK_V + PK_HD - j[0]));
        return out;
    }

    /** アスレの列: 台地の裂け目(縞の崖、底は焦げた土と噴き口)、煉瓦の柱の足場、入口と出口の段の旗竿。 */
    private static void parkour(int u, int v, BlockState[] col, int f) {
        int bottom = f - PK_PIT;
        set(col, bottom, jetGroup(CX + u, CZ + v) >= 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : rnd(u, v, 71, 3) == 0 ? DARK : RED_SAND);
        for (int y = bottom + 1; y <= f + 40; y++) set(col, y, AIR);
        int dy = parkourStep(CX + u, CZ + v);
        if (dy != Integer.MIN_VALUE) {
            int a = pkA(v);
            for (int y = bottom + 1; y < f + dy; y++) set(col, y, strata(y));
            set(col, f + dy, a <= PK_ENTRY_A || a >= PK_EXIT_A ? MUD : CUT_RED);
            if ((a == 0 || a == 2 * PK_HD) && Math.abs(u) == PK_HW) {
                for (int y = f + 1; y <= f + 4; y++) set(col, y, FENCE);
                set(col, f + 5, RED_WOOL);
            }
        }
    }
}
