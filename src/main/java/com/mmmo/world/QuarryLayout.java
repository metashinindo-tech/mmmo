package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;

/**
 * リーフェ T2 北東の石切り場の町(P4 リーフェ。依頼者の参考画像 docs/ref/leafe/IMG_0792・0770・0796・0762 を写す。純関数)。
 * 段々の町(0762): 南から 段 0(G)・段 1(G+5)・段 2(G+10)。段の境は石垣、南北の通りは石段。円い城壁と赤い屋根の塔(型 `quarry_tower`)、東の門。
 * 段 1 = 東西の大通りと広場(転移地点)と石の柱の木の家(`quarry_house` = 0770)。段 2 = 石の館と鐘楼(`quarry_hall` = 0792)と北東の石切り場
 * (段々に掘り下げた穴・起重機・切り出した石の山)。段 0 = 段の上の館(`quarry_mansion` = 0796)と石の置き場。
 * 座標は町の中心からの (u, v)。北 = −v。段 0 の地面の高さは G(城壁の外と東の門は段 1 の高さ = site の y)。
 * 建物の作り直し(依頼者の指示 2026-11-18「最初の町と同じ作り方: 区画整理・広い道・全部の建物の内装・照明・NPC は建物の中」): 建物と道の飾りは
 * tools/gen_quarry.py が書く型(mmmo_stamps/grania_*.stamp)と一覧(grania.json)。地面・石垣・城壁・塔・石切り場はここ(大通りは幅 7、広場は半径 10 に広げた)。
 */
public final class QuarryLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("quarry");
    /** 拠点の高さ(site の y)は段 1 の地面(門の外と同じ高さ)。段 0 は 1 段下。 */
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y() - 5;
    /** 描く範囲、段の高さ、段の境(段 2 は v ≤ EDGE2、段 0 は v ≥ EDGE0)、城壁の内と外、大通りの v、南北の通りの半幅、大通りの半幅、広場の半径。 */
    public static final int R = 60, STEP = 5, EDGE2 = -16, EDGE0 = 24, WALL_IN = 54, WALL_OUT = 57, MAIN_V = 4, STREET = 2, AVE = 3, PLAZA_R = 10;
    /** 石切り場の穴(u0, v0, u1, v1)と段の深さ・幅、一番下の深さ。 */
    public static final int[] PIT = {20, -52, 52, -22};
    public static final int PIT_STEP = 3, PIT_BENCH = 4, PIT_DEPTH = 12;

    private static final int SEED = WorldShape.SEED + 4500;

    /** 建物と道の飾り(tools/gen_quarry.py)。 */
    public static final TownPlan PLAN = new TownPlan("grania", CX, CZ, G);
    /** 前の建物の型(版 60 まで)。作り直しで前の建物の残りを消すため、地形のブロックの一覧へ入れる。 */
    private static final List<String> LEGACY_STAMPS = List.of("quarry_hall", "quarry_house", "quarry_house_wide", "quarry_mansion");

    /** 城壁の塔(角度。東の門の両脇は別)。 */
    static final int[] TOWER_ANGLES = {45, 90, 135, 180, 225, 270, 315};

    public static final List<Stamps.Placed> DECOR = decor();

    private static List<Stamps.Placed> decor() {
        List<Stamps.Placed> out = new ArrayList<>();
        double mid = (WALL_IN + WALL_OUT) / 2.0 - 0.5;
        for (int a : TOWER_ANGLES) {
            int u = (int) Math.round(mid * Math.cos(Math.toRadians(a))), v = (int) Math.round(mid * Math.sin(Math.toRadians(a)));
            out.add(new Stamps.Placed("quarry_tower", CX + u, G + level(v) * STEP, CZ + v, 0));
        }
        out.add(new Stamps.Placed("quarry_tower", CX + 55, G + STEP, CZ + MAIN_V - 8, 0));   // 門の北の塔
        out.add(new Stamps.Placed("quarry_tower", CX + 55, G + STEP, CZ + MAIN_V + 8, 0));   // 門の南の塔
        int[][] trees = {{-30, 30}, {-26, 46}, {26, 46}, {-18, -49}, {-48, 20}};
        for (int[] t : trees) out.add(new Stamps.Placed("tree_spruce", CX + t[0], G + level(t[1]) * STEP, CZ + t[1], 0));
        return List.copyOf(out);
    }

    private static final int[][] BOX_D = boxes(DECOR);

    private static int[][] boxes(List<Stamps.Placed> l) {
        int[][] b = new int[l.size()][];
        for (int i = 0; i < b.length; i++) b[i] = l.get(i).box();
        return b;
    }

    private QuarryLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 形(純関数)

    /** 段(0〜2)。 */
    public static int level(int v) {
        return v <= EDGE2 ? 2 : v < EDGE0 ? 1 : 0;
    }

    /** 南北の通りの石段の段の数(0 = 石段でない)。 */
    static int stairH(int u, int v) {
        if (Math.abs(u) > STREET) return -1;
        if (v >= EDGE2 - 4 && v <= EDGE2) return STEP + (EDGE2 - v);          // 段 2 → 段 1
        if (v >= EDGE0 && v <= EDGE0 + 4) return EDGE0 + 4 - v;                // 段 1 → 段 0
        return -1;
    }

    /** 地面の一番上の高さ(G からの差。石切り場の穴を含む)。 */
    public static int top(int u, int v) {
        int s = stairH(u, v);
        if (s >= 0) return s;
        int h = level(v) * STEP;
        if (pit(u, v)) h -= pitDepth(u, v);
        return h;
    }

    static boolean pit(int u, int v) {
        return u > PIT[0] && u < PIT[2] && v > PIT[1] && v < PIT[3] && Math.hypot(u, v) < WALL_IN - 3;
    }

    /** 穴の深さ(四角の縁からの距離で段々に。城壁の側は切り立った崖のまま)。 */
    static int pitDepth(int u, int v) {
        int d = Math.min(Math.min(u - PIT[0], PIT[2] - u), Math.min(v - PIT[1], PIT[3] - v));
        return Math.min(PIT_DEPTH, (d / PIT_BENCH + 1) * PIT_STEP);
    }

    static boolean street(int u, int v) {
        if (Math.hypot(u, v - MAIN_V) <= PLAZA_R) return true;
        if (Math.abs(v - MAIN_V) <= AVE && u >= -WALL_IN && u <= WALL_OUT + 3) return true;
        return Math.abs(u) <= STREET && v >= EDGE2 - 12 && v <= EDGE0 + 10;
    }

    static boolean gate(int u, int v) {
        return u > 0 && Math.abs(v - MAIN_V) <= AVE + 1;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), PATH = of(Blocks.DIRT_PATH),
            GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT), STONE = of(Blocks.STONE), ANDESITE = of(Blocks.ANDESITE),
            DIORITE = of(Blocks.DIORITE), COBBLE = of(Blocks.COBBLESTONE), MOSSY = of(Blocks.MOSSY_STONE_BRICKS), BRICKS = of(Blocks.STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), SMOOTH = of(Blocks.SMOOTH_STONE), LODESTONE = of(Blocks.LODESTONE), LANTERN = of(Blocks.LANTERN),
            WATER = of(Blocks.WATER), CHAIN = of(Blocks.CHAIN), SHORT = of(Blocks.SHORT_GRASS), STONECUTTER = of(Blocks.STONECUTTER),
            POLISHED = of(Blocks.POLISHED_ANDESITE), LADDER = of(Blocks.LADDER),
            LOG_Y = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
            LOG_X = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            WALL_LOW = Blocks.STONE_BRICK_WALL.defaultBlockState().setValue(WallBlock.UP, true);

    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.STONE,
            Blocks.ANDESITE, Blocks.DIORITE, Blocks.COBBLESTONE, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
            Blocks.SMOOTH_STONE, Blocks.LODESTONE, Blocks.LANTERN, Blocks.WATER, Blocks.CHAIN, Blocks.SHORT_GRASS, Blocks.STONECUTTER,
            Blocks.POLISHED_ANDESITE, Blocks.LADDER, Blocks.SPRUCE_LOG, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICK_STAIRS);

    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        List<String> ids = new ArrayList<>(LEGACY_STAMPS);
        for (Stamps.Placed p : DECOR) ids.add(p.id());
        out.addAll(Stamps.blocks(ids));
        out.addAll(PLAN.blocks());
        return out;
    }

    private static BlockState stone(int x, int y, int z) {
        double q = Noise.rand01(x * 3 + y * 7, z * 5 - y, SEED + 11);
        return q < 0.4 ? BRICKS : q < 0.55 ? COBBLE : q < 0.68 ? ANDESITE : q < 0.8 ? CRACKED : q < 0.9 ? MOSSY : STONE;
    }

    private static BlockState rock(int x, int y, int z) {
        double q = Noise.rand01(x * 5 - y * 3, z * 7 + y, SEED + 13);
        return q < 0.45 ? STONE : q < 0.65 ? ANDESITE : q < 0.8 ? DIORITE : q < 0.92 ? COBBLE : GRAVEL;
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + 60); i++) col[i] = AIR;
        int h = r >= WALL_OUT ? STEP : top(u, v), t = g + h;
        for (int i = g - 4; i <= t; i++) col[i] = DIRT;
        // 段の境の石垣(隣より 2 以上高い列)
        boolean retaining = r < WALL_IN && top(u + 1, v) < h - 1 || top(u - 1, v) < h - 1 || top(u, v + 1) < h - 1 || top(u, v - 1) < h - 1;
        if (pit(u, v)) {
            for (int i = t - 6; i <= t; i++) col[i] = rock(x, i, z);
            col[t] = q < 0.4 ? GRAVEL : (q < 0.7 ? STONE : COBBLE);
            if (h == level(v) * STEP - PIT_DEPTH && Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 15) > 0.6) col[t] = WATER;   // 底の水たまり
            if (retaining) for (int i = t - 6; i <= t; i++) col[i] = rock(x, i, z);
        } else if (retaining) {
            for (int i = g - 2; i <= t; i++) col[i] = stone(x, i, z);
            col[t] = BRICKS;
        } else if (stairH(u, v) >= 0) {
            for (int i = g - 2; i < t; i++) col[i] = BRICKS;
            col[t] = BRICKS;
            int up = top(u, v - 1) > h ? -1 : top(u, v + 1) > h ? 1 : 0;
            if (up != 0) col[t + 1] = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, up < 0 ? Direction.NORTH : Direction.SOUTH);
        } else if (street(u, v)) {
            double n = Noise.fbm(x * 0.2, z * 0.2, 2, SEED + 7);
            col[t] = Math.hypot(u, v - MAIN_V) <= PLAZA_R ? ((u + v & 1) == 0 ? BRICKS : POLISHED) : (n > 0.62 ? COBBLE : (q < 0.3 ? GRAVEL : PATH));
            if (u == 0 && v == MAIN_V) col[t + 1] = LODESTONE;
        } else {
            col[t] = Noise.fbm(x / 9.0, z / 9.0, 2, SEED + 17) > 0.62 ? COARSE : GRASS;
            if (col[t] == GRASS && q < 0.12) col[t + 1] = SHORT;
            // 上の段の縁の低い石の壁
            if (top(u + 1, v) < h - 1 || top(u - 1, v) < h - 1 || top(u, v + 1) < h - 1 || top(u, v - 1) < h - 1) col[t + 1] = WALL_LOW;
        }
        // 段の上の縁(石垣の上の列)の低い壁
        if (!pit(u, v) && stairH(u, v) < 0 && !street(u, v) && (top(u, v + 1) < h - 1 || top(u + 1, v) < h - 1 || top(u - 1, v) < h - 1))
            col[t + 1] = WALL_LOW;
        // 石切り場の起重機と石の山
        crane(u, v, col, g);
        yard(u, v, col, g, q);
        // 城壁(段の地面から 7、上は狭間)。東の門は開けて、上をアーチでつなぐ
        if (r >= WALL_IN && r < WALL_OUT) {
            int base = g + level(v) * STEP;
            if (gate(u, v)) {
                for (int i = base + 6; i <= base + 9; i++) col[i] = stone(x, i, z);
                col[base + 10] = (u + v & 1) == 0 ? BRICKS : AIR;
            } else {
                for (int i = g - 3; i <= base + 7; i++) col[i] = stone(x, i, z);
                col[base + 8] = (Math.floorMod(u + v, 2) == 0) ? BRICKS : AIR;
            }
        }
        apply(x, z, DECOR, BOX_D, col);
        PLAN.apply(x, z, col);
    }

    /** 起重機(穴の西の縁: 丸太の柱と腕、鎖で吊るした石)。 */
    private static void crane(int u, int v, BlockState[] col, int g) {
        int base = g + 2 * STEP;
        int cu = PIT[0] - 2, cv = -36;
        if (u == cu && v == cv) for (int i = base + 1; i <= base + 12; i++) col[i] = LOG_Y;
        if (v == cv && u > cu && u <= cu + 10) col[base + 12] = LOG_X;
        if (v == cv && u == cu + 10) {
            for (int i = base + 5; i <= base + 11; i++) col[i] = CHAIN;
            col[base + 4] = SMOOTH;
        }
        if (u == cu - 1 && Math.abs(v - cv) <= 1) col[base + 1] = SMOOTH;
        if (u == PIT[0] + 1 && v == cv + 2) for (int i = base - PIT_STEP + 1; i <= base; i++) col[i] = LADDER.setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.EAST);
    }

    /** 切り出した石の山(段 2 の穴の南と、段 0 の両脇)と石切り台。 */
    private static void yard(int u, int v, BlockState[] col, int g, double q) {
        int[][] piles = {{24, -18, 2}, {-38, 32, 0}, {36, 30, 0}, {-44, -26, 2}};
        for (int[] p : piles) {
            int du = u - p[0], dv = v - p[1];
            if (Math.abs(du) > 3 || Math.abs(dv) > 2) continue;
            int base = g + p[2] * STEP;
            int hgt = 3 - Math.max(Math.abs(du) / 2, Math.abs(dv));
            for (int i = 1; i <= hgt; i++) col[base + i] = (du + dv + i & 1) == 0 ? SMOOTH : BRICKS;
            if (du == 3 && dv == 0) col[base + 1] = STONECUTTER;
        }
    }

    private static void apply(int x, int z, List<Stamps.Placed> l, int[][] bx, BlockState[] col) {
        for (int i = 0; i < bx.length; i++) {
            int[] b = bx[i];
            if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) l.get(i).apply(x, z, col);
        }
    }
}
