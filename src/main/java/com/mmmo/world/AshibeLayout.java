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
 * エルダ大森林の池の高床の村アシベ(P4。純関数。配置 A「池に浮かぶ村」: 依頼者の決定 2026-11-12)。
 * 村の大半が丸い池。池の上に十字の板の通り(岸の高さ)、真ん中に東屋の台。高床の家は池の上で、扉は東西の通りを向き、短い板道でつなぐ。
 * 西の岸に広場(転移地点)と店・宿。北と南の岸から釣りの桟橋、岸に葦、池に睡蓮と筏。
 * 作り直し(依頼者の指示 2026-11-18): 家・店・宿は tools/gen_elda_villages.py が書く型({@link #PLAN}。置き場所は {@link #BUILDINGS} のまま)。
 * 座標は村の中心からの (u, v)。北 = −v。岸の地面の高さは G、水面は G − 1。
 */
public final class AshibeLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("ashibe");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、池(中心 u と横・縦の半径)、真ん中の台の半径、広場(中心 u と半径)。 */
    public static final int R = 44, POND_U = 4, PLATFORM_R = 6, PLAZA_U = -31, PLAZA_R = 6;
    public static final double POND_RX = 28, POND_RZ = 24;
    /** 家の壁の高さ。 */
    public static final int HOUSE_H = 4;

    private static final int SEED = WorldShape.SEED + 1600;

    /** 建物(中心・半幅 u・奥行き・扉の向き・池の上か・材の乱数)。家は扉の面が東西の通りの側。 */
    public record Building(String id, int u0, int v0, int u1, int v1, int door, boolean stilt, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean roof(int u, int v) {
            return u >= u0 - 1 && u <= u1 + 1 && v >= v0 - 1 && v <= v1 + 1;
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
    }

    public static final List<Building> BUILDINGS = buildings();

    /** 家・店・宿の型(作り直し 2026-11-18: tools/gen_elda_villages.py が書く ashibe_*.stamp と ashibe.json)。 */
    public static final TownPlan PLAN = new TownPlan("ashibe", CX, CZ, G);

    private AshibeLayout() {}

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 岸の店と宿(広場を向く)
        b.add(new Building("shop", -36, -18, -29, -12, 2, false, Noise.hash(1, 0, SEED)));
        b.add(new Building("inn", -37, 11, -28, 18, 0, false, Noise.hash(2, 0, SEED)));
        // 池の上の高床の家(北の列は扉が南、南の列は扉が北)
        // 後ろの 2 軒は村の作り込みで足した東の岸寄りの家(依頼者の決定 2026-11-13)
        int[][] spots = {{14, -11}, {14, 11}, {-6, -11}, {-6, 11}, {24, -12}, {24, 12}, {-16, -9}, {-16, 9}, {33, -8}, {33, 8}};
        int n = 0;
        for (int[] s : spots) {
            boolean north = s[1] < 0;
            int v0 = north ? s[1] - 3 : s[1] - 2, v1 = north ? s[1] + 2 : s[1] + 3;
            b.add(new Building("house_" + n, s[0] - 3, v0, s[0] + 3, v1, north ? 2 : 0, true, Noise.hash(s[0], s[1], SEED + 1)));
            n++;
        }
        return List.copyOf(b);
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 形

    /** 池の形の値(1 未満が水)。縁は雑音で出入りする。 */
    public static double pond(int u, int v) {
        double du = (u - POND_U) / POND_RX, dv = v / POND_RZ;
        return du * du + dv * dv + 0.10 * (Noise.fbm(u / 9.0, v / 9.0, 2, SEED + 2) - 0.5);
    }

    /** 板の通り(十字。池の上と岸の帯)、真ん中の台、家への板道、釣りの桟橋。 */
    public static boolean deck(int u, int v) {
        double p = pond(u, v);
        if (p >= 1.15) return false;
        if (Math.abs(v) <= 1 || Math.abs(u - POND_U) <= 1) return true;
        if (Math.hypot(u - POND_U, v) <= PLATFORM_R) return true;
        for (Building b : BUILDINGS) {
            if (!b.stilt()) continue;
            int mu = (b.u0() + b.u1()) / 2;
            boolean north = b.door() == 2;
            if (Math.abs(u - mu) <= 1 && (north ? v > b.v1() && v < 0 : v < b.v0() && v > 0)) return true;
        }
        for (int[] pier : PIERS) if (Math.abs(u - pier[0]) == 0 && (pier[1] < 0 ? v >= pier[1] && v <= pier[2] : v <= pier[1] && v >= pier[2])) return true;
        return false;
    }

    /** 釣りの桟橋(u と、岸側の v・先の v)。 */
    private static final int[][] PIERS = {{-14, -26, -17}, {-14, 26, 17}, {20, -26, -16}};

    /** 筏(中心)。 */
    private static final int[][] RAFTS = {{-11, -18}, {-11, 18}, {16, -20}};

    /** 小舟(中心。長さは v に沿う 5、幅 3)。桟橋の近くの、深い水の上の空いた所(狙いの点から一番近い所)。 */
    public static final int[][] BOATS = boats(new int[][] {{-10, -16}, {-10, 16}, {8, 19}});

    private static int[][] boats(int[][] aims) {
        int[][] out = new int[aims.length][];
        for (int n = 0; n < aims.length; n++) {
            int[] best = null;
            double bd = 1e9;
            for (int cu = aims[n][0] - 14; cu <= aims[n][0] + 14; cu++) for (int cv = aims[n][1] - 14; cv <= aims[n][1] + 14; cv++) {
                double dd = Math.hypot(cu - aims[n][0], cv - aims[n][1]);
                if (dd >= bd || !boatFits(cu, cv)) continue;
                best = new int[] {cu, cv};
                bd = dd;
            }
            out[n] = best;
        }
        return java.util.Arrays.stream(out).filter(java.util.Objects::nonNull).toArray(int[][]::new);
    }

    /** 小舟の周り 1 マスまでが水で、通り・家・筏から離れている。 */
    private static boolean boatFits(int cu, int cv) {
        for (int du = -2; du <= 2; du++) for (int dv = -3; dv <= 3; dv++) {
            int u = cu + du, v = cv + dv;
            if (pond(u, v) >= 1.0 || deck(u, v)) return false;
            for (Building b : BUILDINGS) if (u >= b.u0() - 1 && u <= b.u1() + 1 && v >= b.v0() - 1 && v <= b.v1() + 1) return false;
            for (int[] r : RAFTS) if (Math.abs(u - r[0]) <= 2 && Math.abs(v - r[1]) <= 3) return false;
        }
        return true;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), PATH = of(Blocks.DIRT_PATH),
            MUD = of(Blocks.MUD), CLAY = of(Blocks.CLAY), SAND = of(Blocks.SAND), GRAVEL = of(Blocks.GRAVEL), WATER = of(Blocks.WATER),
            COBBLE = of(Blocks.MOSSY_COBBLESTONE), PACKED = of(Blocks.PACKED_MUD), SPRUCE = of(Blocks.SPRUCE_PLANKS), OAK = of(Blocks.OAK_PLANKS),
            BIRCH = of(Blocks.BIRCH_PLANKS), MANGROVE = of(Blocks.MANGROVE_PLANKS), SPRUCE_LOG = of(Blocks.SPRUCE_LOG), STRIPPED = of(Blocks.STRIPPED_SPRUCE_LOG),
            OAK_LOG = of(Blocks.OAK_LOG), MANGROVE_LOG = of(Blocks.MANGROVE_LOG), HAY = of(Blocks.HAY_BLOCK), GLASS = of(Blocks.GLASS),
            FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            LODESTONE = of(Blocks.LODESTONE), CANE = of(Blocks.SUGAR_CANE), LILY_PAD = of(Blocks.LILY_PAD), SHORT_GRASS = of(Blocks.SHORT_GRASS),
            FERN = of(Blocks.FERN), BLUE_ORCHID = of(Blocks.BLUE_ORCHID), AZURE = of(Blocks.AZURE_BLUET), BARREL_LIKE = of(Blocks.COMPOSTER),
            DARK = of(Blocks.DARK_OAK_PLANKS), MOSS = of(Blocks.MOSS_BLOCK);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.MUD, Blocks.CLAY, Blocks.SAND, Blocks.GRAVEL,
            Blocks.WATER, Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS, Blocks.MANGROVE_PLANKS,
            Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.OAK_LOG, Blocks.MANGROVE_LOG, Blocks.HAY_BLOCK, Blocks.GLASS, Blocks.SPRUCE_FENCE,
            Blocks.LANTERN, Blocks.LODESTONE, Blocks.SUGAR_CANE, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_SLAB, Blocks.LILY_PAD, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.BLUE_ORCHID, Blocks.AZURE_BLUET,
            Blocks.COMPOSTER, Blocks.DARK_OAK_PLANKS, Blocks.MOSS_BLOCK, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.MANGROVE_STAIRS,
            Blocks.SPRUCE_DOOR, Blocks.OAK_DOOR, Blocks.BIRCH_DOOR, Blocks.MANGROVE_DOOR);

    private static BlockState door(Block block, Direction facing, boolean upper) {
        return block.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    private static Direction facing(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double p = pond(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + 16); i++) col[i] = AIR;
        boolean water = p < 1;
        if (water) {
            // 水(水面は岸の 1 つ下)と泥の底
            col[g - 4] = q < 0.5 ? MUD : CLAY;
            for (int i = g - 3; i <= g - 1; i++) col[i] = WATER;
            col[g] = AIR;
            if (Noise.rand01(u * 5, v * 3, SEED + 6) < 0.06) col[g] = LILY_PAD;
        } else if (p < 1.12) {
            // 岸(砂と泥と葦)
            col[g] = q < 0.4 ? SAND : q < 0.7 ? MUD : GRAVEL;
            if (Noise.rand01(u * 3, v * 7, SEED + 7) < 0.3 && !deck(u, v)) {
                int hgt = 2 + Math.floorMod(Noise.hash(u, v, SEED + 8), 2);
                col[g] = SAND;
                for (int i = g + 1; i <= g + hgt; i++) col[i] = CANE;
            }
        } else {
            ground(u, v, q, col, g);
        }
        if (deck(u, v)) deckCol(u, v, water, col, g);
        rafts(u, v, col, g);
        boats(u, v, col, g);
        if (!water && p >= 1.15 && !deck(u, v)) Detail.PROPS.draw(u, v, col, g);
        PLAN.apply(x, z, col);
        gazebo(u, v, col, g);
        if (u == PLAZA_U && v == 0) col[g + 1] = LODESTONE;
    }

    private static void ground(int u, int v, double q, BlockState[] col, int g) {
        double r = Math.hypot(u - PLAZA_U, v);
        if (r <= PLAZA_R) {
            col[g] = q < 0.4 ? COBBLE : PACKED;
            if (Math.abs(Math.abs(u - PLAZA_U) - 4) == 0 && Math.abs(v) == 4) {
                col[g + 1] = FENCE;
                col[g + 2] = FENCE;
                col[g + 3] = LANTERN;
            }
            return;
        }
        // 道: 広場 ↔ 西の通り、広場 ↔ 店と宿、東の通り ↔ 東の入口
        boolean path = Math.abs(v) <= 1 || (Math.abs(u - (PLAZA_U - 1)) <= 1 && Math.abs(v) <= 12);
        col[g] = path ? (q < 0.3 ? GRAVEL : PATH) : q < 0.6 ? GRASS : q < 0.8 ? MOSS : DIRT;
        if (!path) {
            double f = Noise.rand01(u * 3, v * 5, SEED + 4);
            if (f < 0.10) col[g + 1] = SHORT_GRASS;
            else if (f < 0.14) col[g + 1] = FERN;
            else if (f < 0.16) col[g + 1] = BLUE_ORCHID;
            else if (f < 0.18) col[g + 1] = AZURE;
        }
    }

    /** 板の通り(岸の高さ)。水の上は 4 つごとに杭、杭の上に灯り。 */
    private static void deckCol(int u, int v, boolean water, BlockState[] col, int g) {
        col[g] = SPRUCE;
        for (int i = g + 1; i <= g + 3; i++) col[i] = AIR;
        boolean edgeV = Math.abs(v) == 1 && Math.abs(u - POND_U) > 1, edgeU = Math.abs(u - POND_U) == 1 && Math.abs(v) > 1;
        if (water && (edgeV && Math.floorMod(u, 4) == 0 || edgeU && Math.floorMod(v, 4) == 0)) {
            for (int i = g - 4; i < g; i++) col[i] = SPRUCE_LOG;
        }
        // 桟橋の先の灯り
        for (int[] pier : PIERS) {
            if (u == pier[0] && v == pier[2]) {
                col[g + 1] = FENCE;
                col[g + 2] = LANTERN;
            }
        }
    }

    private static void rafts(int u, int v, BlockState[] col, int g) {
        for (int[] r : RAFTS) {
            int du = u - r[0], dv = v - r[1];
            if (Math.abs(du) > 1 || Math.abs(dv) > 2 || pond(u, v) >= 1 || deck(u, v)) continue;
            col[g - 1] = STRIPPED.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
            col[g] = AIR;
            if (du == 0 && dv == 0) col[g] = BARREL_LIKE;
        }
    }

    /** 小舟(縁は板、中は低い床、舳先と艫は細い。水面に浮かべる)。 */
    private static void boats(int u, int v, BlockState[] col, int g) {
        for (int[] b : BOATS) {
            int du = u - b[0], dv = v - b[1];
            if (Math.abs(du) > 1 || Math.abs(dv) > 2 || pond(u, v) >= 1 || deck(u, v)) continue;
            if (Math.abs(du) == 1 && Math.abs(dv) == 2) continue;          // 角を落とす
            boolean rim = Math.abs(du) == 1 || Math.abs(dv) == 2;
            col[g - 1] = rim ? SPRUCE : Blocks.SPRUCE_SLAB.defaultBlockState();
            col[g] = AIR;
            if (rim && Math.abs(dv) == 2) col[g] = Blocks.SPRUCE_TRAPDOOR.defaultBlockState();
            if (!rim && dv == 1) col[g - 1] = BARREL_LIKE;                // 漁の籠
        }
    }

    /** 物の置き場(登録の後に初めて作る)。 */
    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    /** 岸に網の干し場・魚の干し棚・石の灯籠。桟橋の付け根に灯籠。 */
    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        for (int[] pier : PIERS) p.add(new TownDetail.Prop(TownDetail.Type.STONE_LANTERN, pier[0] + 2, pier[1] + (pier[1] < 0 ? -1 : 1), 0, pier[0]));
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            double r = Math.hypot(u, v);
            if (r > R - 3 || pond(u, v) < 1.2 || deck(u, v)) return false;
            if (Math.abs(v) <= 2 || Math.abs(u - (PLAZA_U - 1)) <= 2 && Math.abs(v) <= 13) return false;   // 道
            if (Math.hypot(u - PLAZA_U, v) <= PLAZA_R + 2) return false;
            for (Building b : BUILDINGS) if (u >= b.u0() - 3 && u <= b.u1() + 3 && v >= b.v0() - 3 && v <= b.v1() + 3) return false;
            return true;
        };
        TownDetail.fill(p, R - 3, 6, SEED + 40, free, new TownDetail.Type[] {TownDetail.Type.NET_RACK, TownDetail.Type.FISH_RACK, TownDetail.Type.STONE_LANTERN,
                TownDetail.Type.WOODPILE, TownDetail.Type.FLOWERS, TownDetail.Type.CRATES, TownDetail.Type.BENCH});
        return p;
    }

    /** 真ん中の東屋(4 本の柱と四方から上がる屋根、吊り灯)。 */
    private static void gazebo(int u, int v, BlockState[] col, int g) {
        int du = u - POND_U, dv = v;
        int ring = Math.max(Math.abs(du), Math.abs(dv));
        if (ring > 5) return;
        if (Math.abs(du) == 4 && Math.abs(dv) == 4) for (int i = g + 1; i <= g + 4; i++) col[i] = MANGROVE_LOG;
        if (du == 0 && dv == 0) col[g + 4] = HANGING;
        Direction up = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? Direction.WEST : Direction.EAST) : (dv > 0 ? Direction.NORTH : Direction.SOUTH);
        int y = g + 5 + (5 - ring) / 2;
        if (ring == 0) col[g + 8] = MANGROVE;
        else col[y] = stair(Blocks.MANGROVE_STAIRS, up);
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
