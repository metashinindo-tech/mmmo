package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の桜の社の町ハナミヤ(P4。純関数。配置 A「段々の門前町」、家は白壁・黒瓦: 依頼者の決定 2026-11-12)。
 * 南の入口(大鳥居)から北の社へ、石垣の段 4 つ(段ごとに 5 ブロック上がる)。真ん中を石畳の参道が通り、段の境は石段。
 * 1 段目 = 町家の並ぶ通り、2 段目 = 広場(転移地点)と施設、3 段目 = 平屋と蔵・三重の塔、4 段目 = 社の境内(拝殿・本殿・御神木の桜)。
 * 作り直し(依頼者の指示 2026-11-18): 施設・家・段の上の飾り(灯籠・桜・畑)は tools/gen_hanamiya.py が書く型({@link #PLAN})。
 * ここに残すのは段と石垣と石段、参道(幅 7)・通り・広場(半径 9)の地面、鳥居、境内の灯籠、三重の塔、拝殿と本殿、御神木の桜。
 * 座標は町の中心からの (u, v)。北 = −v。1 段目の地面の高さは G。
 */
public final class HanamiyaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("hanamiya");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲(中心からの距離)。 */
    public static final int R = 62;
    /** 段の高さ、段の境(段 1〜3 の南の縁の v。北へ行くほど高い)、段ごとの通りの v。 */
    public static final int STEP = 5;
    public static final int[] EDGE = {0, 28, 0, -26}, STREETS = {44, 14, -13};
    /** 参道の半幅、広場の中心(v)と半径、鳥居(v と段)。 */
    public static final int APPROACH = 3, PLAZA_V = 14, PLAZA_R = 9;
    public static final int[][] TORII = {{59, 0}, {-25, 2}};

    private static final int SEED = WorldShape.SEED + 1200;

    public enum Style { HEIYA, MACHIYA, KURA, SHRINE, PAGODA }

    /** 建物。段 level、足元 (u0, v0)〜(u1, v1)、壁の高さ h、扉の向き door(0 北・1 東・2 南・3 西)、棟の向き、軒の出 eave、材の乱数。 */
    public record Building(String id, Style style, int level, int u0, int v0, int u1, int v1, int h, int door, boolean ridgeU, int eave, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean roof(int u, int v) {
            return u >= u0 - eave && u <= u1 + eave && v >= v0 - eave && v <= v1 + eave;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }

        public int[] doorstep() {
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            return switch (door) {
                case 0 -> new int[] {mu, v0 - 2};
                case 1 -> new int[] {u1 + 2, mv};
                case 2 -> new int[] {mu, v1 + 2};
                default -> new int[] {u0 - 2, mv};
            };
        }

        /** 地面の高さ(段の高さ)。 */
        public int ground() {
            return G + STEP * level;
        }
    }

    public static final List<Building> BUILDINGS = buildings();
    /** 施設・家・段の上の飾り(作り直し 2026-11-18: tools/gen_hanamiya.py が書く型と hanamiya.json)。 */
    public static final TownPlan PLAN = new TownPlan("hanamiya", CX, CZ, G);

    private HanamiyaLayout() {}

    // ---- 段

    /** 段の境の v(参道の近くはまっすぐ、離れるとゆるく波打つ)。 */
    public static double edge(int k, int u) {
        double far = Math.max(0, Math.min(1, (Math.abs(u) - 6) / 8.0));
        return EDGE[k] + 2.5 * Math.sin(u / 13.0 + k * 1.7) * far;
    }

    /** 段(0 = 南の入口 〜 3 = 境内)。 */
    public static int level(int u, int v) {
        for (int k = 3; k >= 1; k--) if (v < edge(k, u)) return k;
        return 0;
    }

    /** 地面の一番上の高さ(参道の石段を含む)。町の外は G。 */
    public static int top(int u, int v) {
        if (u * u + v * v > R * R) return G;
        int k = level(u, v);
        if (Math.abs(u) <= APPROACH && k > 0) {
            int s = EDGE[k] - v;
            if (s >= 1 && s < STEP) return G + STEP * (k - 1) + s;
        }
        return G + STEP * k;
    }

    /** 石段の段か(上に階段のブロックを置く)。 */
    private static boolean stairStep(int u, int v) {
        if (Math.abs(u) > APPROACH) return false;
        int k = level(u, v);
        if (k == 0) return false;
        int s = EDGE[k] - v;
        return s >= 1 && s < STEP;
    }

    /** 石垣(隣より 2 以上高い列)。 */
    public static boolean wall(int u, int v) {
        int t = top(u, v);
        return top(u + 1, v) < t - 1 || top(u - 1, v) < t - 1 || top(u, v + 1) < t - 1 || top(u, v - 1) < t - 1;
    }

    private static boolean approach(int u, int v) {
        return Math.abs(u) <= APPROACH;
    }

    private static boolean street(int u, int v) {
        int k = level(u, v);
        return k < 3 && Math.abs(v - STREETS[k]) <= 2 && Math.abs(u) <= 56;
    }

    private static boolean plaza(int u, int v) {
        return u * u + (v - PLAZA_V) * (v - PLAZA_V) <= PLAZA_R * PLAZA_R;
    }

    // ---- 配置

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 3 段目の三重の塔、4 段目の拝殿と本殿
        b.add(new Building("pagoda", Style.PAGODA, 2, -40, -22, -34, -16, 4, 2, true, 2, Noise.hash(5, 0, SEED)));
        b.add(new Building("haiden", Style.SHRINE, 3, -8, -46, 8, -36, 6, 2, true, 2, Noise.hash(6, 0, SEED)));
        b.add(new Building("honden", Style.SHRINE, 3, -5, -57, 5, -50, 5, 2, true, 2, Noise.hash(7, 0, SEED)));
        return List.copyOf(b);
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

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), PATH = of(Blocks.DIRT_PATH),
            GRAVEL = of(Blocks.GRAVEL), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), STONE = of(Blocks.STONE),
            ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE), BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS),
            WALL = of(Blocks.STONE_BRICK_WALL), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), LODESTONE = of(Blocks.LODESTONE), LANTERN = of(Blocks.LANTERN),
            SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            RED = of(Blocks.RED_CONCRETE), BLACK = of(Blocks.POLISHED_BLACKSTONE_BRICKS), CALCITE = of(Blocks.CALCITE), WHITE_TERRACOTTA = of(Blocks.WHITE_TERRACOTTA),
            PACKED_MUD = of(Blocks.PACKED_MUD), SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED_DARK = of(Blocks.STRIPPED_DARK_OAK_LOG), TILES = of(Blocks.DEEPSLATE_TILES),
            DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), CHERRY_LOG = of(Blocks.CHERRY_LOG), CHERRY_LEAVES = leaves(Blocks.CHERRY_LEAVES),
            PETALS = of(Blocks.PINK_PETALS), SHORT_GRASS = of(Blocks.SHORT_GRASS), FENCE = of(Blocks.DARK_OAK_FENCE), ANVIL = of(Blocks.ANVIL),
            CAULDRON = of(Blocks.CAULDRON), WATER_CAULDRON = of(Blocks.WATER_CAULDRON), CHAIN = of(Blocks.CHAIN), MOSS = of(Blocks.MOSS_BLOCK),
            AZURE = of(Blocks.AZURE_BLUET), LILY = of(Blocks.LILY_OF_THE_VALLEY), WHITE_TULIP = of(Blocks.WHITE_TULIP);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.DIRT, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE,
            Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.CHISELED_STONE_BRICKS,
            Blocks.LODESTONE, Blocks.LANTERN, Blocks.STONE_BRICK_SLAB, Blocks.RED_CONCRETE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CALCITE,
            Blocks.WHITE_TERRACOTTA, Blocks.PACKED_MUD, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG,
            Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, Blocks.PINK_PETALS,
            Blocks.SHORT_GRASS, Blocks.DARK_OAK_FENCE, Blocks.ANVIL, Blocks.CAULDRON, Blocks.WATER_CAULDRON, Blocks.CHAIN, Blocks.MOSS_BLOCK,
            Blocks.AZURE_BLUET, Blocks.LILY_OF_THE_VALLEY, Blocks.WHITE_TULIP, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS,
            Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.STONE_BRICK_STAIRS, Blocks.SPRUCE_TRAPDOOR, Blocks.DARK_OAK_TRAPDOOR,
            Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.CHERRY_DOOR, Blocks.GRASS_BLOCK);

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

    /** 腰の石(作り直し 2026-11-15: 家の石を主に、苔石・安山岩を混ぜた継ぎはぎ)。 */
    private static BlockState base(Building b, int u, int v) {
        double q = Noise.rand01(u * 7 + 1, v * 3, SEED + 11);
        return q < 0.55 ? m(b).base() : q < 0.75 ? MOSSY_COBBLE : q < 0.9 ? ANDESITE : COBBLE;
    }

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    /** 格子の窓(開いた跳ね上げ戸)。 */
    private static BlockState lattice(Block b, Direction facing) {
        return b.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, facing).setValue(TrapDoorBlock.HALF, Half.BOTTOM);
    }

    /** 石垣の石(野面積みのまだら)。 */
    private static BlockState wallStone(int u, int v, int y) {
        double q = Noise.rand01(u * 13 + y * 7, v, SEED + 9);
        return q < 0.3 ? STONE : q < 0.5 ? ANDESITE : q < 0.68 ? COBBLE : q < 0.8 ? MOSSY_COBBLE : q < 0.92 ? BRICKS : MOSSY_BRICKS;
    }

    // ---- 家ごとの材

    /** 家ごとの材: 柱、白壁、腰の石、格子、屋根(階段と本体)、扉、古び。 */
    private record Mat(BlockState frame, BlockState white, BlockState base, Block lattice, Block roofStair, BlockState roofBody, Block door, boolean weathered) {}

    private static int pick(Building b, int salt, int n) {
        return Math.floorMod(Noise.hash(b.variant(), salt, SEED + 20), n);
    }

    private static final java.util.Map<String, Mat> MATS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Mat m(Building b) {
        return MATS.computeIfAbsent(b.id(), k -> {
            BlockState frame = new BlockState[] {DARK_LOG, SPRUCE_LOG, STRIPPED_DARK, DARK_LOG}[pick(b, 1, 4)];
            BlockState white = new BlockState[] {CALCITE, WHITE_TERRACOTTA, CALCITE, PACKED_MUD}[pick(b, 2, 4)];
            BlockState base = new BlockState[] {BRICKS, COBBLE, P_ANDESITE}[pick(b, 3, 3)];
            Block lattice = pick(b, 4, 2) == 0 ? Blocks.SPRUCE_TRAPDOOR : Blocks.DARK_OAK_TRAPDOOR;
            int r = new int[] {0, 0, 0, 1, 1, 2, 2, 3}[pick(b, 5, 8)];
            Block roofStair = new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.DARK_OAK_STAIRS}[r];
            BlockState roofBody = new BlockState[] {TILES, DEEP_BRICKS, BLACK, DARK}[r];
            Block door = new Block[] {Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.CHERRY_DOOR}[pick(b, 6, 4)];
            if (b.style() == Style.SHRINE || b.style() == Style.PAGODA) {
                roofStair = Blocks.DEEPSLATE_TILE_STAIRS;
                roofBody = TILES;
                door = Blocks.DARK_OAK_DOOR;
                white = CALCITE;
            }
            return new Mat(frame, white, base, lattice, roofStair, roofBody, door, pick(b, 7, 2) == 0);
        });
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g0 = G - WorldShape.MIN_Y;
        int t = top(u, v) - WorldShape.MIN_Y, k = level(u, v);
        for (int i = g0 + 1; i < Math.min(col.length, t + 45); i++) col[i] = AIR;
        boolean wall = wall(u, v);
        for (int i = g0; i < t; i++) col[i] = wall ? wallStone(u, v, i) : i < t - 3 ? STONE : DIRT;
        double q = Noise.rand01(x, z, SEED + 3);
        // 地面
        if (stairStep(u, v)) {
            col[t] = stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, false);
            col[t - 1] = BRICKS;
        } else if (approach(u, v)) {
            col[t] = q < 0.15 ? MOSSY_BRICKS : q < 0.6 ? BRICKS : P_ANDESITE;
        } else if (wall) {
            col[t] = q < 0.4 ? MOSSY_BRICKS : BRICKS;
            col[t + 1] = WALL;
        } else if (plaza(u, v)) {
            col[t] = u * u + (v - PLAZA_V) * (v - PLAZA_V) >= (PLAZA_R - 1) * (PLAZA_R - 1) ? CHISELED : q < 0.3 ? P_ANDESITE : BRICKS;
        } else if (street(u, v)) {
            col[t] = Math.abs(v - STREETS[k]) == 2 ? (q < 0.5 ? TownDetail.cobble(x, z, SEED + 31) : P_ANDESITE) : TownDetail.path(x, z, SEED + 32);
        } else if (k == 3) {
            col[t] = q < 0.1 ? MOSS : GRAVEL;
        } else {
            col[t] = TownDetail.grass(x, z, SEED + 30);   // 草花は型の方(作り直し 2026-11-18)
        }
        lanterns(u, v, col, t);
        for (Building b : BUILDINGS) if (b.roof(u, v)) building(b, u, v, col);
        PLAN.apply(x, z, col);
        torii(u, v, col);
        trees(u, v, col);
        if (u == 0 && v == PLAZA_V) col[t + 1] = LODESTONE;
    }

    /** 石灯籠: 境内の参道の両脇(広場と下の段の灯籠は型の方)。 */
    private static void lanterns(int u, int v, BlockState[] col, int t) {
        boolean at = Math.abs(u) == 5 && (v == -33 || v == -48);
        if (!at || wall(u, v)) return;
        col[t + 1] = WALL;
        col[t + 2] = LANTERN;
        col[t + 3] = SLAB;
    }

    /** 鳥居(参道をまたぐ。柱は朱、上の笠木は黒)。 */
    private static void torii(int u, int v, BlockState[] col) {
        for (int[] tr : TORII) {
            if (v != tr[0] || Math.abs(u) > 7) continue;
            int base = G + STEP * tr[1] - WorldShape.MIN_Y;
            // 参道を幅 7 に広げたので柱は u = ±4(作り直し 2026-11-18)
            if (Math.abs(u) == 4) for (int i = base + 1; i <= base + 6; i++) col[i] = RED;
            if (Math.abs(u) <= 5) col[base + 5] = RED;
            if (Math.abs(u) <= 6) col[base + 7] = BLACK;
            if (Math.abs(u) == 7) col[base + 7] = stair(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, u > 0 ? Direction.WEST : Direction.EAST, true);
            if (u == 0) col[base + 6] = BLACK;
        }
    }

    // ---- 桜の木

    /** 御神木(境内の大きな桜。u, v, 幹, 冠の半径)。 */
    private static final int[][] SACRED = {{-18, -42, 8, 6}, {18, -42, 8, 6}, {-15, -53, 6, 5}, {15, -53, 6, 5}, {-27, -34, 6, 5}, {27, -34, 6, 5}};

    /** 御神木(段の上の桜は型の方: 作り直し 2026-11-18)。 */
    private static void trees(int u, int v, BlockState[] col) {
        for (int[] s : SACRED) cherry(u, v, s[0], s[1], s[2], s[3], col);
    }

    /** 桜(幹と、丸く垂れた花の冠)。 */
    private static void cherry(int u, int v, int tu, int tv, int trunk, int rad, BlockState[] col) {
        int du = u - tu, dv = v - tv;
        if (Math.abs(du) > rad || Math.abs(dv) > rad) return;
        int base = top(tu, tv) - WorldShape.MIN_Y;
        if (du == 0 && dv == 0) for (int i = base + 1; i <= base + trunk; i++) col[i] = CHERRY_LOG;
        double cy = base + trunk + 1;
        for (int i = base + trunk - rad / 2; i <= base + trunk + rad; i++) {
            double ry = (i - cy) / (i < cy ? rad * 0.9 : rad * 0.7);
            double d = (du * du + dv * dv) / (double) (rad * rad) + ry * ry;
            if (d <= 1 && col[i].isAir() && Noise.rand01(u * 5 + i, v, SEED + 41) < 0.92) col[i] = CHERRY_LEAVES;
        }
        // 垂れた花(縁の下へ)
        if (du * du + dv * dv >= (rad - 1) * (rad - 1) && du * du + dv * dv <= rad * rad && Noise.rand01(u, v, SEED + 42) < 0.4) {
            int low = base + trunk - rad / 2 - 1;
            if (low > base + 2 && col[low].isAir()) col[low] = CHERRY_LEAVES;
        }
    }

    // ---- 建物

    private static void building(Building b, int u, int v, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        if (b.style() == Style.PAGODA) {
            pagoda(b, u, v, col, g);
            return;
        }
        boolean foot = b.foot(u, v), edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
        if (foot) {
            col[g] = edge ? m(b).base() : b.style() == Style.SHRINE ? DARK : SPRUCE;
            if (edge) wallCol(b, u, v, along, corner, col, g);
            int[] c = b.center();
            if (b.id().equals("smith") && !edge && u == c[0] && v == c[1]) col[g + 1] = ANVIL;
            if (b.id().equals("smith") && !edge && u == c[0] + 2 && v == c[1]) col[g + 1] = CAULDRON;
            if (b.id().equals("haiden") && !edge && u == c[0] && v == b.v0() + 2) col[g + 1] = WATER_CAULDRON;
        } else {
            // 町家の庇(扉の面の外、1 階の上)
            if (b.style() == Style.MACHIYA && onDoorSide(b, u, v)) col[g + 4] = stair(m(b).roofStair(), facing(b.door()).getOpposite(), false);
        }
        roof(b, u, v, foot, col, g);
        // 扉の横の灯り
        int[] s = b.doorstep();
        int lu = s[0] + (b.door() % 2 == 0 ? 2 : 0) + (b.door() == 1 ? -1 : b.door() == 3 ? 1 : 0);
        int lv = s[1] + (b.door() % 2 == 1 ? 2 : 0) + (b.door() == 2 ? -1 : b.door() == 0 ? 1 : 0);
        if (u == lu && v == lv && col[g + 1].isAir()) col[g + 1] = LANTERN;
    }

    /** 扉のある面の外の列か(角は除く)。 */
    private static boolean onDoorSide(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0() - 1 && u >= b.u0() && u <= b.u1();
            case 1 -> u == b.u1() + 1 && v >= b.v0() && v <= b.v1();
            case 2 -> v == b.v1() + 1 && u >= b.u0() && u <= b.u1();
            default -> u == b.u0() - 1 && v >= b.v0() && v <= b.v1();
        };
    }

    private static Direction facing(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static boolean doorAt(Building b, int u, int v) {
        int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
        return switch (b.door()) {
            case 0 -> v == b.v0() && u == mu;
            case 1 -> u == b.u1() && v == mv;
            case 2 -> v == b.v1() && u == mu;
            default -> u == b.u0() && v == mv;
        };
    }

    private static void wallCol(Building b, int u, int v, int along, boolean corner, BlockState[] col, int g) {
        Mat t = m(b);
        Direction out = u == b.u0() ? Direction.WEST : u == b.u1() ? Direction.EAST : v == b.v0() ? Direction.NORTH : Direction.SOUTH;
        Direction.Axis run = (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z;
        boolean doorHere = doorAt(b, u, v), front = onDoorFace(b, u, v);
        int h = b.h();
        for (int i = g + 1; i <= g + h; i++) {
            int y = i - g;
            BlockState s;
            if (doorHere && y <= 2) s = door(t.door(), facing(b.door()), y == 2);
            else if (corner) s = b.style() == Style.SHRINE ? RED : b.style() == Style.KURA ? t.white() : t.frame();
            else s = switch (b.style()) {
                case SHRINE -> {
                    if (Math.floorMod(along, 2) == 0) yield RED;
                    if (y == h) yield log(DARK_LOG, run);
                    yield y <= 2 && front ? lattice(t.lattice(), out) : CALCITE;
                }
                case KURA -> {
                    // 海鼠壁(腰の 2 段は黒と白の市松)と、小さな窓
                    if (y <= 2) yield Math.floorMod(u + v + y, 2) == 0 ? BLACK : CALCITE;
                    if (y == h) yield t.white();
                    yield y == h - 1 && Math.floorMod(along, 5) == 2 ? lattice(Blocks.DARK_OAK_TRAPDOOR, out) : t.white();
                }
                case MACHIYA -> {
                    if (Math.floorMod(along, 3) == 0 || y == 4 || y == h) yield log(t.frame(), y == 4 || y == h ? run : Direction.Axis.Y);
                    // 1 階の表は一面の格子、2 階は小窓
                    if (y <= 3 && front) yield lattice(t.lattice(), out);
                    if (y == 1) yield base(b, u, v);
                    yield (y == 2 || y == 6) && Math.floorMod(along, 3) == 1 ? lattice(t.lattice(), out) : t.white();
                }
                default -> {
                    if (Math.floorMod(along, 3) == 0) yield t.frame();
                    if (y == 1) yield base(b, u, v);
                    if (y == h) yield log(t.frame(), run);
                    yield (y == 2 || y == 3) && Math.floorMod(along, 3) == 1 ? lattice(t.lattice(), out) : t.white();
                }
            };
            col[i] = s;
        }
    }

    private static boolean onDoorFace(Building b, int u, int v) {
        return switch (b.door()) {
            case 0 -> v == b.v0();
            case 1 -> u == b.u1();
            case 2 -> v == b.v1();
            default -> u == b.u0();
        };
    }

    /** 階段の切妻の瓦屋根(軒の出 eave。棟は本体のブロック)。妻壁は白壁で屋根まで埋める。 */
    private static void roof(Building b, int u, int v, boolean foot, BlockState[] col, int g) {
        Mat t = m(b);
        int c = b.ridgeU() ? v : u, e0 = (b.ridgeU() ? b.v0() : b.u0()) - b.eave(), e1 = (b.ridgeU() ? b.v1() : b.u1()) + b.eave();
        int a = c - e0, z = e1 - c, k = Math.min(a, z);
        int y = g + b.h() + k - (b.eave() - 1);
        if (y >= col.length) return;
        if (a == z) col[y] = t.roofBody();
        else col[y] = stair(t.roofStair(), b.ridgeU() ? (a < z ? Direction.SOUTH : Direction.NORTH) : (a < z ? Direction.EAST : Direction.WEST), false);
        boolean gable = foot && (b.ridgeU() ? (u == b.u0() || u == b.u1()) : (v == b.v0() || v == b.v1()));
        if (gable) for (int i = g + b.h() + 1; i < y; i++) col[i] = b.style() == Style.SHRINE ? CALCITE : t.white();
        // 棟の両端の飾り(鬼瓦の代わり)
        if (a == z && (b.ridgeU() ? (u == b.u0() - b.eave() || u == b.u1() + b.eave()) : (v == b.v0() - b.eave() || v == b.v1() + b.eave())) && y + 1 < col.length) col[y + 1] = BLACK;
    }

    /** 三重の塔(層ごとに細くなる。各層に二段の軒、てっぺんに相輪)。 */
    private static void pagoda(Building b, int u, int v, BlockState[] col, int g) {
        int[] c = b.center();
        int du = u - c[0], dv = v - c[1], d = Math.max(Math.abs(du), Math.abs(dv));
        for (int i = g + 1; i <= g + 20 && i < col.length; i++) col[i] = AIR;
        if (b.foot(u, v)) col[g] = d == 3 ? BRICKS : DARK;
        for (int t = 0; t < 3; t++) {
            int half = 3 - t, base = g + 4 * t;
            if (d == half) {
                boolean corner = Math.abs(du) == half && Math.abs(dv) == half;
                for (int i = base + 1; i <= base + 3; i++) {
                    int y = i - base;
                    if (t == 0 && du == 0 && dv == half && y <= 2) col[i] = door(Blocks.DARK_OAK_DOOR, Direction.SOUTH, y == 2);
                    else if (corner || Math.abs(du) % 2 == 0 && Math.abs(dv) == half || Math.abs(dv) % 2 == 0 && Math.abs(du) == half) col[i] = RED;
                    else col[i] = y == 2 ? lattice(Blocks.DARK_OAK_TRAPDOOR, Math.abs(du) == half ? (du > 0 ? Direction.EAST : Direction.WEST) : (dv > 0 ? Direction.SOUTH : Direction.NORTH)) : CALCITE;
                }
            }
            // 軒: 中は床(次の層の床)、外へ 2 段下がる
            Direction in = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? Direction.WEST : Direction.EAST) : (dv > 0 ? Direction.NORTH : Direction.SOUTH);
            if (d <= half) col[base + 4] = TILES;
            else if (d == half + 1) col[base + 4] = stair(Blocks.DEEPSLATE_TILE_STAIRS, in, false);
            else if (d == half + 2 && t < 2 || d == half + 2 && t == 2) col[base + 3] = stair(Blocks.DEEPSLATE_TILE_STAIRS, in, false);
        }
        // 相輪
        if (du == 0 && dv == 0) {
            for (int i = g + 13; i <= g + 17 && i < col.length; i++) col[i] = i == g + 13 ? BLACK : CHAIN;
            if (g + 18 < col.length) col[g + 18] = FENCE;
        }
    }
}
