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
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の都シルヴァラ(P4。純関数。配置 1: 依頼者の決定 2026-11-12)。
 * 北に精霊を祀る巨木(根元のうろに祠、幹に螺旋の階段、上に展望台)。中心の広場(転移地点)から北へ参道。
 * 東西の通り(街道が通る)、南の市場通りと市場の屋根 2 つ。広場の四隅に施設(ギルド・宿・店・銀行)と鍛冶場。
 * 東西に家(外観の型は地区ごと: Style)。外周は躑躅の生け垣で、東・西・南に門。
 * 座標は都の中心からの (u, v)。北 = −v。地面の高さは都の整地の高さ(WorldLayout.City.y)。
 */
public final class SilvaraLayout {

    public static final WorldLayout.City CITY = WorldLayout.city("silvara");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();
    /** 宿の 1 階のカードの卓の始まり(町の座標)。 */
    public static final int INN_CARD_U = -14, INN_CARD_V = -18;
    /** 描く範囲(中心からの距離)。 */
    public static final int R = 92;
    /** 巨木の根元の中心、幹の半径、幹の高さ、展望台の高さ、階段 1 周の上がり幅、階段の始まりの向き(北から時計回り)。 */
    // 大きく神聖に(依頼者の指示 2026-11-18): 幹の半径 6 → 9、高さ 74 → 110、展望台 64 → 96、樹冠の半径 26 → 40
    public static final int TREE_U = 0, TREE_V = -55, TRUNK_TOP = 110, DECK = 96, RISE = 16;
    public static final double TRUNK_R = 9, STAIR_IN = 9.5, STAIR_OUT = 12.5, DECK_OUT = 18, A0 = Math.PI + 0.45;
    /** 樹冠の中心の高さと、横・縦の半径。 */
    public static final int CROWN_Y = 114, CROWN_RX = 40, CROWN_RY = 18;

    private static final int SEED = WorldShape.SEED + 900;

    /** 建物と道と広場(tools/gen_silvara.py が書く型。作り直し 2026-11-18)。 */
    public static final TownPlan PLAN = new TownPlan("silvara", CX, CZ, G);

    /** 巨木の根(根元からの先端の位置)。南(参道の側)には伸ばさない。 */
    private static final int[][] ROOTS = {{-36, -9}, {-27, -30}, {0, -39}, {27, -30}, {36, -9}, {-24, 14}, {24, 14}};

    private SilvaraLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), PATH = of(Blocks.DIRT_PATH), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            COBBLE = of(Blocks.COBBLESTONE), BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS),
            LOG = of(Blocks.DARK_OAK_LOG), PLANKS = of(Blocks.DARK_OAK_PLANKS), SPRUCE = of(Blocks.SPRUCE_PLANKS), MUD = of(Blocks.MUD_BRICKS), GLASS = of(Blocks.GLASS),
            MOSS = of(Blocks.MOSS_BLOCK), FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            AZALEA = leaves(Blocks.AZALEA_LEAVES), BLOOM = leaves(Blocks.FLOWERING_AZALEA_LEAVES), DARK_LEAVES = leaves(Blocks.DARK_OAK_LEAVES),
            SHROOM = of(Blocks.SHROOMLIGHT), HAY = of(Blocks.HAY_BLOCK), MELON = of(Blocks.MELON), PUMPKIN = of(Blocks.PUMPKIN), ANVIL = of(Blocks.ANVIL),
            CAULDRON = of(Blocks.CAULDRON), SHORT_GRASS = of(Blocks.SHORT_GRASS), FERN = of(Blocks.FERN), ALLIUM = of(Blocks.ALLIUM),
            LILY = of(Blocks.LILY_OF_THE_VALLEY), OXEYE = of(Blocks.OXEYE_DAISY), CORNFLOWER = of(Blocks.CORNFLOWER),
            PACKED_MUD = of(Blocks.PACKED_MUD), CALCITE = of(Blocks.CALCITE), BIRCH = of(Blocks.BIRCH_PLANKS), TILES = of(Blocks.DEEPSLATE_TILES),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG), DARK_WOOD = of(Blocks.DARK_OAK_WOOD),
            SPRUCE_WOOD = of(Blocks.SPRUCE_WOOD), STONE_FLOOR = of(Blocks.POLISHED_ANDESITE),
            OAK_LOG = of(Blocks.OAK_LOG), STRIPPED_DARK_OAK = of(Blocks.STRIPPED_DARK_OAK_LOG), OAK_PLANKS = of(Blocks.OAK_PLANKS),
            WHITE_TERRACOTTA = of(Blocks.WHITE_TERRACOTTA), DEEP_COBBLE = of(Blocks.COBBLED_DEEPSLATE), TUFF_BRICKS = of(Blocks.TUFF_BRICKS),
            MANGROVE = of(Blocks.MANGROVE_PLANKS), OAK_WOOD = of(Blocks.OAK_WOOD), MANGROVE_WOOD = of(Blocks.MANGROVE_WOOD),
            OAK_LEAVES = leaves(Blocks.OAK_LEAVES), RED_BRICKS = of(Blocks.BRICKS),
            // 作り直し(2026-11-15): 青緑と橙の屋根、継ぎはぎの石の土台
            TEAL = of(Blocks.WAXED_OXIDIZED_CUT_COPPER), SAGE = of(Blocks.WAXED_WEATHERED_CUT_COPPER), ACACIA = of(Blocks.ACACIA_PLANKS),
            ANDESITE = of(Blocks.ANDESITE), TUFF = of(Blocks.TUFF), MOSS_CARPET = of(Blocks.MOSS_CARPET), WHITE = of(Blocks.CALCITE),
            // 大きく神聖に(2026-11-18): 注連縄と紙垂、祠の灯り、花びら、光る実の蔓、蛙の灯り
            WHITE_WOOL = of(Blocks.WHITE_WOOL), SEA = of(Blocks.SEA_LANTERN), CLUSTER = of(Blocks.AMETHYST_CLUSTER), FROG = of(Blocks.PEARLESCENT_FROGLIGHT),
            PETALS = Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, 3),
            GLOW_VINE = Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(net.minecraft.world.level.block.CaveVinesPlantBlock.BERRIES, true),
            GLOW_TIP = Blocks.CAVE_VINES.defaultBlockState().setValue(net.minecraft.world.level.block.CaveVinesBlock.BERRIES, true);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.MUD_BRICKS, Blocks.GLASS, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_DOOR,
            Blocks.DARK_OAK_STAIRS, Blocks.HAY_BLOCK, Blocks.MELON, Blocks.ANVIL, Blocks.CAULDRON, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY,
            Blocks.PACKED_MUD, Blocks.CALCITE, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.STRIPPED_SPRUCE_LOG,
            Blocks.DARK_OAK_WOOD, Blocks.SPRUCE_WOOD, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.MOSS_BLOCK, Blocks.DARK_OAK_LOG,
            Blocks.STRIPPED_DARK_OAK_LOG, Blocks.OAK_STAIRS, Blocks.WHITE_TERRACOTTA, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF_BRICKS, Blocks.MANGROVE_PLANKS,
            Blocks.MANGROVE_STAIRS, Blocks.MUD_BRICK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.OAK_DOOR, Blocks.BIRCH_DOOR, Blocks.MANGROVE_DOOR, Blocks.OAK_WOOD,
            Blocks.MANGROVE_WOOD, Blocks.BRICKS, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS, Blocks.WAXED_WEATHERED_CUT_COPPER,
            Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_STAIRS, Blocks.ANDESITE, Blocks.TUFF, Blocks.MOSS_CARPET, Blocks.VINE,
            Blocks.SPRUCE_TRAPDOOR, Blocks.WHITE_WOOL, Blocks.SEA_LANTERN, Blocks.AMETHYST_CLUSTER, Blocks.PEARLESCENT_FROGLIGHT, Blocks.PINK_PETALS,
            Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Blocks.SHROOMLIGHT);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis axis) {
        return s.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState eave(Direction facing) {
        return Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    /** 壁に付く蔦(付く面 = 壁の向き)。 */
    private static BlockState vine(Direction toWall) {
        return Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(toWall), true);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ。真ん中の広場と転移地点は、この後に WorldShape が描く)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 140); i++) col[i] = AIR;
        col[g] = TownDetail.grass(x, z, SEED + 30);
        ground(x, z, u, v, col, g);
        PLAN.apply(x, z, col);
        // 宿の 1 階の酒場のカードの卓と敷物(依頼者の決定 2026-11-14。tavern/CardTables の silvara と合わせる。宿の型はこの場所を空けてある)
        BlockState card = com.mmmo.tavern.CardTables.layout(u, v, INN_CARD_U, INN_CARD_V, net.minecraft.core.Direction.EAST);
        if (card != null) col[g + 1] = card;
        tree(x, z, u, v, col, g);
    }

    private static void ground(int x, int z, int u, int v, BlockState[] col, int g) {
        double r = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        // 外周の生け垣と門(東・西・南)
        if (r >= 85 && r < 87.5) {
            boolean eastWest = Math.abs(v) <= 5 && Math.abs(u) > 50, south = Math.abs(u) <= 6 && v > 50;
            if (eastWest || south) {
                if ((eastWest && Math.abs(v) == 5) || (south && Math.abs(u) == 6)) {
                    for (int i = g + 1; i <= g + 4; i++) col[i] = LOG;
                }
                col[g + 5] = PLANKS;
                if ((eastWest && v == 0) || (south && u == 0)) col[g + 4] = HANGING;
            } else {
                col[g + 1] = q < 0.25 ? BLOOM : AZALEA;
                col[g + 2] = AZALEA;
            }
        }
        // 参道の木の門(2 つ)と灯り
        if ((v == -20 || v == -34) && Math.abs(u) <= 5) {
            if (Math.abs(u) == 4) for (int i = g + 1; i <= g + 5; i++) col[i] = LOG;
            if (Math.abs(u) <= 5) col[g + 6] = PLANKS;
            if (u == 0) col[g + 5] = HANGING;
            if (Math.abs(u) == 4) return;
        }
    }

    private static double trunkR(int hrel) {
        if (hrel <= 10) return TRUNK_R + (10 - hrel) * 0.6;
        if (hrel > 80) return TRUNK_R - (hrel - 80) * 0.08;
        return TRUNK_R;
    }

    private static double seg(double px, double pz, double ax, double az, double bx, double bz, double[] t) {
        double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        double tt = Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2));
        t[0] = tt;
        return Math.hypot(ax + tt * dx - px, az + tt * dz - pz);
    }

    private static void tree(int x, int z, int u, int v, BlockState[] col, int g) {
        int du = u - TREE_U, dv = v - TREE_V;
        double d = Math.hypot(du, dv);
        if (d > CROWN_RX + 4) return;
        double[] t = new double[1];
        // 根: 根元から盛り上がって、先へ行くほど細く低い
        for (int[] root : ROOTS) {
            double sd = seg(du, dv, 0, 0, root[0], root[1], t);
            double rad = 4.5 * (1 - t[0]) + 1.0;
            if (sd >= rad) continue;
            int top = g + (int) Math.round((rad - sd) * 1.4 + 3.5 * (1 - t[0]));
            for (int i = g + 1; i <= top; i++) col[i] = Noise.rand01(x * 3 + i, z, SEED + 51) < 0.12 ? MOSS : LOG;
            // 根の上の光る苔(神聖の印)
            if (top + 1 < col.length && Noise.rand01(x, z * 7, SEED + 52) < 0.08) col[top + 1] = MOSS_CARPET;
        }
        // 幹: 根元は広がり、根元のうろに祠(南に入口)
        for (int hrel = 0; hrel <= TRUNK_TOP; hrel++) {
            int i = g + hrel;
            if (d >= trunkR(hrel)) continue;
            // 根元のうろ(半径 5.5・高さ 9。南に高さ 5 の入口)。中は光る
            if (hrel >= 1 && hrel <= 9 && d < 5.5) {
                col[i] = hrel == 9 && Noise.rand01(x * 5, z * 3, SEED + 53) < 0.3 ? SHROOM : AIR;
                continue;
            }
            if (hrel >= 1 && hrel <= 5 && dv > 0 && Math.abs(du) <= 1) {
                col[i] = AIR;
                continue;
            }
            if (hrel == 0) {
                col[i] = d < 5.5 ? (d > 4.5 && Math.floorMod(du + dv, 3) == 0 ? SHROOM : MOSS) : LOG;
                continue;
            }
            // 注連縄(幹に巻いた干し草の綱と、垂れる白い紙の代わりの白い羊毛)
            if ((hrel == 12 || hrel == 13) && d >= trunkR(hrel) - 1) {
                col[i] = HAY;
                continue;
            }
            col[i] = d > trunkR(hrel) - 1.2 && Noise.rand01(x * 7 + hrel, z, SEED + 11) < 0.14 ? MOSS : LOG;
        }
        // 注連縄の外側に垂れる紙垂(白い羊毛、8 方向)
        if (d >= trunkR(12) && d < trunkR(12) + 1) {
            double ang = Math.atan2(du, -dv);
            if (Math.abs(ang * 4 / Math.PI - Math.round(ang * 4 / Math.PI)) < 0.12) {
                col[g + 11] = WHITE_WOOL;
                col[g + 10] = WHITE_WOOL;
            }
        }
        // 祠(うろの奥: 彫った石の台と海の灯籠、両脇に紫水晶の結晶と灯り)
        if (du == 0 && dv == -2) {
            col[g + 1] = CHISELED;
            col[g + 2] = SEA;
        }
        if (Math.abs(du) == 2 && dv == -3) {
            col[g + 1] = CHISELED;
            col[g + 2] = CLUSTER;
        }
        if (Math.abs(du) == 3 && dv == 0) col[g + 1] = LANTERN;
        // 根元の花びら(神聖な森の床)
        if (d >= 9 && d < 30 && col[g + 1].isAir() && Noise.rand01(x * 13, z * 11, SEED + 54) < 0.18) col[g + 1] = PETALS;
        crown(x, z, du, dv, d, col, g);
        // 螺旋の階段(幹の外側。半分の段で上る)と手すり
        double a = Math.atan2(du, -dv);
        if (a < 0) a += Math.PI * 2;
        double s = ((a - A0) % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2) / (Math.PI * 2);
        for (int turn = 0; turn * RISE <= DECK; turn++) {
            double h = (s + turn) * RISE;
            if (h > DECK) continue;
            int yb = g + (int) Math.floor(h);
            boolean halfStep = h - Math.floor(h) >= 0.5;
            if (d >= STAIR_IN && d < STAIR_OUT) {
                col[yb] = SPRUCE;
                int feet = yb + 1;
                if (halfStep) col[feet++] = SLAB;
                for (int i = feet; i <= feet + 2 && i < col.length; i++) col[i] = AIR;
            } else if (d >= STAIR_OUT && d < STAIR_OUT + 1 && h >= 2) {
                col[yb + 1] = SPRUCE_FENCE;
            }
        }
        // 展望台(階段の最後の 1/4 周の上は穴にして、階段から上がれるようにする)
        boolean hole = d >= STAIR_IN && d < STAIR_OUT && s > 0.72;
        if (d >= STAIR_IN && d < DECK_OUT && !hole) {
            col[g + DECK] = SPRUCE;
            for (int i = g + DECK + 1; i <= g + DECK + 3; i++) col[i] = AIR;
        } else if (d >= DECK_OUT && d < DECK_OUT + 1) {
            col[g + DECK + 1] = SPRUCE_FENCE;
            for (int i = g + DECK + 2; i <= g + DECK + 3; i++) col[i] = AIR;
            if (Math.floorMod(Noise.hash(u, v, SEED + 19), 9) == 0) col[g + DECK + 2] = LANTERN;
        }
        weeping(x, z, d, col, g);
        for (int k = 0; k < PODS.length; k++) pod(k, x, z, du, dv, col, g);
    }

    /** 枝と樹冠(都の外へ張り出す所も描く: crownOnly)。 */
    private static void crown(int x, int z, int du, int dv, double d, BlockState[] col, int g) {
        double[] t = new double[1];
        // 枝: 幹から 10 方向へ、外ほど高く
        for (int j = 0; j < 10; j++) {
            double a = j * Math.PI / 5 + 0.39, ex = Math.sin(a) * 34, ez = -Math.cos(a) * 34;
            double sd = seg(du, dv, Math.sin(a) * 7, -Math.cos(a) * 7, ex, ez, t);
            if (sd > 1.8 - t[0] * 0.6) continue;
            int y = g + 98 + (int) Math.round(t[0] * 12);
            if (y + 1 < col.length) {
                col[y] = LOG;
                if (sd < 0.9 && t[0] < 0.6) col[y + 1] = LOG;
            }
        }
        // 樹冠: でこぼこの楕円体。躑躅がまじり、中に灯り
        for (int i = g + CROWN_Y - CROWN_RY - 1; i <= g + CROWN_Y + CROWN_RY + 1 && i < col.length; i++) {
            if (col[i] != AIR) continue;
            double ny = (i - g - CROWN_Y) / (double) CROWN_RY, q = (d / CROWN_RX) * (d / CROWN_RX) + ny * ny;
            double lump = Noise.fbm(x / 6.0 + i * 0.13, z / 6.0 - i * 0.11, 2, SEED + 13);
            if (q >= 0.78 + 0.45 * lump) continue;
            double pick = Noise.rand01(x * 31 + i, z, SEED + 17);
            // 中の灯り(光る茸と蛙の灯り)を増やし、外側は花の咲く躑躅を多めに(神聖に)
            col[i] = q < 0.6 && pick < 0.03 ? (pick < 0.012 ? FROG : SHROOM) : pick < 0.45 ? DARK_LEAVES : pick < 0.75 ? AZALEA : BLOOM;
        }
    }

    /** 樹冠が都の縁(半径 R)の外へ張り出す列か。 */
    public static boolean crownReach(int x, int z) {
        int du = x - CX - TREE_U, dv = z - CZ - TREE_V;
        return !covers(x, z) && Math.hypot(du, dv) <= CROWN_RX + 4;
    }

    /** 都の外の列に、樹冠と枝と垂れる蔓だけを描く(高い所の空気だけを書き換える)。 */
    public static void crownOnly(int x, int z, BlockState[] col) {
        int du = x - CX - TREE_U, dv = z - CZ - TREE_V, g = G - WorldShape.MIN_Y;
        double d = Math.hypot(du, dv);
        crown(x, z, du, dv, d, col, g);
        weeping(x, z, d, col, g);
    }

    // ---- 樹上の家(作り直し 2026-11-15: 巨木の幹に張り付く家。螺旋の階段の外に床を張り、階段から渡る)

    /** 樹上の家の床の高さ(根元から)。螺旋の階段がその高さで通る向きに置く。 */
    public static final int[] PODS = {16, 36, 56, 76};
    /** 家の中心の幹からの距離、床の半径、家の半幅、壁の高さ。 */
    public static final double POD_DIST = 20, POD_R = 5.5;
    public static final int POD_HALF = 2, POD_H = 4;

    /** k 番目の家の向き(北から時計回りの角)。 */
    public static double podAngle(int k) {
        double s = PODS[k] / (double) RISE;
        return A0 + (s - Math.floor(s)) * Math.PI * 2;
    }

    /** k 番目の家の中心(巨木の根元からの du, dv)。 */
    public static double[] podCenter(int k) {
        double a = podAngle(k);
        return new double[] {Math.sin(a) * POD_DIST, -Math.cos(a) * POD_DIST};
    }

    private static void pod(int k, int x, int z, int du, int dv, BlockState[] col, int g) {
        double[] c = podCenter(k);
        double a = podAngle(k);
        double fx = Math.sin(a), fz = -Math.cos(a);
        // 家の座標(前 = 幹から外、横)
        double pu = du - c[0], pv = dv - c[1];
        double out = pu * fx + pv * fz, side = pu * fz * -1 + pv * fx;  // side は右手
        double r = Math.hypot(pu, pv), d = Math.hypot(du, dv);
        int floor = g + PODS[k];
        if (floor + POD_H + 8 >= col.length) return;
        // 支え: 幹から床の下へ斜めの梁(2 本)
        for (int bsgn = -1; bsgn <= 1; bsgn += 2) {
            double sx = fx * 0 + fz * -1 * bsgn * 1.5, sz = fz * 0 + fx * bsgn * 1.5;
            double[] t = new double[1];
            double sd = seg(du, dv, fx * TRUNK_R + sx, fz * TRUNK_R + sz, c[0] + sx, c[1] + sz, t);
            if (sd < 0.75) {
                int y = floor - 1 - (int) Math.round((1 - t[0]) * 5);
                if (col[y].isAir()) col[y] = DARK_WOOD;
            }
        }
        if (r > POD_R + 0.5) return;
        boolean house = Math.abs(out) <= POD_HALF + 0.5 && Math.abs(side) <= POD_HALF + 0.5;
        boolean wallRing = house && (Math.abs(out) > POD_HALF - 0.5 || Math.abs(side) > POD_HALF - 0.5);
        // 床(階段と重なる所は階段のまま)
        if (d >= STAIR_OUT) {
            col[floor] = r > POD_R - 0.8 ? STRIPPED_DARK_OAK : SPRUCE;
            for (int i = floor + 1; i <= floor + POD_H + 7; i++) if (!house || !wallRing) col[i] = AIR;
            // 縁の手すり(階段の側は空ける)と、床の下に垂れる蔦
            boolean towardStair = out < -1.5;
            if (r > POD_R - 0.8 && !towardStair && !house) {
                col[floor + 1] = SPRUCE_FENCE;
                if (Noise.rand01(x * 3, z * 5, SEED + 41) < 0.25) col[floor + 2] = LANTERN;
            }
            if (r > POD_R - 1.5 && Noise.rand01(x * 11, z * 7, SEED + 42) < 0.35) {
                int len = 2 + Math.floorMod(Noise.hash(x, z, SEED + 43), 5);
                for (int i = floor - 1; i >= floor - len; i--) if (col[i].isAir()) col[i] = hangVine();
            }
        } else if (d >= STAIR_OUT - 0.01 || d >= STAIR_IN) {
            // 階段の手すりを、家への渡り口だけ外す
            for (int i = floor + 1; i <= floor + 2; i++) if (col[i].getBlock() == Blocks.SPRUCE_FENCE) col[i] = AIR;
        }
        if (d >= STAIR_OUT - 1 && d < STAIR_OUT + 1) for (int i = floor - 1; i <= floor + 2; i++) if (col[i].getBlock() == Blocks.SPRUCE_FENCE) col[i] = AIR;
        if (!house || d < STAIR_OUT) return;
        // 家: 1 段目は苔の石、上は白壁に木組み。扉は幹の側、窓は横と外。急な屋根(青緑)
        boolean corner = Math.abs(out) > POD_HALF - 0.5 && Math.abs(side) > POD_HALF - 0.5;
        boolean door = out < -POD_HALF + 0.5 && Math.abs(side) < 0.5;
        if (wallRing) {
            for (int i = floor + 1; i <= floor + POD_H; i++) {
                int y = i - floor;
                BlockState w;
                if (door && y <= 2) w = AIR;
                else if (corner || y == POD_H) w = STRIPPED_DARK_OAK;
                else if (y == 1) w = Noise.rand01(x * 7, z * 3 + y, SEED + 44) < 0.5 ? MOSSY_COBBLE : MOSSY_BRICKS;
                else if (y == 2 && !door && (Math.abs(side) < 0.5 || Math.abs(out) < 0.5)) w = GLASS;
                else w = WHITE;
                col[i] = w;
            }
        }
        // 屋根: 棟は外へ向く。横へ下る切妻
        double across = Math.abs(side);
        int ry = floor + POD_H + 1 + (int) Math.floor((POD_HALF + 1.5 - across) * 1.6);
        if (across <= POD_HALF + 1.5 && Math.abs(out) <= POD_HALF + 1.5) {
            for (int i = floor + POD_H + 1; i <= ry; i++) {
                boolean shell = i >= ry - 1;
                if (shell) col[i] = Noise.rand01(x + i, z, SEED + 45) < 0.12 ? MOSS : TEAL;
                else if (Math.abs(out) > POD_HALF - 0.5 && across <= POD_HALF + 0.5) col[i] = WHITE;  // 妻壁
            }
        }
        if (Math.abs(out) < 0.5 && Math.abs(side) < 0.5) col[floor + POD_H] = HANGING;
    }

    /** 下へ垂れる蔦(上の物に付く)。 */
    private static BlockState hangVine() {
        return Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.UP, true);
    }

    /** 樹冠の下に垂れる蔦(作り直し 2026-11-15)。階段・展望台・家のある所は空ける。 */
    private static void weeping(int x, int z, double d, BlockState[] col, int g) {
        if (d < DECK_OUT + 1.5 || d > CROWN_RX) return;
        if (Noise.rand01(x * 17, z * 13, SEED + 46) >= 0.3) return;
        int low = -1;
        for (int i = g + CROWN_Y - CROWN_RY - 1; i <= g + CROWN_Y; i++) if (!col[i].isAir()) {
            low = i;
            break;
        }
        if (low < 0) return;
        int len = 4 + Math.floorMod(Noise.hash(x, z, SEED + 47), 14);
        boolean glow = Noise.rand01(x * 5, z * 19, SEED + 48) < 0.4;   // 光る実の蔓(神聖に)
        int bottom = Math.max(g + 14, low - len);
        for (int i = low - 1; i >= bottom; i--) {
            if (!col[i].isAir()) break;
            col[i] = glow ? (i == bottom ? GLOW_TIP : GLOW_VINE) : hangVine();
        }
    }
}
