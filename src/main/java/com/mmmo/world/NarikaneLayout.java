package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * ノクト湿地の霧の鐘の村ナリカネ(P4。純関数。村割り A「鐘の塔の輪」: 依頼者の決定 2026-11-14)。
 * 真ん中の段の小山に霧の鐘の塔(石の塔、上の鐘の間に銅の大鐘、尖り屋根と灯り)。小山の周りに環の道、その外に家の輪(扉は塔の向き)。
 * 環の道から東西南北へ小径、小径の脇に「導きの鐘」(高い松の柱の上の小さな銅の鐘と灯り)。南に広場(転移地点)、東の小径は街道へ。
 * 霧の中で迷う人と死者の両方を鐘の音で導く村。家は石の 1 階に黒い木組み、急な瓦の屋根(雪山の裾)。
 * 参考: イングランドの鐘の言い伝え(道に迷った人が鐘の音で帰り着き、毎日鳴らす習わしになった)、サウスポートの霧の鐘(高い松の柱の上の鐘と鳴らし手の小屋)。
 * 座標は村の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class NarikaneLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("narikane");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    public static final int R = 42;
    /** 小山(段 3 つ、上は半径 MOUND_TOP)、環の道(半径 RING_IN〜RING_OUT)、南の広場と転移地点。 */
    public static final double MOUND_TOP = 8.5, MOUND = 12, RING_IN = 13, RING_OUT = 15.5;
    public static final int SQ_V0 = 15, SQ_V1 = 21, SQ_U = 6, LODE_U = 3, LODE_V = 18;
    /** 塔(7×7)の高さ: 体、鐘の間、屋根。 */
    public static final int TOWER_BODY = 18, BELFRY = 6;

    private static final int SEED = WorldShape.SEED + 3900;

    public enum Kind { HOUSE, FACILITY }

    public record Building(String id, Kind kind, int u0, int v0, int u1, int v1, int h, int door, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        boolean ring(int u, int v) {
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
    }

    public static final List<Building> BUILDINGS = new ArrayList<>();
    /** 導きの鐘の柱(u, v)。鐘は柱の東隣に吊るす。 */
    public static final List<int[]> GUIDE_BELLS = new ArrayList<>();

    static {
        layout();
    }

    private NarikaneLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    /** 小山の段の高さ(地面からの段数。0 は小山の外)。 */
    public static int mound(int u, int v) {
        double r = Math.hypot(u, v);
        if (r <= MOUND_TOP) return 3;
        if (r <= MOUND_TOP + 1.7) return 2;
        if (r <= MOUND) return 1;
        return 0;
    }

    static boolean ringRoad(int u, int v) {
        double r = Math.hypot(u, v);
        return r >= RING_IN && r <= RING_OUT;
    }

    /** 東西南北の小径(幅 3。環の道から外へ)と、南の小山の段の道。 */
    static boolean path(int u, int v) {
        double r = Math.hypot(u, v);
        if (r < RING_IN - 1) return Math.abs(u) <= 1 && v > 0;
        return Math.abs(u) <= 1 || Math.abs(v) <= 1;
    }

    static boolean square(int u, int v) {
        return Math.abs(u) <= SQ_U && v >= SQ_V0 && v <= SQ_V1;
    }

    // ---- 間取り

    private static void layout() {
        // 導きの鐘: 小径の脇(左右交互)
        for (int r = 20; r <= 38; r += 8) {
            GUIDE_BELLS.add(new int[] {3, -r});
            GUIDE_BELLS.add(new int[] {-3, r + 4});
            GUIDE_BELLS.add(new int[] {r, 3});
            GUIDE_BELLS.add(new int[] {-r, -3});
        }
        String[] names = {"ringer", "shop", "inn"};
        // 作り直し 2026-11-19: 前の所は環の道・小径・導きの鐘に近くて 3 つとも置けていなかった(鐘守と商人が外に立っていた)ので、置ける所へずらす
        int[][] fixed = {{-11, 21, 6, 6}, {13, 21, 7, 6}, {-25, -9, 8, 7}};
        for (int i = 0; i < fixed.length; i++) {
            int[] f = fixed[i];
            int u0 = f[0] - f[2] / 2, v0 = f[1] - f[3] / 2;
            Building b = new Building(names[i], Kind.FACILITY, u0, v0, u0 + f[2] - 1, v0 + f[3] - 1, i == 2 ? 6 : 5, doorToward(f[0], f[1]), Noise.hash(i, 9, SEED));
            if (fits(b)) BUILDINGS.add(b);
        }
        int n = 0;
        for (double rad : new double[] {22, 31}) {
            int count = rad < 25 ? 12 : 16;
            for (int k = 0; k < count; k++) {
                double a = (k + (rad < 25 ? 0.5 : 0)) * Math.PI * 2 / count;
                int cu = (int) Math.round(Math.cos(a) * rad), cv = (int) Math.round(Math.sin(a) * rad);
                int h = Noise.hash(cu, cv, SEED + 3);
                int w = 5 + Math.floorMod(h, 3), d = 5 + Math.floorMod(h >> 2, 2);
                int u0 = cu - w / 2, v0 = cv - d / 2;
                Building b = new Building("house_" + n, Kind.HOUSE, u0, v0, u0 + w - 1, v0 + d - 1, 4 + Math.floorMod(h >> 5, 2), doorToward(cu, cv), h);
                if (fits(b)) {
                    BUILDINGS.add(b);
                    n++;
                }
            }
        }
    }

    /** 塔の向きの扉(中心への向きの大きい方の軸)。 */
    private static int doorToward(int u, int v) {
        if (Math.abs(u) > Math.abs(v)) return u > 0 ? 3 : 1;
        return v > 0 ? 0 : 2;
    }

    private static boolean fits(Building b) {
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) {
            double r = Math.hypot(u, v);
            if (r > R - 5 || r < RING_OUT + 1 || path(u, v) || square(u, v)) return false;
            for (int[] gb : GUIDE_BELLS) if (Math.abs(u - gb[0]) <= 2 && Math.abs(v - gb[1]) <= 1) return false;
        }
        for (Building o : BUILDINGS) {
            if (b.u0() - 2 <= o.u1() && b.u1() + 2 >= o.u0() && b.v0() - 2 <= o.v1() && b.v1() + 2 >= o.v0()) return false;
        }
        return true;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), BRICKS = of(Blocks.STONE_BRICKS),
            CRACKED = of(Blocks.CRACKED_STONE_BRICKS), COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), DEEP_COBBLE = of(Blocks.COBBLED_DEEPSLATE),
            ANDESITE = of(Blocks.POLISHED_ANDESITE), GRAVEL = of(Blocks.GRAVEL), GRASS = of(Blocks.GRASS_BLOCK), MOSS = of(Blocks.MOSS_BLOCK),
            COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL), DARK_LOG = of(Blocks.DARK_OAK_LOG), SPRUCE_LOG = of(Blocks.SPRUCE_LOG),
            DARK_PLANKS = of(Blocks.DARK_OAK_PLANKS), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), WHITE_TERRA = of(Blocks.WHITE_TERRACOTTA), CALCITE = of(Blocks.CALCITE),
            GLASS = of(Blocks.GLASS), FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN), SOUL_LANTERN = of(Blocks.SOUL_LANTERN),
            HANG = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), SOUL_HANG = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LODESTONE = of(Blocks.LODESTONE), DEEP_TILES = of(Blocks.DEEPSLATE_TILES), BELL_METAL = of(Blocks.WEATHERED_CUT_COPPER), BELL_DARK = of(Blocks.OXIDIZED_CUT_COPPER),
            ROD = of(Blocks.LIGHTNING_ROD), CHAIN = of(Blocks.CHAIN), SHORT_GRASS = of(Blocks.SHORT_GRASS), FERN = of(Blocks.FERN), SNOW = of(Blocks.SNOW),
            SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
            DEEP_SLAB = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    private static final BlockState[] STONES = {COBBLE, MOSSY_COBBLE, BRICKS, DEEP_COBBLE, ANDESITE};
    private static final BlockState[] INFILL = {WHITE_TERRA, CALCITE, SPRUCE_PLANKS, WHITE_TERRA};

    public static final List<Block> BLOCKS = List.of(Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE, Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_ANDESITE, Blocks.GRAVEL, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.WHITE_TERRACOTTA, Blocks.CALCITE, Blocks.GLASS,
            Blocks.SPRUCE_FENCE, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.LODESTONE, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB,
            Blocks.WEATHERED_CUT_COPPER, Blocks.WEATHERED_CUT_COPPER_STAIRS, Blocks.OXIDIZED_CUT_COPPER, Blocks.LIGHTNING_ROD, Blocks.CHAIN, Blocks.SHORT_GRASS,
            Blocks.FERN, Blocks.SNOW, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.STONE_BRICK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR);

    private static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }

    private static Direction dir(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 44); i++) col[i] = AIR;
        ground(x, z, u, v, col, g);
        int m = mound(u, v);
        if (m > 0) {
            moundColumn(x, z, u, v, m, col, g);
            return;
        }
        if (u == LODE_U && v == LODE_V) {
            col[g + 1] = LODESTONE;
            return;
        }
        boolean inside = false;
        for (Building b : BUILDINGS) if (b.ring(u, v)) house(b, u, v, col, g);
        for (Building b : BUILDINGS) if (b.ring(u, v)) signFor(b, u, v, col, g);
        for (Building b : BUILDINGS) {
            if (!b.foot(u, v)) continue;
            inside = true;
            if (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1()) continue;
            TownDetail.furnish(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), role(b), SEED + 50, u, v, col, g);
            TownDetail.furnishSmall(b.u0(), b.v0(), b.u1(), b.v1(), b.door(), null, u, v, col, g);   // 作り直し 2026-11-19: 足しと灯り
            TownDetail.hangLights(b.u0(), b.v0(), b.u1(), b.v1(), new int[] {0}, null, u, v, col, g);
        }
        if (inside) return;
        for (Building b : BUILDINGS) if (b.ring(u, v)) return;
        if (guideBell(u, v, col, g)) return;
        if (ringRoad(u, v) && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(v, u))), 30) == 0 && Math.hypot(u, v) > RING_OUT - 0.6) {
            col[g + 1] = FENCE;
            col[g + 2] = FENCE;
            col[g + 3] = SOUL_LANTERN;
            return;
        }
        if (!path(u, v) && !ringRoad(u, v) && !square(u, v)) Detail.PROPS.draw(u, v, col, g);
    }

    private static TownDetail.Role role(Building b) {
        return switch (b.id()) {
            case "shop" -> TownDetail.Role.SHOP;
            case "inn" -> TownDetail.Role.INN;
            default -> TownDetail.Role.HOUSE;
        };
    }

    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.NOTICE, -4, SQ_V1 - 1, 0, 1));
        p.add(new TownDetail.Prop(TownDetail.Type.WELL, 5, SQ_V0 + 1, 0, 2));
        TownDetail.Type[] kinds = {TownDetail.Type.WOODPILE, TownDetail.Type.LAUNDRY, TownDetail.Type.GARDEN, TownDetail.Type.SHED, TownDetail.Type.HAYSTACK,
                TownDetail.Type.STONE_LANTERN, TownDetail.Type.FLOWERS};
        TownDetail.fill(p, R - 6, 6, SEED + 63, NarikaneLayout::free, kinds);
        return p;
    }

    private static boolean free(int u, int v) {
        double r = Math.hypot(u, v);
        if (r > R - 6 || r < RING_OUT + 1 || path(u, v) || square(u, v)) return false;
        for (Building b : BUILDINGS) if (u >= b.u0() - 2 && u <= b.u1() + 2 && v >= b.v0() - 2 && v <= b.v1() + 2) return false;
        for (int[] gb : GUIDE_BELLS) if (Math.abs(u - gb[0]) <= 2 && Math.abs(v - gb[1]) <= 2) return false;
        return true;
    }

    private static void ground(int x, int z, int u, int v, BlockState[] col, int g) {
        if (square(u, v)) {
            boolean edge = Math.abs(u) == SQ_U || v == SQ_V0 || v == SQ_V1;
            col[g] = edge ? MOSSY_BRICKS : Math.floorMod(u + v, 2) == 0 ? BRICKS : ANDESITE;
            return;
        }
        if (ringRoad(u, v) || path(u, v)) {
            double q = Noise.rand01(x, z, SEED + 20);
            col[g] = q < 0.55 ? GRAVEL : q < 0.85 ? TownDetail.path(x, z, SEED + 21) : COBBLE;
            return;
        }
        double q = Noise.fbm(x / 6.0, z / 6.0, 2, SEED + 22);
        col[g] = q < 0.3 ? MOSS : q < 0.45 ? PODZOL : q < 0.85 ? GRASS : COARSE;
        // 北の縁(雪山の裾)は薄く雪
        if (v < -30 && Noise.rand01(x, z, SEED + 23) < (-v - 30) / 15.0) col[g + 1] = SNOW;
        else if (Noise.rand01(x, z, SEED + 24) < 0.08) col[g + 1] = Noise.rand01(z, x, SEED + 25) < 0.5 ? FERN : SHORT_GRASS;
    }

    /** 段の小山: 石積みの縁、上は苔と草、南に段の道、上に鐘の塔。 */
    private static void moundColumn(int x, int z, int u, int v, int m, BlockState[] col, int g) {
        int top = g + m;
        for (int i = g; i < top; i++) col[i] = Noise.rand01(x, z * 3 + i, SEED + 30) < 0.3 ? MOSSY_BRICKS : BRICKS;
        boolean rim = mound(u + 1, v) < m || mound(u - 1, v) < m || mound(u, v + 1) < m || mound(u, v - 1) < m;
        col[top] = rim ? MOSSY_COBBLE : Noise.rand01(x, z, SEED + 31) < 0.4 ? MOSS : GRASS;
        if (Math.abs(u) <= 1 && v > 0) {
            // 南の段の道(上る向きは北)
            col[top] = rim ? stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, false) : GRAVEL;
            if (rim) col[top - 1] = BRICKS;
        }
        tower(u, v, col, g + 3);
    }

    /** 霧の鐘の塔(7×7): 石の体(南に扉、細い窓)、上に開いた鐘の間と銅の大鐘(軛の梁から吊るし、舌は避雷針)、尖り屋根と灯り。 */
    private static void tower(int u, int v, BlockState[] col, int base) {
        int du = Math.abs(u), dv = Math.abs(v);
        if (du > 3 || dv > 3) return;
        boolean wall = du == 3 || dv == 3, corner = du == 3 && dv == 3;
        int body = base + TOWER_BODY, bel = body + BELFRY;
        for (int i = base + 1; i <= body; i++) {
            int k = i - base;
            if (!wall) col[i] = k == TOWER_BODY ? DARK_PLANKS : AIR;
            else if (u == 0 && v == 3 && k <= 2) col[i] = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                    .setValue(DoorBlock.HALF, k == 2 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
            else if (corner) col[i] = k % 4 == 0 ? ANDESITE : MOSSY_BRICKS;
            else if ((du == 0 || dv == 0) && (k == 7 || k == 8 || k == 13 || k == 14)) col[i] = GLASS;
            else col[i] = Noise.rand01(u * 3 + k, v, SEED + 40) < 0.15 ? CRACKED : BRICKS;
        }
        if (u == 0 && v == 3) col[base + 3] = HANG;
        // 鐘の間: 四隅の柱、腰の手すり、軒の帯
        for (int i = body + 1; i <= bel; i++) {
            int k = i - body;
            if (corner) col[i] = MOSSY_BRICKS;
            else if (wall) col[i] = k == 1 ? stair(Blocks.STONE_BRICK_STAIRS, du == 3 ? (u < 0 ? Direction.EAST : Direction.WEST) : (v < 0 ? Direction.SOUTH : Direction.NORTH), false)
                    : k == BELFRY ? BRICKS : AIR;
            else col[i] = AIR;
        }
        // 大鐘(真ん中の 3×3): 上 = 軛の梁と鎖、鐘の頭、裾は広がる、舌
        if (du <= 2 && dv == 0) col[bel - 1] = axis(DARK_LOG, Direction.Axis.X);
        if (du <= 1 && dv <= 1) {
            if (du == 0 && dv == 0) {
                col[bel - 2] = CHAIN;
                col[bel - 3] = BELL_METAL;
                col[bel - 5] = ROD;
            }
            if (du + dv > 0) col[bel - 4] = du == 1 && dv == 1 ? BELL_DARK : BELL_METAL;
            else col[bel - 4] = BELL_METAL;
        }
        // 尖り屋根(四角錐、2 段ずつ)と灯り
        int e = 4 - Math.max(du, dv), ry = bel + 1 + e * 2;
        if (Math.max(du, dv) == 4) return;
        for (int i = bel + 1; i < ry; i++) col[i] = DEEP_TILES;
        col[ry] = du == 0 && dv == 0 ? DEEP_TILES : stair(Blocks.DEEPSLATE_TILE_STAIRS, du >= dv ? (u < 0 ? Direction.EAST : Direction.WEST) : (v < 0 ? Direction.SOUTH : Direction.NORTH), false);
        if (du == 0 && dv == 0) {
            col[ry + 1] = FENCE;
            col[ry + 2] = SOUL_LANTERN;
        }
        if (wall && !corner) col[bel + 1] = stair(Blocks.DEEPSLATE_TILE_STAIRS, du == 3 ? (u < 0 ? Direction.EAST : Direction.WEST) : (v < 0 ? Direction.SOUTH : Direction.NORTH), false);
    }

    /** 導きの鐘: 高い松の柱、上に板の笠と腕、腕から鎖で小さな銅の鐘、柱に灯り。 */
    private static boolean guideBell(int u, int v, BlockState[] col, int g) {
        for (int[] gb : GUIDE_BELLS) {
            if (u == gb[0] && v == gb[1]) {
                for (int i = g + 1; i <= g + 6; i++) col[i] = SPRUCE_LOG;
                col[g + 7] = SPRUCE_SLAB;
                return true;
            }
            if (u == gb[0] + 1 && v == gb[1]) {
                col[g + 6] = axis(SPRUCE_LOG, Direction.Axis.X);
                col[g + 5] = CHAIN;
                col[g + 4] = BELL_METAL;
                col[g + 3] = ROD;
                return true;
            }
            if (u == gb[0] - 1 && v == gb[1]) {
                col[g + 4] = SOUL_HANG;
                col[g + 5] = SPRUCE_SLAB;
                return true;
            }
        }
        return false;
    }

    // ---- 家

    private static int pick(Building b, int shift, int n) {
        return Math.floorMod(b.variant() >> shift, n);
    }

    /** 家: 石の 1 階(腰 2 段)に黒い木組みと漆喰、急な瓦の切妻(1 列で 2 段)、扉の脇の灯り。 */
    private static void house(Building b, int u, int v, BlockState[] col, int g) {
        boolean foot = b.foot(u, v);
        boolean edge = foot && (u == b.u0() || u == b.u1() || v == b.v0() || v == b.v1());
        boolean corner = (u == b.u0() || u == b.u1()) && (v == b.v0() || v == b.v1());
        int along = (v == b.v0() || v == b.v1()) ? u - b.u0() : v - b.v0();
        BlockState stone = STONES[pick(b, 3, STONES.length)], infill = INFILL[pick(b, 6, INFILL.length)];
        int[] dc = b.doorCell();
        int top = g + b.h();
        if (foot) {
            col[g] = edge ? stone : SPRUCE_PLANKS;
            if (edge) for (int y = 1; y <= b.h(); y++) {
                BlockState s;
                if (u == dc[0] && v == dc[1] && y <= 2) s = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, dir(b.door()))
                        .setValue(DoorBlock.HALF, y == 2 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                else if (y <= 2) s = corner ? MOSSY_COBBLE : stone;
                else if (corner || Math.floorMod(along, 3) == 0) s = DARK_LOG;
                else if (y == b.h()) s = axis(DARK_LOG, (v == b.v0() || v == b.v1()) ? Direction.Axis.X : Direction.Axis.Z);
                else if (y == 3 && Math.floorMod(along, 3) != 0) s = GLASS;
                else s = infill;
                col[g + y] = s;
            }
        } else {
            int fu = dc[0] + (b.door() == 1 ? 1 : b.door() == 3 ? -1 : 0), fv = dc[1] + (b.door() == 2 ? 1 : b.door() == 0 ? -1 : 0);
            int su = fu + (b.door() % 2 == 0 ? 2 : 0), sv = fv + (b.door() % 2 == 1 ? 2 : 0);
            if (u == su && v == sv) {
                col[g + 1] = FENCE;
                col[g + 2] = LANTERN;
            }
        }
        // 切妻(棟は扉の面に平行)
        boolean ru = b.door() % 2 == 0;
        int c = ru ? v : u, c0 = (ru ? b.v0() : b.u0()) - 1, c1 = (ru ? b.v1() : b.u1()) + 1, a = ru ? u : v, a0 = ru ? b.u0() : b.v0(), a1 = ru ? b.u1() : b.v1();
        if (c < c0 || c > c1 || a < a0 - 1 || a > a1 + 1) return;
        int e = Math.min(c - c0, c1 - c), w = c1 - c0 + 1, y = top + e * 2;
        if (w % 2 == 1 && e == w / 2) {
            col[y] = DEEP_TILES;
            col[y - 1] = DEEP_TILES;
            col[y + 1] = DEEP_SLAB;
        } else {
            col[y] = stair(Blocks.DEEPSLATE_TILE_STAIRS, ru ? (c - c0 < c1 - c ? Direction.SOUTH : Direction.NORTH) : (c - c0 < c1 - c ? Direction.EAST : Direction.WEST), false);
            col[y - 1] = DEEP_TILES;
        }
        if (foot && (a == a0 || a == a1)) for (int i = top + 1; i < y - 1; i++) col[i] = infill;
    }

    /** 施設の吊り看板(作り直し 2026-11-19): 店 = 樽、鍛冶屋 = 金床、宿 = 飼い葉。 */
    private static void signFor(Building b, int u, int v, BlockState[] col, int g) {
        BlockState s = switch (b.id()) {
            case "shop", "general", "apothecary" -> net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP);
            case "smith" -> net.minecraft.world.level.block.Blocks.ANVIL.defaultBlockState();
            case "inn" -> net.minecraft.world.level.block.Blocks.HAY_BLOCK.defaultBlockState();
            default -> null;
        };
        if (s != null) TownDetail.sign(TownDetail.doorCell(b.u0(), b.v0(), b.u1(), b.v1(), b.door()), b.door(), u, v, s, col, g);
    }
}
