package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * カルム荒野の隊商の町ザハラ(P4。純関数。依頼者の決定 2026-11-14: 町 1「オアシスの隊商宿の町」、配置は任された。様式は依頼者の資料の砂岩の街並み)。
 * 真ん中に湧き水の池と椰子の林。池の南に転移地点の広場。北東に中庭を囲む大きな隊商宿(四隅の塔、赤い丸屋根の塔、青緑の旗)。
 * 西にギルド(段の屋上・緑青の丸屋根・蔦の棚)、南に店と鍛冶屋と屋台の通り。空いた所に中庭と小さな池のある白い屋敷。
 * 町は円い低い土の壁(東西南北に門)。座標は町の中心からの (u, v)。北 = −v。
 * 作り直し(依頼者の指示 2026-11-18): 建物(隊商宿・ギルド・店・鍛冶屋・屋敷)と通りの灯りは tools/gen_calm_towns.py が書く型({@link #PLAN})。
 * ここに残す物: 町の壁と門・地面と通り・池・椰子・通りの外の物・転移地点。
 */
public final class ZahraLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("zahra");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、壁の内側と外側の半径、壁の高さ、門の半幅。 */
    public static final int R = 62;
    public static final double WALL_IN = 53, WALL_OUT = 54.6;
    public static final int WALL_H = 5, GATE_HALF = 2;
    /** 池(中心と半径)。 */
    public static final int POOL_U = 0, POOL_V = -8;
    public static final double POOL_R = 9.5;
    /** 転移地点(広場の真ん中)と広場の半幅。 */
    public static final int LODE_U = 0, LODE_V = 18, PLAZA_HALF = 7;
    /** 南北の大通りの半幅(作り直し 2026-11-18: 2 → 3、7 幅)、東西の通りの半幅、東西の通りの v。 */
    public static final int MAIN_HALF = 3, STREET_HALF = 2, EW_V = 18;

    private static final int SEED = WorldShape.SEED + 2100;

    /** 建物と通りの灯り(作り直し 2026-11-18: tools/gen_calm_towns.py が書く zahra_*.stamp と zahra.json)。 */
    public static final TownPlan PLAN = new TownPlan("zahra", CX, CZ, G);

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 形

    /** 壁の内側。 */
    public static boolean inside(int u, int v) {
        return Math.hypot(u, v) < WALL_IN;
    }

    public static boolean wall(int u, int v) {
        double d = Math.hypot(u, v);
        return d >= WALL_IN && d <= WALL_OUT;
    }

    /** 門(壁の帯の、東西南北の通りの所)。 */
    public static boolean gate(int u, int v) {
        return wall(u, v) && (Math.abs(u) <= MAIN_HALF || Math.abs(v - EW_V) <= GATE_HALF);
    }

    /** 池の周り: 池の中 = 0 以上(縁からの深さ)、縁の石 = 0、池の周りの道 = 1、それ以外 = −1。 */
    private static int poolRing(int u, int v) {
        double d = Math.hypot(u - POOL_U, v - POOL_V);
        if (d <= POOL_R) return 2;
        if (d <= POOL_R + 1.2) return 0;
        if (d <= 16) return 1;
        return -1;
    }

    /** 通り(石を敷く所)。 */
    public static boolean street(int u, int v) {
        if (Math.abs(u) <= MAIN_HALF && Math.abs(v) <= R) return poolRing(u, v) < 0 || poolRing(u, v) == 1;
        if (Math.abs(v - EW_V) <= STREET_HALF) return true;
        if (Math.abs(u - LODE_U) <= PLAZA_HALF && Math.abs(v - LODE_V) <= PLAZA_HALF) return true;
        double d = Math.hypot(u - POOL_U, v - POOL_V);
        return d > 13 && d <= 16;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SAND = of(Blocks.SAND), SANDSTONE = of(Blocks.SANDSTONE), SMOOTH = of(Blocks.SMOOTH_SANDSTONE),
            CUT = of(Blocks.CUT_SANDSTONE), CHISELED = of(Blocks.CHISELED_SANDSTONE), END_BRICKS = of(Blocks.END_STONE_BRICKS), CALCITE = of(Blocks.CALCITE),
            GRANITE = of(Blocks.POLISHED_GRANITE), TERRACOTTA = of(Blocks.TERRACOTTA), BROWN_TC = of(Blocks.BROWN_TERRACOTTA), RED_TC = of(Blocks.RED_TERRACOTTA),
            BLUE_TILE = of(Blocks.BLUE_GLAZED_TERRACOTTA), LIGHT_TILE = of(Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA), COPPER = of(Blocks.WAXED_OXIDIZED_CUT_COPPER),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), SPRUCE_SLAB = of(Blocks.SPRUCE_SLAB), WINDOW = of(Blocks.BROWN_STAINED_GLASS),
            WATER = of(Blocks.WATER), LILY = of(Blocks.LILY_PAD), CANE = of(Blocks.SUGAR_CANE), GRASS = of(Blocks.GRASS_BLOCK), COARSE = of(Blocks.COARSE_DIRT),
            PACKED_MUD = of(Blocks.PACKED_MUD), LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LODESTONE = of(Blocks.LODESTONE), ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON), HAY = of(Blocks.HAY_BLOCK), CYAN = of(Blocks.CYAN_WOOL),
            RED = of(Blocks.RED_WOOL), WHITE = of(Blocks.WHITE_WOOL), ORANGE = of(Blocks.ORANGE_WOOL), POLISHED = of(Blocks.POLISHED_GRANITE),
            PALM_LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            VINE_LEAVES = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            BLOOM = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), DEAD_BUSH = of(Blocks.DEAD_BUSH),
            CACTUS = of(Blocks.CACTUS);

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.END_STONE_BRICKS,
            Blocks.POLISHED_GRANITE, Blocks.BROWN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLUE_GLAZED_TERRACOTTA, Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA,
            Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.BROWN_STAINED_GLASS, Blocks.LILY_PAD,
            Blocks.SUGAR_CANE, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.LANTERN, Blocks.ANVIL, Blocks.CAULDRON, Blocks.HAY_BLOCK, Blocks.CYAN_WOOL,
            Blocks.RED_WOOL, Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL, Blocks.JUNGLE_LEAVES, Blocks.OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.JUNGLE_LOG,
            Blocks.SPRUCE_DOOR, Blocks.JUNGLE_DOOR, Blocks.LADDER, Blocks.CACTUS, Blocks.DEAD_BUSH, Blocks.GRASS_BLOCK, Blocks.WATER);

    private static Direction dir(int d) {
        return switch (d) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static int rnd(int u, int v, int salt, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + salt), n);
    }

    /** 白っぽい砂岩の継ぎはぎ(町の家は都より白い)。 */
    private static BlockState wallMix(int u, int v, int y, int variant) {
        int k = rnd(u * 13 + y, v * 7 - y, 11 + Math.floorMod(variant, 3), 10);
        return k < 5 ? SMOOTH : k < 7 ? CALCITE : k < 9 ? END_BRICKS : CUT;
    }

    private static BlockState tile(int u, int v) {
        return Math.floorMod(u + v, 2) == 0 ? BLUE_TILE : LIGHT_TILE;
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        for (int i = g - 4; i < g; i++) col[i] = SANDSTONE;
        ground(u, v, col, g);
        if (wall(u, v)) {
            townWall(u, v, col, g);
            return;
        }
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        PLAN.apply(x, z, col);
        if (!nearPlan(u, v, 0)) {
            pool(u, v, col, g);
            Detail.PROPS.draw(u, v, col, g);
            palm(u, v, col, g);
        }
    }

    private static void ground(int u, int v, BlockState[] col, int g) {
        if (street(u, v) && inside(u, v) || gate(u, v) || Math.abs(u) <= MAIN_HALF && !inside(u, v) || Math.abs(v - EW_V) <= STREET_HALF && !inside(u, v)) {
            int k = rnd(u, v, 1, 20);
            col[g] = k < 11 ? SMOOTH : k < 16 ? CUT : SANDSTONE;
            if (Math.abs(u - LODE_U) <= PLAZA_HALF && Math.abs(v - LODE_V) <= PLAZA_HALF && (Math.abs(u - LODE_U) == PLAZA_HALF || Math.abs(v - LODE_V) == PLAZA_HALF))
                col[g] = CHISELED;
            return;
        }
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 3), 20);
        // 池の周りの林は草と粗い土、町の中は砂のまだら、外は砂
        double dp = Math.hypot(u - POOL_U, v - POOL_V);
        if (inside(u, v) && dp < 26) col[g] = k < 10 ? GRASS : k < 15 ? COARSE : SAND;
        else if (inside(u, v)) col[g] = k < 10 ? SAND : k < 14 ? SANDSTONE : k < 17 ? COARSE : PACKED_MUD;
        else col[g] = k < 17 ? SAND : SANDSTONE;
    }

    /** 町の壁(低い土の壁、狭間、門の上は拱)。 */
    private static void townWall(int u, int v, BlockState[] col, int g) {
        for (int y = 1; y <= WALL_H; y++) col[g + y] = y == WALL_H ? GRANITE : y == WALL_H - 1 ? tile(u, v) : wallMix(u, v, y, 0);
        if (Math.floorMod(u + v, 2) == 0) col[g + WALL_H + 1] = CUT;
        if (gate(u, v)) {
            for (int y = 1; y <= 4; y++) col[g + y] = AIR;
            col[g] = SMOOTH;
            boolean ns = Math.abs(u) <= GATE_HALF;
            int off = ns ? u : v - EW_V, half = ns ? MAIN_HALF : GATE_HALF;
            col[g + 4] = Math.abs(off) == half ? CHISELED : AIR;
            col[g + 5] = CHISELED;
            col[g + 6] = Math.abs(off) == half ? LANTERN : AIR;
        }
    }

    /** 湧き水の池: 深さ 2、縁は砂岩、水の上に睡蓮、縁に葦(砂糖黍)。 */
    private static void pool(int u, int v, BlockState[] col, int g) {
        int p = poolRing(u, v);
        if (p == 2) {
            double d = Math.hypot(u - POOL_U, v - POOL_V);
            col[g] = WATER;
            col[g - 1] = d < POOL_R - 2 ? WATER : SAND;
            col[g - 2] = SAND;
            if (rnd(u, v, 21, 9) == 0 && d < POOL_R - 1) col[g + 1] = LILY;
        } else if (p == 0) {
            col[g] = CUT;
            if (rnd(u, v, 22, 5) == 0) {
                col[g] = SAND;
                col[g + 1] = CANE;
                col[g + 2] = CANE;
            }
        }
    }

    // ---- 椰子(池の周りの林と、町の外)

    private static final int[][] PALMS = palms();

    private static int[][] palms() {
        List<int[]> p = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI * 2 / 14 + 0.2;
            double r = 18 + Math.floorMod(Noise.hash(i, 1, SEED + 31), 6);
            int u = POOL_U + (int) Math.round(Math.cos(a) * r), v = POOL_V + (int) Math.round(Math.sin(a) * r);
            if (street(u, v) || occupied(u, v, 3)) continue;
            p.add(new int[] {u, v, 6 + Math.floorMod(Noise.hash(i, 2, SEED + 31), 4)});
        }
        for (int i = 0; i < 18; i++) {
            int h = Noise.hash(i, 3, SEED + 33);
            double a = Math.floorMod(h, 360) * Math.PI / 180, r = 56 + Math.floorMod(h >> 9, 5);
            int u = (int) Math.round(Math.cos(a) * r), v = (int) Math.round(Math.sin(a) * r);
            if (Math.abs(u) <= 4 || Math.abs(v - EW_V) <= 4) continue;
            p.add(new int[] {u, v, 5 + Math.floorMod(h >> 14, 4)});
        }
        return p.toArray(new int[0][]);
    }

    private static boolean occupied(int u, int v, int m) {
        return nearPlan(u, v, m);
    }

    private static void palm(int u, int v, BlockState[] col, int g) {
        for (int[] p : PALMS) {
            int du = u - p[0], dv = v - p[1], h = p[2];
            if (Math.abs(du) > 3 || Math.abs(dv) > 3) continue;
            if (du == 0 && dv == 0) {
                for (int y = 1; y <= h; y++) col[g + y] = Blocks.JUNGLE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
                col[g + h + 1] = PALM_LEAVES;
            } else if (du == 0 || dv == 0 || Math.abs(du) == Math.abs(dv) && Math.abs(du) <= 2) {
                int d = Math.max(Math.abs(du), Math.abs(dv));
                col[g + h + (d == 3 ? -1 : 0)] = PALM_LEAVES;
            }
        }
    }

    // ---- 通りと空き地の物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static boolean free(int u, int v) {
        if (!inside(u, v) || street(u, v) || poolRing(u, v) >= 0) return false;
        if (Math.hypot(u, v) > WALL_IN - 2) return false;
        if (occupied(u, v, 2)) return false;
        for (int[] p : PALMS) if (Math.abs(u - p[0]) <= 2 && Math.abs(v - p[1]) <= 2) return false;
        return true;
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 屋台の通り(東西の通りの両脇、広場の外)
        for (int u = -40; u <= 40; u += 8) {
            if (Math.abs(u) <= PLAZA_HALF + 2) continue;
            if (free(u, EW_V - 4)) p.add(new TownDetail.Prop(TownDetail.Type.STALL, u, EW_V - 4, 2, Noise.hash(u, 1, SEED + 80)));
            if (free(u + 4, EW_V + 4)) p.add(new TownDetail.Prop(TownDetail.Type.STALL, u + 4, EW_V + 4, 0, Noise.hash(u, 2, SEED + 80)));
        }
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, LODE_U + 5, LODE_V - 5, 2, SEED + 81));
        TownDetail.Type[] kinds = {TownDetail.Type.CRATES, TownDetail.Type.CART, TownDetail.Type.PLANTER, TownDetail.Type.BENCH, TownDetail.Type.POST_LAMP,
                TownDetail.Type.WELL, TownDetail.Type.CRATES};
        TownDetail.fill(p, (int) WALL_IN, 7, SEED + 82, ZahraLayout::free, kinds);
        return p;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
