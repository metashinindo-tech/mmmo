package com.mmmo.world;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * カルマードの砂の闘技場(P4。対人の試合の場所。純関数)。ローマのコロッセオの再現(依頼者の指示 2026-11-14)。都の南、街道の西。
 * 手本の形(実物: 長径 188m・短径 156m・高さ 48m の楕円、試合場 83×48m)を約 2.6 分の 1 にした:
 * 楕円の試合場(砂。東西 A・南北 B)→ 貴賓の壁(ポディウム)→ 外へせり上がる観客席(カヴェア。下 = 大理石の席、中 = 石の席、上 = 木の席)→
 * 外壁(3 層のアーチの列 + 窓の付いた最上層(アティック)+ 天幕の柱の受け)。アーチは 1 周 BAYS 個、柱型は層ごとに積む。
 * 地上の層のアーチは全部が入口で、観客席の下の回廊(アンブラクルム)へ通じ、東西南北の階段の通路(ヴォミトリウム)から席へ上がる。
 * 西の短い軸の席に皇帝の席(プルヴィナル)、南北の長い軸の壁に闘士の門。南西の外壁は、今の実物のように最上層が崩れている。
 * 試合場の縁は手すりと見えない壁(観客は落ちず、闘士は出られない。闘士は試合の進行が運ぶ)。
 * u = x − CX(東が +)、v = z − CZ(南が +)。w = 試合場の縁からの外への距離(中心からの線の上で測る)。進行は arena/Arena。
 */
public final class CalmArenaLayout {

    public static final int CX = -1440, CZ = -3140;
    /** 地面(試合場の床・回廊・外の敷石)の高さ(決めた値。周りの地面へなだらかに混ぜる)。 */
    public static final int G = 71;
    /** 試合場の楕円の半径(東西・南北)。 */
    public static final int A = 12, B = 18;
    /** w の区切り: 貴賓の壁の外、階段の通路の内と外、回廊の内、外壁の内と外、敷石の外、混ぜる外。 */
    public static final double PODIUM = 1.5, STAIR_IN = 4.5, CORRIDOR = 10.5, WALL_IN = 14.5, WALL_OUT = 17, PAVE = 21, EDGE = 27;
    /** 層の高さ、アーチの層の数、外壁の一番上(地面から)、アーチの数、闘士の立つ所(中心からの南北)。 */
    public static final int STORY = 5, ARCADES = 3, TOP = 22, BAYS = 40, START_V = 8;
    /** 崩れた外壁の区切り(アーチの番号。南 = 10、西 = 20)。 */
    public static final int RUIN_FROM = 11, RUIN_TO = 17;

    private static final int SEED = WorldShape.SEED + 3900;

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = s(Blocks.AIR), SAND = s(Blocks.SAND), RED_SAND = s(Blocks.RED_SAND), SANDSTONE = s(Blocks.SANDSTONE),
            SMOOTH = s(Blocks.SMOOTH_SANDSTONE), CUT = s(Blocks.CUT_SANDSTONE), CHISELED = s(Blocks.CHISELED_SANDSTONE), CUT_RED = s(Blocks.CUT_RED_SANDSTONE),
            RED_WOOL = s(Blocks.RED_WOOL), LANTERN = s(Blocks.LANTERN), BARRIER = s(Blocks.BARRIER), GOLD = s(Blocks.GOLD_BLOCK),
            WALL = s(Blocks.SANDSTONE_WALL), BRICK = s(Blocks.TERRACOTTA), DARK = s(Blocks.BROWN_TERRACOTTA), PLANKS = s(Blocks.SPRUCE_PLANKS),
            WHITE_WOOL = s(Blocks.WHITE_WOOL), FENCE = s(Blocks.SPRUCE_FENCE), CHAIN = s(Blocks.CHAIN), BOOKSHELF = s(Blocks.BOOKSHELF),
            BARREL = Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP),
            COUNTER = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.TOP);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE,
            Blocks.CHISELED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.RED_WOOL, Blocks.LANTERN, Blocks.BARRIER, Blocks.GOLD_BLOCK,
            Blocks.SANDSTONE_WALL, Blocks.TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.SPRUCE_PLANKS, Blocks.WHITE_WOOL, Blocks.SPRUCE_FENCE, Blocks.CHAIN,
            Blocks.BOOKSHELF, Blocks.BARREL, Blocks.SPRUCE_SLAB);

    private CalmArenaLayout() {}

    public static boolean covers(int x, int z) {
        return Math.abs(x - CX) <= A + EDGE && Math.abs(z - CZ) <= B + EDGE;
    }

    /** 試合場の楕円の中の割合(1 = 縁)。 */
    private static double k(double u, double v) {
        return Math.hypot(u / A, v / B);
    }

    /** 試合場の縁からの外への距離(負 = 試合場の中)。 */
    public static double w(double u, double v) {
        double k = k(u, v);
        return k < 1e-6 ? -Math.min(A, B) : Math.hypot(u, v) * (1 - 1 / k);
    }

    /** 闘士の立つ所(k = 0 が北、1 が南。x, 立つ高さ, z, 向き)。 */
    public static double[] start(int k) {
        return new double[] {CX + 0.5, G + 1, CZ + (k == 0 ? -START_V : START_V) + 0.5, k == 0 ? 0 : 180};
    }

    /** 受付の小屋(東の入口の外の北。作り直し 2026-11-19: 受付の人は小屋の中)の範囲(u0, v0, u1, v1)と、受付の人の立つ所(u, v)。 */
    public static final int BOOTH_U0 = 29, BOOTH_V0 = -7, BOOTH_U1 = 32, BOOTH_V1 = -3, CLERK_U = 31, CLERK_V = -4;

    /** 受付の前(試合の後に戻る所・並ぶ所。東の入口の外。x, 立つ高さ, z)。 */
    public static int[] lobby() {
        return new int[] {CX + A + 19, G + 1, CZ};
    }

    /** 試合場の中か(闘士が居てよい範囲)。 */
    public static boolean inPit(double x, double y, double z) {
        return k(x - (CX + 0.5), z - (CZ + 0.5)) <= 1.03 && y >= G && y <= G + 14;
    }

    /** 受付に並べる距離の中か(闘技場とその周り)。 */
    public static boolean near(double x, double z) {
        return Math.hypot(x - CX, z - CZ) <= B + EDGE + 16;
    }

    /** 観客席の一番上の高さ(w = PODIUM〜WALL_IN)。 */
    public static int seatTop(double w) {
        return G + 3 + (int) Math.floor((w - PODIUM) * 0.85);
    }

    /** アーチの位置(0〜BAYS。東 = 0、南 = 10、西 = 20、北 = 30)。 */
    private static double bay(int u, int v) {
        double p = Math.atan2(v, u) / (Math.PI * 2) * BAYS;
        return p < 0 ? p + BAYS : p;
    }

    /** 外壁の一番上の高さ(崩れた所は最上層が無く、端はぎざぎざに下がる)。 */
    public static int wallTop(int u, int v) {
        int b = (int) Math.round(bay(u, v)) % BAYS;
        if (b >= RUIN_FROM && b <= RUIN_TO) return G + ARCADES * STORY + 1 + (int) (Noise.rand01(u, v, SEED + 5) * 2.2);
        if (b == RUIN_FROM - 1 || b == RUIN_TO + 1) return G + ARCADES * STORY + 4 + (int) (Noise.rand01(u, v, SEED + 5) * 2.2);
        return G + TOP;
    }

    /** 東西南北の軸の通り(階段の通路と入口。幅 3)か。 */
    private static boolean axis(int u, int v) {
        return Math.abs(v) <= 1 || Math.abs(u) <= 1;
    }

    private static void set(BlockState[] col, int y, BlockState st) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = st;
    }

    /** 列 (x, z) に闘技場を描く。h は地面の一番上。描いたら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (!covers(x, z)) return false;
        int u = x - CX, v = z - CZ;
        double w = w(u, v);
        if (w >= EDGE) return false;
        if (w >= PAVE) {
            // 周りの地面へ混ぜる
            double t = (w - PAVE) / (EDGE - PAVE);
            t = t * t * (3 - 2 * t);
            int ny = (int) Math.round(G + (h - G) * t);
            for (int y = Math.min(h, ny) - 3; y < ny; y++) set(col, y, SANDSTONE);
            set(col, ny, Math.abs(v) <= 1 && u > 0 ? CUT_RED : SAND);
            for (int y = ny + 1; y <= Math.max(h, ny) + 40; y++) set(col, y, AIR);
            return true;
        }
        for (int y = Math.min(h, G) - 4; y < G; y++) set(col, y, SANDSTONE);
        for (int y = G + 1; y <= Math.max(h, G + TOP) + 40; y++) set(col, y, AIR);
        double p = bay(u, v), f = p - Math.round(p);          // f = アーチの真ん中からのずれ(−0.5〜0.5)
        int bi = (int) Math.round(p) % BAYS;
        if (w < 0) {
            arena(u, v, x, z, col);
        } else if (w < PODIUM) {
            // 貴賓の壁: 高さ 3、上に手すり、その上は見えない壁。南北の端は闘士の門
            boolean gate = Math.abs(u) <= 1;
            set(col, G, CUT);
            for (int y = G + 1; y <= G + 3; y++) set(col, y, gate ? DARK : y == G + 3 ? CUT : SMOOTH);
            set(col, G + 4, WALL);
            for (int y = G + 5; y <= G + 14; y++) set(col, y, BARRIER);
        } else if (w < WALL_IN) {
            seats(u, v, w, x, z, col);
        } else if (w < WALL_OUT) {
            facade(u, v, w, f, bi, x, z, col);
        } else {
            // 外の敷石。東の入口の前は赤い敷石、所々に境の石
            set(col, G, Math.abs(v) <= 1 && u > 0 ? CUT_RED : (u + v) % 2 == 0 ? SMOOTH : CUT);
            if (booth(u, v, col)) return true;
            if (Math.abs(w - 20) < 0.5 && Math.abs(f) > 0.45 && bi % 4 == 2) {
                set(col, G + 1, WALL);
                set(col, G + 2, LANTERN);
            }
        }
        return true;
    }

    /**
     * 受付の小屋(作り直し 2026-11-19): 砂岩の 3 方の壁と、南(受付の前の方)に売り台。赤と白の日よけの屋根(南へ 1 張り出す)、
     * 中に樽・本棚・吊るした灯り。看板 = 日よけの東の端の腕木から吊るした金の印。描いたら true。
     */
    private static boolean booth(int u, int v, BlockState[] col) {
        if (u < BOOTH_U0 || u > BOOTH_U1 || v < BOOTH_V0 || v > BOOTH_V1 + 1) return false;
        boolean awning = v == BOOTH_V1 + 1;
        set(col, G + 4, Math.floorMod(u, 2) == 0 ? RED_WOOL : WHITE_WOOL);
        if (awning) {
            if (u == BOOTH_U1) {
                set(col, G + 3, CHAIN);
                set(col, G + 2, GOLD);
            }
            return true;
        }
        boolean wall = v == BOOTH_V0 || u == BOOTH_U0 || u == BOOTH_U1;
        boolean front = v == BOOTH_V1;
        if (wall) {
            for (int y = G + 1; y <= G + 3; y++) set(col, y, front ? FENCE : y == G + 3 ? CUT : SMOOTH);
            return true;
        }
        set(col, G, PLANKS);
        if (front) set(col, G + 1, COUNTER);
        else if (v == BOOTH_V0 + 1) {
            set(col, G + 1, u == BOOTH_U0 + 1 ? BARREL : BOOKSHELF);
            if (u == BOOTH_U0 + 1) set(col, G + 2, BARREL);
        } else if (u == BOOTH_U0 + 1 && v == CLERK_V) set(col, G + 1, BARREL);
        if (u == BOOTH_U0 + 1 && v == BOOTH_V0 + 2) set(col, G + 3, LANTERN.setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        return true;
    }

    /** 試合場: 砂。縁に赤い砂の帯、真ん中の紋、闘士の立つ所の印、地下の通路の名残の筋。 */
    private static void arena(int u, int v, int x, int z, BlockState[] col) {
        double k = k(u, v);
        BlockState f = Math.abs(u) <= 1 && Math.abs(v) <= 1 ? CHISELED : k > 0.88 ? RED_SAND
                : (u == 0 || Math.abs(u) == 4) && Math.abs(v) < B - 3 && (Math.abs(v) % 4 != 3) ? SANDSTONE
                : Noise.rand01(x, z, SEED + 1) < 0.15 ? RED_SAND : SAND;
        if (u == 0 && Math.abs(v) == START_V) f = GOLD;
        set(col, G, f);
    }

    /** 観客席: 外へせり上がる段。下に回廊、軸の通りに階段の通路、西に皇帝の席。 */
    private static void seats(int u, int v, double w, int x, int z, BlockState[] col) {
        int top = seatTop(w);
        // 皇帝の席(西の短い軸。金の縁の台、四隅の柱、赤い天幕)
        if (u < 0 && Math.abs(v) <= 2 && w < STAIR_IN) {
            for (int y = G; y <= G + 3; y++) set(col, y, SMOOTH);
            set(col, G + 4, Math.abs(v) == 2 || w < PODIUM + 1 ? GOLD : CUT_RED);
            boolean corner = Math.abs(v) == 2 && (w < PODIUM + 1 || w >= STAIR_IN - 1);
            if (corner) for (int y = G + 5; y <= G + 7; y++) set(col, y, CUT);
            set(col, G + 8, RED_WOOL);
            return;
        }
        // 階段の通路(軸の通り。回廊から内へ 1 つずつ上り、席の高さで出る。上は開いている)
        if (axis(u, v) && w >= STAIR_IN && w < CORRIDOR) {
            int st = Math.min(G + Math.max(0, (int) Math.round(CORRIDOR - 0.5 - w)), top);
            for (int y = G; y <= st; y++) set(col, y, y == st ? CUT : SANDSTONE);
            return;
        }
        if (w >= CORRIDOR) {
            // 回廊: 床、高さ 4 の通路、その上は席の土台
            set(col, G, (u + v) % 2 == 0 ? SMOOTH : CUT);
            for (int y = G + 5; y < top; y++) set(col, y, y == G + 5 ? BRICK : SANDSTONE);
            if (Math.floorMod(u * 3 + v * 5, 11) == 0) set(col, G + 4, LANTERN.setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        } else {
            for (int y = G; y < top; y++) set(col, y, SANDSTONE);
        }
        // 席の面: 下 = 大理石、中 = 石、上 = 木
        set(col, top, w < 6 ? SMOOTH : w < 12 ? CUT : PLANKS);
    }

    /** 外壁: 3 層のアーチの列(地上の層は入口)と最上層。柱型は柱の真ん中の外の面。 */
    private static void facade(int u, int v, double w, double f, int bi, int x, int z, BlockState[] col) {
        int top = wallTop(u, v);
        boolean open = Math.abs(f) < 0.3 || axis(u, v), shoulder = Math.abs(f) >= 0.18 && !axis(u, v), column = Math.abs(f) > 0.42 && w >= WALL_OUT - 0.9;
        boolean outer = w >= WALL_IN + 0.9;
        set(col, G, CUT);
        for (int y = G + 1; y <= top; y++) {
            int rel = y - G - 1, story = rel / STORY, in = rel % STORY;
            BlockState st;
            if (story < ARCADES) {
                if (in == STORY - 1) st = column ? CHISELED : CUT;                              // 層の上の帯
                else if (open && story == 0 && in <= (shoulder ? 2 : 3)) st = AIR;              // 地上の層: 通り抜けの入口
                else if (open && story > 0 && in >= 1 && in <= (shoulder ? 2 : 3)) st = outer ? AIR : BRICK;   // 上の層: 奥が煉瓦のくぼみ
                else st = column ? CUT : Noise.rand01(x * 3 + y, z, SEED + 3) < 0.25 ? SANDSTONE : SMOOTH;
            } else {
                // 最上層: 柱型と、1 つおきの小さな窓、上に帯
                boolean window = Math.abs(f) < 0.12 && bi % 2 == 0 && (y == G + 18 || y == G + 19);
                st = y == G + TOP ? CUT : window ? (outer ? AIR : DARK) : column ? CUT : Noise.rand01(x * 3 + y, z, SEED + 4) < 0.2 ? SANDSTONE : SMOOTH;
            }
            set(col, y, st);
        }
        // 天幕の柱の受け(崩れていない所の、柱の上)
        if (top == G + TOP && column) set(col, top + 1, WALL);
    }
}
