package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * カルム荒野の名所 8(P4。発見地点。純関数。依頼者の決定 2026-11-14: 案 A)。
 * 砂岩の大アーチ・砂に埋もれた王の巨像の顔・オアシスの泉・隊商の骨の墓場・塩湖の鏡・風の彫った奇岩群・落ちた星の窪み・崩れた王の水道橋。
 * 形は自作(特定の作品の写しではない)。土台の高さは中心の地面(WorldShape.height)で、初めて描く時に1回だけ測る。
 */
public final class CalmLandmarks {

    public enum Kind { ARCH, FACE, OASIS, BONES, SALT_LAKE, HOODOOS, CRATER, AQUEDUCT }

    /**
     * @param r 描く範囲の半径(木を避ける範囲 = r + 4)
     */
    public record Landmark(String id, Kind kind, int x, int z, int r) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }
    }

    public static final List<Landmark> ALL = List.of(
            new Landmark("sandstone_arch", Kind.ARCH, -1480, -3200, 24),
            new Landmark("buried_face", Kind.FACE, -2150, -3650, 22),
            new Landmark("oasis_spring", Kind.OASIS, -2300, -3560, 22),
            new Landmark("caravan_bones", Kind.BONES, -2250, -3720, 20),
            new Landmark("salt_mirror", Kind.SALT_LAKE, -1010, -4050, 26),
            new Landmark("wind_hoodoos", Kind.HOODOOS, -650, -3880, 24),
            new Landmark("star_crater", Kind.CRATER, -1000, -3930, 26),
            new Landmark("royal_aqueduct", Kind.AQUEDUCT, -1680, -3210, 38));

    /** 大アーチ: 外と内の楕円(横の半径・高さ)、厚さ(南北の半分)。 */
    public static final double ARCH_OA = 13, ARCH_OB = 17, ARCH_IA = 8, ARCH_IB = 12, ARCH_T = 3;
    /** 巨像の顔: 頭の楕円の半径(東西・高さ・南北)、頭の中心の深さ(土台から)。顔は南を向く。 */
    public static final double FACE_RX = 10, FACE_RY = 15, FACE_RZ = 8;
    public static final int FACE_SINK = 1, FACE_EYE_Y = 8, FACE_EYE_U = 4;
    /** 泉: 池の半径・深さ。 */
    public static final double POOL_R = 6.5;
    public static final int POOL_DEPTH = 3;
    /** 骨: 背骨の高さ(土台から)、肋骨の半径、骨の長さ(東西の半分)。 */
    public static final int SPINE_Y = 5, BONE_HALF = 11;
    public static final double RIB_R = 5;
    /** 塩湖: 水の半径。 */
    public static final double SALT_R = 20;
    /** 窪み: 縁の半径・中心の深さ・縁の高さ、星の塊の半径。 */
    public static final double CRATER_R = 16, STAR_R = 4;
    public static final int CRATER_DEPTH = 8, CRATER_RIM = 3;
    /** 水道橋: 東西の半分の長さ、橋の上の高さ(土台から)、柱の間隔、崩れた所(u の範囲)。 */
    public static final int AQ_HALF = 34, AQ_H = 12, AQ_BAY = 8, AQ_GAP0 = -6, AQ_GAP1 = 3;

    private static final int SEED = WorldShape.SEED + 3700;

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = s(Blocks.AIR), WATER = s(Blocks.WATER), SAND = s(Blocks.SAND), SANDSTONE = s(Blocks.SANDSTONE),
            SMOOTH_SS = s(Blocks.SMOOTH_SANDSTONE), CUT_SS = s(Blocks.CUT_SANDSTONE), CHISELED_SS = s(Blocks.CHISELED_SANDSTONE),
            RED_SAND = s(Blocks.RED_SAND), RED_SS = s(Blocks.RED_SANDSTONE), SMOOTH_RED = s(Blocks.SMOOTH_RED_SANDSTONE), CUT_RED = s(Blocks.CUT_RED_SANDSTONE),
            TERRA = s(Blocks.TERRACOTTA), ORANGE_T = s(Blocks.ORANGE_TERRACOTTA), RED_T = s(Blocks.RED_TERRACOTTA), WHITE_T = s(Blocks.WHITE_TERRACOTTA),
            YELLOW_T = s(Blocks.YELLOW_TERRACOTTA), BROWN_T = s(Blocks.BROWN_TERRACOTTA), GOLD = s(Blocks.GOLD_BLOCK), RAW_GOLD = s(Blocks.RAW_GOLD_BLOCK),
            BLACKSTONE = s(Blocks.BLACKSTONE), GRASS = s(Blocks.GRASS_BLOCK), DIRT = s(Blocks.DIRT), SHORT_GRASS = s(Blocks.SHORT_GRASS),
            CANE = s(Blocks.SUGAR_CANE), CLAY = s(Blocks.CLAY), LILY = s(Blocks.LILY_PAD), DEAD_BUSH = s(Blocks.DEAD_BUSH),
            PALM_LOG = s(Blocks.JUNGLE_LOG), PALM_LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            BONE_Y = s(Blocks.BONE_BLOCK), BONE_X = Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            BONE_Z = Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), PLANKS = s(Blocks.SPRUCE_PLANKS),
            FENCE = s(Blocks.SPRUCE_FENCE), BARREL = s(Blocks.BARREL), POT = s(Blocks.DECORATED_POT), WOOL = s(Blocks.WHITE_WOOL),
            CALCITE = s(Blocks.CALCITE), QUARTZ = s(Blocks.SMOOTH_QUARTZ), QUARTZ_PILLAR = s(Blocks.QUARTZ_PILLAR),
            OBSIDIAN = s(Blocks.OBSIDIAN), CRYING = s(Blocks.CRYING_OBSIDIAN), AMETHYST = s(Blocks.AMETHYST_BLOCK), GLOW = s(Blocks.GLOWSTONE),
            TINTED = s(Blocks.TINTED_GLASS), MAGMA = s(Blocks.MAGMA_BLOCK), CLUSTER = s(Blocks.AMETHYST_CLUSTER);

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.SAND, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE,
            Blocks.CHISELED_SANDSTONE, Blocks.RED_SAND, Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.TERRACOTTA,
            Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.GOLD_BLOCK,
            Blocks.RAW_GOLD_BLOCK, Blocks.BLACKSTONE, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.SHORT_GRASS, Blocks.SUGAR_CANE, Blocks.CLAY, Blocks.LILY_PAD,
            Blocks.DEAD_BUSH, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, Blocks.BONE_BLOCK, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.BARREL,
            Blocks.DECORATED_POT, Blocks.WHITE_WOOL, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_PILLAR, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN,
            Blocks.AMETHYST_BLOCK, Blocks.GLOWSTONE, Blocks.TINTED_GLASS, Blocks.MAGMA_BLOCK, Blocks.AMETHYST_CLUSTER);

    private CalmLandmarks() {}

    // ---- 土台の高さ(初めて使う時に測る。WorldShape の初期化の中では呼ばない)

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];

        static {
            for (int i = 0; i < ALL.size(); i++) Y[i] = WorldShape.height(ALL.get(i).x(), ALL.get(i).z());
        }
    }

    /** 名所の土台(地面の一番上のブロック)の高さ。 */
    public static int baseY(Landmark l) {
        return Ground.Y[ALL.indexOf(l)];
    }

    public static Landmark byId(String id) {
        for (Landmark l : ALL) if (l.id().equals(id)) return l;
        return null;
    }

    /** 木を生やさない所。高さを測らない。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Landmark l : ALL) {
            double m = l.r() + 4;
            if (Math.abs(x - l.x()) <= m && Math.abs(z - l.z()) <= m) return true;
        }
        return false;
    }

    /** 名所の発見の中心。 */
    public static int[] center(Landmark l) {
        return new int[] {l.x(), l.z()};
    }

    // ---- 描く

    /** 列 (x, z) に名所を描く。地面の一番上 h。描いた(道・木・草花を足さない)なら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        for (int i = 0; i < ALL.size(); i++) {
            Landmark l = ALL.get(i);
            if (!l.covers(x, z)) continue;
            int b = Ground.Y[i];
            int u = x - l.x(), v = z - l.z();
            return switch (l.kind()) {
                case ARCH -> arch(u, v, x, z, col, h, b);
                case FACE -> face(u, v, x, z, col, h, b);
                case OASIS -> oasis(u, v, x, z, col, h, b);
                case BONES -> bones(u, v, x, z, col, h, b);
                case SALT_LAKE -> saltLake(u, v, x, z, col, h, b);
                case HOODOOS -> hoodoos(u, v, x, z, col, h, b);
                case CRATER -> crater(u, v, x, z, col, h, b);
                case AQUEDUCT -> aqueduct(u, v, x, z, col, h, b);
            };
        }
        return false;
    }

    private static void set(BlockState[] col, int y, BlockState st) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = st;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : AIR;
    }

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    /** 地面を高さ ny へならす(上は空気、一番上は top、間は砂岩)。 */
    private static void level(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = ny + 1; y <= Math.max(h, ny) + 1; y++) set(col, y, AIR);
        for (int y = Math.min(h, ny) - 2; y < ny; y++) set(col, y, y < ny - 3 ? SANDSTONE : SAND);
        set(col, ny, top);
        for (int y = ny + 1; y <= h + 40 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) if (!get(col, y).isAir()) set(col, y, AIR);
    }

    /** 半径 rIn の中は高さ b、rOut まではなめらかに元の地面へ。新しい地面の高さを返す。 */
    private static int flatten(BlockState[] col, int h, int b, double d, double rIn, double rOut, BlockState top) {
        if (d >= rOut) return h;
        double t = d <= rIn ? 0 : (d - rIn) / (rOut - rIn);
        t = t * t * (3 - 2 * t);
        int ny = (int) Math.round(b + (h - b) * t);
        if (ny != h || d <= rIn) level(col, h, ny, top);
        return ny;
    }

    /** 縞の岩(高さで色が変わる。赤い砂岩・テラコッタの帯)。 */
    private static BlockState band(int x, int y, int z, int k) {
        int n = Math.floorMod(y + (int) Math.floor(Noise.fbm(x / 9.0, z / 9.0, 2, SEED + k) * 3), 7);
        return switch (n) {
            case 0, 1 -> RED_SS;
            case 2 -> ORANGE_T;
            case 3 -> SMOOTH_RED;
            case 4 -> WHITE_T;
            case 5 -> TERRA;
            default -> r01(x * 3 + y, z, k + 1) < 0.5 ? RED_SS : CUT_RED;
        };
    }

    // ---- 砂岩の大アーチ(東西にまたがる。下を歩いてくぐれる)

    /** アーチの岩か(u = 東西、y = 土台から、v = 南北)。 */
    public static boolean inArch(double u, double y, double v) {
        if (y < 0) return false;
        double foot = y < 4 ? (4 - y) * 0.6 : 0;   // 足は裾が広い
        double oa = ARCH_OA + foot, out = (u / oa) * (u / oa) + (y / ARCH_OB) * (y / ARCH_OB);
        double in = (u / ARCH_IA) * (u / ARCH_IA) + (y / ARCH_IB) * (y / ARCH_IB);
        double t = ARCH_T - 0.6 * Math.min(1, y / ARCH_OB) + (y < 4 ? (4 - y) * 0.4 : 0);
        return out <= 1 && in > 1 && Math.abs(v) <= t;
    }

    private static boolean arch(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 16, 24, SAND);
        if (d >= 24) return false;
        for (int y = 0; y <= ARCH_OB + 1; y++) {
            double nv = v + (Noise.fbm(x / 4.0, (b + y) / 4.0, 2, SEED + 11) - 0.5) * 1.6;
            if (inArch(u + 0.5, y + 0.5, nv)) set(col, b + y, band(x, b + y, z, 12));
        }
        // 足元の転がった岩
        if (d > 5 && d < 20 && get(col, g + 1).isAir() && r01(x, z, 13) < 0.025) set(col, g + 1, r01(x, z, 14) < 0.5 ? RED_SS : SMOOTH_RED);
        else if (d > 6 && get(col, g + 1).isAir() && r01(x, z, 15) < 0.02) set(col, g + 1, DEAD_BUSH);
        return true;
    }

    // ---- 砂に埋もれた王の巨像の顔(南を向いた顔の上半分。頭に金の冠)

    /** 頭の中か(u, y, v は頭の中心から)。 */
    private static double headN(double u, double y, double v) {
        return (u / FACE_RX) * (u / FACE_RX) + (y / FACE_RY) * (y / FACE_RY) + (v / FACE_RZ) * (v / FACE_RZ);
    }

    /** 目のくぼみ(南の面の 2 つの穴)か。 */
    private static boolean eye(double u, double y, double v) {
        return Math.abs(Math.abs(u) - FACE_EYE_U) <= 1.6 && Math.abs(y - FACE_EYE_Y) <= 1.0 && headN(u, y + FACE_SINK, v) <= 1 && headN(u, y + FACE_SINK, v + 1.6) > 1;
    }

    /** 顔の岩か(y は土台から)。 */
    public static boolean inFace(double u, double y, double v) {
        if (headN(u, y + FACE_SINK, v) <= 1) return !eye(u, y, v);
        // 鼻(南へ突き出す)
        return Math.abs(u) <= 1.1 && y >= 2 && y <= FACE_EYE_Y - 1 && v > 0 && v <= FACE_RZ + 1.6 - (FACE_EYE_Y - 1 - y) * 0.12;
    }

    private static boolean face(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        // 頭の北側は砂の吹き溜まり(頭の後ろへ盛り上がる)
        double dune = v < 0 ? Math.max(0, 3 - Math.hypot(u * 0.7, (v + 6) * 0.8) * 0.3) : 0;
        int g = flatten(col, h, b + (int) Math.round(dune), d, 12, 22, SAND);
        if (d >= 22) return false;
        double cu = u + 0.5, cv = v + 0.5;
        boolean any = false;
        for (int y = -2; y <= FACE_RY - FACE_SINK + 1; y++) {
            double cy = y + 0.5;
            if (inFace(cu, cy, cv)) {
                double r = r01(x * 7 + y, z, 21);
                // 風化した石(古い王の像。砂より濃い色の筋)
                BlockState st = r < 0.4 ? SMOOTH_SS : r < 0.6 ? CUT_SS : r < 0.82 ? TERRA : YELLOW_T;
                if (eye(cu, cy, cv + 1)) st = BLACKSTONE;   // 目の奥は暗い
                // 冠の帯
                double hy = cy + FACE_SINK;
                if (hy > FACE_RY * 0.68 && hy < FACE_RY * 0.8) st = r < 0.7 ? GOLD : RAW_GOLD;
                set(col, b + y, st);
                any = true;
            } else if (eye(cu, cy, cv)) {
                set(col, b + y, AIR);   // 目の穴
            }
        }
        // 冠の突起(頭の上の輪の 5 か所)
        double a = Math.atan2(cv, cu);
        double ring = Math.hypot(cu / FACE_RX, cv / FACE_RZ);
        if (ring > 0.45 && ring < 0.78) {
            for (int k = 0; k < 5; k++) {
                double ak = -Math.PI / 2 + k * Math.PI * 2 / 5;
                double da = Math.abs(Math.atan2(Math.sin(a - ak), Math.cos(a - ak)));
                if (da < 0.2) {
                    int top = topOf(col, b);
                    for (int y = 1; y <= 3; y++) set(col, top + y, y == 3 ? RAW_GOLD : GOLD);
                }
            }
        }
        if (!any && get(col, g + 1).isAir() && r01(x, z, 22) < 0.02) set(col, g + 1, DEAD_BUSH);
        return true;
    }

    private static int topOf(BlockState[] col, int b) {
        for (int y = b + 24; y > b - 4; y--) if (!get(col, y).isAir()) return y;
        return b;
    }

    // ---- オアシスの泉(池と椰子と草)

    /** 椰子 5 本: 中心からの角度と距離、幹の高さ、傾き。 */
    private static final double[][] PALMS = {{0.3, 10.5, 7, 1}, {1.6, 11, 8, -1}, {2.7, 10, 6, 1}, {3.9, 11.5, 7, -1}, {5.1, 10.5, 8, 1}};

    private static boolean oasis(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 14, 22, SAND);
        if (d >= 22) return false;
        double pr = POOL_R + (Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 31) - 0.5) * 1.6;
        if (d < pr) {
            for (int y = b - POOL_DEPTH + 1; y <= b; y++) set(col, y, WATER);
            set(col, b - POOL_DEPTH, r01(x, z, 32) < 0.5 ? CLAY : SAND);
            for (int y = b + 1; y <= b + 4; y++) set(col, y, AIR);
            if (d > 2 && r01(x, z, 33) < 0.06) set(col, b + 1, LILY);
        } else if (d < pr + 3.5) {
            set(col, g, GRASS);
            set(col, g - 1, DIRT);
            double r = r01(x, z, 34);
            if (d < pr + 1.2 && r < 0.3) for (int y = 1; y <= 2 + (int) (r01(x, z, 35) * 2); y++) set(col, g + y, CANE);
            else if (r < 0.5) set(col, g + 1, SHORT_GRASS);
        } else if (d < pr + 6 && r01(x, z, 36) < 0.3) {
            set(col, g, GRASS);
        }
        for (double[] p : PALMS) palm(u, v, col, b, p);
        return true;
    }

    /** 椰子(根元は泉の外の輪、幹は泉の方へ傾く。上に葉を 8 方向へ)。 */
    private static void palm(int u, int v, BlockState[] col, int b, double[] p) {
        double bu = Math.cos(p[0]) * p[1], bv = Math.sin(p[0]) * p[1];
        int hgt = (int) p[2];
        // 傾きは泉の方へ(幹の上ほど大きく、最大 2 ブロック)
        double tu = -Math.cos(p[0]), tv = -Math.sin(p[0]);
        int ttu = 0, ttv = 0;
        for (int y = 1; y <= hgt; y++) {
            double lean = 2.0 * (y / (double) hgt) * (y / (double) hgt);
            int su = (int) Math.floor(bu + tu * lean), sv = (int) Math.floor(bv + tv * lean);
            if (su == u && sv == v) set(col, b + y, PALM_LOG);
            ttu = su;
            ttv = sv;
        }
        int top = b + hgt;
        // 葉: 頂の 8 方向へ長さ 3〜4、先が下がる
        if (u == ttu && v == ttv) set(col, top + 1, PALM_LEAVES);
        for (int k = 0; k < 8; k++) {
            int du = k == 0 || k == 1 || k == 7 ? 1 : k == 3 || k == 4 || k == 5 ? -1 : 0;
            int dv = k == 1 || k == 2 || k == 3 ? 1 : k == 5 || k == 6 || k == 7 ? -1 : 0;
            int len = (du != 0 && dv != 0) ? 3 : 4;
            for (int s = 1; s <= len; s++) {
                if (ttu + du * s == u && ttv + dv * s == v) set(col, top + (s >= len - 1 ? 0 : 1) - (s == len ? 1 : 0), PALM_LEAVES);
            }
        }
    }

    // ---- 隊商の骨の墓場(大きな獣の骨と、壊れた荷車)

    /** 骨か(u = 東西、y = 土台から、v = 南北)。背骨・肋骨・頭の骨。 */
    public static boolean inBones(int u, int y, int v) {
        // 背骨(東西)
        if (Math.abs(u) <= BONE_HALF && v == 0 && y == SPINE_Y) return true;
        // 肋骨(背骨から南北へ半円)
        if (Math.floorMod(u, 3) == 0 && Math.abs(u) <= BONE_HALF - 2 && y >= 1) {
            double rr = RIB_R - Math.abs(u) * 0.12;
            if (Math.abs(Math.hypot(v, y - 0.0) - rr) < 0.55 && y <= SPINE_Y) return true;
        }
        // 頭の骨(東の端)と角
        double hu = u - (BONE_HALF + 2), hy = y - 3.5;
        if (hu * hu / 6.0 + hy * hy / 3.5 + v * v / 4.0 <= 1) return true;
        return (u == BONE_HALF + 2 && Math.abs(v) == 2 && y >= 5 && y <= 7) || (u == BONE_HALF + 3 && Math.abs(v) == 3 && y == 7);
    }

    private static boolean bones(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 14, 20, d < 12 ? RED_SAND : SAND);
        if (d >= 20) return false;
        for (int y = 1; y <= 8; y++) if (inBones(u, y, v)) set(col, b + y, y == SPINE_Y && v == 0 && Math.abs(u) <= BONE_HALF ? BONE_X : y == SPINE_Y ? BONE_Z : BONE_Y);
        // 壊れた荷車 3 つ(板の台・柵の車輪・樽と壺と布)
        int[][] carts = {{-6, 9}, {7, -10}, {-12, -7}};
        for (int[] c : carts) {
            int cu = u - c[0], cv = v - c[1];
            if (Math.abs(cu) <= 2 && Math.abs(cv) <= 1) {
                set(col, b + 1, (cu + cv) % 3 == 0 ? AIR : PLANKS);
                if (cu == 0 && cv == 0) set(col, b + 2, BARREL);
                else if (cu == 1 && cv == -1) set(col, b + 2, POT);
                else if (cu == -1 && cv == 1) set(col, b + 2, WOOL);
            } else if (Math.abs(cu) == 1 && Math.abs(cv) == 2) set(col, b + 1, FENCE);
        }
        // 散らばる壺と枯れ草
        if (get(col, g + 1).isAir() && d > 4) {
            double r = r01(x, z, 41);
            if (r < 0.012) set(col, g + 1, POT);
            else if (r < 0.04) set(col, g + 1, DEAD_BUSH);
            else if (r < 0.05) set(col, g + 1, BONE_Y);
        }
        return true;
    }

    // ---- 塩湖の鏡(浅い水と塩の殻の網目。空を映す)

    /** 塩の殻(網目の筋)か。 */
    public static boolean saltCrust(int x, int z) {
        double n = Noise.fbm(x / 7.0, z / 7.0, 2, SEED + 51);
        return Math.abs(n - 0.5) < 0.035;
    }

    private static boolean saltLake(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 22, 26, CALCITE);
        if (d >= 26) return false;
        double rr = SALT_R + (Noise.fbm(u / 6.0, v / 6.0, 2, SEED + 52) - 0.5) * 3;
        if (d < rr) {
            set(col, b - 1, r01(x, z, 53) < 0.6 ? CALCITE : QUARTZ);
            // 殻の網目と、東西の殻の道・真ん中の小島(歩いて真ん中まで行ける)
            if (saltCrust(x, z) || Math.abs(v) <= 1 || d < 3) set(col, b, r01(x, z, 54) < 0.5 ? CALCITE : QUARTZ);
            else set(col, b, WATER);
            for (int y = b + 1; y <= b + 4; y++) set(col, y, AIR);
            // 塩の結晶の柱
            if (r01(x, z, 55) < 0.006) for (int y = 0; y <= 1 + (int) (r01(x, z, 56) * 3); y++) set(col, b + y, QUARTZ_PILLAR);
        } else {
            set(col, g, r01(x, z, 57) < 0.5 ? CALCITE : WHITE_T);
        }
        return true;
    }

    // ---- 風の彫った奇岩群(縞の岩の柱。細い首の上に硬い岩の帽子)

    /** 柱 8 本: 中心からの (u, v)、太さ、高さ。 */
    private static final double[][] SPIRES = {{-12, -8, 3.2, 18}, {-3, -15, 2.6, 13}, {9, -11, 3.4, 21}, {15, 0, 2.8, 15}, {8, 10, 3.0, 17},
            {-4, 13, 2.5, 11}, {-15, 5, 3.0, 19}, {1, 1, 2.2, 10}};

    /** 奇岩の岩か(y は土台から)。番号(無ければ -1)。 */
    public static int spireAt(double u, double y, double v) {
        for (int i = 0; i < SPIRES.length; i++) {
            double[] s = SPIRES[i];
            double top = s[3], d = Math.hypot(u - s[0], v - s[1]);
            if (y < 0 || y > top + 1.5) continue;
            double t = y / top;
            // 根元は太く、上へ細く、首の上で帽子が張り出す
            double r = s[2] * (1.15 - 0.55 * t) + (y < 2 ? (2 - y) * 0.5 : 0);
            if (y > top - 1) r = s[2] * 1.05;
            if (d <= r) return i;
        }
        return -1;
    }

    private static boolean hoodoos(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 18, 24, RED_SAND);
        if (d >= 24) return false;
        for (int y = 0; y <= 23; y++) {
            int k = spireAt(u + 0.5, y + 0.5, v + 0.5);
            if (k < 0) continue;
            double top = SPIRES[k][3];
            set(col, b + y, y + 0.5 > top - 1 ? (r01(x, z, 61) < 0.5 ? BROWN_T : SMOOTH_SS) : band(x, b + y, z, 62));
        }
        if (get(col, g + 1).isAir() && r01(x, z, 63) < 0.02) set(col, g + 1, DEAD_BUSH);
        return true;
    }

    // ---- 落ちた星の窪み(丸い窪みと盛り上がった縁、真ん中に光る星の塊)

    /** 窪みの地面の高さ(土台から)。 */
    public static int craterFloor(double d) {
        if (d < CRATER_R) return (int) Math.round(-CRATER_DEPTH * (1 - (d / CRATER_R) * (d / CRATER_R)));
        if (d < CRATER_R + 6) return (int) Math.round(CRATER_RIM * Math.max(0, 1 - Math.abs(d - CRATER_R - 1) / 5));
        return 0;
    }

    private static boolean crater(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        if (d >= 26) return false;
        int g = flatten(col, h, b + craterFloor(d), d, 22, 26, SAND);
        // 窪みの床: 溶けた砂(色ガラス)と黒い筋
        double a = Math.atan2(v, u);
        boolean streak = Math.abs(Math.sin(a * 7 + 0.4)) < 0.12 && d < CRATER_R + 2;
        if (d < CRATER_R) {
            set(col, g, d < 6 ? OBSIDIAN : streak ? BLACKSTONE : r01(x, z, 71) < 0.3 ? TINTED : SMOOTH_SS);
            if (d > 6 && d < 10 && r01(x, z, 72) < 0.04) set(col, g, MAGMA);
        } else if (streak) set(col, g, BLACKSTONE);
        // 星の塊(真ん中、半分埋もれた球)
        int fy = b - CRATER_DEPTH;
        for (int y = -1; y <= STAR_R + 1; y++) {
            double sd = Math.sqrt(u * u + (y - 0.5) * (y - 0.5) + v * v);
            double wob = STAR_R + (Noise.fbm(u / 1.5, (y + v) / 1.5, 2, SEED + 73) - 0.5) * 1.4;
            if (sd <= wob) {
                double r = r01(x * 5 + y, z, 74);
                set(col, fy + y, r < 0.35 ? CRYING : r < 0.6 ? AMETHYST : r < 0.75 ? GLOW : OBSIDIAN);
            } else if (sd <= wob + 1 && y >= 1 && get(col, fy + y - 1).is(Blocks.AMETHYST_BLOCK) && get(col, fy + y).isAir()) {
                set(col, fy + y, CLUSTER);
            }
        }
        return true;
    }

    // ---- 崩れた王の水道橋(東西に並ぶ柱と弧。真ん中が崩れて瓦礫)

    /** 水道橋の石か(u = 東西、y = 土台から、v = 南北)。 */
    public static boolean inAqueduct(int u, int y, int v) {
        if (Math.abs(u) > AQ_HALF || Math.abs(v) > 2) return false;
        // 崩れた所(柱の根元だけ残る)と、東の端の欠け
        boolean gap = u >= AQ_GAP0 && u <= AQ_GAP1;
        int crumble = u > AQ_HALF - 8 ? (u - (AQ_HALF - 8)) * 2 : 0;
        if (gap && y > 3) return false;
        if (y > AQ_H + 1 - crumble) return false;
        int w = Math.floorMod(u + AQ_HALF, AQ_BAY);
        boolean pier = w <= 2;
        if (y > AQ_H) return Math.abs(v) == 2;     // 水路の縁(低い壁)
        if (y == AQ_H) return true;                // 水路の底
        if (pier) return Math.abs(v) <= 2;
        // 弧の開き: 柱と柱の間(幅 5)の上を半円で閉じる
        double open = AQ_H - 4 + Math.sqrt(Math.max(0, 6.25 - (w - 5) * (w - 5)));
        return y > open && Math.abs(v) <= 2;
    }

    private static boolean aqueduct(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        if (Math.abs(v) > 8) return false;
        boolean any = false;
        // 柱は地面の中まで(地面が土台より低い所も浮かせない)
        int w = Math.floorMod(u + AQ_HALF, AQ_BAY);
        if (Math.abs(u) <= AQ_HALF && Math.abs(v) <= 2 && w <= 2) for (int y = Math.min(h, b) - 2; y <= b; y++) set(col, y, CUT_SS);
        for (int y = 1; y <= AQ_H + 1; y++) {
            if (!inAqueduct(u, y, v)) continue;
            double r = r01(x * 3 + y, z, 81);
            set(col, b + y, y == AQ_H ? SMOOTH_SS : w <= 2 && y <= 2 ? CHISELED_SS : r < 0.5 ? CUT_SS : r < 0.8 ? SANDSTONE : SMOOTH_SS);
            any = true;
        }
        // 水路の中は乾いた砂
        if (Math.abs(u) <= AQ_HALF && Math.abs(v) <= 1 && !(u >= AQ_GAP0 && u <= AQ_GAP1) && inAqueduct(u, AQ_H, v) && r01(x, z, 82) < 0.5)
            set(col, b + AQ_H + 1, SAND);
        // 崩れた所の下の瓦礫
        if (u >= AQ_GAP0 - 3 && u <= AQ_GAP1 + 3 && Math.abs(v) <= 6 && get(col, h + 1).isAir() && r01(x, z, 83) < 0.35) {
            set(col, h + 1, r01(x, z, 84) < 0.5 ? CUT_SS : SANDSTONE);
            if (r01(x, z, 85) < 0.25) set(col, h + 2, SANDSTONE);
            any = true;
        }
        return any;
    }
}
