package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の名所 8(P4。発見地点。純関数。依頼者の決定 2026-11-13)。
 * 大滝と虹の淵・倒れた古木の橋・苔むした巨人の像・環状列石・千年桜・精霊の泉・巨大な茸の環・古い見張り塔の廃墟。
 * 形は自作(特定の作品の写しではない)。土台の高さは中心の地面(WorldShape.height)で、初めて描く時に1回だけ測る。
 * 滝の岩山の南の面の東に「滝裏の洞」(EldaCaves)の入口がある。
 */
public final class EldaLandmarks {

    public enum Kind { FALLS, LOG_BRIDGE, GIANT, STONES, SAKURA, SPRING, SHROOM_RING, TOWER }

    /**
     * @param r 描く範囲の半径(木を避ける範囲 = r + 4)
     */
    public record Landmark(String id, Kind kind, int x, int z, int r) {
        public boolean covers(int px, int pz) {
            return Math.abs(px - x) <= r && Math.abs(pz - z) <= r;
        }
    }

    public static final Landmark GREAT_FALLS = new Landmark("great_falls", Kind.FALLS, -1760, -2575, 30);
    public static final Landmark FALLEN_GIANT = new Landmark("fallen_giant", Kind.LOG_BRIDGE, -1160, -2000, 0);
    public static final List<Landmark> ALL = List.of(
            GREAT_FALLS,
            FALLEN_GIANT,
            new Landmark("giant_head", Kind.GIANT, -1980, -2280, 20),
            new Landmark("standing_stones", Kind.STONES, -1980, -1080, 22),
            new Landmark("elder_cherry", Kind.SAKURA, -1700, -1440, 20),
            new Landmark("spirit_spring", Kind.SPRING, -1600, -2250, 18),
            new Landmark("fairy_ring", Kind.SHROOM_RING, -1140, -1310, 22),
            new Landmark("old_watchtower", Kind.TOWER, -1040, -2220, 16));

    /** 倒れた古木: 川を探す x の範囲(中心から)と、川の両岸から延ばす長さ、幹の半径。 */
    public static final int BRIDGE_SCAN = 150, BRIDGE_OVER = 10;
    public static final double LOG_R = 2.4;
    /** 滝: 岩山の南の面の z(中心から)、滝の x(中心から)、淵の中心(中心から)と半径、岩山の高さ。 */
    public static final int FACE = 11, FALL_X0 = -3, FALL_X1 = -1, POOL_U = -2, POOL_V = 18, CRAG_TOP = 24;
    public static final double POOL_R = 6.5;
    /** 見張り塔: 外の半径・壁の厚さ・上の床の高さ(土台から)・1 周で上る高さ(半ブロックの数)。 */
    public static final double TOWER_R = 4.5;
    public static final int TOWER_FLOOR = 15, TOWER_TURN = 24;

    private static final int SEED = WorldShape.SEED + 3100;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            ANDESITE = Blocks.ANDESITE.defaultBlockState(), MOSSY_COBBLE = Blocks.MOSSY_COBBLESTONE.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(),
            GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(),
            MOSS_CARPET = Blocks.MOSS_CARPET.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(),
            FERN = Blocks.FERN.defaultBlockState(), SHORT_GRASS = Blocks.SHORT_GRASS.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(),
            BRICKS = Blocks.STONE_BRICKS.defaultBlockState(), MOSSY_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(),
            CRACKED_BRICKS = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), SMOOTH = Blocks.SMOOTH_STONE.defaultBlockState(),
            SHROOMLIGHT = Blocks.SHROOMLIGHT.defaultBlockState(), CHERRY_LOG = Blocks.CHERRY_LOG.defaultBlockState(), CHERRY_WOOD = Blocks.CHERRY_WOOD.defaultBlockState(),
            CHERRY_LEAVES = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), PETALS = Blocks.PINK_PETALS.defaultBlockState(),
            CALCITE = Blocks.CALCITE.defaultBlockState(), DIORITE = Blocks.POLISHED_DIORITE.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(),
            FROG_VERDANT = Blocks.VERDANT_FROGLIGHT.defaultBlockState(), FROG_PEARL = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(),
            LILY = Blocks.LILY_PAD.defaultBlockState(), LILY_VALLEY = Blocks.LILY_OF_THE_VALLEY.defaultBlockState(), ORCHID = Blocks.BLUE_ORCHID.defaultBlockState(),
            ALLIUM = Blocks.ALLIUM.defaultBlockState(), MYCELIUM = Blocks.MYCELIUM.defaultBlockState(), PODZOL = Blocks.PODZOL.defaultBlockState(),
            STEM = Blocks.MUSHROOM_STEM.defaultBlockState(), RED_CAP = Blocks.RED_MUSHROOM_BLOCK.defaultBlockState(), BROWN_CAP = Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState(),
            RED_SHROOM = Blocks.RED_MUSHROOM.defaultBlockState(), BROWN_SHROOM = Blocks.BROWN_MUSHROOM.defaultBlockState(),
            WALL = Blocks.STONE_BRICK_WALL.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState(), BARRIER = Blocks.BARRIER.defaultBlockState(),
            SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), ROOTED = Blocks.ROOTED_DIRT.defaultBlockState(),
            LOG_X = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), LOG_Z = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z),
            DARK_WOOD = Blocks.DARK_OAK_WOOD.defaultBlockState(), SEA_PICKLE = Blocks.SEA_PICKLE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.SeaPickleBlock.PICKLES, 4).setValue(net.minecraft.world.level.block.SeaPickleBlock.WATERLOGGED, true);
    private static final BlockState[] RAINBOW = {Blocks.RED_STAINED_GLASS.defaultBlockState(), Blocks.ORANGE_STAINED_GLASS.defaultBlockState(),
            Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), Blocks.LIME_STAINED_GLASS.defaultBlockState(), Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(),
            Blocks.PURPLE_STAINED_GLASS.defaultBlockState()};

    /** 作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.GRASS_BLOCK, Blocks.DIRT,
            Blocks.MOSS_BLOCK, Blocks.MOSS_CARPET, Blocks.GRAVEL, Blocks.CLAY, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.TUFF, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.SHROOMLIGHT, Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD,
            Blocks.CHERRY_LEAVES, Blocks.PINK_PETALS, Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.SAND, Blocks.VERDANT_FROGLIGHT, Blocks.PEARLESCENT_FROGLIGHT,
            Blocks.LILY_PAD, Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.ALLIUM, Blocks.MYCELIUM, Blocks.PODZOL, Blocks.MUSHROOM_STEM,
            Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.STONE_BRICK_WALL, Blocks.LANTERN,
            Blocks.BARRIER, Blocks.STONE_BRICK_SLAB, Blocks.ROOTED_DIRT, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.SEA_PICKLE, Blocks.VINE, Blocks.WATER,
            Blocks.RED_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS, Blocks.LIME_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS,
            Blocks.PURPLE_STAINED_GLASS);

    private EldaLandmarks() {}

    // ---- 土台の高さ(初めて使う時に測る。WorldShape の初期化の中では呼ばない)

    private static final class Ground {
        static final int[] Y = new int[ALL.size()];
        /** 倒れた古木: 川の西の岸・東の岸の x、幹の中心の高さ。 */
        static final int BRIDGE_X0, BRIDGE_X1, BRIDGE_Y;

        static {
            for (int i = 0; i < ALL.size(); i++) Y[i] = WorldShape.height(ALL.get(i).x(), ALL.get(i).z());
            int z = FALLEN_GIANT.z(), cx = FALLEN_GIANT.x(), w0 = Integer.MAX_VALUE, w1 = Integer.MIN_VALUE;
            // 中心に一番近い水の列から、東西へ水の続く所まで
            int seed = Integer.MIN_VALUE;
            for (int d = 0; d <= BRIDGE_SCAN && seed == Integer.MIN_VALUE; d++) {
                if (WorldShape.height(cx - d, z) < WorldShape.SEA) seed = cx - d;
                else if (WorldShape.height(cx + d, z) < WorldShape.SEA) seed = cx + d;
            }
            if (seed == Integer.MIN_VALUE) seed = cx;
            w0 = seed;
            while (w0 - 1 > cx - BRIDGE_SCAN && WorldShape.height(w0 - 1, z) < WorldShape.SEA) w0--;
            w1 = seed;
            while (w1 + 1 < cx + BRIDGE_SCAN && WorldShape.height(w1 + 1, z) < WorldShape.SEA) w1++;
            BRIDGE_X0 = w0 - BRIDGE_OVER;
            BRIDGE_X1 = w1 + BRIDGE_OVER;
            int ga = WorldShape.height(w0 - 3, z), gb = WorldShape.height(w1 + 3, z);
            BRIDGE_Y = Math.max(WorldShape.SEA - 1, Math.min(ga, gb) - 2);
        }
    }

    /** 名所の土台(地面の一番上のブロック)の高さ。 */
    public static int baseY(Landmark l) {
        return Ground.Y[ALL.indexOf(l)];
    }

    /** 倒れた古木の西の端・東の端の x と、幹の中心の高さ。 */
    public static int[] bridge() {
        return new int[] {Ground.BRIDGE_X0, Ground.BRIDGE_X1, Ground.BRIDGE_Y};
    }

    /** 倒れた古木の範囲か(東西は川の幅で決まる)。 */
    private static boolean onBridgeBox(int x, int z) {
        return Math.abs(z - FALLEN_GIANT.z()) <= 6 && x >= FALLEN_GIANT.x() - BRIDGE_SCAN - BRIDGE_OVER && x <= FALLEN_GIANT.x() + BRIDGE_SCAN + BRIDGE_OVER;
    }

    /** 木を生やさない所(名所の周り)。WorldLayout.clearOfTrees から呼ぶ(高さを測らない)。 */
    public static boolean clearOfTrees(double x, double z) {
        for (Landmark l : ALL) {
            if (l.kind() == Kind.LOG_BRIDGE) continue;
            double m = l.r() + 4;
            if (Math.abs(x - l.x()) <= m && Math.abs(z - l.z()) <= m) return true;
        }
        return false;
    }

    /** 名所の発見の中心(倒れた古木は川の上の真ん中)。 */
    public static int[] center(Landmark l) {
        if (l.kind() == Kind.LOG_BRIDGE) return new int[] {(Ground.BRIDGE_X0 + Ground.BRIDGE_X1) / 2, l.z()};
        return new int[] {l.x(), l.z()};
    }

    // ---- 描く

    /** 列 (x, z) に名所を描く。地面の一番上 h。描いた(木と草花を足さない)なら true。 */
    public static boolean overlay(int x, int z, BlockState[] col, int h) {
        if (onBridgeBox(x, z) && bridge(x, z, col)) return true;
        for (int i = 0; i < ALL.size(); i++) {
            Landmark l = ALL.get(i);
            if (l.kind() == Kind.LOG_BRIDGE || !l.covers(x, z)) continue;
            int b = Ground.Y[i];
            int u = x - l.x(), v = z - l.z();
            switch (l.kind()) {
                case FALLS -> falls(u, v, x, z, col, h, b);
                case GIANT -> giant(u, v, x, z, col, h, b);
                case STONES -> stones(u, v, x, z, col, h, b);
                case SAKURA -> sakura(u, v, x, z, col, h, b);
                case SPRING -> spring(u, v, x, z, col, h, b);
                case SHROOM_RING -> ring(u, v, x, z, col, h, b);
                case TOWER -> tower(u, v, x, z, col, h, b);
                default -> { }
            }
            return true;
        }
        return false;
    }

    private static void set(BlockState[] col, int y, BlockState s) {
        int i = y - WorldShape.MIN_Y;
        if (i >= 0 && i < col.length) col[i] = s;
    }

    private static BlockState get(BlockState[] col, int y) {
        int i = y - WorldShape.MIN_Y;
        return i >= 0 && i < col.length ? col[i] : AIR;
    }

    /** 地面を高さ ny へならす(上は空気、一番上は top、間は土)。 */
    private static void level(BlockState[] col, int h, int ny, BlockState top) {
        for (int y = ny + 1; y <= Math.max(h, ny) + 1; y++) set(col, y, AIR);
        for (int y = Math.min(h, ny) - 2; y < ny; y++) set(col, y, y < ny - 3 ? STONE : DIRT);
        set(col, ny, top);
        for (int y = ny + 1; y <= h + 40 && y < WorldShape.MIN_Y + WorldShape.HEIGHT; y++) {
            BlockState s = get(col, y);
            if (!s.isAir()) set(col, y, AIR);
        }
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

    private static double r01(int x, int z, int k) {
        return Noise.rand01(x, z, SEED + k);
    }

    /** 草花(なにも無い草の上だけ)。 */
    private static void flora(BlockState[] col, int g, int x, int z, double p) {
        if (!get(col, g + 1).isAir() || !get(col, g).is(Blocks.GRASS_BLOCK)) return;
        double r = r01(x, z, 7);
        if (r < p * 0.5) set(col, g + 1, SHORT_GRASS);
        else if (r < p) set(col, g + 1, FERN);
    }

    // ---- 大滝と虹の淵

    /** 岩山の高さ(土台から。0 なら岩山なし)。南の面は切り立つ。 */
    public static int cragHeight(int u, int v) {
        if (v > FACE || v < -16) return 0;
        double side = Math.max(0, (Math.abs(u) - 9) / 6.0), back = Math.max(0, (-v - 6) / 10.0);
        double fall = Math.max(side, back);
        if (fall >= 1) return 0;
        double n = Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 11);
        int top = (int) Math.round((CRAG_TOP - 3 + n * 6) * (1 - fall * fall));
        return Math.max(0, top);
    }

    private static void falls(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v - 6);
        int g = flatten(col, h, b, d, 22, 30, GRASS);
        if (d >= 22) return;
        double pd = Math.hypot(u - POOL_U, v - POOL_V), pr = POOL_R + (Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 13) - 0.5) * 2;
        int crag = cragHeight(u, v);
        boolean fallCol = u >= FALL_X0 && u <= FALL_X1;
        if (crag > 0) {
            for (int y = b + 1; y <= b + crag; y++) {
                double r = r01(x * 7 + y, z, 21);
                set(col, y, r < 0.25 ? MOSSY_COBBLE : r < 0.45 ? ANDESITE : r < 0.55 ? TUFF : STONE);
            }
            int top = b + crag;
            if (r01(x, z, 22) < 0.5) set(col, top, MOSS);
            // 上の流れ(滝の源)
            if (fallCol && v <= FACE && v >= -6) {
                set(col, top, WATER);
                set(col, top - 1, WATER);
                set(col, top - 2, GRAVEL);
            }
            return;
        }
        // 滝の水の幕(面の前の列)
        if (fallCol && v == FACE + 1) {
            int top = b + cragHeight(u, FACE);
            for (int y = b - 2; y <= top; y++) set(col, y, WATER);
            set(col, b - 3, GRAVEL);
            return;
        }
        if (pd <= pr) {
            for (int y = b - 3; y <= b; y++) set(col, y, WATER);
            set(col, b - 4, r01(x, z, 23) < 0.5 ? CLAY : GRAVEL);
            if (r01(x, z, 24) < 0.05 && pd > 2.5) set(col, b + 1, LILY);
        } else if (pd <= pr + 1.6) {
            set(col, g, r01(x, z, 25) < 0.5 ? MOSSY_COBBLE : GRAVEL);
        } else {
            if (r01(x, z, 26) < 0.3) set(col, g, MOSS);
            flora(col, g, x, z, 0.35);
        }
        // 虹(淵の上の面に、半透明の色の帯)
        if (v == POOL_V + 1) {
            for (int y = b + 1; y <= b + 16; y++) {
                double rho = Math.hypot(u - POOL_U, y - (b - 1));
                if (rho >= 9 && rho < 9 + RAINBOW.length && get(col, y).isAir()) set(col, y, RAINBOW[(int) (rho - 9)]);
            }
        }
    }

    // ---- 倒れた古木の橋

    private static boolean bridge(int x, int z, BlockState[] col) {
        int x0 = Ground.BRIDGE_X0, x1 = Ground.BRIDGE_X1, yc = Ground.BRIDGE_Y;
        if (x < x0 - 3 || x > x1 + 3) return false;
        int dz = z - FALLEN_GIANT.z();
        boolean any = false;
        // 端は少し細く、地面に埋まる
        double taper = x < x0 ? LOG_R - (x0 - x) * 0.5 : x > x1 ? LOG_R - (x - x1) * 0.5 : LOG_R;
        for (int y = yc - 3; y <= yc + 3; y++) {
            double dy = y - yc;
            double rr = dz * dz + dy * dy;
            if (rr <= taper * taper) {
                boolean bark = rr > (taper - 1) * (taper - 1);
                BlockState s = bark ? DARK_WOOD : LOG_X;
                if (dy >= 1.5 && r01(x, z * 3 + y, 31) < 0.45) s = MOSS;
                set(col, y, s);
                any = true;
            }
        }
        if (any) {
            int top = yc + (int) Math.floor(Math.sqrt(Math.max(0, taper * taper - dz * dz)));
            if (get(col, top + 1).isAir()) {
                double r = r01(x, z, 32);
                if (r < 0.25) set(col, top + 1, MOSS_CARPET);
                else if (r < 0.29 && Math.abs(dz) >= 1) set(col, top + 1, r < 0.27 ? RED_SHROOM : BROWN_SHROOM);
            }
            for (int y = top + 2; y <= top + 4; y++) if (!get(col, y).isAir() && !get(col, y).is(Blocks.WATER)) set(col, y, AIR);
        }
        // 枝の折れ残り(横へ)
        if (!any && Math.abs(dz) <= 5 && Math.floorMod(x, 13) == 4 && x > x0 + 2 && x < x1 - 2) {
            set(col, yc + 1, dz > 0 ? LOG_Z : LOG_Z);
            any = true;
        }
        return any;
    }

    // ---- 苔むした巨人の像

    /** 頭(南を向く)の中か。u, v は中心から、y は土台から。 */
    static boolean inHead(double u, double y, double v) {
        double q = (u / 6.5) * (u / 6.5) + ((y - 5) / 9.0) * ((y - 5) / 9.0) + (v / 6.0) * (v / 6.0);
        if (q > 1) {
            // 鼻と眉
            if (Math.abs(u) <= 0.5 && v >= 5.4 && v <= 6.6 && y >= 5 && y <= 7) return true;
            return Math.abs(u) <= 4 && v >= 5.0 && v <= 6.3 && y >= 9.5 && y <= 10.4;
        }
        // 目のくぼみと口
        if (v >= 4.0 && y >= 7.5 && y <= 8.9 && Math.abs(Math.abs(u) - 2.4) <= 1.0) return false;
        return !(v >= 4.6 && y >= 3.0 && y <= 3.9 && Math.abs(u) <= 2.6);
    }

    /** 手(頭の東。地面から突き出た指)。 */
    static boolean inHand(int u, int y, int v) {
        int hu = u - 10, hv = v - 3;
        if (y == 1 && hu >= -2 && hu <= 2 && hv >= -1 && hv <= 1) return true;           // 手のひら
        if (hu == -3 && hv == 0 && y >= 1 && y <= 3) return true;                          // 親指
        if ((hu == -2 || hu == 0 || hu == 2) && hv == 0 && y >= 2) {
            int len = hu == 0 ? 6 : 5;
            return y <= len - 1 || (y == len && hv == 0);
        }
        if (hu == 1 && hv == 0 && y >= 2 && y <= 4) return true;
        return (hu == -2 || hu == 0 || hu == 2) && hv == 1 && y == (hu == 0 ? 6 : 5);        // 指先は前へ曲がる
    }

    private static void giant(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 14, 20, GRASS);
        if (d >= 14) return;
        boolean solid = false;
        for (int y = 0; y <= 15; y++) {
            if (inHead(u, y, v) || inHand(u, y, v)) {
                double r = r01(x * 5 + y, z, 41);
                BlockState s = r < 0.35 ? MOSSY_BRICKS : r < 0.55 ? CRACKED_BRICKS : r < 0.7 ? ANDESITE : BRICKS;
                if (y >= 11 && r01(x, z, 42) < 0.7) s = MOSS;
                set(col, b + y, s);
                solid = true;
            } else if (y >= 1) {
                // 目の奥は淡く光る
                if (v >= 3.0 && v < 4.0 && y >= 7.5 && y <= 8.9 && Math.abs(Math.abs(u) - 2.4) <= 1.0) set(col, b + y, SHROOMLIGHT);
                else if (vineFace(u, y, v) != null) set(col, b + y, vine(vineFace(u, y, v), x, z, y));
            }
        }
        if (!solid) {
            if (r01(x, z, 43) < 0.35) set(col, g, MOSS);
            flora(col, g, x, z, 0.3);
        }
    }

    /** 頭の横に蔦をはわせる向き(無ければ null)。 */
    private static Direction vineFace(int u, int y, int v) {
        if (y < 2 || y > 13) return null;
        if (inHead(u + 1, y, v) && u < 0) return Direction.EAST;
        if (inHead(u - 1, y, v) && u > 0) return Direction.WEST;
        if (inHead(u, y, v + 1) && v < 0) return Direction.SOUTH;
        return null;
    }

    private static BlockState vine(Direction d, int x, int z, int y) {
        if (r01(x * 3 + y, z, 44) > 0.25) return AIR;
        return Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d), true);
    }

    // ---- 環状列石

    /** 立ち石の番号(無ければ -1)。u, v は中心から。 */
    public static int stoneAt(int u, int v) {
        return stone(u, v);
    }

    /** 立ち石の番号(無ければ -1)。 */
    static int stone(int u, int v) {
        double a = Math.atan2(v, u), d = Math.hypot(u, v);
        for (int i = 0; i < 12; i++) {
            double ai = i * Math.PI / 6 + (r01(i, 0, 51) - 0.5) * 0.12;
            double du = d * Math.cos(a - ai) - 10, dt = d * Math.sin(a - ai);   // 動径の外れ・接線の外れ
            boolean fallen = i == 4 || i == 9;
            if (fallen ? Math.abs(du) <= 1.0 && dt >= -2 && dt <= 2.2 : Math.abs(du) <= 0.5 && Math.abs(dt) <= 1.0) return i;
        }
        return -1;
    }

    private static void stones(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        // 丘(真ん中が 4 高い)
        int hill = d < 16 ? (int) Math.round(4 * (0.5 + 0.5 * Math.cos(Math.PI * d / 16))) : 0;
        int g = flatten(col, h, b + hill, d, 15, 22, GRASS);
        if (d >= 15) return;
        if (r01(x, z, 52) < 0.25) set(col, g, MOSS);
        int i = stone(u, v);
        if (i >= 0) {
            boolean fallen = i == 4 || i == 9;
            int hgt = fallen ? 1 : 4 + (int) (r01(i, 1, 53) * 3);
            for (int y = 1; y <= hgt; y++) {
                double r = r01(x * 3 + y, z, 54);
                set(col, g + y, r < 0.3 ? MOSSY_COBBLE : r < 0.6 ? ANDESITE : r < 0.75 ? TUFF : STONE);
            }
            if (!fallen && r01(i, 2, 55) < 0.5) set(col, g + hgt, MOSS);
            return;
        }
        // 真ん中の平石
        if (Math.abs(u) <= 1 && Math.abs(v) <= 1) {
            set(col, g + 1, SMOOTH);
            if (u == 0 && v == 0) set(col, g + 2, Blocks.MOSS_CARPET.defaultBlockState());
            return;
        }
        double r = r01(x, z, 56);
        if (get(col, g + 1).isAir() && get(col, g).is(Blocks.GRASS_BLOCK)) {
            if (r < 0.06) set(col, g + 1, ALLIUM);
            else if (r < 0.10) set(col, g + 1, LILY_VALLEY);
            else if (r < 0.35) set(col, g + 1, SHORT_GRASS);
        }
    }

    // ---- 千年桜

    private static void sakura(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 8, 14, GRASS);
        // 幹(根元は太く、上へ行くほど細く、少し東へ傾く)
        for (int y = b - 2; y <= b + 15; y++) {
            int ty = y - b;
            double cu = Math.max(0, ty) * 0.12, rad = ty < 2 ? 3.0 : 2.6 - ty * 0.07;
            if (Math.hypot(u - cu, v) <= rad) set(col, y, rad - Math.hypot(u - cu, v) < 1 ? CHERRY_WOOD : CHERRY_LOG);
        }
        // 枝 6 本(高さ 10〜14 から外へ上へ)
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + r01(k, 0, 61) * 0.6, len = 7 + r01(k, 1, 62) * 3;
            int y0 = 10 + (int) (r01(k, 2, 63) * 4);
            for (double t = 0; t <= len; t += 0.5) {
                double bu = 1.0 + Math.cos(a) * t, bv = Math.sin(a) * t;
                int by = b + y0 + (int) Math.round(t * 0.45);
                if (Math.abs(u - bu) <= 0.6 && Math.abs(v - bv) <= 0.6) set(col, by, CHERRY_WOOD);
            }
            // 枝先の葉の塊
            double tu = 1.0 + Math.cos(a) * len, tv = Math.sin(a) * len;
            int ty = b + y0 + (int) Math.round(len * 0.45);
            for (int y = ty - 2; y <= ty + 3; y++) {
                double q = Math.hypot(u - tu, v - tv) / 4.6 + Math.abs(y - ty - 0.5) / 3.2;
                if (q <= 1 && get(col, y).isAir() && r01(x * 7 + y, z, 64) < 0.93) set(col, y, CHERRY_LEAVES);
            }
        }
        // 真ん中の大きな冠
        for (int y = b + 13; y <= b + 21; y++) {
            double q = Math.hypot(u - 1.5, v) / 9.5 + Math.abs(y - b - 17) / 4.5;
            if (q <= 1 && get(col, y).isAir() && r01(x * 5 + y, z, 65) < 0.92) set(col, y, CHERRY_LEAVES);
        }
        // 足元の花びらの絨毯
        if (d > 3.2 && d < 17 && get(col, g + 1).isAir() && get(col, g).is(Blocks.GRASS_BLOCK) && r01(x, z, 66) < 0.75 - d * 0.03)
            set(col, g + 1, PETALS.setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, 1 + (int) (r01(x, z, 67) * 4))
                    .setValue(net.minecraft.world.level.block.PinkPetalsBlock.FACING, Direction.from2DDataValue((int) (r01(x, z, 68) * 4))));
        // 石灯籠 2 つ(南の左右)
        if ((u == -5 || u == 5) && v == 7) {
            set(col, g + 1, WALL);
            set(col, g + 2, WALL);
            set(col, g + 3, LANTERN);
        }
    }

    // ---- 精霊の泉

    private static void spring(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 12, 18, GRASS);
        if (d >= 13) return;
        double pr = 7 + (Noise.fbm(u / 3.0, v / 3.0, 2, SEED + 71) - 0.5) * 1.6;
        if (d <= pr) {
            int depth = d < pr - 2 ? 3 : 2;
            for (int y = b - depth + 1; y <= b; y++) set(col, y, WATER);
            double r = r01(x, z, 72);
            set(col, b - depth, r < 0.18 ? FROG_PEARL : r < 0.3 ? FROG_VERDANT : r < 0.65 ? SAND : CLAY);
            if (r >= 0.65 && r < 0.75) set(col, b - depth + 1, SEA_PICKLE);
            if (r01(x, z, 73) < 0.07 && d > 2) set(col, b + 1, LILY);
            for (int y = b + 1; y <= b + 8; y++) if (!get(col, y).isAir() && !get(col, y).is(Blocks.LILY_PAD)) set(col, y, AIR);
            return;
        }
        if (d <= pr + 1.5) {
            set(col, g, r01(x, z, 74) < 0.6 ? CALCITE : DIORITE);
            return;
        }
        // 縁の外: 白い石の折れた柱 3 本と花
        for (int k = 0; k < 3; k++) {
            double a = k * 2.1 + 0.4;
            if (Math.round(Math.cos(a) * 10) == u && Math.round(Math.sin(a) * 10) == v) {
                int hgt = 2 + k;
                for (int y = 1; y <= hgt; y++) set(col, g + y, CALCITE);
                if (k == 2) set(col, g + hgt + 1, FROG_PEARL);
                return;
            }
        }
        double r = r01(x, z, 75);
        if (get(col, g + 1).isAir() && get(col, g).is(Blocks.GRASS_BLOCK)) {
            if (r < 0.12) set(col, g + 1, LILY_VALLEY);
            else if (r < 0.20) set(col, g + 1, ORCHID);
            else if (r < 0.40) set(col, g + 1, FERN);
        }
    }

    // ---- 巨大な茸の環

    private record Shroom(double u, double v, int stem, int cap, boolean red) {}

    private static final List<Shroom> SHROOMS = shrooms();

    private static List<Shroom> shrooms() {
        List<Shroom> out = new java.util.ArrayList<>();
        for (int k = 0; k < 9; k++) {
            double a = k * 2 * Math.PI / 9 + (Noise.rand01(k, 3, SEED + 81) - 0.5) * 0.3;
            double rr = 13 + (Noise.rand01(k, 4, SEED + 82) - 0.5) * 2;
            int stem = 5 + (int) (Noise.rand01(k, 5, SEED + 83) * 5);
            int cap = stem >= 8 ? 4 : 3;
            out.add(new Shroom(Math.cos(a) * rr, Math.sin(a) * rr, stem, cap, k % 3 != 1));
        }
        return List.copyOf(out);
    }

    private static void ring(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 19, 22, GRASS);
        if (d >= 19) return;
        // 地面: 真ん中は草、輪の所は菌糸と腐葉土
        if (d > 8 && d < 18) set(col, g, r01(x, z, 84) < 0.6 ? MYCELIUM : PODZOL);
        // 小さな茸の妖精の輪
        if (Math.abs(d - 6.5) < 0.6 && get(col, g + 1).isAir()) set(col, g + 1, r01(x, z, 85) < 0.5 ? RED_SHROOM : BROWN_SHROOM);
        for (Shroom s : SHROOMS) {
            double du = u - s.u(), dv = v - s.v(), sd = Math.hypot(du, dv);
            if (sd > s.cap() + 0.6) continue;
            int top = g + s.stem();
            if (sd <= 0.7) for (int y = g + 1; y < top; y++) set(col, y, STEM);
            BlockState cap = s.red() ? RED_CAP : BROWN_CAP;
            if (s.red()) {
                // 丸い傘(上と縁が 1 段下がる)
                if (sd <= s.cap() - 1) set(col, top + 1, cap);
                if (sd <= s.cap()) set(col, top, sd > s.cap() - 1.2 ? cap : get(col, top));
                if (sd > s.cap() - 1.2 && sd <= s.cap() + 0.5) set(col, top - 1, cap);
                if (sd <= s.cap() - 1.2 && sd > 0.7) set(col, top, SHROOMLIGHT);
            } else {
                // 平たい傘
                if (sd <= s.cap() + 0.5) set(col, top, cap);
                if (sd <= 1.2) set(col, top - 1, SHROOMLIGHT);
            }
        }
    }

    // ---- 古い見張り塔の廃墟

    /** 階段の段(半ブロックの数。上の床より上なら -1)。角度は南(+z)の入口から時計回り。 */
    static int towerStep(double u, double v) {
        double a = Math.atan2(u, v);           // 南 = 0、東 = +π/2 … 時計回りに増やすため -
        double phi = Math.floorMod((int) Math.round(-a * 1000), (int) Math.round(2 * Math.PI * 1000)) / 1000.0;
        return (int) Math.floor(phi / (2 * Math.PI) * TOWER_TURN);
    }

    private static void tower(int u, int v, int x, int z, BlockState[] col, int h, int b) {
        double d = Math.hypot(u, v);
        int g = flatten(col, h, b, d, 9, 15, GRASS);
        if (d >= 15) return;
        // 崩れた石のかけら(周り)
        if (d > TOWER_R + 1 && d < 9 && r01(x, z, 91) < 0.06) {
            set(col, g + 1, r01(x, z, 92) < 0.5 ? MOSSY_COBBLE : COBBLE);
            return;
        }
        if (d > TOWER_R + 1) {
            flora(col, g, x, z, 0.3);
            return;
        }
        double a = Math.atan2(u, v);
        int wallTop = TOWER_FLOOR + 2 + (int) Math.round((Noise.fbm(a * 2.2 + 5, 0.5, 2, SEED + 93) - 0.5) * 8);
        boolean door = v > 0 && Math.abs(u) <= 1;
        if (d > TOWER_R - 1 && d <= TOWER_R + 0.5) {
            // 壁
            for (int y = b + 1; y <= b + wallTop; y++) {
                if (door && y <= b + 3) {
                    set(col, y, AIR);
                    continue;
                }
                boolean window = (y - b) % 6 == 4 && Math.floorMod((int) Math.round(a * 4), 3) == 0;
                if (window) {
                    set(col, y, AIR);
                    continue;
                }
                double r = r01(x * 3 + y, z, 94);
                set(col, y, r < 0.3 ? MOSSY_BRICKS : r < 0.5 ? CRACKED_BRICKS : r < 0.6 ? COBBLE : BRICKS);
            }
            set(col, b, BRICKS);
            // 上の床より低く崩れた所は見えない壁(落ちない)
            if (wallTop < TOWER_FLOOR + 2) for (int y = b + wallTop + 1; y <= b + TOWER_FLOOR + 2; y++) set(col, y, BARRIER);
            for (int y = b + Math.max(wallTop, TOWER_FLOOR + 2) + 1; y <= b + 24; y++) set(col, y, AIR);
            return;
        }
        if (d > TOWER_R + 0.5) {
            // 壁の外の蔦
            if (r01(x, z, 95) < 0.5) {
                Direction face = Math.abs(u) > Math.abs(v) ? (u > 0 ? Direction.WEST : Direction.EAST) : (v > 0 ? Direction.NORTH : Direction.SOUTH);
                int top = b + Math.min(wallTop, 6 + (int) (r01(x, z, 96) * 8));
                for (int y = b + 2; y <= top; y++) if (get(col, y).isAir()) set(col, y, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(face), true));
            }
            flora(col, g, x, z, 0.2);
            return;
        }
        // 中: 床、壁に沿った螺旋の段(半ブロック刻み)、上の床
        for (int y = b + 1; y <= b + 24; y++) set(col, y, AIR);
        set(col, b, d < 1.5 ? MOSSY_COBBLE : SMOOTH);
        int floorY = b + TOWER_FLOOR;
        int step = towerStep(u, v);
        boolean ramp = d >= 1.8;
        if (ramp) {
            // 何周目でも、上の床の高さまで(段の半ブロックの数 = step + 24k)
            for (int k = 0; k < 3; k++) {
                int half = step + TOWER_TURN * k + 1;
                if (half > TOWER_FLOOR * 2) break;
                int y = b + (half + 1) / 2;
                set(col, y, (half % 2 == 1) ? SLAB : BRICKS);
            }
        }
        // 上の床(階段の最後の段の下 4 段ぶんの上は穴: 頭がつかえない)
        boolean hole = ramp && step >= 0 && step <= TOWER_FLOOR * 2 - TOWER_TURN - 2;
        if (!hole && !(ramp && step == TOWER_FLOOR * 2 - TOWER_TURN - 1)) set(col, floorY, r01(x, z, 97) < 0.3 ? MOSSY_BRICKS : SMOOTH);
        if (u == 0 && v == 0) set(col, floorY + 1, LANTERN);
    }
}
