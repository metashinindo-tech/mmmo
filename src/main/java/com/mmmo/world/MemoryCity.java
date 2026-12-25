package com.mmmo.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 「燃える前の都」の街(依頼者の選択 2026-12-24「1 は A」): 廃都ヴェル(AshCapitalLayout)が燃える夜の姿。通りの格子・城壁の輪・広場の列柱・家の区画は廃都と同じ寸法で、
 * 崩れていない。3 軒に 1 軒ほどが燃え始めている。次元 mmmo:memory に、TILE ごとに同じ街が並ぶ(1 組に 1 つ使う)。純関数。u・v は街の真ん中からの位置。
 */
public final class MemoryCity {

    /** 街の並びの間・地面の高さ・列の高さ。 */
    public static final int TILE = 512, G = 64, HEIGHT = 256;
    /** 城壁・広場・格子・大通りの半幅(廃都と同じ)。 */
    public static final int R_WALL = AshCapitalLayout.R_WALL, FORUM_R = AshCapitalLayout.FORUM_R, CELL = AshCapitalLayout.CELL, MAIN = AshCapitalLayout.MAIN_HW, WALL_HT = AshCapitalLayout.WALL_HT,
            TOWER_R = AshCapitalLayout.TOWER_R, TOWER_H = AshCapitalLayout.TOWER_H + 3;
    /** 見えない壁(街の外へ出られない)と、外の地面の終わり。 */
    public static final int LIMIT = 80, LAND = 170, LIMIT_TOP = G + 40;
    private static final int SEED = WorldShape.SEED + 9100;

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE), BRICK = of(Blocks.POLISHED_BLACKSTONE_BRICKS), GILD = of(Blocks.GILDED_BLACKSTONE), BATTLE = of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL),
            PAVE = of(Blocks.DEEPSLATE_TILES), PAVE2 = of(Blocks.POLISHED_DEEPSLATE), ROAD = of(Blocks.POLISHED_BLACKSTONE), RING = of(Blocks.CHISELED_POLISHED_BLACKSTONE), RIM = of(Blocks.POLISHED_TUFF),
            PILLAR = of(Blocks.POLISHED_BASALT), BASE = of(Blocks.CHISELED_TUFF_BRICKS), WATER = of(Blocks.WATER), POST = of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL), LAMP = of(Blocks.LANTERN),
            HANG = LAMP.setValue(BlockStateProperties.HANGING, true), BANNER = of(Blocks.RED_WOOL), TRIM = of(Blocks.YELLOW_WOOL), PLANK = of(Blocks.DARK_OAK_PLANKS), FRAME = of(Blocks.STRIPPED_DARK_OAK_LOG),
            GLASS = of(Blocks.YELLOW_STAINED_GLASS), ROCK = of(Blocks.NETHERRACK), FIRE = of(Blocks.FIRE), COAL = of(Blocks.MAGMA_BLOCK), SMOKE = of(Blocks.CAMPFIRE).setValue(BlockStateProperties.SIGNAL_FIRE, true),
            HAY = of(Blocks.HAY_BLOCK), BARREL = of(Blocks.BARREL), SHELF = of(Blocks.BOOKSHELF), TABLE = of(Blocks.CRAFTING_TABLE), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.COARSE_DIRT), ASH = of(Blocks.LIGHT_GRAY_CONCRETE_POWDER),
            BARRIER = of(Blocks.BARRIER), TILE_SLAB = of(Blocks.DEEPSLATE_TILE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM), STAIR = of(Blocks.DEEPSLATE_TILE_STAIRS), TILES = of(Blocks.DEEPSLATE_TILES);
    private static final BlockState[] WALLS = {of(Blocks.TUFF_BRICKS), of(Blocks.CALCITE), of(Blocks.DEEPSLATE_BRICKS), of(Blocks.SMOOTH_SANDSTONE)};

    /** 出来事の場所(u, v)。通りの辻と門の内。 */
    public static final List<int[]> FIRES = List.of(new int[] {20, 20}, new int[] {40, 0}, new int[] {20, -20}, new int[] {-20, -20}, new int[] {-40, 0}, new int[] {-20, 20});
    public static final List<int[]> BELLS = List.of(new int[] {40, -40}, new int[] {40, 40}, new int[] {-40, 40}, new int[] {-40, -40});
    public static final List<int[]> BOOKS = List.of(new int[] {-40, 20}, new int[] {-20, 40}, new int[] {0, 40}, new int[] {20, 40}, new int[] {40, 20}, new int[] {54, 0});
    public static final List<int[]> CAPTAINS = List.of(new int[] {-20, -40}, new int[] {40, -20}, new int[] {-20, 40});
    public static final int[] CITIZENS = {-40, -20}, HAVEN = {55, 0}, GATE = {0, 50}, ARRIVE = {0, 12}, BOSS = {0, -9};
    public static final List<int[]> GATE_FOES = List.of(new int[] {0, 70}, new int[] {-3, 72}, new int[] {3, 72}, new int[] {-20, 45}, new int[] {20, 45}), ESCORT_AMBUSH = List.of(new int[] {-20, -20}, new int[] {0, -20}, new int[] {30, 0});

    private MemoryCity() {}

    /** 番号の街の真ん中の x(z は 0)。 */
    public static int centerX(int tile) {
        return tile * TILE;
    }

    public static BlockPos at(int tile, int[] uv) {
        return new BlockPos(centerX(tile) + uv[0], G + 1, uv[1]);
    }

    /** 位置の街の番号。 */
    public static int tileAt(double x) {
        return (int) Math.floor((x + TILE / 2.0) / TILE);
    }

    private static double rnd(int a, int b, int salt) {
        return Noise.rand01(a * 31 + salt * 7, b * 17 - salt * 3, SEED + salt);
    }

    private static boolean street(int u, int v) {
        if (Math.abs(u) <= MAIN || Math.abs(v) <= MAIN) return true;
        int a = Math.floorMod(u, CELL), b = Math.floorMod(v, CELL);
        return a <= 1 || a >= CELL - 1 || b <= 1 || b >= CELL - 1;
    }

    /** 列(添字 = y)。返す配列は呼ぶたびに書き直す。 */
    public static void column(int x, int z, BlockState[] col) {
        java.util.Arrays.fill(col, AIR);
        if (Math.abs(z) > TILE / 2) return;
        int u = x - centerX(tileAt(x)), v = z;
        double r = Math.hypot(u, v);
        if (r > LAND) return;
        for (int y = G - 6; y < G; y++) col[y] = STONE;
        col[G] = rnd(u, v, 1) < 0.3 ? DIRT : GRASS;
        if (Math.abs(r - LIMIT) < 1) for (int y = G + 1; y <= LIMIT_TOP; y++) col[y] = BARRIER;
        if (r > R_WALL + 1.5 || tower(u, v)) {
            if (tower(u, v)) tower(u, v, col);
            else outside(u, v, r, col);
            return;
        }
        if (Math.abs(r - R_WALL) <= 1.5) {
            wall(u, v, r, col);
            return;
        }
        if (r <= FORUM_R) {
            forum(u, v, r, col);
            return;
        }
        if (street(u, v)) {
            boolean main = Math.abs(u) <= MAIN || Math.abs(v) <= MAIN;
            col[G] = main ? (Math.abs(u) == MAIN || Math.abs(v) == MAIN ? RING : ROAD) : rnd(u, v, 2) < 0.2 ? PAVE2 : PAVE;
            lamp(u, v, col);
            return;
        }
        house(u, v, col);
    }

    // ---- 城壁の外

    private static void outside(int u, int v, double r, BlockState[] col) {
        if ((Math.abs(u) <= MAIN || Math.abs(v) <= MAIN) && r < LAND - 8) {
            col[G] = ROAD;
            return;
        }
        if (r < LIMIT + 3) return;
        // 見えない壁の外の、燃える畑と村(近づけない景色)
        int cu = Math.floorDiv(u, 12), cv = Math.floorDiv(v, 12), a = Math.floorMod(u, 12), b = Math.floorMod(v, 12);
        double s = rnd(cu, cv, 3);
        if (s < 0.22 && a >= 3 && a <= 8 && b >= 3 && b <= 8 && Math.hypot(cu * 12 + 6, cv * 12 + 6) < LAND - 14) {
            boolean edge = a == 3 || a == 8 || b == 3 || b == 8;
            int h = 3 + (int) (rnd(u, v, 4) * 3);
            if (edge) for (int y = G + 1; y <= G + h; y++) col[y] = y == G + h ? ROCK : PLANK;
            else col[G + 1] = SMOKE;
            if (edge) col[G + h + 1] = FIRE;
        } else if (rnd(u, v, 5) < 0.012) {
            col[G] = ROCK;
            col[G + 1] = FIRE;
        }
    }

    // ---- 城壁と塔

    private static boolean gate(int u, int v) {
        return Math.abs(u) <= MAIN || Math.abs(v) <= MAIN;
    }

    private static boolean tower(int u, int v) {
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45);
            if (Math.hypot(u - Math.cos(a) * R_WALL, v - Math.sin(a) * R_WALL) <= TOWER_R + 0.3) return true;
        }
        return false;
    }

    private static void tower(int u, int v, BlockState[] col) {
        double d = 99;
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45);
            d = Math.min(d, Math.hypot(u - Math.round(Math.cos(a) * R_WALL), v - Math.round(Math.sin(a) * R_WALL)));
        }
        for (int y = G; y <= G + TOWER_H; y++) col[y] = y > G + 6 && y < G + 9 && Math.floorMod(u * 3 + v, 5) == 0 ? AIR : rnd(u * 3 + y, v, 6) < 0.03 ? GILD : BRICK;
        // 尖り屋根
        for (int k = 0; k < 9; k++) if (d <= TOWER_R + 0.6 - k * 0.55) col[G + TOWER_H + 1 + k] = TILES;
        if (d < 0.5) {
            col[G + TOWER_H + 10] = POST;
            col[G + TOWER_H + 11] = LAMP;
        }
    }

    private static void wall(int u, int v, double r, BlockState[] col) {
        double ang = Math.atan2(v, u);
        if (gate(u, v)) {
            col[G] = ROAD;
            for (int y = G + 6; y <= G + WALL_HT + 2; y++) col[y] = BRICK;   // 門の上の渡り
            if (Math.abs(u) == MAIN && Math.abs(v) > MAIN || Math.abs(v) == MAIN && Math.abs(u) > MAIN) col[G + 5] = BRICK;
            else if ((u == 0 || v == 0) && Math.abs(r - R_WALL) < 0.6) col[G + 5] = HANG;
            return;
        }
        for (int y = G; y <= G + WALL_HT; y++) col[y] = rnd(u * 3 + y, v, 7) < 0.03 ? GILD : BRICK;
        if (r > R_WALL && Math.floorMod((int) Math.round(ang * R_WALL), 2) == 0) col[G + WALL_HT + 1] = BATTLE;
        // 王の旗(内側の面。10 度ごと)
        double deg = Math.toDegrees(ang);
        if (r < R_WALL - 0.6 && Math.abs(deg - Math.round(deg / 10) * 10) < 0.9) {
            for (int y = G + 4; y <= G + 8; y++) col[y] = BANNER;
            col[G + 8] = TRIM;
            col[G + 5] = TRIM;
        }
    }

    // ---- 広場

    private static void forum(int u, int v, double r, BlockState[] col) {
        int ring = (int) r;
        col[G] = ring % 5 == 0 ? RING : ring % 5 == 3 ? PAVE2 : ROAD;
        if (gate(u, v)) return;
        for (int q = 0; q < 4; q++) {   // 水盤(縁まで平ら。戦いの邪魔をしない)
            double a = Math.toRadians(45 + q * 90), d = Math.hypot(u - Math.cos(a) * 11, v - Math.sin(a) * 11);
            if (d <= 3.4) {
                col[G] = d > 2.5 ? RIM : WATER;
                if (d <= 2.5) col[G - 1] = RIM;
                return;
            }
        }
        int n = 20, k = (int) Math.round(Math.atan2(v, u) / (2 * Math.PI) * n);
        double pa = k * 2 * Math.PI / n;
        if (u == (int) Math.round(Math.cos(pa) * (FORUM_R - 1)) && v == (int) Math.round(Math.sin(pa) * (FORUM_R - 1))) {
            col[G + 1] = BASE;
            for (int y = G + 2; y <= G + 8; y++) col[y] = PILLAR;
            col[G + 9] = BASE;
            col[G + 10] = LAMP;
        }
    }

    /** 辻の灯籠(廃都では折れている物も、全部灯る)。 */
    private static void lamp(int u, int v, BlockState[] col) {
        if (Math.floorMod(u, CELL) != 1 || Math.floorMod(v, CELL) != 1 || gate(u, v)) return;
        for (int y = G + 1; y <= G + 3; y++) col[y] = POST;
        col[G + 4] = LAMP;
    }

    // ---- 家

    /** 区画の中の家 1 軒(辺の位置・燃えているか)。無ければ null。 */
    private record Lot(int a0, int a1, int b0, int b1, int id, boolean burning, int walls, BlockState mat, boolean alongA, int doorU, int doorV) {}

    private static Lot lot(int u, int v) {
        int cu = Math.floorDiv(u, CELL), cv = Math.floorDiv(v, CELL), mid = CELL / 2, a = Math.floorMod(u, CELL), b = Math.floorMod(v, CELL);
        if (a == mid || b == mid) return null;
        boolean la = a > mid, lb = b > mid;
        int a0 = la ? mid + 1 : cu == 0 ? MAIN + 1 : 2, a1 = la ? cu == -1 ? CELL - MAIN - 1 : CELL - 2 : mid - 1;
        int b0 = lb ? mid + 1 : cv == 0 ? MAIN + 1 : 2, b1 = lb ? cv == -1 ? CELL - MAIN - 1 : CELL - 2 : mid - 1;
        a0 += cu * CELL;
        a1 += cu * CELL;
        b0 += cv * CELL;
        b1 += cv * CELL;
        double near = 1e9, far = 0;
        for (int x : new int[] {a0, a1}) for (int z : new int[] {b0, b1}) {
            near = Math.min(near, Math.hypot(x, z));
            far = Math.max(far, Math.hypot(x, z));
        }
        if (near < FORUM_R + 1.5 || far > R_WALL - 3.5) return null;
        int id = (cu * 7 + cv * 13) * 4 + (la ? 2 : 0) + (lb ? 1 : 0);
        for (int i = 0; i < 8; i++) {   // 塔と重なる区画は空ける
            double t = Math.toRadians(22.5 + i * 45);
            if (Math.hypot(Math.max(0, Math.max(a0 - Math.cos(t) * R_WALL, Math.cos(t) * R_WALL - a1)), Math.max(0, Math.max(b0 - Math.sin(t) * R_WALL, Math.sin(t) * R_WALL - b1))) < TOWER_R + 1.5) return null;
        }
        boolean alongA = a1 - a0 >= b1 - b0;
        boolean doorA = rnd(id, 5, 8) < 0.5;
        int du = doorA ? (la ? a1 : a0) : (a0 + a1) / 2, dv = doorA ? (b0 + b1) / 2 : lb ? b1 : b0;
        return new Lot(a0, a1, b0, b1, id, rnd(id, 1, 9) < 0.34, rnd(id, 2, 10) < 0.45 ? 8 : 5, WALLS[(int) (rnd(id, 3, 11) * WALLS.length)], alongA, du, dv);
    }

    private static void house(int u, int v, BlockState[] col) {
        Lot l = lot(u, v);
        if (l == null || u < l.a0 || u > l.a1 || v < l.b0 || v > l.b1) {
            // 路地と小さな庭
            col[G] = rnd(u, v, 12) < 0.35 ? DIRT : l == null && rnd(Math.floorDiv(u, 5), Math.floorDiv(v, 5), 13) < 0.3 ? GRASS : PAVE;
            double s = rnd(u, v, 14);
            if (s < 0.02) col[G + 1] = s < 0.012 ? BARREL : HAY;
            return;
        }
        boolean ea = u == l.a0 || u == l.a1, eb = v == l.b0 || v == l.b1, edge = ea || eb, corner = ea && eb;
        // 屋根までの高さ(棟は長い辺に沿う)
        int in = l.alongA ? Math.min(v - l.b0, l.b1 - v) : Math.min(u - l.a0, l.a1 - u), width = l.alongA ? l.b1 - l.b0 : l.a1 - l.a0;
        int top = G + l.walls, roof = top + 1 + in;
        boolean gable = l.alongA ? ea : eb;
        double hole = l.burning ? Noise.value(u / 2.4, v / 2.4, SEED + 15) : 0;
        boolean open = l.burning && hole > 0.42;   // 焼け落ちた屋根
        col[G] = edge ? l.mat : PLANK;
        if (edge) {
            boolean door = u == l.doorU && v == l.doorV;
            for (int y = G + 1; y <= (gable ? roof : top); y++) {
                if (door && y <= G + 2) continue;
                int floor = Math.floorMod(y - G, 5);
                boolean window = !corner && !door && (floor == 2 || floor == 3) && y < top && Math.floorMod(u + v, 3) == 0;
                col[y] = corner || y == top || y == G + 5 && l.walls > 5 ? FRAME : window ? (l.burning ? AIR : GLASS) : l.mat;
            }
            if (l.burning && open) {
                col[gable ? roof : top] = ROCK;
                col[(gable ? roof : top) + 1] = FIRE;
                return;
            }
        } else {
            if (l.walls > 5 && !(l.burning && hole > 0.55)) col[G + 5] = PLANK;
            int cx = (l.a0 + l.a1) / 2, cz = (l.b0 + l.b1) / 2;
            if (u == cx && v == cz) {
                if (l.burning) col[G + 1] = SMOKE;
                else if (l.walls > 5) col[G + 4] = HANG;
            } else if (!l.burning && (u == l.a0 + 1 || u == l.a1 - 1) && (v == l.b0 + 1 || v == l.b1 - 1)) {
                double s = rnd(u, v, 16);
                col[G + 1] = s < 0.3 ? BARREL : s < 0.55 ? SHELF : s < 0.7 ? TABLE : HAY;
            } else if (l.burning && rnd(u, v, 17) < 0.16) {
                col[G] = COAL;
            } else if (l.burning && rnd(u, v, 18) < 0.12) {
                col[G] = ROCK;
                col[G + 1] = FIRE;
            }
        }
        if (open) return;
        // 切妻の屋根
        boolean ridge = in * 2 >= width - 1;
        if (ridge && width % 2 == 0) {
            col[roof] = TILE_SLAB;
            if (!edge) col[roof - 1] = PLANK;
        } else {
            Direction up = l.alongA ? (v - l.b0 < l.b1 - v ? Direction.SOUTH : Direction.NORTH) : u - l.a0 < l.a1 - u ? Direction.EAST : Direction.WEST;
            col[roof] = STAIR.setValue(StairBlock.FACING, up);
        }
        if (l.burning && hole > 0.36) col[roof + 1] = AIR;
    }

    /** 立てる高さ(上から見て、屋根のある所はその下の地面)。通りと広場で使う。 */
    public static boolean open(int u, int v) {
        BlockState[] col = new BlockState[HEIGHT];
        column(u, v, col);
        return col[G + 1].isAir() && col[G + 2].isAir() && !col[G].isAir() && !col[G].is(Blocks.WATER);
    }
}
