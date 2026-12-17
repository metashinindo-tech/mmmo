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
 * グラシエ山脈の氷湖の町ゼーリンデ(P4。純関数。配置 A「崖に積む湖畔町」、入り方は山のトンネル: 依頼者の決定 2026-11-14。参考 ハルシュタット)。
 * 氷河の湖の北東の岸。湖の中心からの距離 r で段を分ける: 段 1 = 岸の遊歩道(湖の側に柵)、段 2 = 広場(転移地点)・ギルド・店・鍛冶屋、
 * 段 3・4 = 家並み・宿、段 5 = 教会(白い壁と高い黒い尖塔)・墓地・見晴らし台とトンネルの口。段ごとに細い石段(互い違い)。
 * 岸から凍った湖へ桟橋 3 本、氷の上に市(屋台)と釣り穴。トンネルは都グラシオンの南門の先から尾根をくぐり、段 5 の奥に出る。
 * 角度の座標 t = (湖の中心から見た角度 − 町の真ん中の角度) × RT(段の上ではほぼブロックの数)。
 */
public final class SeelindeLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("seelinde");
    public static final int CX = SITE.x(), CZ = SITE.z();
    /** 湖の中心、町の真ん中の角度、角度の目盛り(t の倍率)、t の範囲。 */
    public static final double LX = WorldShape.GLACIER_X, LZ = WorldShape.GLACIER_Z, TH0 = Math.atan2(CZ - LZ, CX - LX), RT = 140;
    public static final int TMAX = 62;
    /** 段の始まりの r(段 1〜5)、町の外の縁の r、段 1 の地面、段の高さ。氷の面は WorldShape.SEA。 */
    public static final int[] EDGE = {111, 120, 134, 148, 162};
    public static final int OUTER = 176, Y1 = WorldShape.SEA + 1, STEP = 10, BLEND = 30;
    /** 石段(段 k へ上がる段、t)。 */
    public static final int[][] STAIRS = {{2, -20}, {2, 20}, {3, 0}, {3, -40}, {3, 40}, {4, -20}, {4, 20}, {5, 0}};
    /** 広場の t の半幅、桟橋の t、屋台の t、釣り穴(r, t)。 */
    public static final int SQ_T = 14;
    public static final int[] PIERS = {-30, 0, 30}, STALLS = {-18, -10, 10, 18};
    public static final int[][] HOLES = {{102, -24}, {101, 6}, {103, 22}, {100, -6}};
    /** 段 5 の広場の真ん中の r(転移地点は段 2)。 */
    public static final double LODE_R = 128, LODE_T = 0;
    /** トンネル: 町の側の口(段 5 の奥、t = 0)と、高原の側の口。床の高さ。 */
    public static final int P0_X = 725, P0_Z = -3225, P0_Y = 93, TUNNEL_H = 4;

    private static final int SEED = WorldShape.SEED + 2600;

    public enum Kind { HOUSE, FACILITY }

    /** 建物(世界の座標の四角)。段 level、扉の向き door(0 北・1 東・2 南・3 西)。 */
    public record Building(String id, Kind kind, int level, int x0, int z0, int x1, int z1, int h, int door, boolean ridgeX, int variant) {
        public int w() { return x1 - x0 + 1; }
        public int d() { return z1 - z0 + 1; }

        public boolean foot(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        public boolean roofCell(int x, int z) {
            return x >= x0 - 1 && x <= x1 + 1 && z >= z0 - 1 && z <= z1 + 1;
        }

        public int[] center() {
            return new int[] {(x0 + x1) / 2, (z0 + z1) / 2};
        }

        public int[] doorCell() {
            int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
            return switch (door) {
                case 0 -> new int[] {mx, z0};
                case 1 -> new int[] {x1, mz};
                case 2 -> new int[] {mx, z1};
                default -> new int[] {x0, mz};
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

        public int ground() {
            return base(level);
        }
    }

    // ---- 座標

    public static double r(double x, double z) {
        return Math.hypot(x - LX, z - LZ);
    }

    public static double t(double x, double z) {
        double d = Math.atan2(z - LZ, x - LX) - TH0;
        while (d > Math.PI) d -= 2 * Math.PI;
        while (d < -Math.PI) d += 2 * Math.PI;
        return d * RT;
    }

    /** (r, t) の世界の列。 */
    public static int[] at(double r, double t) {
        double a = TH0 + t / RT;
        return new int[] {(int) Math.round(LX + r * Math.cos(a)), (int) Math.round(LZ + r * Math.sin(a))};
    }

    public static final int[] LODE = at(LODE_R, LODE_T);

    // ---- 段と高さ

    /** 段(0 = 氷の上、1〜5)。 */
    public static int level(double r) {
        int k = 0;
        for (int e : EDGE) if (r >= e) k++;
        return k;
    }

    public static int base(int k) {
        return k == 0 ? WorldShape.SEA : Y1 + STEP * (k - 1);
    }

    /** 石段の列か(段 k の、t から横に 1.5 以内)。 */
    private static boolean stairCol(double r, double t, int k) {
        for (int[] s : STAIRS) if (s[0] == k && Math.abs(t - s[1]) * r / RT <= 1.5) return true;
        return false;
    }

    public static boolean stairStep(int x, int z) {
        double r = r(x, z), t = t(x, z);
        int k = level(r);
        if (k < 2 || !stairCol(r, t, k)) return false;
        int d = (int) Math.floor(r) - EDGE[k - 1];
        return d >= 1 && d < STEP;
    }

    public static int top(int x, int z) {
        double r = r(x, z), t = t(x, z);
        int k = level(r);
        if (k >= 2 && stairCol(r, t, k)) {
            int d = (int) Math.floor(r) - EDGE[k - 1];
            if (d >= 1 && d < STEP) return base(k - 1) + d;
        }
        return base(k);
    }

    public static boolean retaining(int x, int z) {
        int t = top(x, z);
        return top(x + 1, z) < t - 1 || top(x - 1, z) < t - 1 || top(x, z + 1) < t - 1 || top(x, z - 1) < t - 1;
    }

    /** 町の範囲(段 1〜5)。氷の上の市は ice。 */
    private static boolean land(double r, double t) {
        return r >= EDGE[0] && r < OUTER && Math.abs(t) <= TMAX;
    }

    private static boolean ice(double r, double t) {
        return r >= 98 && r < EDGE[0] && Math.abs(t) <= 40;
    }

    public static boolean covers(int x, int z) {
        double r = r(x, z), t = t(x, z);
        return land(r, t) || ice(r, t);
    }

    /** 整地(WorldLayout.flatten が先に聞く)。段をなだらかにした高さ。湖の中は変えない(重み 0)。町の拠点の円の中は必ず答える。 */
    @Nullable
    public static double[] flatten(double x, double z) {
        double r = r(x, z), t = t(x, z);
        double far = Math.max(0, Math.max(r - OUTER, (Math.abs(t) - TMAX) * r / RT));
        boolean inSite = Math.hypot(x - CX, z - CZ) <= SITE.radius() + SITE.blend();
        if (far > BLEND && !inSite) return null;
        if (r < EDGE[0] - 3) return new double[] {0, WorldShape.SEA, 0};
        double y = Y1;
        for (int k = 2; k <= 5; k++) {
            double q = Math.max(0, Math.min(1, (r - EDGE[k - 1] + 3) / 8.0));
            y += STEP * q * q * (3 - 2 * q);
        }
        double w = far <= 0 ? 1 : Math.max(0, 1 - far / BLEND);
        if (r < EDGE[0]) w *= (r - (EDGE[0] - 3)) / 3.0;
        return new double[] {w * w * (3 - 2 * w), y, 0};
    }

    // ---- 通り

    static boolean promenade(double r, double t) {
        int k = level(r);
        if (k == 1) return true;
        if (k < 2) return false;
        int d = (int) Math.floor(r) - EDGE[k - 1];
        return d >= 1 && d <= 3;
    }

    static boolean plaza(double r, double t) {
        return level(r) == 2 && Math.abs(t) <= SQ_T;
    }

    /** 段 5 の見晴らし台とトンネルの前(t の半幅 8)。 */
    static boolean overlook(double r, double t) {
        return level(r) == 5 && Math.abs(t) <= 8;
    }

    static boolean street(int x, int z) {
        double r = r(x, z), t = t(x, z);
        int k = level(r);
        return promenade(r, t) || plaza(r, t) || overlook(r, t) || k >= 2 && stairCol(r, t, k) && (int) Math.floor(r) - EDGE[k - 1] < STEP + 1;
    }

    // ---- 配置

    private static Building place(String id, Kind kind, int k, double r, double t, int w, int d, int h, int salt) {
        int[] c = at(r, t);
        int door = lakeDoor(c[0], c[1]);
        return new Building(id, kind, k, c[0] - w / 2, c[1] - d / 2, c[0] - w / 2 + w - 1, c[1] - d / 2 + d - 1, h, door, w >= d, Noise.hash(salt, 0, SEED));
    }

    /** 湖の側の向き(扉の向き)。 */
    static int lakeDoor(int x, int z) {
        double dx = LX - x, dz = LZ - z;
        return Math.abs(dz) >= Math.abs(dx) ? (dz > 0 ? 2 : 0) : (dx > 0 ? 1 : 3);
    }

    public static final List<Building> BUILDINGS = buildings();

    private SeelindeLayout() {}

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        b.add(place("guild", Kind.FACILITY, 2, 128.5, -32, 9, 8, 9, 1));
        b.add(place("shop", Kind.FACILITY, 2, 128.5, 30, 8, 7, 8, 2));
        b.add(place("smith", Kind.FACILITY, 2, 128.5, 46, 8, 7, 7, 3));
        b.add(place("inn", Kind.FACILITY, 3, 142, -20, 9, 8, 10, 4));
        b.add(place("church", Kind.FACILITY, 5, 170, -24, 9, 8, 8, 5));
        b.add(place("cemetery", Kind.FACILITY, 5, 170, 24, 10, 8, 1, 6));
        int n = 0;
        for (int k = 2; k <= 5; k++) {
            double cr = EDGE[k - 1] + 4 + (k == 5 ? OUTER - EDGE[4] - 4 : 10) / 2.0;
            for (int off : new int[] {0, -3, 3}) {
                for (double t = -TMAX + 4; t <= TMAX - 4; t += 1) {
                    int hh = Noise.hash((int) Math.round(t * 3) + off * 101, k, SEED + 2);
                    int w = 5 + Math.floorMod(hh, 3), d = 5 + Math.floorMod(hh >> 3, 3), h = Math.floorMod(hh >> 6, 3) == 0 ? 6 : 9;
                    Building c = place("house_" + n, Kind.HOUSE, k, cr + off, t, w, d, h, 100 + n * 7 + k);
                    if (!fits(c, b)) c = place("house_" + n, Kind.HOUSE, k, cr + off, t, 5, 5, h, 100 + n * 7 + k);
                    if (fits(c, b)) {
                        b.add(c);
                        n++;
                        t += 2;
                    }
                }
            }
        }
        return List.copyOf(b);
    }

    private static boolean fits(Building c, List<Building> placed) {
        for (int x = c.x0() - 1; x <= c.x1() + 1; x++) {
            for (int z = c.z0() - 1; z <= c.z1() + 1; z++) {
                double r = r(x, z), t = t(x, z);
                if (!land(r, t) || r > OUTER - 2 || Math.abs(t) > TMAX - 2) return false;
                if (level(r) != c.level() || retaining(x, z) || street(x, z)) return false;
            }
        }
        for (Building p : placed) {
            int gp = p.kind() == Kind.HOUSE ? 1 : 2;
            if (c.x0() - gp <= p.x1() && c.x1() + gp >= p.x0() && c.z0() - gp <= p.z1() && c.z1() + gp >= p.z0()) return false;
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

    private static final BlockState AIR = of(Blocks.AIR), WATER = of(Blocks.WATER), SNOW = of(Blocks.SNOW_BLOCK), PACKED_ICE = of(Blocks.PACKED_ICE),
            STONE = of(Blocks.STONE), COBBLE = of(Blocks.COBBLESTONE), ANDESITE = of(Blocks.ANDESITE), P_ANDESITE = of(Blocks.POLISHED_ANDESITE),
            BRICKS = of(Blocks.STONE_BRICKS), MOSSY = of(Blocks.MOSSY_STONE_BRICKS), CHISELED = of(Blocks.CHISELED_STONE_BRICKS), WALL = of(Blocks.STONE_BRICK_WALL),
            COBBLE_WALL = of(Blocks.COBBLESTONE_WALL), GRAVEL = of(Blocks.GRAVEL), DIRT = of(Blocks.DIRT), C_DEEP = of(Blocks.COBBLED_DEEPSLATE),
            DEEP_TILES = of(Blocks.DEEPSLATE_TILES), SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), DARK_LOG = of(Blocks.DARK_OAK_LOG),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), CALCITE = of(Blocks.CALCITE), WHITE_T = of(Blocks.WHITE_TERRACOTTA), YELLOW_T = of(Blocks.YELLOW_TERRACOTTA),
            PINK_T = of(Blocks.PINK_TERRACOTTA), LIGHT_GRAY_T = of(Blocks.LIGHT_GRAY_TERRACOTTA), SMOOTH_QUARTZ = of(Blocks.SMOOTH_QUARTZ),
            PANE = of(Blocks.GLASS_PANE), ICICLE = of(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), ICICLE_W = of(Blocks.WHITE_STAINED_GLASS_PANE),
            LIGHT_BLUE_GLASS = of(Blocks.LIGHT_BLUE_STAINED_GLASS), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), CHAIN = of(Blocks.CHAIN), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), LAVA_CAULDRON = of(Blocks.LAVA_CAULDRON),
            WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), ANVIL = of(Blocks.ANVIL), GOLD = of(Blocks.GOLD_BLOCK),
            BLUE_WOOL = of(Blocks.BLUE_WOOL), WHITE_WOOL = of(Blocks.WHITE_WOOL), LIGHT_BLUE_WOOL = of(Blocks.LIGHT_BLUE_WOOL), ROD = of(Blocks.LIGHTNING_ROD),
            LODESTONE = of(Blocks.LODESTONE), RED_BRICKS = of(Blocks.BRICKS), MOSSY_WALL = of(Blocks.MOSSY_COBBLESTONE_WALL), BARREL_LIKE = of(Blocks.HAY_BLOCK);

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE,
            Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.COBBLESTONE_WALL,
            Blocks.GRAVEL, Blocks.DIRT, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG,
            Blocks.SPRUCE_LOG, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA,
            Blocks.SMOOTH_QUARTZ, Blocks.GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS,
            Blocks.LANTERN, Blocks.CHAIN, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.LAVA_CAULDRON, Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.GOLD_BLOCK,
            Blocks.BLUE_WOOL, Blocks.WHITE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIGHTNING_ROD, Blocks.LODESTONE, Blocks.BRICKS, Blocks.MOSSY_COBBLESTONE_WALL,
            Blocks.HAY_BLOCK, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.STONE_BRICK_STAIRS,
            Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.COBBLESTONE_STAIRS);

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static BlockState stairTop(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.TOP);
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

    /** 湖から外へ向かう向き(石段の上がる向き)。 */
    private static Direction outward(int x, int z) {
        double dx = x - LX, dz = z - LZ;
        return Math.abs(dz) >= Math.abs(dx) ? (dz > 0 ? Direction.SOUTH : Direction.NORTH) : (dx > 0 ? Direction.EAST : Direction.WEST);
    }

    private static BlockState wallStone(int x, int z, int y) {
        double q = Noise.rand01(x * 13 + y * 7, z * 5 - y, SEED + 9);
        return q < 0.35 ? STONE : q < 0.55 ? ANDESITE : q < 0.72 ? COBBLE : q < 0.86 ? BRICKS : q < 0.94 ? MOSSY : C_DEEP;
    }

    private static int pick(Building b, int salt, int n) {
        return Math.floorMod(Noise.hash(b.variant(), salt, SEED + 20), n);
    }

    /** 上の階の壁(淡い漆喰 4 色か黒い唐檜の板)。 */
    private static BlockState upper(Building b) {
        if (b.id().equals("church")) return CALCITE;
        return new BlockState[] {CALCITE, WHITE_T, YELLOW_T, PINK_T, LIGHT_GRAY_T, DARK, SPRUCE, CALCITE}[pick(b, 1, 8)];
    }

    private static Block roofStair(Building b) {
        return b.id().equals("church") ? Blocks.DEEPSLATE_TILE_STAIRS : new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS}[pick(b, 2, 3)];
    }

    private static BlockState roofBody(Building b) {
        return b.id().equals("church") ? DEEP_TILES : new BlockState[] {DEEP_TILES, SPRUCE, DARK}[pick(b, 2, 3)];
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        double r = r(x, z), t = t(x, z);
        if (!land(r, t)) {
            ice(x, z, r, t, col);
            return;
        }
        int top = top(x, z) - WorldShape.MIN_Y;
        int lo = WorldShape.SEA - WorldShape.MIN_Y - 4;
        for (int i = Math.max(1, Math.min(lo, top - 4)); i < Math.min(col.length, top + 60); i++) col[i] = AIR;
        boolean wall = retaining(x, z);
        for (int i = Math.max(1, Math.min(lo, top - 4)); i < top; i++) col[i] = wall && i > top - STEP - 1 ? wallStone(x, z, i) : i < top - 3 ? STONE : DIRT;
        double q = Noise.rand01(x, z, SEED + 3);
        int k = level(r);
        if (stairStep(x, z)) {
            col[top] = stair(Blocks.STONE_BRICK_STAIRS, outward(x, z));
            col[top - 1] = BRICKS;
        } else if (wall) {
            col[top] = q < 0.5 ? BRICKS : SNOW;
            col[top + 1] = WALL;
        } else if (plaza(r, t)) col[top] = Math.floorMod(x + z, 2) == 0 ? P_ANDESITE : q < 0.15 ? PACKED_ICE : BRICKS;
        else if (promenade(r, t) || overlook(r, t)) col[top] = q < 0.45 ? BRICKS : q < 0.7 ? P_ANDESITE : q < 0.88 ? COBBLE : SNOW;
        else col[top] = q < 0.62 ? SNOW : q < 0.76 ? GRAVEL : q < 0.88 ? COBBLE : STONE;
        // 岸の柵(湖の側。桟橋の所は開ける)
        if (k == 1 && (int) Math.floor(r) == EDGE[0] && !pier(r, t)) col[top + 1] = Math.floorMod(x + z, 3) == 0 ? SPRUCE_LOG : SPRUCE_FENCE;
        // 見晴らし台の縁(段 5 の前の縁の手すりと腰掛け)
        boolean inside = false;
        for (Building b : BUILDINGS) {
            if (!b.roofCell(x, z)) continue;
            building(b, x, z, col);
            if (b.foot(x, z)) {
                inside = true;
                furnish(b, x, z, col);
            }
        }
        lamps(x, z, r, t, col, top);
        if (!inside) Detail.PROPS.draw(x - CX, z - CZ, col, top);
        if (x == LODE[0] && z == LODE[1]) col[top + 1] = LODESTONE;
        tunnelMouth(x, z, r, t, col);
    }

    private static boolean pier(double r, double t) {
        for (int p : PIERS) if (Math.abs(t - p) * r / RT <= 1.0) return true;
        return false;
    }

    /** 氷の上: 桟橋(唐檜の板、先に灯り)、釣り穴(氷を割った水)、市の屋台(物)。 */
    private static void ice(int x, int z, double r, double t, BlockState[] col) {
        int s = WorldShape.SEA - WorldShape.MIN_Y;
        if (pier(r, t)) {
            col[s + 1] = SPRUCE;
            boolean edge = false;
            for (int p : PIERS) if (Math.abs(Math.abs(t - p) * r / RT - 1.0) < 0.5) edge = true;
            if ((int) Math.floor(r) == 99 || edge && Math.floorMod(x + z, 4) == 0) {
                col[s + 2] = SPRUCE_FENCE;
                if ((int) Math.floor(r) == 99) col[s + 3] = LANTERN;
            }
            return;
        }
        for (int[] h : HOLES) {
            int[] c = at(h[0], h[1]);
            if (Math.abs(x - c[0]) <= 1 && Math.abs(z - c[1]) <= 1) {
                if (x == c[0] && z == c[1]) col[s] = WATER;
                else if (Math.abs(x - c[0]) + Math.abs(z - c[1]) == 2 && Math.floorMod(x, 2) == 0) col[s + 1] = SPRUCE_FENCE;
                return;
            }
        }
        Detail.PROPS.draw(x - CX, z - CZ, col, s);
    }

    private static boolean lampAt(double r, double t, int x, int z) {
        int k = level(r);
        if (k == 1) return (int) Math.floor(r) == EDGE[0] + 2 && Math.floorMod(x * 7 + z * 3, 23) == 0;
        if (k >= 2 && promenade(r, t)) return (int) Math.floor(r) - EDGE[k - 1] == 1 && Math.floorMod(x * 5 + z * 11, 29) == 0;
        return plaza(r, t) && (int) Math.floor(r) == EDGE[1] + 11 && Math.abs(Math.abs(t) - SQ_T) < 1;
    }

    private static void lamps(int x, int z, double r, double t, BlockState[] col, int top) {
        if (!lampAt(r, t, x, z) || stairStep(x, z)) return;
        if (!col[top + 1].isAir() && !col[top + 1].is(Blocks.STONE_BRICK_WALL)) return;
        col[top + 1] = COBBLE_WALL;
        col[top + 2] = COBBLE_WALL;
        col[top + 3] = LANTERN;
    }

    // ---- トンネル

    /** トンネルの町の側の口。 */
    public static final int[] P1 = at(OUTER - 1, 0);
    private static final double TDX = P0_X - P1[0], TDZ = P0_Z - P1[1], TLEN = Math.hypot(TDX, TDZ);

    /** トンネルの線の上の位置(0 = 町の側の口、1 = 高原の側の口)と、線からの横のずれ。 */
    private static double[] onTunnel(int x, int z) {
        double s = ((x - P1[0]) * TDX + (z - P1[1]) * TDZ) / (TLEN * TLEN);
        double px = P1[0] + s * TDX, pz = P1[1] + s * TDZ;
        return new double[] {s, Math.hypot(x - px, z - pz)};
    }

    public static int tunnelFloor(double s) {
        int y1 = base(5);
        return (int) Math.round(y1 + (P0_Y - y1) * Math.max(0, Math.min(1, s)));
    }

    public static boolean tunnelCovers(int x, int z) {
        double[] p = onTunnel(x, z);
        return p[0] >= -0.02 && p[0] <= 1.02 && p[1] <= 4;
    }

    /**
     * トンネル(町の外の列。WorldShape.fill が呼ぶ。描いたら true): 幅 3・高さ 4(真ん中は 5)、床は石畳、8 つおきに吊り灯。
     * 岩が床から 6 より低い所は空が見える切り通し(両脇に低い石の縁)。高原の側の山へ入る所に石の門。
     */
    public static boolean tunnel(int x, int z, BlockState[] col) {
        double[] p = onTunnel(x, z);
        double s = p[0], side = p[1];
        if (s < -0.02 || s > 1.02 || side > 4) return false;
        int f = tunnelFloor(s) - WorldShape.MIN_Y;
        int natural = 0;
        for (int i = col.length - 1; i > 0; i--) if (!col[i].isAir() && !col[i].is(Blocks.WATER)) { natural = i; break; }
        boolean rock = natural > f + 6;
        if (side <= 1.6) {
            for (int i = f + 1; i <= Math.max(f + TUNNEL_H, natural); i++) if (i < col.length) col[i] = AIR;
            if (rock && side < 0.6) {
                // 天井(真ん中は 1 高い)。外が岩なら天井を残す
                for (int i = f + TUNNEL_H + 2; i <= natural; i++) col[i] = STONE;
                col[f + TUNNEL_H + 1] = AIR;
            } else if (rock) for (int i = f + TUNNEL_H + 1; i <= natural; i++) col[i] = STONE;
            for (int i = Math.min(f - 2, natural); i < f; i++) col[i] = STONE;
            col[f] = Noise.rand01(x, z, SEED + 30) < 0.5 ? BRICKS : COBBLE;
            int step = (int) Math.round(s * TLEN);
            if (rock && side < 0.6 && Math.floorMod(step, 8) == 4) col[f + TUNNEL_H + 1] = HANGING;
            return true;
        }
        if (side <= 2.6) {
            // 壁: 岩の中は石レンガの内張り、切り通しは低い縁
            if (rock) for (int i = f; i <= f + TUNNEL_H + 1; i++) col[i] = Noise.rand01(x * 3 + i, z, SEED + 31) < 0.2 ? MOSSY : BRICKS;
            else {
                for (int i = Math.min(f - 2, natural); i <= f; i++) col[i] = STONE;
                for (int i = f + 1; i <= natural; i++) col[i] = AIR;
                col[f + 1] = COBBLE_WALL;
            }
            return true;
        }
        return false;
    }

    /** 町の側のトンネルの口: 段 5 の奥の崖に、石の門(柱・まぐさ・要の石と灯り)。 */
    private static void tunnelMouth(int x, int z, double r, double t, BlockState[] col) {
        if (r < OUTER - 3 || Math.abs(t) * r / RT > 3.6) return;
        int f = base(5) - WorldShape.MIN_Y;
        double side = Math.abs(t) * r / RT;
        if (side <= 1.6) return;
        for (int i = f + 1; i <= f + TUNNEL_H + 2; i++) col[i] = side > 2.6 ? CHISELED : BRICKS;
        if (side <= 2.6 && (int) Math.floor(r) == OUTER - 3) col[f + TUNNEL_H] = HANGING;
    }

    // ---- 建物

    private static void building(Building b, int x, int z, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        boolean foot = b.foot(x, z);
        boolean edge = foot && (x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1());
        boolean corner = (x == b.x0() || x == b.x1()) && (z == b.z0() || z == b.z1());
        if (b.id().equals("cemetery")) {
            cemetery(b, x, z, col, g);
            return;
        }
        if (foot) {
            for (int i = g + 1; i <= g + b.h(); i++) col[i] = AIR;
            col[g] = edge ? wallStone(x, z, 0) : SPRUCE;
            if (edge) wall(b, x, z, corner, col, g);
            if (!edge && b.h() >= 9 && !b.id().equals("church")) col[g + 5] = SPRUCE;
        }
        roof(b, x, z, foot, col, g);
        balcony(b, x, z, col, g);
        features(b, x, z, col, g);
        if (b.kind() == Kind.HOUSE && pick(b, 3, 3) != 0 && x == b.x0() + 1 && z == b.z0() + 1) {
            int top = Math.min(col.length - 2, g + b.h() + Math.min(Math.min(b.w(), b.d()), 8) + 2);
            for (int i = g + 1; i <= top; i++) col[i] = RED_BRICKS;
            col[top + 1] = COBBLE_WALL;
        }
    }

    private static boolean front(Building b, int x, int z) {
        return switch (b.door()) {
            case 0 -> z == b.z0();
            case 1 -> x == b.x1();
            case 2 -> z == b.z1();
            default -> x == b.x0();
        };
    }

    /** 壁: 1〜2 段は石、上は淡い漆喰か黒い板、角は黒い柱。窓は 3 つおき(2 段・5〜6 段)。教会は白い壁に縦長の色ガラス。 */
    private static void wall(Building b, int x, int z, boolean corner, BlockState[] col, int g) {
        Direction.Axis run = (z == b.z0() || z == b.z1()) ? Direction.Axis.X : Direction.Axis.Z;
        int along = (z == b.z0() || z == b.z1()) ? x - b.x0() : z - b.z0();
        int[] dc = b.doorCell();
        boolean doorHere = x == dc[0] && z == dc[1];
        boolean church = b.id().equals("church");
        for (int y = 1; y <= b.h(); y++) {
            BlockState s;
            if (doorHere && y <= 2) s = door(church ? Blocks.DARK_OAK_DOOR : Blocks.SPRUCE_DOOR, facing(b.door()), y == 2);
            else if (doorHere && y == 3) s = church ? SMOOTH_QUARTZ : log(DARK_LOG, run);
            else if (church) s = corner ? SMOOTH_QUARTZ : y == 1 ? P_ANDESITE : Math.floorMod(along, 3) == 1 && y >= 2 && y <= 6 ? LIGHT_BLUE_GLASS : CALCITE;
            else if (corner) s = y <= 2 ? BRICKS : log(DARK_LOG, Direction.Axis.Y);
            else if (y <= 2) s = y == 2 && Math.floorMod(along, 3) == 1 ? PANE : wallStone(x, z, y);
            else if (y == 4 && b.h() >= 9) s = log(DARK_LOG, run);
            else if (Math.floorMod(along, 3) == 1 && (y == 5 || y == 6 || y == 7 && b.h() < 9)) s = PANE;
            else s = upper(b);
            col[g + y] = s;
        }
    }

    /** 急な切妻(壁から上は 2 上がって 1 内へ)。7 割が雪、棟は雪。軒の下に氷柱。妻は上の壁と同じ材。 */
    private static void roof(Building b, int x, int z, boolean foot, BlockState[] col, int g) {
        int c = b.ridgeX() ? z : x, e0 = (b.ridgeX() ? b.z0() : b.x0()) - 1, e1 = (b.ridgeX() ? b.z1() : b.x1()) + 1;
        int a = c - e0, zz = e1 - c, k = Math.min(a, zz);
        int y = k < 1 ? g + b.h() : g + b.h() + 1 + 2 * Math.min(k - 1, 3) + Math.max(0, k - 4);
        if (y + 2 >= col.length) return;
        double q = Noise.rand01(x * 11 + k, z * 7, SEED + 12);
        if (a == zz) {
            col[y] = roofBody(b);
            col[y + 1] = SNOW;
        } else {
            Direction up = b.ridgeX() ? (a < zz ? Direction.SOUTH : Direction.NORTH) : (a < zz ? Direction.EAST : Direction.WEST);
            col[y] = stair((k < 1 ? q < 0.35 : q < 0.7) ? Blocks.SMOOTH_QUARTZ_STAIRS : roofStair(b), up);
            if (k >= 1 && k <= 4) col[y - 1] = roofBody(b);
            if (Math.abs(a - zz) == 1) col[y + 1] = SNOW;
        }
        boolean gableSide = b.ridgeX() ? (x < b.x0() || x > b.x1()) : (z < b.z0() || z > b.z1());
        if (k == 0 && !gableSide && Math.floorMod(b.ridgeX() ? x : z, 2) == 0 && Noise.rand01(x, z, SEED + 13) < 0.6 && col[y - 1].isAir())
            col[y - 1] = q < 0.5 ? ICICLE : ICICLE_W;
        boolean gable = foot && (b.ridgeX() ? (x == b.x0() || x == b.x1()) : (z == b.z0() || z == b.z1()));
        if (gable) {
            for (int i = g + b.h() + 1; i < y; i++) col[i] = upper(b);
            int mid = b.ridgeX() ? (b.z0() + b.z1()) / 2 : (b.x0() + b.x1()) / 2;
            if ((b.ridgeX() ? z : x) == mid && y - 3 > g + b.h()) col[y - 3] = PANE;
        }
    }

    /** 湖の側の露台(2 階の家。唐檜の半ブロックと柵、扉の上は開ける)。 */
    private static void balcony(Building b, int x, int z, BlockState[] col, int g) {
        if (b.h() < 9 || b.id().equals("church") || pick(b, 4, 2) != 0) return;
        boolean out = switch (b.door()) {
            case 0 -> z == b.z0() - 1 && x >= b.x0() && x <= b.x1();
            case 1 -> x == b.x1() + 1 && z >= b.z0() && z <= b.z1();
            case 2 -> z == b.z1() + 1 && x >= b.x0() && x <= b.x1();
            default -> x == b.x0() - 1 && z >= b.z0() && z <= b.z1();
        };
        if (!out) return;
        col[g + 4] = SPRUCE_SLAB_TOP;
        if (col[g + 5].isAir()) col[g + 5] = SPRUCE_FENCE;
    }

    private static void features(Building b, int x, int z, BlockState[] col, int g) {
        int cx = (b.x0() + b.x1()) / 2, cz = (b.z0() + b.z1()) / 2;
        int[] dc = b.doorCell();
        // 看板(作り直し 2026-11-19): 店 = 樽、鍛冶屋 = 金床
        if (b.id().equals("shop")) TownDetail.sign(dc, b.door(), x, z, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP), col, g);
        if (b.id().equals("smith")) TownDetail.sign(dc, b.door(), x, z, Blocks.ANVIL.defaultBlockState(), col, g);
        switch (b.id()) {
            case "church" -> {
                // 正面の真ん中の高い塔(白い壁、上に吹き抜けと金の鐘、黒い尖塔)
                int fx = dc[0], fz = dc[1];
                int dx = b.door() % 2 == 0 ? x - fx : 0, dz = b.door() % 2 == 1 ? z - fz : 0;
                int depth = switch (b.door()) {
                    case 0 -> z - b.z0();
                    case 1 -> b.x1() - x;
                    case 2 -> b.z1() - z;
                    default -> x - b.x0();
                };
                int across = b.door() % 2 == 0 ? x - fx : z - fz;
                if (Math.abs(across) <= 1 && depth >= 0 && depth <= 2) {
                    int tt = b.h() + 9;
                    boolean rim = Math.abs(across) == 1 || depth == 0 || depth == 2;
                    for (int y = 1; y <= tt; y++) {
                        boolean open = y >= tt - 2 && y <= tt - 1 && (across == 0 || depth == 1);
                        col[g + y] = !rim || open ? AIR : y == tt ? SMOOTH_QUARTZ : CALCITE;
                    }
                    if (across == 0 && depth == 0) {
                        col[g + 1] = door(Blocks.DARK_OAK_DOOR, facing(b.door()), false);
                        col[g + 2] = door(Blocks.DARK_OAK_DOOR, facing(b.door()), true);
                    }
                    if (across == 0 && depth == 1) {
                        col[g + tt - 1] = CHAIN;
                        col[g + tt - 2] = GOLD;
                    }
                    int r = Math.max(Math.abs(across), Math.abs(depth - 1));
                    int sp0 = g + tt + 1;
                    if (r == 1) for (int i = sp0; i <= sp0 + 2; i++) col[i] = Noise.rand01(x + i, z, SEED + 15) < 0.5 ? SNOW : DEEP_TILES;
                    if (r == 0) {
                        for (int i = sp0; i <= sp0 + 7; i++) col[i] = DEEP_TILES;
                        col[sp0 + 8] = COBBLE_WALL;
                        col[sp0 + 9] = ROD;
                    }
                }
                if (b.foot(x, z) && !(x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1())) {
                    int dep = switch (b.door()) {
                        case 0 -> z - b.z0();
                        case 1 -> b.x1() - x;
                        case 2 -> b.z1() - z;
                        default -> x - b.x0();
                    };
                    int acr = b.door() % 2 == 0 ? x - cx : z - cz;
                    Direction toDoor = facing(b.door());
                    if (dep >= 4 && dep <= (b.door() % 2 == 0 ? b.d() : b.w()) - 3 && Math.abs(acr) >= 2 && Math.floorMod(dep, 2) == 0) col[g + 1] = stair(Blocks.DARK_OAK_STAIRS, toDoor.getOpposite());
                    if (dep == (b.door() % 2 == 0 ? b.d() : b.w()) - 2 && Math.abs(acr) <= 1) {
                        col[g + 1] = SMOOTH_QUARTZ;
                        if (acr == 0) col[g + 2] = LANTERN;
                    }
                }
            }
            case "guild" -> {
                if (x == dc[0] && z == dc[1]) for (int y = 4; y <= 7; y++) col[g + y] = y == 5 ? GOLD : BLUE_WOOL;
            }
            case "smith" -> {
                if (x == b.x0() + 2 && z == b.z0() + 2) {
                    col[g + 1] = LAVA_CAULDRON;
                    for (int y = 2; y <= b.h() + 9; y++) col[g + y] = RED_BRICKS;
                }
                if (x == b.x0() + 4 && z == b.z0() + 2) col[g + 1] = ANVIL;
                if (x == b.x0() + 2 && z == b.z0() + 4) col[g + 1] = WATER_CAULDRON;
            }
            case "shop", "inn" -> {
                boolean out = switch (b.door()) {
                    case 0 -> z == b.z0() - 1 && x >= b.x0() && x <= b.x1();
                    case 1 -> x == b.x1() + 1 && z >= b.z0() && z <= b.z1();
                    case 2 -> z == b.z1() + 1 && x >= b.x0() && x <= b.x1();
                    default -> x == b.x0() - 1 && z >= b.z0() && z <= b.z1();
                };
                boolean atDoor = (b.door() % 2 == 0 ? x == dc[0] : z == dc[1]);
                if (out && !atDoor && b.id().equals("shop")) col[g + 3] = Math.floorMod(x + z, 2) == 0 ? LIGHT_BLUE_WOOL : WHITE_WOOL;
            }
            default -> { }
        }
    }

    /** 墓地: 丸石の低い塀(湖の側の真ん中が入口)、砂利の道、十字と墓石。 */
    private static void cemetery(Building b, int x, int z, BlockState[] col, int g) {
        if (!b.foot(x, z)) return;
        for (int i = g + 1; i <= g + 3; i++) col[i] = AIR;
        boolean rim = x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1();
        int[] dc = b.doorCell();
        if (rim) {
            col[g] = COBBLE;
            if (!(x == dc[0] && z == dc[1])) col[g + 1] = Noise.rand01(x, z, SEED + 18) < 0.4 ? MOSSY_WALL : COBBLE_WALL;
            return;
        }
        boolean path = b.door() % 2 == 0 ? x == dc[0] : z == dc[1];
        col[g] = path ? GRAVEL : Noise.rand01(x, z, SEED + 19) < 0.7 ? SNOW : DIRT;
        if (!path && Math.floorMod(x + z, 2) == 0 && Math.floorMod(b.door() % 2 == 0 ? z : x, 2) == 1) {
            boolean cross = Noise.rand01(x, z, SEED + 20) < 0.4;
            col[g + 1] = cross ? COBBLE_WALL : stairTop(Blocks.COBBLESTONE_STAIRS, facing(b.door()));
            if (cross) col[g + 2] = COBBLE_WALL;
        }
    }

    private static void furnish(Building b, int x, int z, BlockState[] col) {
        int g = b.ground() - WorldShape.MIN_Y;
        TownDetail.Role role = switch (b.id()) {
            case "guild" -> TownDetail.Role.GUILD;
            case "shop" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            case "smith" -> TownDetail.Role.SMITH;
            case "church", "cemetery" -> null;
            default -> Math.floorMod(b.variant() >> 3, 3) == 0 && b.level() == 2 ? TownDetail.Role.SHOP : TownDetail.Role.HOUSE;
        };
        // 作り直し 2026-11-19: 全部の階に家具(上の階は寝室)、奥の角の梯子、灯り
        int[] fl = floors(b), ld = ladderCell(b);
        if (role != null) {
            if (TownDetail.ladder(fl, ld, b.door(), x, z, col, g)) return;
            if (!TownDetail.besideLadder(fl, ld, x, z)) for (int i = 0; i < fl.length; i++) {
                TownDetail.furnish(b.x0() - CX, b.z0() - CZ, b.x1() - CX, b.z1() - CZ, b.door(), i == 0 ? role : TownDetail.Role.BEDROOM, SEED + 50 + i,
                        x - CX, z - CZ, col, g + fl[i]);
                TownDetail.furnishSmall(b.x0(), b.z0(), b.x1(), b.z1(), b.door(), fl.length > 1 ? ld : null, x, z, col, g + fl[i]);
            }
        }
        if (!b.id().equals("cemetery")) TownDetail.hangLights(b.x0(), b.z0(), b.x1(), b.z1(), fl, fl.length > 1 ? ld : null, x, z, col, g);
    }

    /** 床の高さ(地面から)。壁の高さ 9 以上は 2 階(教会は吹き抜け)。 */
    public static int[] floors(Building b) {
        return b.h() >= 9 && !b.id().equals("church") ? new int[] {0, 5} : new int[] {0};
    }

    /** 上の階への梯子(世界の座標。奥の角。家の煙突の角は避ける)。 */
    public static int[] ladderCell(Building b) {
        return TownDetail.backCorner(b.x0(), b.z0(), b.x1(), b.z1(), b.door(), b.x0() + 1, b.z0() + 1);
    }

    // ---- 物(町の中心からの u, v)

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        for (int s : STALLS) {
            int[] c = at(105, s);
            p.add(new TownDetail.Prop(TownDetail.Type.STALL, c[0] - CX, c[1] - CZ, lakeDoor(c[0], c[1]) ^ 2, s + 100));
        }
        int[] well = at(127, 8);
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, well[0] - CX, well[1] - CZ, 0, 1));
        for (Building b : BUILDINGS) {
            if (b.id().equals("guild")) {
                int[] o = b.outsideDoor();
                p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, o[0] - CX + (b.door() % 2 == 0 ? 3 : 0), o[1] - CZ + (b.door() % 2 == 1 ? 3 : 0), b.door(), 2));
            }
        }
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            int x = u + CX, z = v + CZ;
            double r = r(x, z), t = t(x, z);
            if (!land(r, t) || r > OUTER - 3 || street(x, z) || retaining(x, z) || level(r) < 2) return false;
            for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) if (retaining(x + du, z + dv) || level(r(x + du, z + dv)) != level(r)) return false;
            for (Building b : BUILDINGS) {
                if (x >= b.x0() - 2 && x <= b.x1() + 2 && z >= b.z0() - 2 && z <= b.z1() + 2) return false;
                int[] o = b.outsideDoor();
                if (Math.abs(x - o[0]) <= 2 && Math.abs(z - o[1]) <= 2) return false;
            }
            return true;
        };
        TownDetail.fill(p, 90, 5, SEED + 60, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.CRATES, TownDetail.Type.BENCH,
                TownDetail.Type.NET_RACK, TownDetail.Type.FISH_RACK, TownDetail.Type.SHED, TownDetail.Type.WOODPILE, TownDetail.Type.CHOP_BLOCK});
        return p;
    }
}
