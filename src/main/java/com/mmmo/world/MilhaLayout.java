package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * カルム荒野の塩の町ミルハ(P4。純関数。依頼者の決定 2026-11-14: 町 2「塩の町」(参考 シワのシャリ)、配置は任された)。
 * 塩の平原の縁。真ん中の北寄りに段の丘(2 段)の古い塩の城: 上の段にギルドの館と煙突の形の塔、1 段目に丸みのある家の輪。
 * 丘の周りに道の輪、南に転移地点の広場、下の町に丸みのある塩と泥の家・店・鍛冶屋・宿。西に塩田(浅い池の格子と塩の道)と塩の山。
 * 家の壁は泥に塩の塊が混ざる(kershef)。角は丸く、上の縁は崩れかける。座標は町の中心からの (u, v)。北 = −v。
 * 作り直し(依頼者の指示 2026-11-18): 建物(ギルドの館と塔・宿・店・鍛冶屋・輪の家・下の町の家)と通りの灯りは tools/gen_calm_towns.py が書く型({@link #PLAN})。
 */
public final class MilhaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("milha");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 62;
    /** 丘の中心と、1 段目・2 段目の半径(縁の外)、1 段の高さ。 */
    public static final int MOUND_U = 0, MOUND_V = -10, STEP = 3;
    public static final double LEVEL1_R = 27, LEVEL2_R = 14;
    /** 丘の周りの道の輪(半径。作り直し 2026-11-18: 外の半径 31 → 33、5 幅)。 */
    public static final double RING_IN = 28, RING_OUT = 33;
    /** 転移地点と広場の半幅、東西の通りの v、通りの半幅。 */
    public static final int LODE_U = 0, LODE_V = 36, PLAZA_HALF = 6, EW_V = 36, STREET_HALF = 2;
    /** 南北の大通りの半幅(丘の外。作り直し 2026-11-18: 2 → 3、7 幅)。 */
    public static final int MAIN_HALF = 3;
    /** 塩田の範囲。 */
    public static final int PAN_U0 = -52, PAN_U1 = -34, PAN_V0 = -22, PAN_V1 = 22;

    private static final int SEED = WorldShape.SEED + 2300;

    /** 建物と通りの灯り(作り直し 2026-11-18: tools/gen_calm_towns.py が書く milha_*.stamp と milha.json)。 */
    public static final TownPlan PLAN = new TownPlan("milha", CX, CZ, G);

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 地面の高さ(丘の段と坂)

    /** 坂(南と北の、丘へ上がる 5 幅の道)。 */
    private static boolean ramp(int u, int v) {
        return Math.abs(u - MOUND_U) <= 2;
    }

    /** 地面の高さ(G からの段)。丘は 2 段(半径 26 で 3、14 で 6)。坂の所は 1 マスに 1 段ずつ上がる。 */
    public static int level(int u, int v) {
        double d = Math.hypot(u - MOUND_U, v - MOUND_V);
        if (ramp(u, v)) {
            if (d >= LEVEL1_R) return 0;
            if (d >= LEVEL1_R - STEP) return (int) Math.min(STEP, Math.floor(LEVEL1_R - d) + 1);
            if (d >= LEVEL2_R) return STEP;
            if (d >= LEVEL2_R - STEP) return STEP + (int) Math.min(STEP, Math.floor(LEVEL2_R - d) + 1);
            return 2 * STEP;
        }
        return d < LEVEL2_R ? 2 * STEP : d < LEVEL1_R ? STEP : 0;
    }

    /** 塩田の池(浅い池の 4×4 の格子、間に 1 幅の塩の道)。m = 周りに足す幅。 */
    private static boolean pans(int u, int v, int m) {
        return u >= PAN_U0 - m && u <= PAN_U1 + m && v >= PAN_V0 - m && v <= PAN_V1 + m;
    }

    private static boolean panWater(int u, int v) {
        return pans(u, v, 0) && Math.floorMod(u - PAN_U0, 5) != 0 && Math.floorMod(v - PAN_V0, 5) != 0 && u != PAN_U1 && v != PAN_V1;
    }

    /** 通り(石を敷く所)。 */
    public static boolean street(int u, int v) {
        double d = Math.hypot(u - MOUND_U, v - MOUND_V);
        if (d >= RING_IN && d <= RING_OUT) return true;
        if (Math.abs(u) <= MAIN_HALF && d > RING_OUT || ramp(u, v)) return true;
        if (Math.abs(v - EW_V) <= STREET_HALF) return true;
        return Math.abs(u - LODE_U) <= PLAZA_HALF && Math.abs(v - LODE_V) <= PLAZA_HALF;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), PACKED_MUD = of(Blocks.PACKED_MUD), MUD_BRICKS = of(Blocks.MUD_BRICKS), CALCITE = of(Blocks.CALCITE),
            DIORITE = of(Blocks.DIORITE), POLISHED_DIORITE = of(Blocks.POLISHED_DIORITE), BROWN_TC = of(Blocks.BROWN_TERRACOTTA), TERRACOTTA = of(Blocks.TERRACOTTA),
            SMOOTH = of(Blocks.SMOOTH_SANDSTONE), CUT = of(Blocks.CUT_SANDSTONE), SANDSTONE = of(Blocks.SANDSTONE), COARSE = of(Blocks.COARSE_DIRT),
            WHITE_POWDER = of(Blocks.WHITE_CONCRETE_POWDER), WATER = of(Blocks.WATER), WINDOW = of(Blocks.BROWN_STAINED_GLASS), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), LODESTONE = of(Blocks.LODESTONE), ANVIL = of(Blocks.ANVIL),
            CAULDRON = of(Blocks.CAULDRON), JUNGLE = of(Blocks.JUNGLE_PLANKS), FENCE = of(Blocks.JUNGLE_FENCE), MUD_WALL = of(Blocks.MUD_BRICK_WALL),
            BLUE_TILE = of(Blocks.BLUE_GLAZED_TERRACOTTA), LIGHT_TILE = of(Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA), COPPER = of(Blocks.WAXED_OXIDIZED_CUT_COPPER),
            CYAN = of(Blocks.CYAN_WOOL), WHITE = of(Blocks.WHITE_WOOL), SMOOTH_STONE = of(Blocks.SMOOTH_STONE), DEAD_BUSH = of(Blocks.DEAD_BUSH);

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.CALCITE, Blocks.DIORITE, Blocks.POLISHED_DIORITE,
            Blocks.BROWN_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.COARSE_DIRT, Blocks.WHITE_CONCRETE_POWDER, Blocks.BROWN_STAINED_GLASS,
            Blocks.LANTERN, Blocks.ANVIL, Blocks.CAULDRON, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_FENCE, Blocks.MUD_BRICK_WALL, Blocks.BLUE_GLAZED_TERRACOTTA,
            Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.CYAN_WOOL, Blocks.WHITE_WOOL, Blocks.SMOOTH_STONE, Blocks.JUNGLE_LOG,
            Blocks.JUNGLE_DOOR, Blocks.WATER, Blocks.DEAD_BUSH);

    private static Direction dir(int d) {
        return switch (d) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState door(Direction facing, boolean upper) {
        return Blocks.JUNGLE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static int rnd(int u, int v, int salt, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + salt), n);
    }

    /** 塩と泥の壁(kershef): 泥に塩の塊。白く塗った家は砂岩と方解石。 */
    private static BlockState kershef(int u, int v, int y, boolean plastered) {
        int k = rnd(u * 13 + y, v * 7 - y, 11, 20);
        if (plastered) return k < 12 ? SMOOTH : k < 17 ? CALCITE : PACKED_MUD;
        return k < 9 ? PACKED_MUD : k < 13 ? MUD_BRICKS : k < 16 ? CALCITE : k < 19 ? DIORITE : BROWN_TC;
    }

    private static BlockState tile(int u, int v) {
        return Math.floorMod(u + v, 2) == 0 ? BLUE_TILE : LIGHT_TILE;
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 40); i++) col[i] = AIR;
        for (int i = g - 4; i < g; i++) col[i] = PACKED_MUD;
        int lv = level(u, v);
        // 丘の段の土台(泥レンガの擁壁)
        for (int y = 1; y <= lv; y++) col[g + y] = y == lv ? PACKED_MUD : MUD_BRICKS;
        int top = g + lv;
        ground(u, v, lv, col, top);
        if (u == LODE_U && v == LODE_V) {
            col[top + 1] = LODESTONE;
            return;
        }
        PLAN.apply(x, z, col);
        if (!nearPlan(u, v, 0)) {
            parapet(u, v, lv, col, top);
            saltField(u, v, col, top);
            if (lv == 0) Detail.PROPS.draw(u, v, col, top);
        }
    }

    private static void ground(int u, int v, int lv, BlockState[] col, int top) {
        if (street(u, v) || Math.abs(u) <= STREET_HALF || Math.abs(v - EW_V) <= STREET_HALF) {
            int k = rnd(u, v, 1, 20);
            col[top] = k < 9 ? SMOOTH : k < 14 ? CUT : k < 17 ? SMOOTH_STONE : POLISHED_DIORITE;
            if (ramp(u, v) && lv > 0 && Math.hypot(u - MOUND_U, v - MOUND_V) < LEVEL1_R) col[top] = CUT;
            return;
        }
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 3), 20);
        if (Math.hypot(u, v) > R - 10) col[top] = k < 14 ? CALCITE : DIORITE;   // 外は塩の平原
        else col[top] = k < 8 ? PACKED_MUD : k < 12 ? COARSE : k < 16 ? CALCITE : k < 18 ? SANDSTONE : WHITE_POWDER;
    }

    /** 丘の段の縁の低い壁(坂と、家の扉の前は空ける)。 */
    private static void parapet(int u, int v, int lv, BlockState[] col, int top) {
        if (lv == 0 || ramp(u, v)) return;
        double d = Math.hypot(u - MOUND_U, v - MOUND_V);
        boolean rim = lv == STEP ? d >= LEVEL1_R - 1 : d >= LEVEL2_R - 1;
        if (!rim) return;
        col[top + 1] = MUD_WALL;
        if (rnd(u, v, 31, 7) == 0) col[top + 2] = LANTERN;
    }

    /** 塩田と塩の山。 */
    private static final int[][] HEAPS = {{-30, -26}, {-28, 26}, {-56, 0}, {-30, 0}};

    private static void saltField(int u, int v, BlockState[] col, int top) {
        if (panWater(u, v)) {
            col[top] = WATER;
            col[top - 1] = CALCITE;
            return;
        }
        if (pans(u, v, 0)) {
            col[top] = rnd(u, v, 41, 3) == 0 ? WHITE_POWDER : CALCITE;
            return;
        }
        for (int[] h : HEAPS) {
            double d = Math.hypot(u - h[0], v - h[1]);
            if (d > 3) continue;
            int hh = (int) Math.round(3.2 - d);
            for (int y = 1; y <= hh; y++) col[top + y] = rnd(u, v + y, 43, 3) == 0 ? CALCITE : WHITE_POWDER;
            if (d < 0.5) col[top + hh + 1] = AIR;
        }
    }

    // ---- 物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static boolean free(int u, int v) {
        if (Math.hypot(u, v) > R - 12 || street(u, v) || level(u, v) > 0 || pans(u, v, 1)) return false;
        if (nearPlan(u, v, 2)) return false;
        for (int[] h : HEAPS) if (Math.hypot(u - h[0], v - h[1]) < 5) return false;
        return true;
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, LODE_U + 4, LODE_V - 4, 2, SEED + 81));
        for (int u = -40; u <= 40; u += 9) {
            if (Math.abs(u) <= PLAZA_HALF + 2) continue;
            if (free(u, EW_V - 4)) p.add(new TownDetail.Prop(TownDetail.Type.STALL, u, EW_V - 4, 2, Noise.hash(u, 1, SEED + 80)));
        }
        TownDetail.Type[] kinds = {TownDetail.Type.CRATES, TownDetail.Type.CART, TownDetail.Type.WELL, TownDetail.Type.BENCH, TownDetail.Type.POST_LAMP,
                TownDetail.Type.CRATES, TownDetail.Type.STALL};
        TownDetail.fill(p, R - 12, 7, SEED + 82, MilhaLayout::free, kinds);
        return p;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
