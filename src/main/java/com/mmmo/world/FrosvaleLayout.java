package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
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
 * 寒冷の都フロスヴェイル(P4、グラシエ山脈。依頼者の決定 2026-11-14: 案 A「肩の台地と氷の聖堂」)。純関数。座標は都の中心からの (u, v)、北 = −v。
 * <ul>
 *   <li>山の肩の台地(地面 y150)を円い城壁(内 80・外 83・高さ 10)で囲む。丸い塔 8 本(青い氷の円錐の屋根)、西と東に門(門の両脇に四角い塔)。</li>
 *   <li>西の門から広場へ「湯の通り」: 真ん中に湯の水路(橋 5 本)、北と南に店。東の門から広場へは石の大通り。広場から南へ小路。</li>
 *   <li>広場の北に氷の聖堂(教会の役目): 方解石の壁と青い氷の柱、色ガラスの窓、正面の鐘楼(金の鐘・青い氷の尖塔)、十字の身廊と翼廊、氷の段の屋根。裏に墓地。</li>
 *   <li>施設(最初の町と同じ役目): 湯の通りの北 = 武器屋・防具屋・銀行、南 = 共同湯・宿。大通りの北 = ギルド・雑貨屋・鍛冶屋、南 = 取引所・鑑定士・不動産屋。
 *       北東 = 兵舎、南 = 貸し馬屋と放牧場。売り家 4。</li>
 *   <li>家並み: 白(方解石と唐檜の柱・黒い瓦)・青(空色の素焼き・唐檜の屋根)・石(石レンガと固めた氷の帯)。急な切妻に雪と氷柱。</li>
 * </ul>
 * 湯の上には、クライアントが湯けむりの粒を出す(client/fx/FrosvaleSteam が hotWater を見る)。
 */
public final class FrosvaleLayout {

    public static final WorldLayout.City CITY = WorldLayout.city("frosvale");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();
    /** 城壁の円(内・外)、描く範囲、高さ、門の半幅と高さ、門の塔、丸い塔。 */
    public static final int WALL_IN = 80, WALL_OUT = 83, R = 88, WALL_H = 10, GATE_HALF = 3, GATE_H = 6, GH_U0 = 77, GH_U1 = 87, GH_V0 = 4, GH_V1 = 9, GH_H = 15,
            TOWER_H = 17;
    /** 通り: 東西の大通りの半幅、南の小路の半幅、広場の半幅、内の環状の道(r)、建物を置く限り(r)。 */
    public static final int ST = 6, LANE = 3, SQ = 18, RING_IN = 77, BUILD_R = 76;
    /** 湯の水路(西の門の内から広場の西まで)と橋。 */
    public static final int CH_W = -76, CH_E = -21;
    public static final int[] BRIDGES = {-70, -58, -46, -34, -25};
    /** 聖堂: 身廊・翼廊・鐘楼(半幅と v の範囲)、壁の高さ、塔の高さ、鐘の段。 */
    public static final int NAVE_HALF = 12, NAVE_N = -70, NAVE_S = -35, TRAN_HALF = 22, TRAN_N = -58, TRAN_S = -48, TOW_HALF = 6, TOW_N = -34, TOW_S = -22,
            NAVE_H = 16, TOWER_TOP = 36, BELFRY0 = 28, BELFRY1 = 32, BELL_V = -28;
    /** 階(2 階・3 階の床)と宿の高さ。 */
    public static final int F2 = 5, F3 = 10, INN_TOP = 14;

    private static final int SEED = WorldShape.SEED + 3300;

    public enum Kind { HOUSE, FACILITY }

    /** 家の型: 白(方解石)・青(空色の素焼き)・石・丸太。 */
    public enum Style { WHITE, BLUE, STONE, LOG }

    public record Building(String id, Kind kind, Style style, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int variant) {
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
    }

    public static final List<Building> BUILDINGS = buildings();

    private FrosvaleLayout() {}

    // ---- 通りと水路

    public static boolean plaza(int u, int v) {
        return Math.abs(u) <= SQ && v >= -20 && v <= SQ;
    }

    public static boolean channel(int u, int v) {
        return Math.abs(v) <= 1 && u >= CH_W && u <= CH_E;
    }

    static boolean bridge(int u, int v) {
        if (Math.abs(v) > 2) return false;
        for (int b : BRIDGES) if (Math.abs(u - b) <= 2) return true;
        return false;
    }

    static boolean ring(int u, int v) {
        int d2 = u * u + v * v;
        return d2 >= RING_IN * RING_IN && d2 < WALL_IN * WALL_IN;
    }

    static boolean street(int u, int v) {
        return Math.abs(v) <= ST && Math.abs(u) < WALL_IN || Math.abs(u) <= LANE && v >= SQ && v < WALL_IN || plaza(u, v) || ring(u, v);
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    /** 湯の水面の高さ(湯けむりの粒を出す所)。湯でなければ −1。水路と共同湯の湯船。 */
    public static int hotWater(int x, int z) {
        int u = x - CX, v = z - CZ;
        if (u * u + v * v > R * R) return -1;
        if (channel(u, v) && !bridge(u, v)) return G - 1;
        Building bath = BATH;
        if (bath != null && bathPool(bath, u, v)) return G;
        return -1;
    }

    private static boolean bathPool(Building b, int u, int v) {
        return u > b.u0() + 2 && u < b.u1() - 2 && v > b.v0() + 2 && v < b.v1() - 2;
    }

    // ---- 聖堂の形

    static boolean inTower(int u, int v) {
        return Math.abs(u) <= TOW_HALF && v >= TOW_N && v <= TOW_S;
    }

    static boolean inNave(int u, int v) {
        return Math.abs(u) <= NAVE_HALF && v >= NAVE_N && v <= NAVE_S;
    }

    static boolean inTransept(int u, int v) {
        return Math.abs(u) <= TRAN_HALF && v >= TRAN_N && v <= TRAN_S;
    }

    static boolean cathedral(int u, int v) {
        return inTower(u, v) || inNave(u, v) || inTransept(u, v);
    }

    /** 聖堂の屋根の高さ(地面から。屋根の無い所は −1)。身廊は棟が南北、翼廊は棟が東西。 */
    static int cathRoof(int u, int v) {
        int r = -1;
        if (Math.abs(u) <= NAVE_HALF + 1 && v >= NAVE_N - 1 && v <= NAVE_S + 1) r = NAVE_H + NAVE_HALF + 1 - Math.abs(u);
        if (Math.abs(u) <= TRAN_HALF + 1 && v >= TRAN_N - 1 && v <= TRAN_S + 1) r = Math.max(r, NAVE_H + (TRAN_S - TRAN_N) / 2 + 1 - Math.abs(v - (TRAN_N + TRAN_S) / 2));
        return r;
    }

    // ---- 配置

    private static Building rect(String id, Style style, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, Kind.FACILITY, style, u0, v0, u1, v1, h, door, door % 2 == 0, Noise.hash(salt, 0, SEED));
    }

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 湯の通りの北(扉は南)と南(扉は北)
        b.add(rect("weapon", Style.WHITE, -66, -21, -56, -9, 9, 2, 1));
        b.add(rect("armor", Style.BLUE, -52, -21, -42, -9, 9, 2, 2));
        b.add(rect("bank", Style.WHITE, -38, -22, -22, -9, 10, 2, 3));
        b.add(rect("bathhouse", Style.WHITE, -66, 9, -48, 26, 8, 0, 4));
        b.add(rect("inn", Style.BLUE, -44, 9, -24, 24, INN_TOP, 0, 5));
        // 大通りの北と南
        b.add(rect("guild", Style.STONE, 22, -24, 40, -9, 12, 2, 6));
        b.add(rect("general", Style.BLUE, 44, -21, 54, -9, 8, 2, 7));
        b.add(rect("smith", Style.STONE, 58, -21, 68, -9, 7, 2, 8));
        b.add(rect("market", Style.LOG, 22, 9, 40, 24, 8, 0, 9));
        b.add(rect("appraiser", Style.WHITE, 44, 9, 53, 18, 13, 0, 10));
        b.add(rect("estate", Style.BLUE, 57, 9, 66, 18, 8, 0, 11));
        // 聖堂(教会)と墓地、兵舎、貸し馬屋と放牧場
        b.add(new Building("church", Kind.FACILITY, Style.WHITE, -TRAN_HALF, NAVE_N, TRAN_HALF, TOW_S, NAVE_H, 2, false, 12));
        b.add(rect("cemetery", Style.STONE, -56, -50, -42, -38, 0, 2, 13));
        b.add(rect("barracks", Style.STONE, 28, -54, 46, -40, 9, 2, 14));
        b.add(new Building("stable", Kind.FACILITY, Style.LOG, 8, 30, 22, 42, 7, 3, false, 15));
        b.add(new Building("paddock", Kind.FACILITY, Style.LOG, 8, 46, 30, 60, 0, 3, false, 16));
        // 売り家(不動産屋の物件。地区ごとに 1 軒)
        b.add(rect("house_sale_w", Style.BLUE, -44, 30, -35, 39, 9, 0, 17));
        b.add(rect("house_sale_e", Style.WHITE, 48, 30, 57, 39, 9, 0, 18));
        b.add(rect("house_sale_n", Style.STONE, -60, -39, -52, -31, 9, 2, 19));
        b.add(rect("house_sale_s", Style.WHITE, -14, 62, -6, 70, 9, 0, 20));
        int[] n = {0};
        // 南の家並み(扉は北)と北の家並み(扉は南)
        for (int v0 : new int[] {29, 41, 53, 65}) row(b, n, v0, 0);
        for (int v1 : new int[] {-29, -41, -53, -65}) row(b, n, v1, 2);
        return List.copyOf(b);
    }

    private static final Building BATH = building("bathhouse");

    /** 家の並び(u に沿って詰める)。front = 通りの側の縁の v。間口 6〜9、奥行き 6〜7、隣の家と 1、施設と 2 空ける。 */
    private static void row(List<Building> out, int[] n, int front, int door) {
        for (int p = -BUILD_R; p <= BUILD_R; ) {
            int hh = Noise.hash(p * 7 + front, 11, SEED + 2);
            int h = Math.floorMod(hh >> 10, 3) == 0 ? 7 : 9;
            Style st = Style.values()[Math.floorMod(hh >> 4, 3)];
            Building placed = null;
            for (int dep = 7; dep >= 6 && placed == null; dep--) {
                for (int k = 0; k < 4 && placed == null; k++) {
                    int width = 6 + Math.floorMod(hh + k, 4);
                    int q0 = door == 0 ? front : front - dep + 1, q1 = door == 0 ? front + dep - 1 : front;
                    Building c = new Building("house_" + n[0], Kind.HOUSE, st, p, q0, p + width - 1, q1, h, door, true, Noise.hash(p, front, SEED + 3));
                    if (fits(c, out)) placed = c;
                }
            }
            if (placed != null) {
                out.add(placed);
                n[0]++;
                p += placed.u1() - placed.u0() + 2;
            } else p++;
        }
    }

    private static boolean fits(Building c, List<Building> placed) {
        for (int u = c.u0() - 1; u <= c.u1() + 1; u++) {
            for (int v = c.v0() - 1; v <= c.v1() + 1; v++) {
                if (u * u + v * v > BUILD_R * BUILD_R) return false;
                if (street(u, v) || channel(u, v)) return false;
            }
        }
        for (Building p : placed) {
            int gp = p.kind() == Kind.HOUSE ? 1 : 2;
            if (c.u0() - gp <= p.u1() && c.u1() + gp >= p.u0() && c.v0() - gp <= p.v1() && c.v1() + gp >= p.v0()) return false;
            int[] d = p.outsideDoor();
            if (d[0] >= c.u0() - 2 && d[0] <= c.u1() + 2 && d[1] >= c.v0() - 2 && d[1] <= c.v1() + 2) return false;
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

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), SNOW = of(Blocks.SNOW_BLOCK), STONE = of(Blocks.STONE),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            BRICKS = of(Blocks.STONE_BRICKS), CRACKED = of(Blocks.CRACKED_STONE_BRICKS), WALL = of(Blocks.STONE_BRICK_WALL), COBBLE_WALL = of(Blocks.COBBLESTONE_WALL),
            MOSSY_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), GRAVEL = of(Blocks.GRAVEL), COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL), TUFF = of(Blocks.TUFF),
            CALCITE = of(Blocks.CALCITE), P_DIORITE = of(Blocks.POLISHED_DIORITE), SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ), QUARTZ_PILLAR = of(Blocks.QUARTZ_PILLAR),
            LB_TERRA = of(Blocks.LIGHT_BLUE_TERRACOTTA), PACKED_ICE = of(Blocks.PACKED_ICE), BLUE_ICE = of(Blocks.BLUE_ICE), SPRUCE = of(Blocks.SPRUCE_PLANKS),
            DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG),
            DEEP_TILES = of(Blocks.DEEPSLATE_TILES), PANE = of(Blocks.GLASS_PANE), GLASS_LB = of(Blocks.LIGHT_BLUE_STAINED_GLASS),
            ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), CHAIN = of(Blocks.CHAIN), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            DARK_FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            STONE_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON),
            WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), ANVIL = of(Blocks.ANVIL), GOLD = of(Blocks.GOLD_BLOCK),
            ROD = of(Blocks.LIGHTNING_ROD), BLUE_WOOL = of(Blocks.BLUE_WOOL), RED_WOOL = of(Blocks.RED_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL),
            GREEN_WOOL = of(Blocks.GREEN_WOOL), LIGHT_BLUE_WOOL = of(Blocks.LIGHT_BLUE_WOOL), LIME_WOOL = of(Blocks.LIME_WOOL), HAY = of(Blocks.HAY_BLOCK),
            RED_BRICKS = of(Blocks.BRICKS), IRON_BARS = of(Blocks.IRON_BARS), SMOOTH_STONE = of(Blocks.SMOOTH_STONE), AMETHYST = of(Blocks.AMETHYST_BLOCK),
            PUMPKIN_HEAD = of(Blocks.CARVED_PUMPKIN);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE,
            Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL, Blocks.MOSSY_COBBLESTONE_WALL,
            Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.TUFF, Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_PILLAR,
            Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG,
            Blocks.STRIPPED_SPRUCE_LOG, Blocks.DEEPSLATE_TILES, Blocks.GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE,
            Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LANTERN, Blocks.CHAIN, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE, Blocks.SPRUCE_SLAB, Blocks.STONE_BRICK_SLAB,
            Blocks.LAVA_CAULDRON, Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.GOLD_BLOCK, Blocks.LIGHTNING_ROD, Blocks.BLUE_WOOL, Blocks.RED_WOOL, Blocks.WHITE_WOOL,
            Blocks.GREEN_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIME_WOOL, Blocks.HAY_BLOCK, Blocks.BRICKS, Blocks.IRON_BARS, Blocks.SMOOTH_STONE, Blocks.AMETHYST_BLOCK,
            Blocks.CARVED_PUMPKIN, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.STONE_BRICK_STAIRS,
            Blocks.SPRUCE_DOOR, Blocks.SPRUCE_FENCE_GATE, Blocks.LADDER);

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

    private static double rnd(int u, int v, int salt) {
        return Noise.rand01(u, v, SEED + salt);
    }

    private static Block roofStair(Building b) {
        return switch (b.style()) {
            case BLUE -> Blocks.SPRUCE_STAIRS;
            case LOG -> Blocks.DARK_OAK_STAIRS;
            default -> Blocks.DEEPSLATE_TILE_STAIRS;
        };
    }

    private static BlockState roofBody(Building b) {
        return switch (b.style()) {
            case BLUE -> SPRUCE;
            case LOG -> DARK;
            default -> DEEP_TILES;
        };
    }

    private static BlockState wallMat(Building b, int u, int v, int y) {
        return switch (b.style()) {
            case WHITE -> rnd(u + y, v, 30) < 0.15 ? SMOOTH_QUARTZ : CALCITE;
            case BLUE -> LB_TERRA;
            case STONE -> rnd(u + y, v, 31) < 0.15 ? CRACKED : BRICKS;
            case LOG -> log(SPRUCE_LOG, Direction.Axis.Y);
        };
    }

    private static BlockState cornerMat(Building b) {
        return switch (b.style()) {
            case WHITE -> log(STRIPPED_SPRUCE, Direction.Axis.Y);
            case BLUE -> CALCITE;
            case STONE -> P_ANDESITE;
            case LOG -> log(DARK_LOG, Direction.Axis.Y);
        };
    }

    private static BlockState bandMat(Building b, Direction.Axis run) {
        return switch (b.style()) {
            case STONE -> PACKED_ICE;
            case BLUE -> CALCITE;
            default -> log(SPRUCE_LOG, run);
        };
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 60); i++) col[i] = AIR;
        double q = rnd(u, v, 3);
        double d = Math.sqrt(u * u + v * v);
        // 地面
        if (plaza(u, v)) col[g] = Math.abs(u) == SQ || v == -20 || v == SQ ? BRICKS : Math.floorMod(u / 3 + v / 3, 2) == 0 ? CALCITE : Math.floorMod(u + v, 2) == 0 ? LB_TERRA : P_DIORITE;
        else if (Math.abs(v) <= ST && Math.abs(u) < WALL_IN || Math.abs(u) <= LANE && v >= SQ && v < WALL_IN)
            col[g] = q < 0.4 ? COBBLE : q < 0.7 ? ANDESITE : q < 0.9 ? P_ANDESITE : GRAVEL;
        else if (ring(u, v)) col[g] = q < 0.5 ? GRAVEL : q < 0.8 ? SNOW : COBBLE;
        else col[g] = q < 0.6 ? SNOW : q < 0.75 ? GRAVEL : q < 0.88 ? COARSE : STONE;
        for (int i = g - 3; i < g; i++) if (col[i].isAir() || col[i].is(Blocks.WATER)) col[i] = STONE;
        if (d >= WALL_IN - 0.5 || Math.abs(u) >= GH_U0 && Math.abs(v) <= GH_V1) {
            walls(u, v, d, col, g);
            return;
        }
        // 湯の水路(水面は岸の 1 下、底は凝灰岩)、岸は石レンガ、橋
        if (channel(u, v)) {
            col[g] = AIR;
            col[g - 1] = WATER;
            col[g - 2] = WATER;
            col[g - 3] = q < 0.5 ? TUFF : STONE;
        } else if (Math.abs(v) == 2 && u >= CH_W - 1 && u <= CH_E + 1 || (u == CH_W - 1 || u == CH_E + 1) && Math.abs(v) <= 1) {
            col[g] = BRICKS;
            col[g - 1] = BRICKS;
            if (Math.abs(v) == 2 && Math.floorMod(u, 8) == 4 && !bridge(u, v)) {
                col[g + 1] = DARK_FENCE;
                col[g + 2] = DARK_FENCE;
                col[g + 3] = LANTERN;
            }
        }
        if (bridge(u, v) && u >= CH_W - 1 && u <= CH_E + 1) bridgeCol(u, v, col, g);
        boolean inside = false;
        for (Building b : BUILDINGS) {
            if (b.id().equals("church")) {
                if (u >= b.u0() - 1 && u <= b.u1() + 1 && v >= b.v0() - 1 && v <= b.v1() + 1) {
                    church(u, v, col, g);
                    if (cathedral(u, v)) inside = true;
                }
                continue;
            }
            if (!b.roofCell(u, v)) continue;
            switch (b.id()) {
                case "cemetery" -> {
                    if (b.foot(u, v)) cemetery(b, u, v, col, g);
                }
                case "paddock" -> {
                    if (b.foot(u, v)) paddock(b, u, v, col, g);
                }
                default -> {
                    building(b, u, v, col, g);
                    if (b.foot(u, v)) {
                        inside = true;
                        furnish(b, u, v, col, g);
                    }
                }
            }
            if (b.foot(u, v)) inside = true;
        }
        lamps(u, v, col, g);
        if (!inside && !channel(u, v)) Detail.PROPS.draw(u, v, col, g);
    }

    /** 橋: 方解石の板(幅 3)と、外の列に黒い柵、真ん中に灯り。 */
    private static void bridgeCol(int u, int v, BlockState[] col, int g) {
        for (int b : BRIDGES) {
            int du = Math.abs(u - b);
            if (du > 2) continue;
            col[g] = du <= 1 ? CALCITE : BRICKS;
            if (du == 2 && Math.abs(v) <= 1) {
                col[g + 1] = DARK_FENCE;
                if (v == 0) {
                    col[g + 2] = DARK_FENCE;
                    col[g + 3] = LANTERN;
                }
            }
            return;
        }
    }

    private static void lamps(int u, int v, BlockState[] col, int g) {
        boolean main = Math.abs(v) == ST && Math.floorMod(u, 10) == 5 && Math.abs(u) > SQ && Math.abs(u) < RING_IN - 2;
        boolean lane = Math.abs(u) == LANE + 1 && Math.floorMod(v, 10) == 5 && v > SQ && v < RING_IN - 2;
        boolean sq = Math.abs(u) == SQ - 2 && (v == -18 || v == SQ - 2);
        if (!(main || lane || sq) || !col[g + 1].isAir()) return;
        col[g + 1] = DARK_FENCE;
        col[g + 2] = DARK_FENCE;
        col[g + 3] = DARK_FENCE;
        col[g + 4] = LANTERN;
    }

    // ---- 城壁・塔・門

    /** 丸い塔の中心(城壁の線の上、門を避けて 22.5° から 45° おき)。 */
    private static final double[][] TOWERS = towers();

    private static double[][] towers() {
        double[][] t = new double[8][];
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            t[k] = new double[] {Math.cos(a) * 81.5, Math.sin(a) * 81.5};
        }
        return t;
    }

    private static void walls(int u, int v, double d, BlockState[] col, int g) {
        int au = Math.abs(u), av = Math.abs(v);
        // 門の両脇の四角い塔
        if (au >= GH_U0 && au <= GH_U1 && av >= GH_V0 && av <= GH_V1) {
            boolean edge = au == GH_U0 || au == GH_U1 || av == GH_V0 || av == GH_V1;
            for (int y = 1; y <= GH_H; y++) col[g + y] = edge ? (y == GH_H - 1 ? CALCITE : rnd(u + y, v, 40) < 0.15 ? CRACKED : BRICKS) : COBBLE;
            if (edge && Math.floorMod(u + v, 2) == 0) col[g + GH_H + 1] = BRICKS;
            if (au == GH_U1 && av == 6) for (int y = 8; y <= 12; y++) col[g + y] = BLUE_WOOL;
            if (au == GH_U1 && av == 7) for (int y = 8; y <= 11; y++) col[g + y] = WHITE_WOOL;
            if (au == GH_U0 && av == 6) col[g + 5] = LANTERN;
            return;
        }
        // 門の通り(上は石の天井と胸壁)
        if (av <= GATE_HALF && au >= GH_U0 && au <= GH_U1) {
            col[g] = av == GATE_HALF ? BRICKS : rnd(u, v, 41) < 0.5 ? COBBLE : P_ANDESITE;
            for (int y = GATE_H + 1; y <= GH_H - 3; y++) col[g + y] = y == GATE_H + 1 && (au == GH_U0 || au == GH_U1) ? stair(Blocks.STONE_BRICK_STAIRS, au == GH_U0 ? (u < 0 ? Direction.WEST : Direction.EAST) : (u < 0 ? Direction.EAST : Direction.WEST)).setValue(StairBlock.HALF, Half.TOP) : BRICKS;
            if (Math.floorMod(u, 2) == 0 && (av == GATE_HALF)) col[g + GH_H - 2] = BRICKS;
            if (au == GH_U0 && av <= 1) col[g + GATE_H] = IRON_BARS;
            return;
        }
        // 丸い塔
        for (double[] t : TOWERS) {
            double dt = Math.hypot(u - t[0], v - t[1]);
            if (dt > 4.5) continue;
            for (int y = 1; y <= TOWER_H; y++) col[g + y] = y == TOWER_H - 2 ? PACKED_ICE : y == 1 ? P_ANDESITE : rnd(u + y, v, 42) < 0.15 ? CRACKED : BRICKS;
            int top = TOWER_H + 1 + (int) Math.round((4.5 - dt) * 1.8);
            for (int y = TOWER_H + 1; y <= top; y++) col[g + y] = y == top ? (dt < 0.8 ? GOLD : SNOW) : Math.floorMod(y, 3) == 0 ? PACKED_ICE : BLUE_ICE;
            if (dt < 0.8) col[g + top + 1] = ROD;
            if (dt > 3.5 && Math.floorMod(u + v, 3) == 0) col[g + TOWER_H - 6] = PANE;
            return;
        }
        if (d >= WALL_OUT + 0.5) return;
        // 城壁(石レンガ、上に方解石の帯と胸壁、内の面に灯り)
        for (int y = 1; y <= WALL_H; y++) col[g + y] = y == WALL_H - 1 ? CALCITE : y == 1 ? P_ANDESITE : rnd(u + y, v, 43) < 0.15 ? CRACKED : BRICKS;
        if (d >= WALL_OUT - 0.5 && Math.floorMod(Math.round(Math.atan2(v, u) * 81.5), 2) == 0) col[g + WALL_H + 1] = BRICKS;
        if (d < WALL_IN + 0.5 && Math.floorMod(Math.round(Math.atan2(v, u) * 81.5), 12) == 0) col[g + 5] = HANGING;
    }

    // ---- 聖堂

    private static void church(int u, int v, BlockState[] col, int g) {
        boolean foot = cathedral(u, v);
        int roof = cathRoof(u, v);
        boolean edge = foot && (!cathedral(u + 1, v) || !cathedral(u - 1, v) || !cathedral(u, v + 1) || !cathedral(u, v - 1));
        boolean tEdge = inTower(u, v) && (Math.abs(u) == TOW_HALF || v == TOW_N || v == TOW_S);
        boolean tIn = inTower(u, v) && !tEdge;
        // 控え壁(身廊の外、6 おき)
        if (!foot) {
            if (Math.abs(u) == NAVE_HALF + 1 && Math.floorMod(v, 6) == 0 && v >= NAVE_N + 2 && v <= NAVE_S - 1 && !(v >= TRAN_N - 1 && v <= TRAN_S + 1)) {
                for (int y = 1; y <= 10; y++) col[g + y] = y == 10 ? PACKED_ICE : BLUE_ICE;
                col[g + 11] = SNOW;
            } else if (roof > 0) {
                roofAt(u, v, roof, col, g);
            }
            return;
        }
        col[g] = edge ? BRICKS : Math.floorMod(u + v, 2) == 0 ? CALCITE : P_DIORITE;
        int wallTop = 0;
        if (edge) wallTop = Math.max(NAVE_H, roof > 0 ? roof - 1 : NAVE_H);
        if (tEdge) wallTop = TOWER_TOP;
        for (int y = 1; y <= wallTop; y++) col[g + y] = cathWall(u, v, y, tEdge);
        if (!tEdge && roof > 0 && !tIn) roofAt(u, v, roof, col, g);
        if (inTower(u, v)) towerTop(u, v, tEdge, col, g);
        if (edge || tEdge) return;
        // 中: 青い氷の柱の列、長椅子、祭壇、吊り灯
        if (inNave(u, v) && Math.abs(u) == 7 && Math.floorMod(v, 6) == 0 && v <= NAVE_S - 3 && v >= NAVE_N + 4) {
            for (int y = 1; y <= NAVE_H; y++) col[g + y] = Math.floorMod(y, 4) == 0 ? PACKED_ICE : BLUE_ICE;
            return;
        }
        if (inNave(u, v) && v >= NAVE_N + 6 && v <= NAVE_S - 3 && Math.floorMod(v, 2) == 0 && Math.abs(u) >= 3 && Math.abs(u) <= NAVE_HALF - 2 && Math.abs(u) != 7)
            col[g + 1] = stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH);
        if (v == NAVE_N + 2 && Math.abs(u) <= 2) {
            col[g + 1] = u == 0 ? GOLD : BLUE_ICE;
            if (Math.abs(u) == 2) col[g + 2] = LANTERN;
            if (u == 0) col[g + 2] = GOLD;
        }
        if (v == NAVE_N + 1 && Math.abs(u) <= 3) col[g + 1] = stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH);
        if (u == 0 && (v == -62 || v == -50 || v == -40)) {
            for (int y = 11; y < roof && y <= NAVE_H + NAVE_HALF; y++) col[g + y] = CHAIN;
            col[g + 10] = HANGING;
        }
        if (tIn) {
            if (Math.abs(u) <= TOW_HALF - 1 && v == TOW_S - 1 && Math.abs(u) >= 3) col[g + 1] = LANTERN;
        }
    }

    private static BlockState cathWall(int u, int v, int y, boolean tEdge) {
        int au = Math.abs(u);
        // 正面の扉(3 幅・4 高)、上に薔薇の窓。鐘楼の奥の壁にも身廊への口(作り直し 2026-11-19: 身廊へ入れなかった)
        if ((v == TOW_S || v == TOW_N) && au <= 1 && y <= 4) return AIR;
        if (v == TOW_S && tEdge && u * u + (y - 21) * (y - 21) <= 9) return GLASS_LB;
        if (v == TOW_S && tEdge && u * u + (y - 21) * (y - 21) <= 16) return BLUE_ICE;
        // 鐘の窓
        if (tEdge && y >= BELFRY0 && y <= BELFRY1 && (v == TOW_S || v == TOW_N ? au <= 2 : Math.abs(v - BELL_V) <= 2)) return AIR;
        // 窓: 身廊の脇(3 おき)、翼廊の妻、奥の大窓
        if (au == NAVE_HALF && Math.floorMod(v, 3) == 0 && y >= 4 && y <= 12 && !(v >= TRAN_N && v <= TRAN_S)) return GLASS_LB;
        if (au == TRAN_HALF && Math.abs(v - (TRAN_N + TRAN_S) / 2) <= 2 && y >= 4 && y <= 13) return GLASS_LB;
        if (v == NAVE_N && au <= 3 && y >= 5 && y <= 15) return GLASS_LB;
        if (tEdge && y > NAVE_H && (au == TOW_HALF && Math.abs(v - BELL_V) <= 0) && y >= 18 && y <= 24) return GLASS_LB;
        // 柱・帯・腰
        boolean pillar = au == NAVE_HALF && Math.floorMod(v, 6) == 0 || tEdge && au == TOW_HALF && (v == TOW_N || v == TOW_S) || au == TRAN_HALF && (v == TRAN_N || v == TRAN_S);
        if (pillar) return BLUE_ICE;
        if (y == NAVE_H || tEdge && y == TOWER_TOP) return PACKED_ICE;
        if (y == 1) return BRICKS;
        return rnd(u + y, v, 50) < 0.12 ? SMOOTH_QUARTZ : CALCITE;
    }

    /** 氷の段の屋根(青い氷と固めた氷を 1 段ごと、半分に雪)。 */
    private static void roofAt(int u, int v, int roof, BlockState[] col, int g) {
        if (!col[g + roof].isAir()) return;
        col[g + roof] = Math.floorMod(roof, 2) == 0 ? BLUE_ICE : PACKED_ICE;
        if (rnd(u, v, 51) < 0.5 && col[g + roof + 1].isAir()) col[g + roof + 1] = SNOW;
        // 軒の下の氷柱
        if (roof == NAVE_H && col[g + roof - 1].isAir() && Math.floorMod(u + v, 2) == 0) col[g + roof - 1] = ICICLE;
    }

    /** 鐘楼の上: 鐘の段の床、金の鐘、胸壁、青い氷の尖塔(金の玉と避雷針)。 */
    private static void towerTop(int u, int v, boolean tEdge, BlockState[] col, int g) {
        int m = Math.max(Math.abs(u), Math.abs(v - BELL_V));
        if (!tEdge) {
            col[g + BELFRY0 - 1] = SPRUCE;
            col[g + TOWER_TOP] = SPRUCE;
            if (u == 0 && v == BELL_V) {
                col[g + BELFRY0 + 1] = GOLD;
                col[g + BELFRY0 + 2] = GOLD;
                for (int y = BELFRY0 + 3; y < TOWER_TOP; y++) col[g + y] = CHAIN;
            }
        }
        if (tEdge) {
            if (Math.floorMod(u + v, 2) == 0) col[g + TOWER_TOP + 1] = CALCITE;
            if (m == TOW_HALF && Math.abs(u) == TOW_HALF && Math.abs(v - BELL_V) == TOW_HALF) col[g + TOWER_TOP + 2] = LANTERN;
            return;
        }
        int top = TOWER_TOP + 1 + (TOW_HALF - m) * 3;
        for (int y = TOWER_TOP + 1; y <= top; y++) col[g + y] = Math.floorMod(y, 3) == 0 ? PACKED_ICE : BLUE_ICE;
        if (m == 0) {
            col[g + top + 1] = GOLD;
            col[g + top + 2] = ROD;
        }
    }

    // ---- 墓地と放牧場

    private static void cemetery(Building b, int u, int v, BlockState[] col, int g) {
        boolean rim = u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
        int[] dc = b.doorCell();
        col[g] = rnd(u, v, 60) < 0.5 ? PODZOL : rnd(u, v, 61) < 0.6 ? SNOW : COARSE;
        if (rim) {
            if (v == b.v1() && Math.abs(u - dc[0]) <= 1) {
                col[g] = GRAVEL;
                if (Math.abs(u - dc[0]) == 1) {
                    col[g + 1] = BRICKS;
                    col[g + 2] = LANTERN;
                }
                return;
            }
            col[g + 1] = rnd(u, v, 62) < 0.4 ? MOSSY_WALL : COBBLE_WALL;
            return;
        }
        int cu = (b.u0() + b.u1()) / 2, cv = (b.v0() + b.v1()) / 2;
        if (u == cu) {
            col[g] = GRAVEL;
            return;
        }
        if (u == cu + 2 && v == cv || u == cu - 2 && v == cv) {
            col[g + 1] = PACKED_ICE;
            col[g + 2] = PACKED_ICE;
            col[g + 3] = BLUE_ICE;
            col[g + 4] = LANTERN;
            return;
        }
        // 墓: 3 おきの列、石の札と前の盛り土
        if (Math.floorMod(v - b.v0(), 3) == 2 && Math.floorMod(u - b.u0(), 3) == 1) col[g + 1] = rnd(u, v, 63) < 0.4 ? MOSSY_WALL : COBBLE_WALL;
        else if (Math.floorMod(v - b.v0(), 3) == 0 && Math.floorMod(u - b.u0(), 3) == 1) col[g] = COARSE;
    }

    private static void paddock(Building b, int u, int v, BlockState[] col, int g) {
        boolean rim = u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1();
        int[] dc = b.doorCell();
        col[g] = rnd(u, v, 70) < 0.5 ? COARSE : rnd(u, v, 71) < 0.6 ? SNOW : GRAVEL;
        if (rim) {
            col[g + 1] = u == dc[0] && v == dc[1] ? Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.WEST) : SPRUCE_FENCE;
            return;
        }
        if (u == b.u1() - 2 && v >= b.v0() + 2 && v <= b.v0() + 4) col[g + 1] = WATER_CAULDRON;
        if (u == b.u1() - 2 && v == b.v1() - 2 || u == b.u1() - 3 && v == b.v1() - 2) col[g + 1] = HAY;
    }

    // ---- 建物

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        boolean open = b.id().equals("market") || b.id().equals("bathhouse") || b.id().equals("stable");
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? COBBLE : b.id().equals("market") ? (rnd(u, v, 80) < 0.5 ? SMOOTH_STONE : P_ANDESITE) : SPRUCE;
            if (edge) wall(b, u, v, corner, col, g);
            if (!edge && !open) {
                if (b.h() >= 9) col[g + F2] = SPRUCE;
                if (b.h() >= 13) col[g + F3] = SPRUCE;
            }
        }
        roof(b, u, v, foot, col, g);
        features(b, u, v, col, g);
    }

    private static boolean front(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0();
            case 1 -> u == b.u1();
            case 2 -> v == b.v1();
            default -> u == b.u0();
        };
    }

    private static void wall(Building b, int u, int v, boolean corner, BlockState[] col, int g) {
        Direction.Axis run = (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        int[] dc = b.doorCell();
        boolean doorHere = u == dc[0] && v == dc[1];
        boolean market = b.id().equals("market");
        for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorHere && y <= 2) s = market ? AIR : door(Blocks.SPRUCE_DOOR, facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = market ? AIR : log(DARK_LOG, run);
            else if (market) s = corner || Math.floorMod(along, 4) == 0 ? log(SPRUCE_LOG, Direction.Axis.Y) : y == b.h() ? log(SPRUCE_LOG, run) : AIR;
            else if (corner) s = cornerMat(b);
            else if (y == 1) s = b.style() == Style.LOG ? COBBLE : P_ANDESITE;
            else if (y == F2 && b.h() >= 9 || y == F3 && b.h() >= 13 || y == b.h()) s = bandMat(b, run);
            else if (Math.floorMod(along, 3) == 1 && (y == 2 || y == 3 || y == 7 || y == 8 || y == 12)) s = PANE;
            else s = wallMat(b, u, v, y);
            col[g + y] = s;
        }
    }

    /** 急な三角屋根(壁から上は 2 上がって 1 内へ、4 段目から 1:1)。7 割が雪、棟は雪。軒の下に氷柱。 */
    private static void roof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        int c = b.ridgeU() ? v : u, e0 = (b.ridgeU() ? b.v0() : b.u0()) - 1, e1 = (b.ridgeU() ? b.v1() : b.u1()) + 1;
        int a = c - e0, z = e1 - c, k = Math.min(a, z);
        int y = k < 1 ? g + b.h() : g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
        if (y + 2 >= col.length) return;
        double q = rnd(u * 11 + k, v * 7, 12);
        if (a == z) {
            col[y] = roofBody(b);
            col[y + 1] = SNOW;
        } else {
            Direction up = b.ridgeU() ? (a < z ? Direction.SOUTH : Direction.NORTH) : (a < z ? Direction.EAST : Direction.WEST);
            col[y] = stair((k < 1 ? q < 0.35 : q < 0.7) ? Blocks.SMOOTH_QUARTZ_STAIRS : roofStair(b), up);
            if (k >= 1 && k <= 4) col[y - 1] = roofBody(b);
            if (Math.abs(a - z) == 1) col[y + 1] = SNOW;
        }
        boolean gableSide = b.ridgeU() ? (u < b.u0() || u > b.u1()) : (v < b.v0() || v > b.v1());
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeU() ? u : v, 2) == 0 && rnd(u, v, 13) < 0.6 && col[y - 1].isAir()) col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
        boolean gable = foot && (b.ridgeU() ? (u == b.u0() || u == b.u1()) : (v == b.v0() || v == b.v1()));
        if (gable) {
            int mid = b.ridgeU() ? (b.v0() + b.v1()) / 2 : (b.u0() + b.u1()) / 2;
            int off = (b.ridgeU() ? v : u) - mid;
            for (int i = g + b.h() + 1; i < y; i++) col[i] = b.id().equals("market") ? log(SPRUCE_LOG, Direction.Axis.Y) : wallMat(b, u, v, i);
            if (Math.abs(off) == 1 && y - 3 > g + b.h()) col[y - 3] = PANE;
        }
    }

    private static void features(Building b, int u, int v, BlockState[] col, int g) {
        int[] dc = b.doorCell();
        boolean fr = front(b, u, v);
        int along = b.door() % 2 == 0 ? u - b.u0() : v - b.v0();
        int mid = b.door() % 2 == 0 ? (b.u1() - b.u0()) / 2 : (b.v1() - b.v0()) / 2;
        // 正面の外の 1 列(扉の前)
        int[] od = b.outsideDoor();
        boolean outFront = switch (b.door()) {
            case 0 -> v == b.v0() - 1 && u >= b.u0() && u <= b.u1();
            case 1 -> u == b.u1() + 1 && v >= b.v0() && v <= b.v1();
            case 2 -> v == b.v1() + 1 && u >= b.u0() && u <= b.u1();
            default -> u == b.u0() - 1 && v >= b.v0() && v <= b.v1();
        };
        if (b.id().startsWith("house_sale") && outFront && along == mid + 2) {
            col[g + 1] = SPRUCE_FENCE;
            col[g + 2] = LIME_WOOL;
            col[g + 3] = LANTERN;
        }
        switch (b.id()) {
            case "weapon", "armor", "general" -> {
                // 店先の日よけ(色は店ごと)
                BlockState c1 = b.id().equals("weapon") ? RED_WOOL : b.id().equals("armor") ? BLUE_WOOL : GREEN_WOOL;
                if (outFront && Math.abs(along - mid) != 0 && col[g + 4].isAir()) col[g + 4] = Math.floorMod(along, 2) == 0 ? c1 : WHITE_WOOL;
                if (b.id().equals("weapon") && outFront && along == mid + 2) {
                    col[g + 1] = ANVIL;
                }
                if (b.id().equals("armor") && outFront && along == mid + 2) {
                    col[g + 1] = DARK_FENCE;
                    col[g + 2] = PUMPKIN_HEAD;
                }
            }
            case "bank" -> {
                // 正面の石英の柱と、奥の金の金庫
                if (outFront && Math.floorMod(along, 3) == 1 && along != mid) for (int y = 1; y <= b.h(); y++) col[g + y] = log(QUARTZ_PILLAR, Direction.Axis.Y);
                if (b.foot(u, v) && u == b.u0() + 1 && v == b.v0() + 1) {
                    col[g + 1] = GOLD;
                    col[g + 2] = GOLD;
                }
                if (u == dc[0] && v == dc[1]) col[g + 4] = GOLD;
            }
            case "guild" -> {
                // 隅の塔(深層岩の四角錐と避雷針)と、扉の上の青い布と金
                if (u >= b.u1() - 4 && u <= b.u1() && v >= b.v0() && v <= b.v0() + 4) {
                    boolean te = u == b.u1() - 4 || u == b.u1() || v == b.v0() || v == b.v0() + 4;
                    for (int y = b.h(); y <= 26; y++) col[g + y] = te ? (y == 26 ? PACKED_ICE : Math.floorMod(along, 2) == 0 && y >= 20 && y <= 23 ? PANE : BRICKS) : AIR;
                    int m = Math.max(Math.abs(u - (b.u1() - 2)), Math.abs(v - (b.v0() + 2)));
                    int top = 27 + (2 - m) * 2;
                    for (int y = 27; y <= top; y++) col[g + y] = DEEP_TILES;
                    if (m == 0) col[g + top + 1] = ROD;
                }
                if (u == dc[0] && v == dc[1]) for (int y = 4; y <= 8; y++) col[g + y] = y == 5 ? GOLD : BLUE_WOOL;
            }
            case "smith" -> {
                if (u == b.u1() - 2 && v == b.v0() + 2) {
                    col[g + 1] = LAVA_CAULDRON;
                    for (int y = 2; y <= b.h() + 9; y++) col[g + y] = RED_BRICKS;
                }
                if (u == b.u1() - 4 && v == b.v0() + 2) col[g + 1] = ANVIL;
                if (u == b.u1() - 2 && v == b.v0() + 4) col[g + 1] = WATER_CAULDRON;
            }
            case "inn" -> {
                if (u == dc[0] + 2 && v == b.v0() - 1) {
                    col[g + 1] = DARK_FENCE;
                    col[g + 2] = DARK_FENCE;
                    col[g + 3] = BLUE_WOOL;
                }
                if (u == b.u0() + 1 && v == b.v1() - 1) {
                    for (int y = 1; y <= F3; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
                }
            }
            case "bathhouse" -> {
                if (b.foot(u, v) && u > b.u0() && u < b.u1() && v > b.v0() && v < b.v1()) {
                    boolean pool = bathPool(b, u, v);
                    boolean rim = !pool && u >= b.u0() + 2 && u <= b.u1() - 2 && v >= b.v0() + 2 && v <= b.v1() - 2;
                    if (pool) {
                        col[g] = WATER;
                        col[g - 1] = STONE;
                    } else if (rim) {
                        col[g] = SMOOTH_STONE;
                        col[g + 1] = STONE_SLAB;
                    }
                }
                if (fr && b.foot(u, v) && Math.abs(along - mid) == 1) col[g + 3] = LIGHT_BLUE_WOOL;
            }
            case "market" -> {
                // 売り場の台の列(唐檜の半ブロック)
                if (b.foot(u, v) && u > b.u0() + 1 && u < b.u1() - 1 && v > b.v0() + 2 && v < b.v1() - 1 && Math.floorMod(u - b.u0(), 5) == 2) col[g + 1] = SPRUCE_SLAB_TOP;
            }
            case "appraiser" -> {
                // 3 階の窓は紫水晶
                if (b.foot(u, v) && col[g + 12].is(Blocks.GLASS_PANE)) col[g + 12] = AMETHYST;
                int cu = (b.u0() + b.u1()) / 2, cv = (b.v0() + b.v1()) / 2;
                if (u == cu && v == cv) {
                    int k = Math.min(b.u1() - b.u0(), b.v1() - b.v0()) / 2 + 1;
                    int ridge = g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
                    col[ridge + 1] = CALCITE;
                    col[ridge + 2] = AMETHYST;
                    col[ridge + 3] = ROD;
                }
            }
            case "estate" -> {
                if (outFront && along == mid + 2) {
                    col[g + 1] = DARK_FENCE;
                    col[g + 2] = stair(Blocks.SPRUCE_STAIRS, Direction.NORTH);
                }
            }
            case "barracks" -> {
                if (outFront && (along == mid - 2 || along == mid + 2)) {
                    col[g + 1] = DARK_FENCE;
                    col[g + 2] = DARK_FENCE;
                    col[g + 3] = BLUE_WOOL;
                    col[g + 4] = BLUE_WOOL;
                }
                // 稽古の人形(門の前の左右)
                if (v == od[1] + 3 && (u == od[0] - 5 || u == od[0] + 5)) {
                    col[g + 1] = SPRUCE_FENCE;
                    col[g + 2] = HAY;
                    col[g + 3] = PUMPKIN_HEAD;
                }
            }
            case "stable" -> {
                // 馬房(奥の壁沿いに戸)
                if (b.foot(u, v) && u == b.u1() - 3 && v > b.v0() && v < b.v1()) col[g + 1] = Math.floorMod(v - b.v0(), 3) == 0
                        ? SPRUCE_FENCE : Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.WEST);
                if (b.foot(u, v) && u == b.u1() - 1 && v > b.v0() && v < b.v1() && Math.floorMod(v, 3) == 0) col[g + 1] = HAY;
            }
            default -> { }
        }
        // 看板(作り直し 2026-11-19): 鍛冶屋 = 金床、貸し馬屋 = 飼い葉(正面の壁の外の腕木と鎖)
        BlockState mark = b.id().equals("smith") ? ANVIL : b.id().equals("stable") ? HAY : null;
        if (mark != null && outFront && along == 1) {
            col[g + 4] = SPRUCE_FENCE;
            col[g + 3] = CHAIN;
            col[g + 2] = mark;
        }
    }

    private static void furnish(Building b, int u, int v, BlockState[] col, int g) {
        TownDetail.Role role = switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "weapon", "armor", "general", "appraiser", "estate" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            case "bank" -> TownDetail.Role.BANK;
            case "smith" -> TownDetail.Role.SMITH;
            case "market", "bathhouse", "stable" -> null;
            default -> TownDetail.Role.HOUSE;
        };
        int[] fl = floors(b), ld = ladderCell(b);
        if (role != null) {
            // 上の階への梯子(作り直し 2026-11-19: 宿の外にも。梯子の脇は空ける)
            if (fl.length > 1 && u == ld[0] && v == ld[1]) {
                for (int y = 1; y <= fl[fl.length - 1]; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladderFacing(b));
                return;
            }
            boolean nearLadder = fl.length > 1 && Math.abs(u - ld[0]) + Math.abs(v - ld[1]) == 1;
            for (int i = 0; i < fl.length && !nearLadder; i++) {
                TownDetail.Role r = i == 0 ? role : i == fl.length - 1 ? TownDetail.Role.BEDROOM : TownDetail.Role.HOUSE;
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), r, SEED + 50 + i, u, v, col, g + fl[i]);
            }
        }
        lights(b, u, v, col, g);
    }

    /** 階の床の高さ(地面から。作り直し 2026-11-19: 全部の階に部屋と家具と灯り)。 */
    public static int[] floors(Building b) {
        if (b.id().equals("market") || b.id().equals("bathhouse") || b.id().equals("stable")) return new int[] {0};
        return b.h() >= 13 ? new int[] {0, F2, F3} : b.h() >= 9 ? new int[] {0, F2} : new int[] {0};
    }

    /** 上の階への梯子の列(宿は前からの所。ほかは扉の反対の奥の角のうち、都の真ん中に近い方。銀行の金庫の角は避ける)。 */
    public static int[] ladderCell(Building b) {
        if (b.id().equals("inn")) return new int[] {b.u0() + 1, b.v1() - 1};
        int[][] c = switch (b.door()) {
            case 0 -> new int[][] {{b.u0() + 1, b.v1() - 1}, {b.u1() - 1, b.v1() - 1}};
            case 1 -> new int[][] {{b.u0() + 1, b.v0() + 1}, {b.u0() + 1, b.v1() - 1}};
            case 2 -> new int[][] {{b.u0() + 1, b.v0() + 1}, {b.u1() - 1, b.v0() + 1}};
            default -> new int[][] {{b.u1() - 1, b.v0() + 1}, {b.u1() - 1, b.v1() - 1}};
        };
        if (b.id().equals("bank")) return c[1];
        return c[0][0] * c[0][0] + c[0][1] * c[0][1] <= c[1][0] * c[1][0] + c[1][1] * c[1][1] ? c[0] : c[1];
    }

    private static Direction ladderFacing(Building b) {
        if (b.id().equals("inn")) return Direction.NORTH;
        return switch (b.door()) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    /** 階ごとの吊るした灯り(部屋の広さに合わせて 5 マスおき。天井から鎖で下ろす)。 */
    private static void lights(Building b, int u, int v, BlockState[] col, int g) {
        if (u <= b.u0() || u >= b.u1() || v <= b.v0() || v >= b.v1()) return;
        if (!lightAt(b.u0(), b.u1(), u) || !lightAt(b.v0(), b.v1(), v)) return;
        int[] fl = floors(b), ld = ladderCell(b);
        if (fl.length > 1 && u == ld[0] && v == ld[1]) return;
        for (int f : fl) {
            int y0 = g + f + 3;
            if (y0 + 1 >= col.length || !col[y0].isAir()) continue;
            int ceil = -1;
            for (int y = y0 + 1; y <= Math.min(col.length - 1, g + f + 16); y++) if (!col[y].isAir()) { ceil = y; break; }
            if (ceil < 0) continue;
            int lamp = Math.min(ceil - 1, g + f + 4);
            if (lamp < y0) continue;
            for (int y = lamp + 1; y < ceil; y++) col[y] = CHAIN;
            col[lamp] = HANGING;
        }
    }

    private static boolean lightAt(int a0, int a1, int a) {
        int in = a1 - a0 - 1, n = Math.max(1, (in + 4) / 5);
        for (int i = 0; i < n; i++) if (a == a0 + 1 + (int) (in / (double) n * (i + 0.5))) return true;
        return false;
    }

    // ---- 物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, -12, 12, 0, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 12, 12, 0, 2));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, -12, -12, 0, 3));
        Building guild = building("guild");
        int[] o = guild.outsideDoor();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, o[0] + 4, o[1] + 1, guild.door(), 4));
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            if (u * u + v * v > (BUILD_R - 1) * (BUILD_R - 1) || street(u, v) || channel(u, v) || Math.abs(v) <= 2 && u >= CH_W - 1 && u <= CH_E + 1) return false;
            if (cathedral(u, v) || Math.abs(u) <= NAVE_HALF + 2 && v >= NAVE_N - 2 && v <= NAVE_S + 1 || Math.abs(u) <= TRAN_HALF + 2 && v >= TRAN_N - 2 && v <= TRAN_S + 2)
                return false;
            for (Building b : BUILDINGS) {
                if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
                int[] d = b.outsideDoor();
                if (Math.abs(u - d[0]) <= 2 && Math.abs(v - d[1]) <= 2) return false;
            }
            return true;
        };
        TownDetail.fill(p, BUILD_R, 5, SEED + 60, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.CRATES, TownDetail.Type.BENCH,
                TownDetail.Type.STONE_LANTERN, TownDetail.Type.SHED, TownDetail.Type.HAYSTACK, TownDetail.Type.CHOP_BLOCK});
        return p;
    }
}
