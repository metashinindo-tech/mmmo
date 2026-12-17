package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * グラシエ山脈の坑の町ベルグホルム(P4。純関数。配置 A「坑口の段々町」: 依頼者の決定 2026-11-14。参考 ノルウェーの鉱山の町ロロス)。
 * 北の縁を街道が通り、街道沿いの 1 段目に広場(転移地点)・ギルド・店・宿・鍛冶屋・製錬所(大煙突)と鉱滓の黒い丘。南へ石垣の段で登り、
 * 2・3 段目に鉱夫の長屋と教会(白い石と塔。町の印)、4 段目が坑口の前の広場(坑口 3 つ・トロッコの線路・巻き上げ小屋)。
 * 4 段目の西から 2 段目へ索道が下り、鉱石の桶が吊られる。家は黒く焼いた丸太で、正面だけ赤・黄土色に塗り、石の屋根に雪。
 * 座標は町の中心からの (u, v)。北 = −v(南へ行くほど高い)。1 段目の地面の高さは G。
 */
public final class BergholmLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("bergholm");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲(円の半径と、南の崖の帯の半幅・南端)、周りへつなぐ幅。 */
    public static final int R = 60, CLIFF_HALF = 34, SOUTH = 72, BLEND = 30;
    /** 段の高さと、段の境(段 k は v > EDGE[k])、崖(坑口の面)の v と高さ。 */
    public static final int STEP = 10;
    public static final int[] EDGE = {0, 4, 22, 40};
    public static final int CLIFF_V = 59, CLIFF_TOP = G + 3 * STEP + 18;
    /** 大通り(南北)の半幅、脇の石段の u、索道の u と両端の v、広場、転移地点の v。 */
    public static final int MAIN = 2, SIDE = 40, CABLE_U = -41, CABLE_LO = 6, CABLE_HI = 48, SQ_U = 12, SQ_N = -32, SQ_S = -14, LODE_V = -23;
    /** 坑口の u、坑道の奥行き、高さ。 */
    public static final int[] ADITS = {-20, 0, 20};
    public static final int ADIT_DEPTH = 11, ADIT_H = 4;
    /** 製錬所の煙突の高さ(地面から)。 */
    public static final int CHIMNEY_TOP = 26;

    private static final int SEED = WorldShape.SEED + 2400;

    public enum Kind { HOUSE, FACILITY }

    /** 建物。段 level、足元 (u0, v0)〜(u1, v1)、壁の高さ h、扉の向き door(0 北・1 東・2 南・3 西)、棟の向き、材の乱数。 */
    public record Building(String id, Kind kind, int level, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int variant) {
        public int w() { return u1 - u0 + 1; }
        public int d() { return v1 - v0 + 1; }

        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean roofCell(int u, int v) {
            return u >= u0 - 1 && u <= u1 + 1 && v >= v0 - 1 && v <= v1 + 1;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        public int[] doorCell() {
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, v0};
                case 1 -> new int[] {u1, mv};
                case 2 -> new int[] {mu, v1};
                default -> new int[] {u0, mv};
            };
        }

        public int[] outsideDoor() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 1};
                case 1 -> new int[] {c[0] + 1, c[1]};
                case 2 -> new int[] {c[0], c[1] + 1};
                default -> new int[] {c[0] - 1, c[1]};
            };
        }

        public int[] doorstep() {
            int[] c = doorCell();
            return switch (door) {
                case 0 -> new int[] {c[0], c[1] - 2};
                case 1 -> new int[] {c[0] + 2, c[1]};
                case 2 -> new int[] {c[0], c[1] + 2};
                default -> new int[] {c[0] - 2, c[1]};
            };
        }

        public int ground() {
            return G + STEP * level;
        }
    }

    /** 鉱滓の丘(中心 u・v、半径、高さ)。 */
    public static final int[][] SLAG = {{-46, -27, 6, 5}, {-40, -35, 3, 3}};

    public static final List<Building> BUILDINGS = buildings();

    private BergholmLayout() {}

    // ---- 段と高さ

    public static int level(int u, int v) {
        for (int k = 3; k >= 1; k--) if (v > EDGE[k]) return k;
        return 0;
    }

    private static boolean stairCol(int u) {
        return Math.abs(u) <= MAIN || Math.abs(u - SIDE) <= 1;
    }

    public static boolean stairStep(int u, int v) {
        int k = level(u, v);
        if (k == 0 || !stairCol(u) || v >= CLIFF_V) return false;
        int d = v - EDGE[k];
        return d >= 1 && d < STEP;
    }

    public static int top(int u, int v) {
        if (v >= CLIFF_V) return CLIFF_TOP;
        int k = level(u, v);
        if (k > 0 && stairCol(u)) {
            int d = v - EDGE[k];
            if (d >= 1 && d < STEP) return G + STEP * (k - 1) + d;
        }
        return G + STEP * k;
    }

    public static boolean retaining(int u, int v) {
        int t = top(u, v);
        return top(u + 1, v) < t - 1 || top(u - 1, v) < t - 1 || top(u, v + 1) < t - 1 || top(u, v - 1) < t - 1;
    }

    /** 範囲(円と南の崖の帯)の縁からの距離(中は 0)。 */
    private static double outside(double u, double v) {
        double circle = Math.max(0, Math.sqrt(u * u + v * v) - R);
        double ru = Math.max(0, Math.abs(u) - CLIFF_HALF), rv = Math.max(0, Math.max(-v, v - SOUTH));
        return Math.min(circle, Math.sqrt(ru * ru + rv * rv));
    }

    public static boolean covers(int x, int z) {
        return outside(x - CX, z - CZ) <= 0;
    }

    /** 整地(WorldLayout.flatten が先に聞く): 段をなだらかにした高さ。南の崖の先は崖の高さ。外は BLEND で周りへつなぐ。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        double u = x - CX, v = z - CZ, d = outside(u, v);
        if (d > BLEND) return null;
        double y = G;
        for (int k = 1; k <= 3; k++) {
            double t = Math.max(0, Math.min(1, (v - EDGE[k] + 3) / 8.0));
            y += STEP * t * t * (3 - 2 * t);
        }
        double c = Math.max(0, Math.min(1, (v - CLIFF_V + 4) / 6.0));
        y += (CLIFF_TOP - G - 3 * STEP) * c * c * (3 - 2 * c);
        if (d <= 0) return new double[] {1, y, 0};
        double t = 1 - d / BLEND;
        return new double[] {t * t * (3 - 2 * t), y, 0};
    }

    // ---- 通り

    /** 街道の中心の v(列 u)。 */
    static double hwV(int u) {
        return -41 + 56.0 / 656.0 * u;
    }

    static boolean highway(int u, int v) {
        return Math.abs(v - hwV(u)) <= 3 && level(u, v) == 0;
    }

    static boolean plaza(int u, int v) {
        return Math.abs(u) <= SQ_U && v >= SQ_N && v <= SQ_S;
    }

    static boolean mainStreet(int u, int v) {
        return Math.abs(u) <= MAIN && v > hwV(u) && v < CLIFF_V;
    }

    /** 段の縁の歩道(2〜4 段目の石垣の上の 3 列)。 */
    static boolean promenade(int u, int v) {
        int k = level(u, v);
        if (k == 0 || v >= CLIFF_V) return false;
        int d = v - EDGE[k];
        return d >= 1 && d <= 3;
    }

    /** 4 段目の坑口の前の広場(線路と鉱石の山)。 */
    static boolean yard(int u, int v) {
        return level(u, v) == 3 && v < CLIFF_V;
    }

    static boolean cableway(int u, int v) {
        return Math.abs(u - CABLE_U) <= 3 && v >= CABLE_LO - 3 && v <= CABLE_HI + 3;
    }

    static boolean street(int u, int v) {
        return highway(u, v) || plaza(u, v) || mainStreet(u, v) || promenade(u, v) || yard(u, v) || stairStep(u, v) || Math.abs(u - SIDE) <= 1 && level(u, v) > 0;
    }

    static boolean slag(int u, int v) {
        for (int[] s : SLAG) if ((u - s[0]) * (u - s[0]) + (v - s[1]) * (v - s[1]) <= (s[2] + 1) * (s[2] + 1)) return true;
        return false;
    }

    // ---- 配置

    private static Building rect(String id, int level, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, Kind.FACILITY, level, u0, v0, u1, v1, h, door, u1 - u0 >= v1 - v0, Noise.hash(salt, 0, SEED));
    }

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 1 段目: 広場の西 = ギルド、東 = 店と宿、南東 = 鍛冶屋、南西 = 製錬所(大煙突)
        b.add(rect("guild", 0, -32, -34, -16, -20, 10, 1, 1));
        b.add(rect("shop", 0, 16, -32, 28, -22, 8, 3, 2));
        b.add(rect("inn", 0, 32, -30, 46, -14, 10, 3, 3));
        b.add(rect("smith", 0, 16, -10, 30, 2, 7, 0, 4));
        b.add(rect("smelter", 0, -52, -12, -32, 2, 9, 1, 5));
        // 3 段目: 教会(白い石と塔)。4 段目: 巻き上げ小屋
        b.add(rect("church", 2, 10, 27, 26, 38, 8, 0, 6));
        b.add(rect("winch", 3, 26, 44, 36, 52, 7, 3, 7));
        int[] n = {0};
        // 1 段目: 街道の北(扉は南)と南(扉は北)、大通りの両脇
        row(b, n, false, -56, 56, u -> (int) Math.floor(hwV(u)) - 5, -1, 2, 0);
        row(b, n, false, -56, 56, u -> (int) Math.ceil(hwV(u)) + 5, 1, 0, 0);
        row(b, n, true, -12, 2, u -> -MAIN - 2, -1, 1, 0);
        row(b, n, true, -12, 2, u -> MAIN + 2, 1, 3, 0);
        // 2・3 段目: 歩道の南に、北向きの長屋
        for (int k = 1; k <= 2; k++) {
            int kk = k;
            row(b, n, false, -56, 56, u -> EDGE[kk] + 5, 1, 0, k);
        }
        return List.copyOf(b);
    }

    private static void row(List<Building> out, int[] n, boolean alongV, int s0, int s1, IntUnaryOperator edge, int sign, int door, int level) {
        for (int p = s0; p <= s1; ) {
            int a = edge.applyAsInt(p);
            int hh = Noise.hash(p * 7 + a, alongV ? 11 : 13 + level, SEED + 2);
            int h = Math.floorMod(hh >> 10, 3) == 0 ? 9 : 6;
            Building placed = null;
            for (int dep = 8; dep >= 6 && placed == null; dep--) {
                for (int k = 0; k < 4 && placed == null; k++) {
                    int width = level > 0 ? 8 + Math.floorMod(hh + k, 5) : 5 + Math.floorMod(hh + k, 4);
                    int q0 = sign > 0 ? a : a - dep + 1, q1 = sign > 0 ? a + dep - 1 : a;
                    Building c = alongV
                            ? new Building("house_" + n[0], Kind.HOUSE, level, q0, p, q1, p + width - 1, h, door, false, Noise.hash(p, a, SEED + 3))
                            : new Building("house_" + n[0], Kind.HOUSE, level, p, q0, p + width - 1, q1, h, door, true, Noise.hash(p, a, SEED + 3));
                    if (fits(c, out)) placed = c;
                }
            }
            if (placed != null) {
                out.add(placed);
                n[0]++;
                p += (alongV ? placed.d() : placed.w()) + 1;
            } else p++;
        }
    }

    private static boolean fits(Building c, List<Building> placed) {
        for (int u = c.u0() - 1; u <= c.u1() + 1; u++) {
            for (int v = c.v0() - 1; v <= c.v1() + 1; v++) {
                if (u * u + v * v > (R - 3) * (R - 3) || v >= CLIFF_V - 1) return false;
                if (level(u, v) != c.level() || retaining(u, v) || street(u, v) || cableway(u, v) || slag(u, v)) return false;
            }
        }
        for (Building p : placed) {
            int gp = p.kind() == Kind.HOUSE ? 1 : 3;
            if (c.u0() - gp <= p.u1() && c.u1() + gp >= p.u0() && c.v0() - gp <= p.v1() && c.v1() + gp >= p.v0()) return false;
        }
        return true;
    }

    @Nullable
    public static Building building(String id) {
        for (Building b : BUILDINGS) if (b.id().equals(id)) return b;
        return null;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), SNOW = of(Blocks.SNOW_BLOCK), PACKED_ICE = of(Blocks.PACKED_ICE), STONE = of(Blocks.STONE),
            COBBLE = of(Blocks.COBBLESTONE), ANDESITE = of(Blocks.ANDESITE), BRICKS = of(Blocks.STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS),
            WALL = of(Blocks.STONE_BRICK_WALL), COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT),
            DIRT = of(Blocks.DIRT), C_DEEP = of(Blocks.COBBLED_DEEPSLATE), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS),
            TUFF = of(Blocks.TUFF), BLACKSTONE = of(Blocks.BLACKSTONE), BASALT = of(Blocks.BASALT), COAL_BLOCK = of(Blocks.COAL_BLOCK),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), MANGROVE = of(Blocks.MANGROVE_PLANKS), ACACIA = of(Blocks.ACACIA_PLANKS), JUNGLE = of(Blocks.JUNGLE_PLANKS),
            RED_T = of(Blocks.RED_TERRACOTTA), CALCITE = of(Blocks.CALCITE), SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ), RED_BRICKS = of(Blocks.BRICKS),
            PANE = of(Blocks.GLASS_PANE), ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            CHAIN_Y = of(Blocks.CHAIN), CHAIN_Z = Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z),
            CAULDRON = of(Blocks.CAULDRON), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON), WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3),
            ANVIL = of(Blocks.ANVIL), RAIL = of(Blocks.RAIL), IRON_ORE = of(Blocks.DEEPSLATE_IRON_ORE), COAL_ORE = of(Blocks.DEEPSLATE_COAL_ORE),
            COPPER_ORE = of(Blocks.DEEPSLATE_COPPER_ORE), RAW_IRON = of(Blocks.RAW_IRON_BLOCK), BLUE_WOOL = of(Blocks.BLUE_WOOL), RED_WOOL = of(Blocks.RED_WOOL),
            WHITE_WOOL = of(Blocks.WHITE_WOOL), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), LODESTONE = of(Blocks.LODESTONE), HAY = of(Blocks.HAY_BLOCK),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), ROD = of(Blocks.LIGHTNING_ROD), GOLD = of(Blocks.GOLD_BLOCK),
            P_DIORITE = of(Blocks.POLISHED_DIORITE), LIGHT_BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS);

    public static final List<Block> BLOCKS = List.of(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT, Blocks.COBBLED_DEEPSLATE,
            Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS, Blocks.TUFF, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.COAL_BLOCK, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS,
            Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.MANGROVE_PLANKS, Blocks.ACACIA_PLANKS, Blocks.JUNGLE_PLANKS,
            Blocks.RED_TERRACOTTA, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ, Blocks.BRICKS, Blocks.GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE,
            Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LANTERN, Blocks.CHAIN, Blocks.CAULDRON, Blocks.LAVA_CAULDRON, Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.RAIL,
            Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.RAW_IRON_BLOCK, Blocks.BLUE_WOOL, Blocks.RED_WOOL,
            Blocks.WHITE_WOOL, Blocks.SPRUCE_FENCE, Blocks.LODESTONE, Blocks.HAY_BLOCK, Blocks.SPRUCE_SLAB, Blocks.LIGHTNING_ROD, Blocks.GOLD_BLOCK,
            Blocks.POLISHED_DIORITE, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS,
            Blocks.STONE_BRICK_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.COBBLESTONE_STAIRS);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static BlockState log(BlockState s, Direction.Axis axis) {
        return s.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Direction facing(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static BlockState wallStone(int u, int v, int y) {
        double q = Noise.rand01(u * 13 + y * 7, v * 5 - y, SEED + 9);
        return q < 0.35 ? STONE : q < 0.55 ? ANDESITE : q < 0.75 ? COBBLE : q < 0.9 ? C_DEEP : TUFF;
    }

    private static int pick(Building b, int salt, int n) {
        return Math.floorMod(Noise.hash(b.variant(), salt, SEED + 20), n);
    }

    /** 正面の色(赤・黄土色・黄・赤い素焼き。4 軒に 1 軒は塗らない)。 */
    private static BlockState paint(Building b) {
        return new BlockState[] {MANGROVE, ACACIA, JUNGLE, RED_T, MANGROVE, ACACIA, DARK, MANGROVE}[pick(b, 1, 8)];
    }

    private static Block roofStair(Building b) {
        return b.id().equals("church") ? Blocks.DEEPSLATE_TILE_STAIRS
                : new Block[] {Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.STONE_BRICK_STAIRS, Blocks.COBBLESTONE_STAIRS}[pick(b, 2, 4)];
    }

    private static BlockState roofBody(Building b) {
        return b.id().equals("church") ? DEEP_TILES : new BlockState[] {C_DEEP, DEEP_TILES, BRICKS, COBBLE}[pick(b, 2, 4)];
    }

    private static boolean stoneHall(Building b) {
        return b.id().equals("smelter") || b.id().equals("smith") || b.id().equals("church");
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ;
        int t = top(u, v) - WorldShape.MIN_Y;
        int lo = G - WorldShape.MIN_Y - 6;
        for (int i = Math.max(1, Math.min(lo, t - 6)); i < Math.min(col.length, Math.max(t, G + 40) + 40); i++) col[i] = AIR;
        boolean wall = retaining(u, v);
        for (int i = Math.max(1, Math.min(lo, t - 6)); i < t; i++) col[i] = wall && i > t - STEP - 1 ? wallStone(u, v, i) : i < t - 3 ? STONE : DIRT;
        double q = Noise.rand01(x, z, SEED + 3);
        col[t] = ground(x, z, u, v, q, wall);
        if (v >= CLIFF_V) {
            cliff(u, v, col);
            return;
        }
        if (stairStep(u, v)) {
            col[t] = stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH);
            col[t - 1] = BRICKS;
        } else if (wall) col[t + 1] = COBBLE_WALL;
        boolean inside = false;
        for (Building b : BUILDINGS) {
            if (!b.roofCell(u, v)) continue;
            building(b, u, v, col);
            if (b.foot(u, v)) {
                inside = true;
                furnish(b, u, v, col);
            }
        }
        slagHeaps(u, v, col, t);
        cable(u, v, col);
        rails(u, v, col, t);
        lamps(u, v, col, t);
        if (!inside && !slag(u, v)) Detail.PROPS.draw(u, v, col, t);
        if (u == 0 && v == LODE_V) col[t + 1] = LODESTONE;
    }

    private static BlockState ground(int x, int z, int u, int v, double q, boolean wall) {
        if (wall) return q < 0.5 ? COBBLE : SNOW;
        if (plaza(u, v)) return Math.abs(u) == SQ_U || v == SQ_N || v == SQ_S ? BRICKS : Math.floorMod(u + v, 2) == 0 ? ANDESITE : COBBLE;
        if (highway(u, v) || mainStreet(u, v) || promenade(u, v)) return q < 0.4 ? COBBLE : q < 0.65 ? GRAVEL : q < 0.85 ? ANDESITE : q < 0.95 ? C_DEEP : PACKED_ICE;
        if (yard(u, v)) return q < 0.35 ? GRAVEL : q < 0.6 ? COARSE : q < 0.8 ? C_DEEP : q < 0.92 ? TUFF : COAL_BLOCK;
        // 製錬所の周りは煤で黒い
        if (u < -24 && v > -40 && v < 6 && q < 0.45) return q < 0.2 ? BLACKSTONE : q < 0.35 ? COARSE : TUFF;
        return q < 0.62 ? SNOW : q < 0.76 ? GRAVEL : q < 0.88 ? COARSE : STONE;
    }

    /** 南の崖: 坑口(丸太の枠)と坑道(線路・支え・吊り灯・奥の鉱石)。 */
    private static void cliff(int u, int v, BlockState[] col) {
        int base = G + 3 * STEP - WorldShape.MIN_Y;
        // 崖の上はでこぼこ(岩の頭と雪)
        int rough = (int) Math.round(8 * (Noise.fbm(u / 9.0, v / 9.0, 2, SEED + 4) - 0.5)) + (int) Math.round(3 * Noise.rand01(u, v, SEED + 11));
        int ct = CLIFF_TOP - WorldShape.MIN_Y + (v > CLIFF_V + 1 ? rough : Math.min(0, rough));
        for (int i = base; i <= ct; i++) col[i] = wallStone(u, v, i);
        col[ct + 1] = Noise.rand01(u, v, SEED + 5) < 0.7 ? SNOW : AIR;
        for (int c : ADITS) {
            int du = u - c, dv = v - CLIFF_V;
            if (Math.abs(du) > 2 || dv > ADIT_DEPTH) continue;
            if (Math.abs(du) <= 1 && dv < ADIT_DEPTH) {
                for (int y = 1; y <= ADIT_H; y++) col[base + y] = AIR;
                col[base] = du == 0 ? RAIL : GRAVEL;
                col[base + ADIT_H + 1] = Math.floorMod(dv, 3) == 0 ? log(DARK_LOG, Direction.Axis.X) : C_DEEP;
                if (du == 0 && Math.floorMod(dv, 4) == 2) col[base + ADIT_H] = HANGING;
            } else if (Math.abs(du) == 2 && Math.floorMod(dv, 3) == 0 && dv < ADIT_DEPTH) {
                for (int y = 1; y <= ADIT_H; y++) col[base + y] = log(DARK_LOG, Direction.Axis.Y);
            }
            if (dv == ADIT_DEPTH && Math.abs(du) <= 1) {
                for (int y = 1; y <= ADIT_H; y++) {
                    double r = Noise.rand01(u * 3 + y, v, SEED + 6);
                    col[base + y] = r < 0.35 ? IRON_ORE : r < 0.6 ? COAL_ORE : r < 0.75 ? COPPER_ORE : C_DEEP;
                }
            }
            // 坑口の枠(崖の面の 1 列)
            if (dv == 0) {
                if (Math.abs(du) == 2) for (int y = 1; y <= ADIT_H + 1; y++) col[base + y] = log(DARK_LOG, Direction.Axis.Y);
                col[base + ADIT_H + 1] = log(DARK_LOG, Direction.Axis.X);
                if (du == 0) col[base + ADIT_H + 2] = LANTERN;
            }
        }
    }

    /** トロッコの線路: 坑口から 4 段目の北の縁まで。北の端に鉱石の山。 */
    private static void rails(int u, int v, BlockState[] col, int t) {
        if (!yard(u, v)) return;
        for (int c : ADITS) {
            if (u == c && v >= EDGE[3] + 5 && col[t + 1].isAir()) col[t + 1] = RAIL;
            if (Math.abs(u - c) <= 1 && v >= EDGE[3] + 3 && v <= EDGE[3] + 4 && c != 0) {
                col[t + 1] = Noise.rand01(u, v, SEED + 7) < 0.5 ? RAW_IRON : COAL_ORE;
                if (u == c) col[t + 2] = IRON_ORE;
            }
        }
    }

    /** 鉱滓の丘(黒石・玄武岩・凝灰岩の盛り土、上に雪)。 */
    private static void slagHeaps(int u, int v, BlockState[] col, int t) {
        for (int[] s : SLAG) {
            double d = Math.sqrt((u - s[0]) * (u - s[0]) + (v - s[1]) * (double) (v - s[1]));
            if (d > s[2]) continue;
            int h = (int) Math.round(s[3] * (1 - (d / s[2]) * (d / s[2])) + Noise.rand01(u, v, SEED + 8) * 1.2);
            for (int y = 1; y <= h; y++) {
                double r = Noise.rand01(u * 3 + y, v * 5, SEED + 9);
                col[t + y] = r < 0.45 ? BLACKSTONE : r < 0.7 ? BASALT : r < 0.85 ? TUFF : COAL_BLOCK;
            }
            if (h > 0 && Noise.rand01(u, v, SEED + 10) < 0.35) col[t + h + 1] = SNOW;
        }
    }

    /** 索道の高さ(地面からではなく絶対の高さ)。 */
    static int cableY(int v) {
        int lo = G + STEP + 9, hi = G + 3 * STEP + 12;
        return lo + (int) Math.round((hi - lo) * (v - CABLE_LO) / (double) (CABLE_HI - CABLE_LO));
    }

    /** 索道: 両端と真ん中の櫓(丸太の 2 本の柱と横木)、鎖の綱、6 つおきに鉱石の桶(大釜)。 */
    private static void cable(int u, int v, BlockState[] col) {
        if (Math.abs(u - CABLE_U) > 1 || v < CABLE_LO || v > CABLE_HI) return;
        int mid = (CABLE_LO + CABLE_HI) / 2;
        boolean trestle = v == CABLE_LO || v == CABLE_HI || v == mid;
        int cy = cableY(v) - WorldShape.MIN_Y;
        if (trestle) {
            int ground = top(u, v) - WorldShape.MIN_Y;
            if (u != CABLE_U) for (int i = ground + 1; i < cy; i++) col[i] = log(SPRUCE_LOG, Direction.Axis.Y);
            col[cy] = log(DARK_LOG, Direction.Axis.X);
            if (u == CABLE_U) col[cy + 1] = CHAIN_Z;
            return;
        }
        if (u != CABLE_U) return;
        col[cy] = CHAIN_Z;
        if (Math.floorMod(v - CABLE_LO, 6) == 3 && col[cy - 2].isAir()) {
            col[cy - 1] = CHAIN_Y;
            col[cy - 2] = CAULDRON;
        }
    }

    private static boolean lampAt(int u, int v) {
        return (Math.abs(u) == SQ_U - 1 && (v == SQ_N + 1 || v == SQ_S - 1)) || (Math.abs(u) == MAIN + 1 && level(u, v) > 0 && Math.floorMod(v, 9) == 0 && !stairStep(u, v))
                || (Math.abs(v - (int) Math.round(hwV(u))) == 4 && Math.floorMod(u, 14) == 0);
    }

    private static void lamps(int u, int v, BlockState[] col, int t) {
        if (!lampAt(u, v) || !col[t + 1].isAir()) return;
        col[t + 1] = SPRUCE_FENCE;
        col[t + 2] = SPRUCE_FENCE;
        col[t + 3] = SPRUCE_FENCE;
        col[t + 4] = LANTERN;
    }

    // ---- 建物

    private static void building(Building b, int u, int v, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? wallStone(u, v, 0) : SPRUCE;
            if (edge) wall(b, u, v, corner, col, g);
            if (!edge && b.h() >= 9 && !b.id().equals("church") && !b.id().equals("smelter")) col[g + 5] = SPRUCE;
        }
        roof(b, u, v, foot, col, g);
        features(b, u, v, col, g);
        // 煙突(家の奥の角の 1 つ内側)
        if (b.kind() == Kind.HOUSE && pick(b, 3, 3) != 0 && u == b.u0() + 1 && v == b.v1() - 1) {
            int top = Math.min(col.length - 2, g + b.h() + Math.min(b.d(), 9) + 2);
            for (int i = g + 1; i <= top; i++) col[i] = pick(b, 4, 2) == 0 ? RED_BRICKS : COBBLE;
            col[top + 1] = COBBLE_WALL;
        }
        int[] s = b.doorstep();
        int lu = s[0] + (b.door() % 2 == 0 ? 2 : 0) + (b.door() == 1 ? -1 : b.door() == 3 ? 1 : 0);
        int lv = s[1] + (b.door() % 2 == 1 ? 2 : 0) + (b.door() == 2 ? -1 : b.door() == 0 ? 1 : 0);
        if (u == lu && v == lv && col[g + 1].isAir()) col[g + 1] = LANTERN;
    }

    private static boolean front(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0();
            case 1 -> u == b.u1();
            case 2 -> v == b.v1();
            default -> u == b.u0();
        };
    }

    /**
     * 壁: 家 = 1 段目は石、上は横に寝かせた黒い丸太(焼いた色と剥いだ色の互い違い)、正面だけ塗った板(4 軒に 1 軒は黒い板)。
     * 角は丸太の組み(向きを互い違い)。窓は 3 つおき。製錬所・鍛冶屋 = 石、教会 = 白い石と石英の角。
     */
    private static void wall(Building b, int u, int v, boolean corner, BlockState[] col, int g) {
        Direction.Axis run = (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        int[] dc = b.doorCell();
        boolean doorHere = u == dc[0] && v == dc[1];
        boolean fr = front(b, u, v);
        boolean church = b.id().equals("church");
        for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorHere && y <= 2) s = door(church ? Blocks.DARK_OAK_DOOR : Blocks.SPRUCE_DOOR, facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = log(DARK_LOG, run);
            else if (church) s = corner ? SMOOTH_QUARTZ : y == 1 ? P_DIORITE : Math.floorMod(along, 3) == 1 && y >= 3 && y <= 6 ? LIGHT_BLUE_GLASS : CALCITE;
            else if (stoneHall(b)) s = corner ? BRICKS : Math.floorMod(along, 4) == 2 && (y == 2 || y == 5) ? PANE : wallStone(u, v, y);
            else if (corner) s = log(DARK_LOG, Math.floorMod(y, 2) == 0 ? Direction.Axis.X : Direction.Axis.Z);
            else if (y == 1) s = wallStone(u, v, y);
            else if (Math.floorMod(along, 3) == 1 && (y == 2 || y == 3 || y == 6 || y == 7)) s = PANE;
            else if (fr && pick(b, 5, 4) != 0) s = paint(b);
            else s = log(Math.floorMod(y, 2) == 0 ? STRIPPED_DARK : DARK_LOG, run);
            col[g + y] = s;
        }
    }

    /** 急な切妻(壁から上は 2 上がって 1 内へ、4 段目から 1:1)。7 割が雪、棟は雪のかたまり。軒の下に氷柱。妻は丸太か石。 */
    private static void roof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        int c = b.ridgeU() ? v : u, e0 = (b.ridgeU() ? b.v0() : b.u0()) - 1, e1 = (b.ridgeU() ? b.v1() : b.u1()) + 1;
        int a = c - e0, z = e1 - c, k = Math.min(a, z);
        int y = k < 1 ? g + b.h() : g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
        if (y + 2 >= col.length) return;
        double q = Noise.rand01(u * 11 + k, v * 7, SEED + 12);
        boolean snowy = k < 1 ? q < 0.35 : q < 0.7;
        if (a == z) {
            col[y] = roofBody(b);
            col[y + 1] = SNOW;
        } else {
            Direction up = b.ridgeU() ? (a < z ? Direction.SOUTH : Direction.NORTH) : (a < z ? Direction.EAST : Direction.WEST);
            col[y] = stair(snowy ? Blocks.SMOOTH_QUARTZ_STAIRS : roofStair(b), up);
            if (k >= 1 && k <= 4) col[y - 1] = roofBody(b);
            if (Math.abs(a - z) == 1) col[y + 1] = SNOW;
        }
        boolean gableSide = b.ridgeU() ? (u < b.u0() || u > b.u1()) : (v < b.v0() || v > b.v1());
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeU() ? u : v, 2) == 0 && Noise.rand01(u, v, SEED + 13) < 0.6 && col[y - 1].isAir())
            col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
        boolean gable = foot && (b.ridgeU() ? (u == b.u0() || u == b.u1()) : (v == b.v0() || v == b.v1()));
        if (gable) {
            for (int i = g + b.h() + 1; i < y; i++) col[i] = b.id().equals("church") ? CALCITE : stoneHall(b) ? wallStone(u, v, i) : log(DARK_LOG, b.ridgeU() ? Direction.Axis.Z : Direction.Axis.X);
            int mid = b.ridgeU() ? (b.v0() + b.v1()) / 2 : (b.u0() + b.u1()) / 2;
            if ((b.ridgeU() ? v : u) == mid && y - 3 > g + b.h()) col[y - 3] = PANE;
        }
    }

    /** 施設の決め手。 */
    private static void features(Building b, int u, int v, BlockState[] col, int g) {
        int cu = (b.u0() + b.u1()) / 2, cv = (b.v0() + b.v1()) / 2;
        switch (b.id()) {
            case "smelter" -> {
                // 大煙突(奥の西の角、3×3 の赤煉瓦、中は空)と、炉(溶岩の大釜)・鉱石の山
                int sx = b.u0() + 2, sz = b.v1() - 2;
                if (Math.abs(u - sx) <= 1 && Math.abs(v - sz) <= 1) {
                    boolean in = u == sx && v == sz;
                    for (int y = 1; y <= CHIMNEY_TOP; y++) col[g + y] = in ? AIR : y % 6 == 0 ? BRICKS : RED_BRICKS;
                    if (in) col[g + 1] = LAVA_CAULDRON;
                    col[g + CHIMNEY_TOP + 1] = in ? AIR : COBBLE_WALL;
                }
                if (b.foot(u, v) && v == cv && (u == cu - 2 || u == cu + 2)) col[g + 1] = LAVA_CAULDRON;
                if (b.foot(u, v) && v == cv + 2 && u == cu) col[g + 1] = ANVIL;
                if (u == b.u1() + 1 && (v == b.v0() + 1 || v == b.v0() + 3)) {
                    col[g + 1] = Noise.rand01(u, v, SEED + 14) < 0.5 ? RAW_IRON : COAL_BLOCK;
                    col[g + 2] = IRON_ORE;
                }
            }
            case "smith" -> {
                if (u == b.u1() - 2 && v == b.v1() - 2) col[g + 1] = LAVA_CAULDRON;
                if (u == b.u1() - 4 && v == b.v1() - 2) col[g + 1] = ANVIL;
                if (u == b.u1() - 2 && v == b.v1() - 4) col[g + 1] = WATER_CAULDRON;
                if (u == b.u1() - 2 && v == b.v1() - 1) for (int y = 1; y <= b.h() + 9; y++) col[g + y] = RED_BRICKS;
            }
            case "church" -> {
                // 正面(北)の真ん中の塔: 白い石、上は吹き抜けに鐘、四角錐の黒い屋根と金の先
                if (Math.abs(u - cu) <= 2 && v >= b.v0() && v <= b.v0() + 4) {
                    boolean rim = Math.abs(u - cu) == 2 || v == b.v0() || v == b.v0() + 4;
                    int tt = b.h() + 10;
                    for (int y = 1; y <= tt; y++) {
                        boolean open = y >= tt - 3 && y <= tt - 1 && (u == cu || v == b.v0() + 2);
                        if (!rim || open) col[g + y] = AIR;
                        else col[g + y] = y == 1 ? P_DIORITE : y == tt ? SMOOTH_QUARTZ : CALCITE;
                    }
                    if (u == cu && v == b.v0()) {
                        col[g + 1] = door(Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
                        col[g + 2] = door(Blocks.DARK_OAK_DOOR, Direction.NORTH, true);
                    }
                    if (u == cu && v == b.v0() + 2) {
                        col[g + tt - 1] = CHAIN_Y;
                        col[g + tt - 2] = GOLD;
                    }
                    int r = Math.max(Math.abs(u - cu), Math.abs(v - (b.v0() + 2)));
                    for (int s = 0; s <= 2; s++) if (r == 2 - s) for (int y = tt + 1 + s * 2; y <= tt + 2 + s * 2; y++) col[g + y] = Noise.rand01(u + y, v, SEED + 15) < 0.6 ? SNOW : DEEP_TILES;
                    if (r == 0) {
                        col[g + tt + 7] = COBBLE_WALL;
                        col[g + tt + 8] = ROD;
                    }
                }
                if (b.foot(u, v) && v > b.v0() + 5 && v < b.v1() - 2 && Math.abs(u - cu) >= 2 && Math.floorMod(v, 2) == 0 && u > b.u0() && u < b.u1())
                    col[g + 1] = stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH);
                if (b.foot(u, v) && v == b.v1() - 1 && Math.abs(u - cu) <= 1) col[g + 1] = u == cu ? SMOOTH_QUARTZ : CALCITE;
                if (b.foot(u, v) && v == b.v1() - 1 && u == cu) col[g + 2] = LANTERN;
            }
            case "guild" -> {
                // 扉の上の青い旗と、正面の掲示板の庇
                int[] dc = b.doorCell();
                if (u == dc[0] && Math.abs(v - dc[1]) <= 1) for (int y = 4; y <= 7; y++) col[g + y] = v == dc[1] ? (y == 5 ? GOLD : BLUE_WOOL) : BLUE_WOOL;
            }
            case "shop", "inn" -> {
                // 正面の布の日よけ(赤と白)
                int[] dc = b.doorCell();
                boolean out = b.door() == 3 ? u == b.u0() - 1 : b.door() == 1 ? u == b.u1() + 1 : false;
                if (out && v >= b.v0() && v <= b.v1() && v != dc[1]) col[g + 3] = Math.floorMod(v, 2) == 0 ? RED_WOOL : WHITE_WOOL;
                if (out && v == dc[1] + 2 && b.id().equals("inn")) {
                    col[g + 1] = SPRUCE_FENCE;
                    col[g + 2] = SPRUCE_FENCE;
                    col[g + 3] = BLUE_WOOL;
                }
            }
            case "winch" -> { }
            default -> { }
        }
        // 看板(作り直し 2026-11-19): 店 = 樽、鍛冶屋 = 金床、製錬所 = 鉄のかたまり
        switch (b.id()) {
            case "shop" -> TownDetail.sign(b.doorCell(), b.door(), u, v, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP), col, g);
            case "smith" -> TownDetail.sign(b.doorCell(), b.door(), u, v, Blocks.ANVIL.defaultBlockState(), col, g);
            case "smelter" -> TownDetail.sign(b.doorCell(), b.door(), u, v, Blocks.IRON_BLOCK.defaultBlockState(), col, g);
            default -> { }
        }
        switch (b.id()) {
            case "winch" -> {
                // 巻き上げの大きな輪(西の外、丸太の輪と軸)
                int wv = cv, wy = 5;
                if (u == b.u0() - 1 && Math.abs(v - wv) <= 3) {
                    for (int y = 1; y <= 9; y++) {
                        double d = Math.sqrt((v - wv) * (v - wv) + (y - wy) * (double) (y - wy));
                        if (d > 2.5 && d < 3.5 || v == wv && y == wy) col[g + y] = log(SPRUCE_LOG, Direction.Axis.X);
                    }
                }
            }
            default -> { }
        }
    }

    private static void furnish(Building b, int u, int v, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        TownDetail.Role role = switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "shop" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            case "smith" -> TownDetail.Role.SMITH;
            case "church", "smelter" -> null;
            default -> Math.floorMod(b.variant() >> 3, 3) == 0 && b.level() == 0 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
        // 作り直し 2026-11-19: 全部の階に家具(上の階は寝室)、奥の角の梯子、灯り
        int[] fl = floors(b), ld = ladderCell(b);
        if (role != null) {
            if (TownDetail.ladder(fl, ld, b.door(), u, v, col, g)) return;
            // 煙突が手前の角(扉が南か西の家)にあると寝台が半分になるので、上の階は居間
            boolean chimneyFront = b.kind() == Kind.HOUSE && pick(b, 3, 3) != 0 && (b.door() == 2 || b.door() == 3);
            TownDetail.Role upper = chimneyFront ? TownDetail.Role.HOUSE : TownDetail.Role.BEDROOM;
            if (!TownDetail.besideLadder(fl, ld, u, v)) for (int i = 0; i < fl.length; i++)
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), i == 0 ? role : upper, SEED + 50 + i, u, v, col, g + fl[i]);
        }
        TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), fl, fl.length > 1 ? ld : null, u, v, col, g);
    }

    /** 床の高さ(地面から)。壁の高さ 9 以上は 2 階(教会と製錬所は吹き抜け)。 */
    public static int[] floors(Building b) {
        return b.h() >= 9 && !b.id().equals("church") && !b.id().equals("smelter") ? new int[] {0, 5} : new int[] {0};
    }

    /** 上の階への梯子(奥の角。家の煙突の角は避ける)。 */
    public static int[] ladderCell(Building b) {
        return TownDetail.backCorner(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), b.u0() + 1, b.v1() - 1);
    }

    // ---- 通りと空き地の物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -7, SQ_S - 3, 0, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 7, SQ_S - 3, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, 7, SQ_N + 4, 0, 3));
        for (Building b : BUILDINGS) {
            int[] st = b.doorstep();
            if (b.id().equals("guild")) p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, st[0], st[1] + 5, b.door(), 4));
            if (b.id().equals("smith")) p.add(new TownDetail.Prop(TownDetail.Type.SMITHY, st[0] + 6, st[1], b.door(), 5));
        }
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            if (u * u + v * v > (R - 3) * (R - 3) || v >= CLIFF_V - 1 || street(u, v) || retaining(u, v) || cableway(u, v) || slag(u, v)) return false;
            for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) if (retaining(u + du, v + dv) || level(u + du, v + dv) != level(u, v)) return false;
            for (Building b : BUILDINGS) {
                if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
                int[] st = b.doorstep();
                if (Math.abs(u - st[0]) <= 2 && Math.abs(v - st[1]) <= 2) return false;
            }
            return true;
        };
        TownDetail.fill(p, 60, 6, SEED + 60, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.CRATES, TownDetail.Type.CART,
                TownDetail.Type.CHOP_BLOCK, TownDetail.Type.AXE_RACK, TownDetail.Type.CHARCOAL, TownDetail.Type.SHED, TownDetail.Type.BENCH, TownDetail.Type.WOODPILE});
        java.util.function.BiPredicate<Integer, Integer> yardFree = (u, v) -> {
            if (!yard(u, v) || v < EDGE[3] + 6 || v > CLIFF_V - 2) return false;
            for (int c : ADITS) if (Math.abs(u - c) <= 2) return false;
            if (Math.abs(u - SIDE) <= 2 || cableway(u, v)) return false;
            for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
            return true;
        };
        TownDetail.fill(p, 60, 5, SEED + 61, yardFree, new TownDetail.Type[] {TownDetail.Type.CRATES, TownDetail.Type.CART, TownDetail.Type.CHARCOAL,
                TownDetail.Type.AXE_RACK});
        return p;
    }
}
