package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * エルダ大森林の川港の町トルヴァ(P4。純関数。配置 A「両岸の町」: 依頼者の決定 2026-11-12)。
 * エルダの川が町の真ん中を流れる(川の線は自然の川の中心を測って決める)。両岸は石の岸壁と遊歩道。
 * 東西の大通りは石橋で川を渡り、南に屋根付きの木の橋。西岸 = 広場(転移地点)・施設・水車小屋・筏の船着き場、
 * 東岸 = 製材所・水車小屋・丸太置き場。岸には半分水に掛かる高床の家。家の型は川べりの 4 つ(板張り・漆喰・倉庫・高床)。
 * 作り直し(依頼者の指示 2026-11-18): 道・広場・全部の建物は tools/gen_torva.py が書く型({@link #PLAN})。ここに残すのは川・岸壁・遊歩道・橋・船着き場・生け簀・水車の輪・川の門。
 * 座標は町の中心からの (u, v)。北 = −v。地面の高さは G(水面 SEA の 3 つ上)。
 */
public final class TorvaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("torva");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲(中心からの距離)。 */
    public static final int R = 62;
    /** 川の中心からの距離で決める帯: 水、岸壁、遊歩道、川に沿う通りの中心(型の道)。 */
    public static final double WET = 8.5, QUAY = 9.5, PROMENADE = 12.5;
    public static final int STREET = 31;
    /** 屋根付きの橋の通り(v)、船着き場の桟橋(v)、水車の中心(v)、水車の軸の高さと半径。 */
    public static final int COVERED_V = 30, WHEEL_Y = WorldShape.SEA + 1, WHEEL_R = 4;
    public static final int[] PIERS = {36, 43, 50};
    /** 屋根付きの橋の、柵の柱の間隔。 */
    private static final int POST_STEP = 4;
    /** 川の底の高さ。 */
    public static final int BED = WorldShape.SEA - 4;

    private static final int SEED = WorldShape.SEED + 1100;
    private static final int OFF = R + 8;
    /** 川の中心の u(v ごと。自然の川の中心を測って、なだらかにした物)。 */
    private static final double[] RIVER = river();

    /** 広場の中心(大通りと西の通りの交わる所)。転移地点はここ。広場の半径は型の方(11)。 */
    public static final int PLAZA_U = (int) Math.round(cu(0) - STREET);

    /** 道と建物(作り直し 2026-11-18: tools/gen_torva.py が書く型と torva.json)。 */
    public static final TownPlan PLAN = new TownPlan("torva", CX, CZ, G);
    /** 水車(川の側 −1 西岸・1 東岸, 輪の中心の v)。水車小屋は PLAN の mill_0・mill_1(tools/gen_torva.py の MILLS と同じ)。 */
    public static final int[][] MILLS = {{-1, -35}, {1, -21}};

    private TorvaLayout() {}

    // ---- 川

    private static double[] river() {
        double[] raw = new double[OFF * 2 + 1];
        for (int v = -OFF; v <= OFF; v++) {
            double best = Double.MAX_VALUE;
            int at = 0;
            for (int u = -60; u <= 60; u++) {
                double d = Continent.riverDist(CX + u, CZ + v, 200);
                if (d < best) {
                    best = d;
                    at = u;
                }
            }
            raw[v + OFF] = at;
        }
        double[] out = new double[raw.length];
        for (int i = 0; i < raw.length; i++) {
            double sum = 0;
            int n = 0;
            for (int j = Math.max(0, i - 8); j <= Math.min(raw.length - 1, i + 8); j++) {
                sum += raw[j];
                n++;
            }
            out[i] = sum / n;
        }
        return out;
    }

    /** 川の中心の u。 */
    public static double cu(int v) {
        return RIVER[Math.max(0, Math.min(RIVER.length - 1, v + OFF))];
    }

    /** 川の中心からの距離。 */
    public static double dw(int u, int v) {
        return Math.abs(u - cu(v));
    }

    /** 川の側(−1 西岸・1 東岸)。 */
    public static int side(int u, int v) {
        return u < cu(v) ? -1 : 1;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 通り

    /** 船着き場の桟橋と筏の行(西岸の水と岸)。 */
    private static boolean pierRow(int u, int v) {
        if (side(u, v) > 0 || dw(u, v) >= PROMENADE) return false;
        for (int p : PIERS) if (v >= p - 1 && v <= p + 4) return true;
        return false;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), PATH = of(Blocks.DIRT_PATH), WATER = of(Blocks.WATER),
            GRAVEL = of(Blocks.GRAVEL), SAND = of(Blocks.SAND), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS),
            WALL = of(Blocks.STONE_BRICK_WALL), LODESTONE = of(Blocks.LODESTONE), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), FENCE = of(Blocks.SPRUCE_FENCE),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), OAK = of(Blocks.OAK_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), BIRCH = of(Blocks.BIRCH_PLANKS),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG), OAK_LOG = of(Blocks.OAK_LOG),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), STRIPPED_OAK = of(Blocks.STRIPPED_OAK_LOG), CALCITE = of(Blocks.CALCITE),
            WHITE_TERRACOTTA = of(Blocks.WHITE_TERRACOTTA), PACKED_MUD = of(Blocks.PACKED_MUD), GLASS = of(Blocks.GLASS),
            HAY = of(Blocks.HAY_BLOCK), CHAIN = of(Blocks.CHAIN), STONECUTTER = of(Blocks.STONECUTTER), ANVIL = of(Blocks.ANVIL),
            CAULDRON = of(Blocks.CAULDRON), SHORT_GRASS = of(Blocks.SHORT_GRASS), FERN = of(Blocks.FERN), POPPY = of(Blocks.POPPY),
            DANDELION = of(Blocks.DANDELION), CORNFLOWER = of(Blocks.CORNFLOWER), AZURE = of(Blocks.AZURE_BLUET), TILES = of(Blocks.DEEPSLATE_TILES),
            MANGROVE = of(Blocks.MANGROVE_PLANKS), RED_BRICKS = of(Blocks.BRICKS), BARREL_LIKE = of(Blocks.COMPOSTER),
            // 作り直し(2026-11-15): 川港は橙と赤茶の屋根、継ぎはぎの石の腰
            ACACIA = of(Blocks.ACACIA_PLANKS), COPPER = of(Blocks.WAXED_CUT_COPPER), ANDESITE = of(Blocks.ANDESITE), TUFF = of(Blocks.TUFF),
            LILY_PAD = of(Blocks.LILY_PAD), SEAGRASS = of(Blocks.SEAGRASS);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRAVEL, Blocks.SAND, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.LODESTONE, Blocks.LANTERN, Blocks.SPRUCE_FENCE,
            Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
            Blocks.OAK_LOG, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA, Blocks.PACKED_MUD, Blocks.GLASS,
            Blocks.HAY_BLOCK, Blocks.CHAIN, Blocks.STONECUTTER, Blocks.ANVIL, Blocks.CAULDRON, Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER,
            Blocks.AZURE_BLUET, Blocks.DEEPSLATE_TILES, Blocks.MANGROVE_PLANKS, Blocks.BRICKS, Blocks.COMPOSTER, Blocks.SPRUCE_STAIRS,
            Blocks.DARK_OAK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.MANGROVE_STAIRS, Blocks.BRICK_STAIRS, Blocks.OAK_STAIRS, Blocks.SPRUCE_DOOR,
            Blocks.OAK_DOOR, Blocks.DARK_OAK_DOOR, Blocks.BIRCH_DOOR, Blocks.DIRT_PATH, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.WATER,
            Blocks.ACACIA_PLANKS, Blocks.ACACIA_STAIRS, Blocks.WAXED_CUT_COPPER, Blocks.WAXED_CUT_COPPER_STAIRS, Blocks.ANDESITE, Blocks.TUFF, Blocks.VINE,
            Blocks.LILY_PAD, Blocks.SEAGRASS);

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis axis) {
        return s.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double d = dw(u, v);
        int top = Math.min(col.length, g + 40);
        for (int i = g + 1; i < top; i++) col[i] = AIR;
        col[g] = TownDetail.grass(x, z, SEED + 30);
        if (d < QUAY) water(u, v, d, col, g);
        else ground(x, z, u, v, d, col, g);
        bridges(u, v, d, col, g);
        docks(u, v, d, col, g);
        pens(u, v, d, col, g);
        PLAN.apply(x, z, col);
        wheels(u, v, d, col, g);
        gate(u, v, col, g);
        if (u == PLAZA_U && v == 0) col[g + 1] = LODESTONE;
    }

    /** 川(水と底)と岸壁。 */
    // ---- 川の門(作り直し 2026-11-15): 町の北の川の両岸に石の円塔、塔の間に川をまたぐ屋根付きの渡り廊下

    /** 門の v、塔の中心の川の中心からの距離、塔の半径、塔の壁の高さ、渡り廊下の床の高さ(地面から)。 */
    public static final int GATE_V = -57, GATE_TOP = 12, WALK_Y = 7;
    public static final double GATE_D = 9.5, GATE_TR = 2.6;

    /** s(−1 西・1 東)の塔の中心の u。 */
    public static double gateTowerU(int s) {
        return cu(GATE_V) + s * GATE_D;
    }

    private static void gate(int u, int v, BlockState[] col, int g) {
        int bed = BED - WorldShape.MIN_Y, dv = v - GATE_V;
        double w = gateTowerU(-1), e = gateTowerU(1);
        // 渡り廊下(塔の壁の内側まで)
        if (Math.abs(dv) <= 2 && u > w + GATE_TR - 0.5 && u < e - GATE_TR + 0.5) {
            int f = g + WALK_Y;
            int along = (int) Math.round(u - w);
            if (Math.abs(dv) <= 1) {
                col[f] = SPRUCE;
                if (Math.abs(dv) == 1) {
                    boolean post = Math.floorMod(along, 3) == 0;
                    for (int y = 1; y <= 3; y++) col[f + y] = post ? log(STRIPPED_SPRUCE, Direction.Axis.Y) : y == 2 && Math.floorMod(along, 3) == 1 ? GLASS : CALCITE;
                    col[f + 4] = log(SPRUCE_LOG, Direction.Axis.X);
                    // 床の下の持ち送り
                    if (post) col[f - 1] = stair(Blocks.SPRUCE_STAIRS, dv > 0 ? Direction.NORTH : Direction.SOUTH, true);
                } else {
                    for (int y = 1; y <= 3; y++) col[f + y] = AIR;
                    if (Math.floorMod(along, 4) == 2) col[f + 4] = HANGING;
                    col[f + 5] = ACACIA;
                    col[f + 6] = ACACIA;
                }
            }
            // 切妻の屋根(棟は u に沿う)
            int k = 2 - Math.abs(dv);
            Direction up = dv > 0 ? Direction.NORTH : Direction.SOUTH;
            col[f + 4 + k] = k == 2 ? ACACIA : stair(Blocks.ACACIA_STAIRS, up, false);
            return;
        }
        // 塔
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            double tu = gateTowerU(sgn), dist = Math.hypot(u - tu, dv);
            if (dist > GATE_TR + 1.5) continue;
            int top = g + GATE_TOP;
            if (dist <= GATE_TR + 0.5) {
                boolean wall = dist > GATE_TR - 0.7;
                for (int i = bed; i <= g; i++) col[i] = stone(u, v, i);
                for (int i = g + 1; i <= top; i++) {
                    int y = i - g;
                    boolean slit = (u == Math.round(tu) || v == GATE_V) && (y == 4 || y == 10) && !(v == GATE_V && y >= WALK_Y);
                    col[i] = !wall ? (y == WALK_Y ? SPRUCE : AIR) : slit ? GLASS : stone(u, v, i);
                }
                if (u == Math.round(tu) && v == GATE_V) col[g + 1] = LANTERN;
            }
            // 円錐の屋根(軒は 1 張り出す)と、てっぺんの柵と灯り
            int layer = (int) Math.floor(GATE_TR + 1.5 - dist);
            if (layer >= 0) col[top + 1 + layer] = Noise.rand01(u * 3, v + layer, SEED + 72) < 0.1 ? COPPER : ACACIA;
            if (u == Math.round(tu) && v == GATE_V) {
                int peak = top + 1 + (int) Math.floor(GATE_TR + 1.5);
                col[peak + 1] = FENCE;
                col[peak + 2] = LANTERN;
            }
        }
    }

    /** 塔の石(継ぎはぎ)。 */
    private static BlockState stone(int u, int v, int i) {
        double q = Noise.rand01(u * 7 + i, v * 3 - i, SEED + 73);
        return q < 0.3 ? MOSSY_COBBLE : q < 0.55 ? BRICKS : q < 0.7 ? ANDESITE : q < 0.82 ? MOSSY_BRICKS : COBBLE;
    }

    // ---- 生け簀(作り直し 2026-11-15): 東岸の北の川に、板の通路で区切った生け簀。通路は岸の高さで、杭で支える

    /** 生け簀の並ぶ v の範囲と、1 つの生け簀の長さ。川の中心から東へ PEN_IN〜WET。 */
    public static final int PEN_V0 = -54, PEN_V1 = -34, PEN_STEP = 5;
    public static final double PEN_IN = 1.5;

    /** 生け簀の通路か(岸の高さの板)。 */
    public static boolean penDeck(int u, int v) {
        if (v < PEN_V0 || v > PEN_V1 || side(u, v) != 1) return false;
        double d = dw(u, v);
        if (d < PEN_IN || d >= WET) return false;
        if (nearPlan(u, v, 1)) return false;
        int p = (int) Math.floor(d - PEN_IN), last = (int) Math.floor(WET - PEN_IN - 0.001);
        return p == 0 || p == last || Math.floorMod(v - PEN_V0, PEN_STEP) == 0;
    }

    private static void pens(int u, int v, double d, BlockState[] col, int g) {
        if (v < PEN_V0 || v > PEN_V1 || side(u, v) != 1 || d < PEN_IN || d >= WET) return;
        if (nearPlan(u, v, 1)) return;
        int bed = BED - WorldShape.MIN_Y, sea = WorldShape.SEA - WorldShape.MIN_Y;
        int p = (int) Math.floor(d - PEN_IN), last = (int) Math.floor(WET - PEN_IN - 0.001);
        boolean cross = Math.floorMod(v - PEN_V0, PEN_STEP) == 0;
        if (penDeck(u, v)) {
            col[g] = SPRUCE;
            boolean post = cross && (p == 0 || p == last);
            if (post) for (int i = bed + 1; i < g; i++) col[i] = log(SPRUCE_LOG, Direction.Axis.Y);
            // 川の側の縁に手すり、角の柱に灯り
            if (p == 0) {
                col[g + 1] = FENCE;
                if (cross && Math.floorMod(v - PEN_V0, PEN_STEP * 2) == 0) col[g + 2] = LANTERN;
            }
            return;
        }
        // 生け簀の中: 網の囲い(水面の下の柵)と、浮き草
        if (Noise.rand01(u * 5, v * 3, SEED + 70) < 0.18) col[sea + 1] = LILY_PAD;
        col[bed + 1] = Noise.rand01(u * 7, v, SEED + 71) < 0.4 ? SEAGRASS : WATER;
    }

    private static void water(int u, int v, double d, BlockState[] col, int g) {
        int bed = BED - WorldShape.MIN_Y, sea = WorldShape.SEA - WorldShape.MIN_Y;
        if (d < WET) {
            col[bed] = Noise.rand01(u, v, SEED + 5) < 0.3 ? SAND : GRAVEL;
            for (int i = bed + 1; i <= sea; i++) col[i] = WATER;
            for (int i = sea + 1; i <= g; i++) col[i] = AIR;
        } else {
            for (int i = bed; i <= g; i++) col[i] = i <= sea + 1 && Noise.rand01(u * 3 + i, v, SEED + 6) < 0.35 ? MOSSY_BRICKS : BRICKS;
        }
    }

    /** 岸の遊歩道(遊歩道より外の道・広場・草の飾りは型の方)。 */
    private static void ground(int x, int z, int u, int v, double d, BlockState[] col, int g) {
        if (d >= PROMENADE) return;
        double q = Noise.rand01(x, z, SEED + 3);
        if (Math.abs(v) <= 2) {
            col[g] = q < 0.6 ? TownDetail.cobble(x, z, SEED + 31) : TownDetail.bricks(x, z, SEED + 32);
            return;
        }
        if (Math.abs(v - COVERED_V) <= 1) {
            col[g] = TownDetail.path(x, z, SEED + 34);
            return;
        }
        col[g] = TownDetail.cobble(x, z, SEED + 35);
        // 岸の灯り
        if (d < QUAY + 1 && Math.floorMod(v, 8) == 4 && !pierRow(u, v) && !nearPlan(u, v, 1)) {
            col[g + 1] = FENCE;
            col[g + 2] = LANTERN;
        }
    }

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    /** 大通りの石橋と、南の屋根付きの木の橋。 */
    private static void bridges(int u, int v, double d, BlockState[] col, int g) {
        int bed = BED - WorldShape.MIN_Y;
        // 石橋(岸壁から岸壁まで)
        if (Math.abs(v) <= 3 && d < QUAY) {
            col[g] = BRICKS;
            col[g - 1] = BRICKS;
            col[g - 2] = Math.abs(v) == 3 ? stair(Blocks.STONE_BRICK_STAIRS, v > 0 ? Direction.NORTH : Direction.SOUTH, true) : col[g - 2];
            if (d < 1.5) for (int i = bed; i < g; i++) col[i] = BRICKS;
            if (Math.abs(v) == 3) {
                col[g + 1] = WALL;
                if (d >= WET && d < QUAY) col[g + 2] = LANTERN;
            }
            return;
        }
        // 屋根付きの木の橋(遊歩道まで屋根)
        int dv = Math.abs(v - COVERED_V);
        if (dv <= 3 && d < PROMENADE) {
            boolean over = d < QUAY;
            if (dv <= 2 && over) {
                col[g] = SPRUCE;
                col[g - 1] = log(STRIPPED_SPRUCE, Direction.Axis.X);
                if (d < 1.5) for (int i = bed; i < g - 1; i++) col[i] = SPRUCE_LOG;
            }
            if (dv == 2) {
                boolean post = Math.floorMod(u, POST_STEP) == 0;
                for (int i = g + 1; i <= g + 3; i++) col[i] = post ? SPRUCE_LOG : i == g + 1 ? FENCE : AIR;
            }
            if (dv == 0 && Math.floorMod(u, 8) == 0) col[g + 3] = HANGING;
            int y = g + 4 + (3 - dv);
            col[y] = dv == 0 ? SPRUCE : stair(Blocks.SPRUCE_STAIRS, v < COVERED_V ? Direction.SOUTH : Direction.NORTH, false);
        }
    }

    /** 西岸の筏の船着き場: 桟橋(水面の 1 つ上)と、つないだ筏。 */
    private static void docks(int u, int v, double d, BlockState[] col, int g) {
        if (side(u, v) > 0) return;
        int sea = WorldShape.SEA - WorldShape.MIN_Y, bed = BED - WorldShape.MIN_Y;
        for (int p : PIERS) {
            if (Math.abs(v - p) <= 1 && d >= 3.5 && d < QUAY) {
                if (d >= WET) {
                    // 岸壁を 1 段下げて、桟橋へ下りる段にする
                    col[g] = AIR;
                    col[g - 1] = SPRUCE;
                    return;
                }
                col[sea + 1] = SPRUCE;
                int dd = (int) Math.floor(d);
                if (Math.abs(v - p) == 1 && (dd == 4 || dd == 7)) for (int i = bed + 1; i <= sea; i++) col[i] = SPRUCE_LOG;
                if (dd == 3 && Math.abs(v - p) == 1) {
                    col[sea + 2] = FENCE;
                    if (v > p) col[sea + 3] = LANTERN;
                }
                return;
            }
            // 筏(桟橋の南。丸太を並べて浮かべる)
            if (v >= p + 2 && v <= p + 4 && d >= 3.5 && d < 7.5) {
                col[sea] = log(STRIPPED_SPRUCE, Direction.Axis.X);
                int dd = (int) Math.floor(d);
                if (v == p + 3 && dd == 5) col[sea + 1] = Math.floorMod(p, 2) == 0 ? HAY : FENCE;
                if (v == p + 3 && dd == 5 && Math.floorMod(p, 2) != 0) col[sea + 2] = LANTERN;
                return;
            }
        }
    }

    /** 水車(川の中に立つ輪。軸は小屋の壁へ)。 */
    private static void wheels(int u, int v, double d, BlockState[] col, int g) {
        for (int[] mill : MILLS) {
            if (side(u, v) != mill[0]) continue;
            int vc = mill[1], dv = v - vc;
            if (Math.abs(dv) > WHEEL_R) continue;
            int y0 = WHEEL_Y - WorldShape.MIN_Y;
            if (d >= 5.5 && d < 7.5) {
                for (int dy = -WHEEL_R; dy <= WHEEL_R; dy++) {
                    double r = Math.hypot(dv, dy);
                    if (Math.abs(r - WHEEL_R) < 0.6) col[y0 + dy] = SPRUCE;
                    else if (r < WHEEL_R && (dv == 0 || dy == 0)) col[y0 + dy] = log(STRIPPED_SPRUCE, dv == 0 ? Direction.Axis.Y : Direction.Axis.Z);
                }
            }
            // 軸(輪から小屋の壁まで)
            if (dv == 0 && d >= 5.5 && d < 10.5) col[y0] = log(DARK_LOG, Direction.Axis.X);
        }
    }
}
