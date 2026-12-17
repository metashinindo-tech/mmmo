package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * カルム荒野の砂の都カルマード(P4。純関数。依頼者の決定 2026-11-14: 案 B「塔の家の都」(参考 シバーム)、配置 案 2「覆われた大市場の通り」)。
 * 四角い土の城壁(四隅は面取りして塔)。街道が南南西の門から広場を通って東の門へ抜け、城壁の中は屋根付きの大市場の通り。
 * 北半分は 5〜8 階の塔の家が格子の通りに並ぶ住宅地(屋上どうしを木の橋で渡す)。広場の北に硬貨の紋を刻んだ鋳造所。
 * 南半分に施設(ギルド・武器/防具/雑貨・鍛冶屋・鑑定士・銀行・宿と駱駝舎の中庭・祈りの塔・売り家)。城壁の西の外に椰子林。
 * 作り直し(依頼者の指示 2026-11-18): 鋳造所と祈りの塔のほかの建物(塔の家・施設・宿の中庭・売り家)と屋上の橋・通りの灯りは tools/gen_calmard.py が書く型({@link #PLAN})。
 * 塔の家は全部の階に部屋と家具と灯り。通りを広げた(北の住宅地の東西の通り 5・南北の小路 3・北の門への道 5、環の通り・西と東の通り 5、南西の小路 3)。
 * 座標は都の中心からの (u, v)。北 = −v。地面の高さは都の整地の高さ(WorldLayout.City.y)。
 */
public final class CalmardLayout {

    public static final WorldLayout.City CITY = WorldLayout.city("calmard");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();
    /** 描く範囲(中心からの距離)。 */
    public static final int R = 92;
    /** 城壁: 内側の面 IN、外側の面 OUT(|u|・|v| の最大)。四隅の面取り(|u| + |v|)の内側の面 CH_IN・外側の面 CH_OUT。高さ。 */
    public static final int IN = 64, OUT = 66, CH_IN = 116, CH_OUT = 118, WALL_H = 9;
    /** 門(真ん中と半幅): 南南西(街道)・東(街道)・北。 */
    public static final int GATE_S = -22, GATE_E = -11, GATE_N = 0, GATE_HALF = 3, GATE_H = 6;
    /** 塔の家の 1 階の高さ。 */
    public static final int FLOOR = 4;
    /** 市場の通りの半幅と、屋根の高さ。 */
    public static final double SOUK_HALF = 3.5;
    public static final int AWNING_Y = 6;
    /** 広場の四角(石畳)の半幅。真ん中の半径 7 は WorldShape.plaza が描く。 */
    public static final int SQUARE = 12;
    /** 鋳造所の足元、本体の高さ、塔の範囲と高さ、紋の中心の高さ。 */
    public static final int MINT_U0 = -15, MINT_V0 = -39, MINT_U1 = 15, MINT_V1 = -17, MINT_H = 12, MINT_T0 = -5, MINT_T1 = 5, MINT_TV0 = -33, MINT_TV1 = -23,
            MINT_TOP = 34, CREST_Y = 8, TOWER_CREST_Y = 26;

    private static final int SEED = WorldShape.SEED + 1900;

    public enum Kind { HOUSE, FACILITY }

    /** 形: 塔の家、鋳造所、円い塔(鑑定士)、中庭(宿)、祈りの塔、店(日よけ)、四角い施設、売り家(屋上の庭)。 */
    public enum Shape { TOWER, MINT, ROUND, COURT, PRAYER, SHOP, BOX, SALE }

    /**
     * 建物。足元の範囲 (u0, v0)〜(u1, v1)、壁の高さ h、扉の向き door(0 北・1 東・2 南・3 西)、違いの乱数 variant。
     */
    public record Building(String id, Kind kind, Shape shape, int u0, int v0, int u1, int v1, int h, int door, int variant) {
        public boolean foot(int u, int v) {
            if (shape == Shape.ROUND) return inCircle(u, v);
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        /** 描く範囲(足元 + 日よけ・扉の前の飾りの分)。 */
        public boolean near(int u, int v) {
            return u >= u0 - 3 && u <= u1 + 3 && v >= v0 - 3 && v <= v1 + 3;
        }

        public int radius() {
            return Math.min(u1 - u0, v1 - v0) / 2;
        }

        public boolean inCircle(int u, int v) {
            int[] c = center();
            return u >= u0 && u <= u1 && v >= v0 && v <= v1 && Math.hypot(u - c[0], v - c[1]) <= radius() + 0.5;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        /** 扉の前(外側の 1 マス)。 */
        public int[] doorstep() {
            int[] c = center();
            return switch (door) {
                case 0 -> new int[] {c[0], v0 - 1};
                case 1 -> new int[] {u1 + 1, c[1]};
                case 2 -> new int[] {c[0], v1 + 1};
                default -> new int[] {u0 - 1, c[1]};
            };
        }

        /** 中の床の上で、歩いて着ける所(GameTest 用)。 */
        public int[] inside() {
            if (shape == Shape.COURT) return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
            int[] c = center();
            return switch (door) {
                case 0 -> new int[] {c[0], v0 + 1};
                case 1 -> new int[] {u1 - 1, c[1]};
                case 2 -> new int[] {c[0], v1 - 1};
                default -> new int[] {u0 + 1, c[1]};
            };
        }
    }

    /** Java が描く建物(鋳造所と祈りの塔)。ほかの建物は型({@link #PLAN})。 */
    public static final List<Building> BUILDINGS;
    /** 建物と屋上の橋と通りの灯り(作り直し 2026-11-18: tools/gen_calmard.py が書く calmard_*.stamp と calmard.json)。 */
    public static final TownPlan PLAN = new TownPlan("calmard", CX, CZ, G);

    // ---- 配置

    static {
        List<Building> b = new ArrayList<>();
        b.add(new Building("mint", Kind.FACILITY, Shape.MINT, MINT_U0, MINT_V0, MINT_U1, MINT_V1, MINT_H, 2, Noise.hash(1, 0, SEED)));
        b.add(new Building("prayer", Kind.FACILITY, Shape.PRAYER, 41, 38, 57, 54, 8, 0, Noise.hash(10, 0, SEED)));
        BUILDINGS = List.copyOf(b);
    }

    /** 型の建物の足元(縁 m を含む)か。 */
    public static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 城壁・通り・市場の形

    /** 城壁の内側。 */
    public static boolean inside(int u, int v) {
        return Math.max(Math.abs(u), Math.abs(v)) < IN && Math.abs(u) + Math.abs(v) < CH_IN && !cornerTower(u, v);
    }

    /** 城壁の帯(四隅の塔を含む)。 */
    public static boolean wallBand(int u, int v) {
        if (cornerTower(u, v)) return true;
        return !inside(u, v) && Math.max(Math.abs(u), Math.abs(v)) <= OUT && Math.abs(u) + Math.abs(v) <= CH_OUT;
    }

    /** 門の穴(城壁の帯の中で、門の幅の所)。 */
    public static boolean gate(int u, int v) {
        if (!wallBand(u, v)) return false;
        if (v >= IN && Math.abs(u - GATE_S) <= GATE_HALF) return true;
        if (u >= IN && Math.abs(v - GATE_E) <= GATE_HALF) return true;
        return v <= -IN && Math.abs(u - GATE_N) <= GATE_HALF;
    }

    /** 四隅の塔の中心(面取りの真ん中)と半幅。 */
    public static final int CORNER = 59, CORNER_HALF = 3;

    /** 四隅の塔(7×7)。 */
    public static boolean cornerTower(int u, int v) {
        return Math.abs(Math.abs(u) - CORNER) <= CORNER_HALF && Math.abs(Math.abs(v) - CORNER) <= CORNER_HALF;
    }

    /** 市場の通りの線(街道と同じ): 南南西の門の外 → 広場 → 東の門の外。{距離, 線に沿った長さ}。 */
    public static double[] souk(int u, int v) {
        double[] a = seg(u, v, 0, 0, -26, 78), b = seg(u, v, 0, 0, 78, -13);
        return a[0] <= b[0] ? a : b;
    }

    private static double[] seg(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, len = Math.hypot(dx, dz);
        double t = Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / (len * len)));
        return new double[] {Math.hypot(px - ax - t * dx, pz - az - t * dz), t * len};
    }

    /** 北の住宅地の南北の小路(中心の u。幅 3)。 */
    private static final int[] NS_LANES = {-45, -27, 27, 45};

    /** 通り(石を敷く所)。作り直し 2026-11-18 で広げた(tools/gen_calmard.py の street と同じ)。 */
    public static boolean street(int u, int v) {
        if (Math.abs(u) <= SQUARE && Math.abs(v) <= SQUARE) return true;
        if (souk(u, v)[0] <= SOUK_HALF) return true;
        if (v >= -IN && v <= -12) {
            if (v >= -59 && v <= -55 || v >= -43 && v <= -39 || v >= -16 && v <= -12) return true;
            if (v >= -27 && v <= -23 && Math.abs(u) >= 16) return true;
            if (v <= -39 && Math.abs(u) <= 2) return true;
            for (int lane : NS_LANES) if (Math.abs(u - lane) <= 1) return true;
        }
        if (v >= 31 && v <= 35) return true;                    // 環の通り
        if (u >= -39 && u <= -35 && v >= -12) return true;       // 西の通り
        if (u >= 29 && u <= 33 && v >= -6) return true;          // 東の通り
        if (v >= 42 && v <= 44 && u <= -35) return true;         // 南西の小路
        return false;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SAND = of(Blocks.SAND), RED_SAND = of(Blocks.RED_SAND), SANDSTONE = of(Blocks.SANDSTONE),
            SMOOTH_SANDSTONE = of(Blocks.SMOOTH_SANDSTONE), CUT_SANDSTONE = of(Blocks.CUT_SANDSTONE), CHISELED_SANDSTONE = of(Blocks.CHISELED_SANDSTONE),
            COARSE = of(Blocks.COARSE_DIRT), PACKED_MUD = of(Blocks.PACKED_MUD), MUD_BRICKS = of(Blocks.MUD_BRICKS), TERRACOTTA = of(Blocks.TERRACOTTA),
            ORANGE_TC = of(Blocks.ORANGE_TERRACOTTA), WHITE_TC = of(Blocks.WHITE_TERRACOTTA), BROWN_TC = of(Blocks.BROWN_TERRACOTTA), CALCITE = of(Blocks.CALCITE),
            SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ), SMOOTH_RED = of(Blocks.SMOOTH_RED_SANDSTONE), CUT_RED = of(Blocks.CUT_RED_SANDSTONE),
            CHISELED_RED = of(Blocks.CHISELED_RED_SANDSTONE), RED_SANDSTONE = of(Blocks.RED_SANDSTONE), JUNGLE_PLANKS = of(Blocks.JUNGLE_PLANKS),
            ACACIA_PLANKS = of(Blocks.ACACIA_PLANKS), FENCE = of(Blocks.JUNGLE_FENCE), WINDOW = of(Blocks.BROWN_STAINED_GLASS), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), GOLD = of(Blocks.GOLD_BLOCK), RAW_GOLD = of(Blocks.RAW_GOLD_BLOCK),
            ANVIL = of(Blocks.ANVIL), CAULDRON = of(Blocks.CAULDRON), BARS = of(Blocks.IRON_BARS), AMETHYST = of(Blocks.AMETHYST_BLOCK), HAY = of(Blocks.HAY_BLOCK),
            WATER = of(Blocks.WATER), GRASS = of(Blocks.GRASS_BLOCK), LIME_WOOL = of(Blocks.LIME_WOOL), POLISHED = of(Blocks.POLISHED_GRANITE),
            PALM_LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            BUSH = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), DEAD_BUSH = of(Blocks.DEAD_BUSH),
            POPPY = of(Blocks.POPPY), DANDELION = of(Blocks.DANDELION), CARPET = of(Blocks.WHITE_CARPET),
            END_BRICKS = of(Blocks.END_STONE_BRICKS), SPRUCE = of(Blocks.SPRUCE_PLANKS), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            SPRUCE_SLAB = of(Blocks.SPRUCE_SLAB), BLUE_TILE = of(Blocks.BLUE_GLAZED_TERRACOTTA), LIGHT_TILE = of(Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA),
            COPPER = of(Blocks.WAXED_OXIDIZED_CUT_COPPER), VINE_LEAVES = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
            CYAN_WOOL = of(Blocks.CYAN_WOOL), CHAIN_Z = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
    private static final BlockState[] AWNING = {of(Blocks.ORANGE_WOOL), of(Blocks.RED_WOOL), of(Blocks.WHITE_WOOL), of(Blocks.YELLOW_WOOL)};

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.COARSE_DIRT,
            Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.BROWN_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE,
            Blocks.CHISELED_RED_SANDSTONE, Blocks.JUNGLE_PLANKS, Blocks.ACACIA_PLANKS, Blocks.JUNGLE_FENCE, Blocks.BROWN_STAINED_GLASS, Blocks.LANTERN,
            Blocks.GOLD_BLOCK, Blocks.RAW_GOLD_BLOCK, Blocks.ANVIL, Blocks.CAULDRON, Blocks.IRON_BARS, Blocks.AMETHYST_BLOCK, Blocks.HAY_BLOCK, Blocks.LIME_WOOL,
            Blocks.POLISHED_GRANITE, Blocks.JUNGLE_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.POPPY, Blocks.DANDELION, Blocks.ORANGE_WOOL, Blocks.RED_WOOL,
            Blocks.WHITE_WOOL, Blocks.YELLOW_WOOL, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG, Blocks.ACACIA_LOG, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR,
            Blocks.LADDER, Blocks.GRASS_BLOCK, Blocks.WATER, Blocks.WHITE_CARPET, Blocks.DEAD_BUSH, Blocks.END_STONE_BRICKS, Blocks.SPRUCE_PLANKS,
            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_DOOR, Blocks.BLUE_GLAZED_TERRACOTTA, Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA,
            Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.OAK_LEAVES, Blocks.CYAN_WOOL, Blocks.CHAIN, Blocks.POLISHED_GRANITE);

    private static Direction dir(int d) {
        return switch (d) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState log(Block b, Direction.Axis axis) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static BlockState ladder(Direction facing) {
        return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
    }

    /** 家ごとの材: 壁、白い帯、梁、扉。 */
    /**
     * 家ごとの材(依頼者の資料 2026-11-14 の砂岩の街並み): 壁は 3 種の継ぎはぎ(wall 6 割・alt 3 割・third 1 割)、
     * 床の線の帯と 1 階の付け柱(band)、角の柱(corner)、窓の上の楣と胸壁(trim)、扉。
     */
    private record Mat(BlockState wall, BlockState alt, BlockState third, BlockState band, BlockState corner, BlockState trim, Block door) {
        BlockState patch(int u, int v, int y) {
            int k = Math.floorMod(Noise.hash(u * 13 + y, v * 7 - y, SEED + 91), 10);
            return k < 6 ? wall : k < 9 ? alt : third;
        }
    }

    private static final BlockState[][] WALLS = {{SMOOTH_SANDSTONE, SANDSTONE, CUT_SANDSTONE}, {SANDSTONE, SMOOTH_SANDSTONE, END_BRICKS},
            {SMOOTH_SANDSTONE, CALCITE, SANDSTONE}, {CUT_SANDSTONE, SMOOTH_SANDSTONE, TERRACOTTA}, {SMOOTH_SANDSTONE, END_BRICKS, CUT_SANDSTONE}};
    private static final BlockState[] BANDS = {POLISHED, TERRACOTTA, BROWN_TC, CUT_RED};
    private static final BlockState[] CORNERS = {CUT_SANDSTONE, SMOOTH_SANDSTONE, SANDSTONE};
    private static final BlockState[] TRIMS = {CUT_SANDSTONE, SMOOTH_SANDSTONE, SPRUCE};
    private static final Block[] DOORS = {Blocks.SPRUCE_DOOR, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR};

    private static Mat mat(Building b) {
        int h = b.variant();
        BlockState[] w = WALLS[Math.floorMod(h, WALLS.length)];
        return new Mat(w[0], w[1], w[2], BANDS[Math.floorMod(h >> 4, BANDS.length)], CORNERS[Math.floorMod(h >> 6, CORNERS.length)],
                TRIMS[Math.floorMod(h >> 8, TRIMS.length)], DOORS[Math.floorMod(h >> 10, DOORS.length)]);
    }

    /** 屋上の下の青い模様の帯(濃い青と水色を交互)。 */
    private static BlockState tile(int u, int v) {
        return Math.floorMod(u + v, 2) == 0 ? BLUE_TILE : LIGHT_TILE;
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ。真ん中の広場と転移地点は、この後に WorldShape が描く)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + MINT_TOP + 8); i++) col[i] = AIR;
        for (int i = g - 3; i < g; i++) col[i] = SANDSTONE;
        ground(u, v, col, g);
        if (wallBand(u, v)) {
            wall(u, v, col, g);
            return;
        }
        boolean in = false;
        for (Building b : BUILDINGS) if (b.near(u, v) && !b.foot(u, v)) draw(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (!b.foot(u, v)) continue;
            draw(b, u, v, col, g);
            in = true;
        }
        PLAN.apply(x, z, col);
        if (!in && !nearPlan(u, v, 0)) {
            bunting(u, v, col, g);
            awning(u, v, col, g);
            Detail.PROPS.draw(u, v, col, g);
        }
        if (!in) palm(u, v, col, g);
    }

    /** 砂岩の継ぎはぎ(城壁と鋳造所)。 */
    private static BlockState sand(int u, int v, int y) {
        int k = Math.floorMod(Noise.hash(u * 13 + y, v * 7 - y, SEED + 92), 10);
        return k < 6 ? SMOOTH_SANDSTONE : k < 9 ? SANDSTONE : CUT_SANDSTONE;
    }

    private static int rnd(int u, int v, int salt, int n) {
        return Math.floorMod(Noise.hash(u, v, SEED + salt), n);
    }

    private static void ground(int u, int v, BlockState[] col, int g) {
        if (street(u, v) && (inside(u, v) || souk(u, v)[0] <= SOUK_HALF) || v < -OUT && Math.abs(u - GATE_N) <= 2) {
            int k = rnd(u, v, 1, 20);
            col[g] = k < 12 ? SMOOTH_SANDSTONE : k < 17 ? CUT_SANDSTONE : SANDSTONE;
            if (Math.abs(u) <= SQUARE && Math.abs(v) <= SQUARE && (Math.abs(u) == SQUARE || Math.abs(v) == SQUARE || (u + v) % 6 == 0 && Math.abs(u - v) % 6 == 0)) col[g] = CHISELED_SANDSTONE;
            return;
        }
        if (wallBand(u, v)) {
            col[g] = TERRACOTTA;
            return;
        }
        // 砂のまだら(2×2 の塊で: 砂・砂岩・粗い土・固めた泥・赤い砂)
        int k = Math.floorMod(Noise.hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), SEED + 3), 20);
        if (!inside(u, v)) col[g] = k < 15 ? SAND : k < 18 ? RED_SAND : SANDSTONE;
        else col[g] = k < 9 ? SAND : k < 13 ? SANDSTONE : k < 16 ? COARSE : k < 19 ? PACKED_MUD : RED_SAND;
    }

    // ---- 城壁と門と四隅の塔

    private static void wall(int u, int v, BlockState[] col, int g) {
        boolean tower = cornerTower(u, v);
        int top = tower ? WALL_H + 5 : WALL_H;
        boolean outer = Math.max(Math.abs(u), Math.abs(v)) == OUT || Math.abs(u) + Math.abs(v) >= CH_OUT - 1;
        for (int y = 1; y <= top; y++) {
            BlockState s = y == top - 1 ? tile(u, v) : y == top || y % 4 == 0 ? POLISHED : sand(u, v, y);
            col[g + y] = s;
        }
        // 狭間(外側の面に一つおき)
        if ((outer || tower) && Math.floorMod(u + v, 2) == 0) col[g + top + 1] = CUT_SANDSTONE;
        // 四隅の塔の上の灯り
        if (tower && Math.abs(u) == CORNER && Math.abs(v) == CORNER) col[g + top + 1] = LANTERN;
        if (gate(u, v)) {
            boolean ns = Math.abs(v) >= IN;
            int off = ns ? (v > 0 ? u - GATE_S : u - GATE_N) : v - GATE_E;
            for (int y = 1; y <= GATE_H; y++) col[g + y] = AIR;
            if (Math.abs(off) == GATE_HALF) col[g + GATE_H] = CHISELED_RED;
            col[g + GATE_H + 1] = CHISELED_RED;
            col[g] = SMOOTH_SANDSTONE;
        }
        // 門の両脇の柱(高く)
        boolean ns = Math.abs(v) >= IN && Math.abs(v) <= OUT;
        boolean ew = Math.abs(u) >= IN && Math.abs(u) <= OUT;
        boolean pillar = ns && v > 0 && Math.abs(u - GATE_S) == GATE_HALF + 1 || ns && v < 0 && Math.abs(u - GATE_N) == GATE_HALF + 1
                || ew && u > 0 && Math.abs(v - GATE_E) == GATE_HALF + 1;
        if (pillar && !tower) {
            for (int y = 1; y <= WALL_H + 3; y++) col[g + y] = y > WALL_H ? CUT_SANDSTONE : y % 3 == 0 ? POLISHED : CUT_SANDSTONE;
            col[g + WALL_H + 4] = LANTERN;
        }
    }

    // ---- 市場の通りの日よけ(色の布の帯、天窓、柱、吊り灯り)

    private static void awning(int u, int v, BlockState[] col, int g) {
        if (!inside(u, v) || Math.max(Math.abs(u), Math.abs(v)) >= IN - 2) return;
        if (Math.abs(u) <= SQUARE + 1 && Math.abs(v) <= SQUARE + 1) return;
        double[] s = souk(u, v);
        if (s[0] > SOUK_HALF) return;
        int t = (int) Math.floor(s[1]);
        if (s[0] > SOUK_HALF - 0.9 && Math.floorMod(t, 6) == 0) for (int y = 1; y < AWNING_Y; y++) col[g + y] = FENCE;
        if (Math.floorMod(t, 12) >= 2) col[g + AWNING_Y] = AWNING[Math.floorMod(t / 3, AWNING.length)];
        if (s[0] < 0.7 && Math.floorMod(t, 6) == 3) col[g + AWNING_Y - 1] = HANGING;
    }

    // ---- 通りの上に張り渡す色の旗(鎖に、赤・青緑・黄の布を一つおき)

    private static void bunting(int u, int v, BlockState[] col, int g) {
        if (!inside(u, v) || souk(u, v)[0] <= SOUK_HALF + 1) return;
        boolean ew = v >= -58 && v <= -56 || v >= -42 && v <= -40 || v >= -26 && v <= -24 && Math.abs(u) >= 16 || v >= 32 && v <= 34;   // 広げた通りの真ん中の 3 列
        if (!ew || Math.floorMod(u - 3, 11) != 0) return;
        int y = 9;
        if (!col[g + y].isAir() || !col[g + y - 1].isAir()) return;
        col[g + y] = CHAIN_Z;
        if (Math.floorMod(v, 2) == 0) col[g + y - 1] = switch (Math.floorMod(u / 11 + v, 3)) {
            case 0 -> AWNING[1];
            case 1 -> CYAN_WOOL;
            default -> AWNING[3];
        };
    }

    // ---- 椰子(城壁の西の外の林・広場の四隅・宿の中庭)

    private static final int[][] PALMS = palms();

    private static int[][] palms() {
        List<int[]> p = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            int h = Noise.hash(i, 5, SEED + 51);
            int u = -88 + Math.floorMod(h, 18), v = -36 + Math.floorMod(h >> 6, 80);
            if (u * u + v * v > (R - 4) * (R - 4) || wallBand(u, v) || inside(u, v) || souk(u, v)[0] < 6) continue;
            p.add(new int[] {u, v, 6 + Math.floorMod(h >> 12, 4)});
        }
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) p.add(new int[] {su * 10, sv * 10, 6});
        p.add(new int[] {8, 46, 7});
        p.add(new int[] {20, 54, 6});
        return p.toArray(new int[0][]);
    }

    private static void palm(int u, int v, BlockState[] col, int g) {
        for (int[] p : PALMS) {
            int du = u - p[0], dv = v - p[1], h = p[2];
            if (Math.abs(du) > 3 || Math.abs(dv) > 3) continue;
            if (du == 0 && dv == 0) {
                for (int y = 1; y <= h; y++) col[g + y] = log(Blocks.JUNGLE_LOG, Direction.Axis.Y);
                col[g + h + 1] = PALM_LEAVES;
            } else if (du == 0 || dv == 0 || Math.abs(du) == Math.abs(dv) && Math.abs(du) <= 2) {
                int d = Math.max(Math.abs(du), Math.abs(dv));
                if (col[g + h].isAir()) col[g + h + (d == 3 ? -1 : 0)] = PALM_LEAVES;
            }
        }
        // 椰子林の水場(城壁の西の外)
        int du = u + 82, dv = v - 10;
        if (du * du + dv * dv <= 9) col[g] = WATER;
        else if (du * du + dv * dv <= 16) col[g] = SMOOTH_SANDSTONE;
    }

    // ---- 建物

    private static void draw(Building b, int u, int v, BlockState[] col, int g) {
        switch (b.shape()) {
            case MINT -> mint(b, u, v, col, g);
            case PRAYER -> prayer(b, u, v, col, g);
            default -> { }
        }
    }

    private static boolean edge(Building b, int u, int v) {
        return u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
    }

    private static boolean corner(Building b, int u, int v) {
        return (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
    }

    /** 壁の上の位置(角から数えて)。 */
    private static int along(Building b, int u, int v) {
        return (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
    }

    /** 鋳造所: 赤い砂岩の大きな箱(白い帯と狭間)。真ん中に高い塔。南の面と塔の南の面に硬貨の紋(金の輪と器)。中は柱と打ち台。 */
    private static void mint(Building b, int u, int v, BlockState[] col, int g) {
        if (!b.foot(u, v)) {
            // 扉の前の石段と両脇の灯り
            if (v == b.v1() + 1 && Math.abs(u) == 3) col[g + 1] = LANTERN;
            return;
        }
        boolean edge = edge(b, u, v), corner = corner(b, u, v);
        int along = along(b, u, v);
        boolean inTower = u >= MINT_T0 && u <= MINT_T1 && v >= MINT_TV0 && v <= MINT_TV1;
        boolean towerEdge = inTower && (u == MINT_T0 || u == MINT_T1 || v == MINT_TV0 || v == MINT_TV1);
        col[g] = edge ? CUT_RED : POLISHED;
        if (edge) {
            for (int y = 1; y <= MINT_H; y++) {
                BlockState s = y == MINT_H - 1 ? tile(u, v) : y == MINT_H || y % 4 == 0 ? POLISHED : sand(u, v, y);
                if (!corner && Math.floorMod(along, 4) == 2 && y >= 2 && y <= 3) s = BARS;
                col[g + y] = s;
            }
            // 南の大扉(3 幅・高さ 5)と、北の裏口
            if (v == b.v1() && Math.abs(u) <= 1) {
                for (int y = 1; y <= 5; y++) col[g + y] = AIR;
                col[g + 6] = CHISELED_RED;
            }
            if (v == b.v0() && u == 0) {
                col[g + 1] = AIR;
                col[g + 2] = AIR;
            }
            // 南の面の紋(金の輪と器)
            if (v == b.v1()) crest(u, col, g, CREST_Y, 3);
            col[g + MINT_H + 1] = CUT_SANDSTONE;
            if (corner || Math.floorMod(along, 2) == 0) col[g + MINT_H + 2] = CUT_SANDSTONE;
            return;
        }
        col[g + MINT_H] = SMOOTH_RED;
        if (towerEdge) {
            for (int y = MINT_H + 1; y <= MINT_TOP; y++) {
                BlockState s = y == MINT_TOP - 1 ? tile(u, v) : y == MINT_TOP || y % 5 == 0 ? POLISHED : sand(u, v, y);
                boolean mid = (u == 0 || v == (MINT_TV0 + MINT_TV1) / 2);
                if (mid && y % 6 == 3) s = WINDOW;
                col[g + y] = s;
            }
            if (v == MINT_TV1) crest(u, col, g, TOWER_CREST_Y, 4);
            col[g + MINT_TOP + 1] = CUT_SANDSTONE;
            boolean tc = (u == MINT_T0 || u == MINT_T1) && (v == MINT_TV0 || v == MINT_TV1);
            if (tc || Math.floorMod(u + v, 2) == 0) col[g + MINT_TOP + 2] = CUT_SANDSTONE;
            if (tc) col[g + MINT_TOP + 3] = LANTERN;
            return;
        }
        if (inTower) col[g + MINT_TOP] = SMOOTH_RED;
        // 中: 柱(5 ごと)・打ち台(金床)と溶かし釜(大釜)の列・金の山
        int du = u - b.u0(), dv = v - b.v0();
        if (du % 6 == 3 && dv % 6 == 3 && Math.abs(u) > 2) for (int y = 1; y < MINT_H; y++) col[g + y] = SMOOTH_SANDSTONE;
        else if (Math.abs(u) >= 6 && Math.abs(u) <= 12 && dv % 6 == 0 && dv > 0 && v < b.v1() - 2) col[g + 1] = Math.floorMod(u, 2) == 0 ? ANVIL : CAULDRON;
        else if (Math.abs(u) == 4 && v == MINT_TV1 + 4) col[g + 1] = RAW_GOLD;
        if (Math.abs(u) == 6 && Math.floorMod(dv, 6) == 3) col[g + MINT_H - 1] = HANGING;
    }

    /** 硬貨の紋(願いの器): 面の上の (u, 高さ cy) を中心に、半径 r の金の輪と、中に器の形(生の金)。 */
    private static void crest(int u, BlockState[] col, int g, int cy, int r) {
        for (int y = cy - r - 1; y <= cy + r + 1; y++) {
            double d = Math.hypot(u, y - cy);
            if (d >= r - 0.5 && d <= r + 0.5) col[g + y] = GOLD;
            else if (d < r - 0.5) col[g + y] = BROWN_TC;     // 紋の地(金が映えるように濃く)
        }
        // 器: 口(上)が広く、脚が細い
        int dy0 = cy - r + 1;
        if (Math.abs(u) <= 0) col[g + dy0] = RAW_GOLD;                       // 脚
        if (Math.abs(u) <= 1) col[g + dy0 + 1] = RAW_GOLD;                   // 胴
        if (Math.abs(u) == Math.max(1, r - 2) || r >= 4 && Math.abs(u) <= r - 2) col[g + dy0 + 2] = RAW_GOLD;   // 口
    }

    /** 祈りの塔: 白と赤の帯の四角い堂(高さ h)と、真ん中の細い塔(高さ 34、上に灯りの部屋)。扉は北の拱門。 */
    private static void prayer(Building b, int u, int v, BlockState[] col, int g) {
        int[] c = b.center();
        if (!b.foot(u, v)) {
            int[] st = b.doorstep();
            if (v == st[1] && Math.abs(u - st[0]) == 3) col[g + 1] = LANTERN;
            return;
        }
        int h = b.h(), top = 34;
        boolean edge = edge(b, u, v), corner = corner(b, u, v);
        boolean spire = Math.abs(u - c[0]) <= 2 && Math.abs(v - c[1]) <= 2, spireEdge = spire && (Math.abs(u - c[0]) == 2 || Math.abs(v - c[1]) == 2);
        col[g] = edge ? CALCITE : SMOOTH_SANDSTONE;
        if (edge) {
            boolean arch = v == b.v0() && Math.abs(u - c[0]) <= 1;
            for (int y = 1; y <= h; y++) {
                BlockState s = y == h - 1 ? tile(u, v) : y % 3 == 0 ? POLISHED : sand(u, v, y);
                if (!corner && Math.floorMod(along(b, u, v), 4) == 2 && y >= 2 && y <= 4) s = WINDOW;
                if (arch && y <= 4) s = AIR;
                if (arch && y == 5) s = CHISELED_RED;
                col[g + y] = s;
            }
            col[g + h + 1] = CUT_SANDSTONE;
            if (corner) col[g + h + 2] = LANTERN;
            return;
        }
        col[g + h] = SMOOTH_SANDSTONE;
        if (spireEdge) {
            for (int y = h + 1; y <= top; y++) {
                BlockState s = y == top - 5 ? tile(u, v) : y % 4 == 0 ? POLISHED : sand(u, v, y);
                if ((u == c[0] || v == c[1]) && y >= top - 3 && y <= top - 1) s = AIR;   // 灯りの部屋の窓
                col[g + y] = s;
            }
            col[g + top + 1] = POLISHED;
            col[g + top + 2] = COPPER;
        } else if (spire) {
            col[g + top - 4] = SMOOTH_SANDSTONE;
            if (u == c[0] && v == c[1]) {
                col[g + top - 2] = HANGING;
                for (int y = top + 1; y <= top + 4; y++) col[g + y] = y == top + 4 ? GOLD : COPPER;
            }
        }
        if (!spire) {
            int k = rnd(u, v, 83, 9);
            if (k == 0 && Math.abs(u - c[0]) > 3) col[g + 1] = CARPET;
            if (u == c[0] && v == b.v1() - 2) col[g + 1] = CHISELED_SANDSTONE;
        }
        if (Math.abs(u - c[0]) == 5 && Math.abs(v - c[1]) == 5) col[g + h - 1] = HANGING;
    }

    // ---- 通りと空き地の物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static boolean free(int u, int v) {
        if (!inside(u, v) || street(u, v)) return false;
        if (Math.max(Math.abs(u), Math.abs(v)) >= IN - 1) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        if (nearPlan(u, v, 2)) return false;
        for (int[] p : PALMS) if (Math.abs(u - p[0]) <= 2 && Math.abs(v - p[1]) <= 2) return false;
        return true;
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        // 市場の通りの屋台(両脇、通りの外の縁に、通りを向く)
        for (int k = 14; k < 78; k += 7) {
            for (int side = -1; side <= 1; side += 2) {
                double[][] lines = {{-26, 78}, {78, -13}};
                for (double[] e : lines) {
                    double len = Math.hypot(e[0], e[1]), du = e[0] / len, dv = e[1] / len;
                    int u = (int) Math.round(du * k - dv * side * 6), v = (int) Math.round(dv * k + du * side * 6);
                    if (!inside(u, v) || !free(u, v)) continue;
                    // 通りの線の方を向く
                    double tu = du * k - u, tv = dv * k - v;
                    int facing = Math.abs(tu) > Math.abs(tv) ? (tu > 0 ? 1 : 3) : (tv > 0 ? 2 : 0);
                    p.add(new TownDetail.Prop(TownDetail.Type.STALL, u, v, facing, Noise.hash(u, v, SEED + 90)));
                }
            }
        }
        // 広場の脇の腰掛けと井戸
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, -9, 0, 1, SEED));
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, 9, 3, 3, SEED + 1));
        // 空き地を埋める(砂漠の物: 木箱・荷車・屋台・花壇・腰掛け・灯り)
        TownDetail.Type[] kinds = {TownDetail.Type.CRATES, TownDetail.Type.CART, TownDetail.Type.STALL, TownDetail.Type.PLANTER, TownDetail.Type.BENCH,
                TownDetail.Type.POST_LAMP, TownDetail.Type.CRATES};
        TownDetail.fill(p, IN, 6, SEED + 91, CalmardLayout::free, kinds);
        return p;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
