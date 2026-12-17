package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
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
 * グラシエ山脈の峠の湯ヴァルメ(P4。純関数。配置 B「湯の川の谷」: 依頼者の決定 2026-11-14。参考 銀山温泉)。
 * 南東の峠の狭い谷。真ん中を街道(南北)が通り、その西を湯の川が流れる(北の端の源泉の池から湧き、南の端の堰で地下へ)。
 * 川の両岸に 3 階建ての木の宿(1 階は黒い板、上の階は白い漆喰と黒い柱、通りの側に露台と吊り灯、急な三角屋根に雪)、川に木の橋 4 つ。
 * 街道の東に広場(転移地点)と足湯、ギルド・店・鍛冶屋、北に共同湯(大きな湯屋。中に湯船)。川の西の大きな宿が施設の宿。
 * 湯の上には、クライアントが湯けむりの粒を出す(client/fx/HotSpringSteam が hotWater を見る)。座標は町の中心からの (u, v)。北 = −v。
 */
public final class ValmeLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("valme");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 55;
    /** 街道の半幅、川(u の範囲と v の範囲)、源泉の池、橋の v、西の岸の歩道。 */
    public static final int ST = 3, RIVER_W = -12, RIVER_E = -6, RIVER_N = -44, RIVER_S = 46, SPRING_U = -9, SPRING_V = -48, SPRING_R = 5;
    public static final int[] BRIDGES = {-30, -10, 12, 32};
    public static final int WALK_W = -16, WALK_E = -14;
    /** 広場(街道の東)、転移地点、足湯。 */
    public static final int SQ_U0 = 4, SQ_U1 = 20, SQ_N = -9, SQ_S = 9, LODE_U = 12, LODE_V = 0;
    public static final int[] FOOTBATH = {7, 5, 15, 7};
    /** 宿(施設)の階。 */
    public static final int INN_F2 = 4, INN_F3 = 8, INN_TOP = 11;

    private static final int SEED = WorldShape.SEED + 2800;

    public enum Kind { HOUSE, FACILITY }

    public record Building(String id, Kind kind, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int variant) {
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
    }

    public static final List<Building> BUILDINGS = buildings();

    private ValmeLayout() {}

    // ---- 湯の川と通り

    public static boolean river(int u, int v) {
        return u >= RIVER_W && u <= RIVER_E && v >= RIVER_N && v <= RIVER_S;
    }

    public static boolean spring(int u, int v) {
        return (u - SPRING_U) * (u - SPRING_U) + (v - SPRING_V) * (v - SPRING_V) <= SPRING_R * SPRING_R;
    }

    public static boolean footbath(int u, int v) {
        return u > FOOTBATH[0] && u < FOOTBATH[2] && v > FOOTBATH[1] && v < FOOTBATH[3];
    }

    static boolean bridge(int u, int v) {
        if (u < RIVER_W - 1 || u > RIVER_E + 1) return false;
        for (int b : BRIDGES) if (Math.abs(v - b) <= 2) return true;
        return false;
    }

    static boolean street(int u, int v) {
        return Math.abs(u) <= ST || (u >= WALK_W && u <= WALK_E) || u == RIVER_E + 1 || plaza(u, v) || bridge(u, v);
    }

    static boolean plaza(int u, int v) {
        return u >= SQ_U0 && u <= SQ_U1 && v >= SQ_N && v <= SQ_S;
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    /** 湯の水面の高さ(湯けむりの粒を出す所)。湯でなければ −1。共同湯の湯船・足湯・川・源泉。 */
    public static int hotWater(int x, int z) {
        int u = x - CX, v = z - CZ;
        if (u * u + v * v > R * R) return -1;
        if (river(u, v) && !bridge(u, v) || spring(u, v)) return G - 1;
        if (footbath(u, v)) return G;
        Building bath = BATH;
        if (bath != null && u > bath.u0() + 2 && u < bath.u1() - 2 && v > bath.v0() + 2 && v < bath.v1() - 2) return G;
        return -1;
    }

    // ---- 配置

    private static Building rect(String id, int u0, int v0, int u1, int v1, int h, int door, int salt) {
        return new Building(id, Kind.FACILITY, u0, v0, u1, v1, h, door, door % 2 == 1, Noise.hash(salt, 0, SEED));
    }

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        b.add(rect("bathhouse", 6, -38, 26, -22, 8, 3, 1));
        b.add(rect("guild", 22, -12, 34, -1, 9, 3, 2));
        b.add(rect("shop", 22, 3, 32, 12, 8, 3, 3));
        b.add(rect("smith", 22, 16, 34, 26, 7, 3, 4));
        b.add(rect("inn", -38, -12, -18, 6, INN_TOP, 1, 5));
        int[] n = {0};
        // 街道の東(扉は西)、川の西の歩道の西(扉は東)
        row(b, n, -52, 52, ST + 2, 1, 3);
        row(b, n, -52, 52, WALK_W - 2, -1, 1);
        // 2 列目(東の奥は扉が西、西の奥は扉が東。前の列との間は裏の小道)
        row(b, n, -50, 50, 38, 1, 3);
        row(b, n, -48, 48, -32, -1, 1);
        return List.copyOf(b);
    }

    private static final Building BATH = findBath();

    private static Building findBath() {
        for (Building b : BUILDINGS) if (b.id().equals("bathhouse")) return b;
        return null;
    }

    /** 通りに沿った宿の並び(v に沿って詰める)。a = 通りの側の縁、sign = 奥の向き。間口 6〜9、奥行き 8〜11、隣と 1 空ける。 */
    private static void row(List<Building> out, int[] n, int s0, int s1, int a, int sign, int door) {
        for (int p = s0; p <= s1; ) {
            int hh = Noise.hash(p * 7 + a, 11, SEED + 2);
            int h = Math.floorMod(hh >> 10, 3) == 0 ? 8 : 11;
            Building placed = null;
            for (int dep = 11; dep >= 7 && placed == null; dep--) {
                for (int k = 0; k < 4 && placed == null; k++) {
                    int width = 6 + Math.floorMod(hh + k, 4);
                    int q0 = sign > 0 ? a : a - dep + 1, q1 = sign > 0 ? a + dep - 1 : a;
                    Building c = new Building("house_" + n[0], Kind.HOUSE, q0, p, q1, p + width - 1, h, door, true, Noise.hash(p, a, SEED + 3));
                    if (fits(c, out)) placed = c;
                }
            }
            if (placed != null) {
                out.add(placed);
                n[0]++;
                p += placed.d() + 1;
            } else p++;
        }
    }

    private static boolean fits(Building c, List<Building> placed) {
        for (int u = c.u0() - 1; u <= c.u1() + 1; u++) {
            for (int v = c.v0() - 1; v <= c.v1() + 1; v++) {
                if (u * u + v * v > (R - 3) * (R - 3)) return false;
                if (street(u, v) || river(u, v) || spring(u, v) || footbath(u, v)) return false;
            }
        }
        for (Building p : placed) {
            int gp = p.kind() == Kind.HOUSE ? 1 : 2;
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

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), SNOW = of(Blocks.SNOW_BLOCK), STONE = of(Blocks.STONE),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            BRICKS = of(Blocks.STONE_BRICKS), WALL = of(Blocks.STONE_BRICK_WALL), COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), GRAVEL = of(Blocks.GRAVEL),
            COARSE = of(Blocks.COARSE_DIRT), DIRT = of(Blocks.DIRT), TUFF = of(Blocks.TUFF), CALCITE = of(Blocks.CALCITE), SPRUCE = of(Blocks.SPRUCE_PLANKS),
            DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), DEEP_TILES = of(Blocks.DEEPSLATE_TILES),
            PANE = of(Blocks.GLASS_PANE), ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE),
            LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            DARK_FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            STONE_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON),
            WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), ANVIL = of(Blocks.ANVIL), GOLD = of(Blocks.GOLD_BLOCK),
            BLUE_WOOL = of(Blocks.BLUE_WOOL), RED_WOOL = of(Blocks.RED_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL), LODESTONE = of(Blocks.LODESTONE),
            RED_BRICKS = of(Blocks.BRICKS), IRON_BARS = of(Blocks.IRON_BARS), SMOOTH_STONE = of(Blocks.SMOOTH_STONE);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE,
            Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.DIRT,
            Blocks.TUFF, Blocks.CALCITE, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.DEEPSLATE_TILES,
            Blocks.GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LANTERN, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE,
            Blocks.SPRUCE_SLAB, Blocks.STONE_BRICK_SLAB, Blocks.LAVA_CAULDRON, Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.GOLD_BLOCK, Blocks.BLUE_WOOL, Blocks.RED_WOOL,
            Blocks.WHITE_WOOL, Blocks.LODESTONE, Blocks.BRICKS, Blocks.IRON_BARS, Blocks.SMOOTH_STONE, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS,
            Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.STONE_BRICK_STAIRS);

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

    private static int pick(Building b, int salt, int n) {
        return Math.floorMod(Noise.hash(b.variant(), salt, SEED + 20), n);
    }

    private static Block roofStair(Building b) {
        return new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_STAIRS}[pick(b, 2, 3)];
    }

    private static BlockState roofBody(Building b) {
        return new BlockState[] {DEEP_TILES, DARK, SPRUCE}[pick(b, 2, 3)];
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 50); i++) col[i] = AIR;
        double q = Noise.rand01(x, z, SEED + 3);
        // 地面
        if (Math.abs(u) <= ST) col[g] = q < 0.4 ? COBBLE : q < 0.7 ? ANDESITE : q < 0.9 ? GRAVEL : P_ANDESITE;
        else if (plaza(u, v)) col[g] = u == SQ_U0 || u == SQ_U1 || v == SQ_N || v == SQ_S ? BRICKS : Math.floorMod(u + v, 2) == 0 ? P_ANDESITE : SMOOTH_STONE;
        else if (u >= WALK_W && u <= WALK_E || u == RIVER_E + 1) col[g] = q < 0.5 ? BRICKS : q < 0.8 ? COBBLE : P_ANDESITE;
        else col[g] = q < 0.6 ? SNOW : q < 0.75 ? GRAVEL : q < 0.88 ? COARSE : STONE;
        // 湯の川(水面は岸の 1 下、底は石と凝灰岩。岸は石レンガ)と源泉の池(岩の縁)、南の堰
        if (river(u, v) || spring(u, v)) {
            col[g] = AIR;
            col[g - 1] = WATER;
            col[g - 2] = WATER;
            col[g - 3] = q < 0.5 ? TUFF : STONE;
            if (spring(u, v) && (u - SPRING_U) * (u - SPRING_U) + (v - SPRING_V) * (v - SPRING_V) <= 2) col[g - 3] = MOSSY_COBBLE;
        } else if (u == RIVER_W - 1 || u == RIVER_E + 1 || v == RIVER_S + 1 && u >= RIVER_W && u <= RIVER_E) {
            if (v >= RIVER_N && v <= RIVER_S + 1) {
                col[g] = BRICKS;
                col[g - 1] = BRICKS;
                if (v == RIVER_S + 1) {
                    col[g + 1] = IRON_BARS;
                }
            }
        }
        // 源泉の周りの岩
        double ds = Math.sqrt((u - SPRING_U) * (u - SPRING_U) + (v - SPRING_V) * (double) (v - SPRING_V));
        if (ds > SPRING_R && ds <= SPRING_R + 1.5 && !(u >= RIVER_W && u <= RIVER_E && v > SPRING_V)) {
            col[g + 1] = q < 0.5 ? MOSSY_COBBLE : COBBLE;
            if (q < 0.3) col[g + 2] = COBBLE_WALL;
        }
        // 岸の灯り(西の岸、8 つおき)
        if (u == RIVER_W - 1 && Math.floorMod(v, 8) == 4 && !bridge(u, v) && v > RIVER_N && v < RIVER_S) {
            col[g + 1] = DARK_FENCE;
            col[g + 2] = DARK_FENCE;
            col[g + 3] = LANTERN;
        }
        // 橋
        if (bridge(u, v)) bridgeCol(u, v, col, g);
        // 足湯
        if (u >= FOOTBATH[0] && u <= FOOTBATH[2] && v >= FOOTBATH[1] && v <= FOOTBATH[3]) {
            if (footbath(u, v)) {
                col[g] = WATER;
                col[g - 1] = STONE;
            } else {
                col[g] = BRICKS;
                col[g + 1] = STONE_SLAB;
            }
        }
        boolean inside = false;
        for (Building b : BUILDINGS) {
            if (!b.roofCell(u, v)) continue;
            building(b, u, v, col, g);
            if (b.foot(u, v)) {
                inside = true;
                furnish(b, u, v, col, g);
            }
        }
        lamps(u, v, col, g);
        if (!inside && !river(u, v) && !spring(u, v)) Detail.PROPS.draw(u, v, col, g);
        if (u == LODE_U && v == LODE_V) col[g + 1] = LODESTONE;
    }

    /** 木の橋: 唐檜の板(幅 3)と、外の列に黒い柵と真ん中の灯り。 */
    private static void bridgeCol(int u, int v, BlockState[] col, int g) {
        for (int b : BRIDGES) {
            int dv = Math.abs(v - b);
            if (dv > 2) continue;
            col[g] = dv <= 1 ? SPRUCE : DARK;
            if (dv == 2 && u >= RIVER_W && u <= RIVER_E) {
                col[g + 1] = DARK_FENCE;
                if (u == (RIVER_W + RIVER_E) / 2) {
                    col[g + 2] = DARK_FENCE;
                    col[g + 3] = LANTERN;
                }
            }
            return;
        }
    }

    private static void lamps(int u, int v, BlockState[] col, int g) {
        boolean at = Math.abs(u) == ST + 1 && Math.floorMod(v, 10) == 5 && !plaza(u, v) || plaza(u, v) && (u == SQ_U0 + 1 || u == SQ_U1 - 1) && (v == SQ_N + 1 || v == SQ_S - 1);
        if (!at || !col[g + 1].isAir()) return;
        col[g + 1] = DARK_FENCE;
        col[g + 2] = DARK_FENCE;
        col[g + 3] = LANTERN;
    }

    // ---- 建物

    private static void building(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? COBBLE : SPRUCE;
            if (edge) wall(b, u, v, corner, col, g);
            if (!edge && b.h() >= 11 && !b.id().equals("bathhouse")) {
                col[g + INN_F2] = SPRUCE;
                col[g + INN_F3] = SPRUCE;
            } else if (!edge && b.h() >= 8 && !b.id().equals("bathhouse")) col[g + INN_F2] = SPRUCE;
        }
        roof(b, u, v, foot, col, g);
        balconies(b, u, v, col, g);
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

    /** 壁: 1 階は黒い板と石の腰(正面は格子の窓)、上の階は白い漆喰と黒い柱(階の境に横の梁)。窓は 3 つおき。 */
    private static void wall(Building b, int u, int v, boolean corner, BlockState[] col, int g) {
        Direction.Axis run = (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        int[] dc = b.doorCell();
        boolean doorHere = u == dc[0] && v == dc[1];
        boolean fr = front(b, u, v);
        for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorHere && y <= 2) s = door(Blocks.SPRUCE_DOOR, facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = log(DARK_LOG, run);
            else if (corner) s = log(DARK_LOG, Direction.Axis.Y);
            else if (y == 1) s = fr ? DARK : COBBLE;
            else if (y <= 3) s = Math.floorMod(along, 2) == 1 && (fr || Math.floorMod(along, 4) == 1) ? PANE : DARK;
            else if (y == INN_F2 || y == INN_F3 || y == b.h()) s = log(DARK_LOG, run);
            else if (Math.floorMod(along, 3) == 0) s = log(DARK_LOG, Direction.Axis.Y);
            else if (Math.floorMod(along, 3) == 1 && (y == 5 || y == 6 || y == 9 || y == 10)) s = PANE;
            else s = CALCITE;
            col[g + y] = s;
        }
    }

    /** 急な三角屋根(壁から上は 2 上がって 1 内へ、4 段目から 1:1)。7 割が雪、棟は雪。軒の下に氷柱。妻は白い漆喰と黒い梁。 */
    private static void roof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        int c = b.ridgeU() ? v : u, e0 = (b.ridgeU() ? b.v0() : b.u0()) - 1, e1 = (b.ridgeU() ? b.v1() : b.u1()) + 1;
        int a = c - e0, z = e1 - c, k = Math.min(a, z);
        int y = k < 1 ? g + b.h() : g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
        if (y + 2 >= col.length) return;
        double q = Noise.rand01(u * 11 + k, v * 7, SEED + 12);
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
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeU() ? u : v, 2) == 0 && Noise.rand01(u, v, SEED + 13) < 0.6 && col[y - 1].isAir())
            col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
        boolean gable = foot && (b.ridgeU() ? (u == b.u0() || u == b.u1()) : (v == b.v0() || v == b.v1()));
        if (gable) {
            int mid = b.ridgeU() ? (b.v0() + b.v1()) / 2 : (b.u0() + b.u1()) / 2;
            int off = (b.ridgeU() ? v : u) - mid;
            for (int i = g + b.h() + 1; i < y; i++) col[i] = off == 0 || Math.floorMod(i - g, 4) == 0 ? log(DARK_LOG, Direction.Axis.Y) : CALCITE;
            if (Math.abs(off) == 1 && y - 3 > g + b.h()) col[y - 3] = PANE;
        }
    }

    /** 通りの側の露台(2 階と 3 階。唐檜の半ブロックと黒い柵)と、露台の下の吊り灯。 */
    private static void balconies(Building b, int u, int v, BlockState[] col, int g) {
        if (b.h() < 8 || b.id().equals("bathhouse") || b.id().equals("smith")) return;
        boolean out = switch (b.door()) {
            case 0 -> v == b.v0() - 1 && u > b.u0() && u < b.u1();
            case 1 -> u == b.u1() + 1 && v > b.v0() && v < b.v1();
            case 2 -> v == b.v1() + 1 && u > b.u0() && u < b.u1();
            default -> u == b.u0() - 1 && v > b.v0() && v < b.v1();
        };
        if (!out) return;
        col[g + INN_F2] = SPRUCE_SLAB_TOP;
        if (col[g + INN_F2 + 1].isAir()) col[g + INN_F2 + 1] = DARK_FENCE;
        int along = b.door() % 2 == 0 ? u - b.u0() : v - b.v0();
        if (Math.floorMod(along, 3) == 1 && col[g + INN_F2 - 1].isAir()) col[g + INN_F2 - 1] = HANGING;
        if (b.h() >= 11) {
            col[g + INN_F3] = SPRUCE_SLAB_TOP;
            if (col[g + INN_F3 + 1].isAir()) col[g + INN_F3 + 1] = DARK_FENCE;
        }
    }

    private static void features(Building b, int u, int v, BlockState[] col, int g) {
        int[] dc = b.doorCell();
        switch (b.id()) {
            case "bathhouse" -> {
                // 湯船(中、縁は石。水面は床の高さ)と、屋根の上の湯気抜き(小さな屋根の櫓)
                if (b.foot(u, v) && u > b.u0() && u < b.u1() && v > b.v0() && v < b.v1()) {
                    boolean pool = u > b.u0() + 2 && u < b.u1() - 2 && v > b.v0() + 2 && v < b.v1() - 2;
                    boolean rim = !pool && u >= b.u0() + 2 && u <= b.u1() - 2 && v >= b.v0() + 2 && v <= b.v1() - 2;
                    if (pool) {
                        col[g] = WATER;
                        col[g - 1] = STONE;
                    } else if (rim) {
                        col[g] = SMOOTH_STONE;
                        col[g + 1] = STONE_SLAB;
                    }
                }
                int cu = (b.u0() + b.u1()) / 2, cv = (b.v0() + b.v1()) / 2;
                if (Math.abs(u - cu) <= 2 && Math.abs(v - cv) <= 2) {
                    int ridge = g + b.h() + 1 + 2 * 3 + Math.max(0, (Math.min(b.w(), b.d()) + 2) / 2 - 4);
                    boolean rim = Math.abs(u - cu) == 2 || Math.abs(v - cv) == 2;
                    for (int y = ridge - 1; y <= ridge + 2; y++) col[y] = rim ? (Math.abs(u - cu) == 2 && Math.abs(v - cv) == 2 ? log(DARK_LOG, Direction.Axis.Y) : y == ridge + 2 ? DARK : AIR) : AIR;
                    col[ridge + 3] = Math.max(Math.abs(u - cu), Math.abs(v - cv)) <= 1 ? (Noise.rand01(u, v, SEED + 14) < 0.6 ? SNOW : DEEP_TILES) : DEEP_TILES;
                }
                // 入口の暖簾(青と白の布)
                if (front(b, u, v) && b.foot(u, v) && Math.abs(v - dc[1]) <= 1 && v != dc[1]) col[g + 3] = BLUE_WOOL;
            }
            case "guild" -> {
                if (u == dc[0] && v == dc[1]) for (int y = 4; y <= 7; y++) col[g + y] = y == 5 ? GOLD : BLUE_WOOL;
            }
            case "shop" -> {
                if (u == b.u0() - 1 && v >= b.v0() && v <= b.v1() && v != dc[1]) col[g + 3] = Math.floorMod(v, 2) == 0 ? RED_WOOL : WHITE_WOOL;
                TownDetail.sign(dc, b.door(), u, v, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP), col, g);
            }
            case "smith" -> {
                if (u == b.u1() - 2 && v == b.v0() + 2) {
                    col[g + 1] = LAVA_CAULDRON;
                    for (int y = 2; y <= b.h() + 10; y++) col[g + y] = RED_BRICKS;
                }
                if (u == b.u1() - 4 && v == b.v0() + 2) col[g + 1] = ANVIL;
                if (u == b.u1() - 2 && v == b.v0() + 4) col[g + 1] = WATER_CAULDRON;
                TownDetail.sign(dc, b.door(), u, v, ANVIL, col, g);
            }
            case "inn" -> {
                // 吊り看板(扉の脇の柵と青い布)
                if (u == b.u1() + 1 && v == dc[1] + 2) {
                    col[g + 1] = DARK_FENCE;
                    col[g + 2] = DARK_FENCE;
                    col[g + 3] = BLUE_WOOL;
                }
                // 2・3 階への梯子
                if (u == b.u0() + 1 && v == b.v0() + 1) {
                    for (int y = 1; y <= INN_F3; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.SOUTH);
                }
            }
            default -> { }
        }
    }

    private static void furnish(Building b, int u, int v, BlockState[] col, int g) {
        TownDetail.Role role = switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "shop" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            case "smith" -> TownDetail.Role.SMITH;
            case "bathhouse" -> null;
            default -> TownDetail.Role.INN;
        };
        // 作り直し 2026-11-19: 全部の階に家具(一番上の階は寝室)、奥の角の梯子(宿は前からの梯子)、灯り
        int[] fl = floors(b), ld = ladderCell(b);
        if (role != null) {
            boolean inn = b.id().equals("inn");
            if (!inn && TownDetail.ladder(fl, ld, b.door(), u, v, col, g)) return;
            if (inn && u == ld[0] && v == ld[1]) return;
            if (!TownDetail.besideLadder(fl, ld, u, v)) for (int i = 0; i < fl.length; i++) {
                TownDetail.Role r = i == 0 ? role : i == fl.length - 1 ? TownDetail.Role.BEDROOM : TownDetail.Role.HOUSE;
                TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), r, SEED + 50 + i, u, v, col, g + fl[i]);
            }
        }
        TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), fl, fl.length > 1 ? ld : null, u, v, col, g);
    }

    /** 床の高さ(地面から)。壁の高さ 11 以上は 3 階、8 以上は 2 階(湯屋は吹き抜け)。 */
    public static int[] floors(Building b) {
        if (b.id().equals("bathhouse")) return new int[] {0};
        return b.h() >= 11 ? new int[] {0, INN_F2, INN_F3} : b.h() >= 8 ? new int[] {0, INN_F2} : new int[] {0};
    }

    /** 上の階への梯子(宿は前からの北西の角。ほかは奥の角)。 */
    public static int[] ladderCell(Building b) {
        if (b.id().equals("inn")) return new int[] {b.u0() + 1, b.v0() + 1};
        return TownDetail.backCorner(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), Integer.MIN_VALUE, 0);
    }

    // ---- 物

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 8, SQ_N + 3, 3, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.STALL, 17, SQ_N + 3, 3, 2));
        Building guild = building("guild");
        int[] o = guild.outsideDoor();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, o[0] - 1, o[1] - 4, guild.door(), 3));
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            if (u * u + v * v > (R - 3) * (R - 3) || street(u, v) || river(u, v) || spring(u, v) || footbath(u, v)) return false;
            if (u >= RIVER_W - 1 && u <= RIVER_E + 1) return false;
            double ds = Math.sqrt((u - SPRING_U) * (u - SPRING_U) + (v - SPRING_V) * (double) (v - SPRING_V));
            if (ds <= SPRING_R + 3) return false;
            for (Building b : BUILDINGS) {
                if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
                int[] d = b.outsideDoor();
                if (Math.abs(u - d[0]) <= 2 && Math.abs(v - d[1]) <= 2) return false;
            }
            return true;
        };
        TownDetail.fill(p, R, 5, SEED + 60, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.CRATES, TownDetail.Type.BENCH,
                TownDetail.Type.STONE_LANTERN, TownDetail.Type.SHED, TownDetail.Type.WOODPILE, TownDetail.Type.CHOP_BLOCK});
        return p;
    }
}
