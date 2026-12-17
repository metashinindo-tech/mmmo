package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * エルダ大森林の炭焼きの野営地スミカ(P4。純関数。配置 A「森の空き地の窯」: 依頼者の決定 2026-11-12)。
 * 深い森を丸く伐り開いた空き地。土をかぶせたドームの炭窯 3 基(北 = 煙を上げて焼いている窯、西 = 薪を積んで土をかぶせている途中の窯、
 * 東 = 焼き終えて崩した黒い炭の山)。窯の周りは黒ずんだ地面と薪の山。芝をかぶせた円錐の小屋 6 つが、扉(口)を近い窯へ向けて囲む。
 * 真ん中に焚き火と転移地点、南の入口の道の両側に丸太小屋の店と宿。空き地の縁は伐り株、外周は森。
 * 作り直し(依頼者の指示 2026-11-18): 円錐の小屋と店・宿は tools/gen_elda_villages.py が書く型({@link #PLAN}。置き場所は {@link #HUTS}・{@link #BUILDINGS} のまま)。
 * 座標は野営地の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class SumikaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("sumika");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、空き地の半径(縁は雑音で出入り)、広場の半径、転移地点(広場の南寄り)。 */
    public static final int R = 44, CLEAR_R = 35, PLAZA_R = 7, LODE_V = 4;
    /** 窯の半径(土のドーム)と、周りの黒ずんだ地面の半径。 */
    public static final double KILN_R = 5.5, SCORCH_R = 8.5;
    /** 円錐の小屋の裾の半径と高さ。 */
    public static final double HUT_R = 3.5;
    public static final int HUT_H = 5;

    private static final int SEED = WorldShape.SEED + 1700;

    /** 窯の状態: 焼いている(煙)・積んでいる途中・焼き終えて崩した。 */
    public enum KilnState { BURNING, BUILDING, OPENED }

    public record Kiln(int u, int v, KilnState state) {}

    public static final List<Kiln> KILNS = List.of(new Kiln(0, -22, KilnState.BURNING), new Kiln(-22, 2, KilnState.BUILDING), new Kiln(22, 2, KilnState.OPENED));

    /** 円錐の小屋(中心と、口の向き = 近い窯の方。0 北・1 東・2 南・3 西)。 */
    public record Hut(int u, int v, int door) {
        public int[] doorstep() {
            int d = (int) Math.ceil(HUT_R) + 1;
            return switch (door) {
                case 0 -> new int[] {u, v - d};
                case 1 -> new int[] {u + d, v};
                case 2 -> new int[] {u, v + d};
                default -> new int[] {u - d, v};
            };
        }
    }

    public static final List<Hut> HUTS = huts();

    /** 丸太小屋(店と宿。扉は入口の道の側)。 */
    public record Building(String id, int u0, int v0, int u1, int v1, int door, int variant) {
        public boolean foot(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }

        public boolean roof(int u, int v) {
            return u >= u0 - 1 && u <= u1 + 1 && v >= v0 - 1 && v <= v1 + 1;
        }

        public int[] center() {
            return new int[] {(u0 + u1) / 2, (v0 + v1) / 2};
        }
    }

    public static final List<Building> BUILDINGS = List.of(
            new Building("shop", -17, 20, -10, 26, 1, Noise.hash(1, 0, SEED)),
            new Building("inn", 10, 19, 18, 26, 3, Noise.hash(2, 0, SEED)));

    /** 薪の山(範囲と、丸太の向き。true = 東西)。 */
    private static final int[][] WOODPILES = {{4, -32, 8, -31, 1}, {-8, -30, -5, -29, 1}, {-32, -3, -31, 1, 0}, {-30, 9, -29, 12, 0}, {31, -3, 32, 1, 0}};

    /** 小屋と店・宿の型(作り直し 2026-11-18: tools/gen_elda_villages.py が書く sumika_*.stamp と sumika.json)。 */
    public static final TownPlan PLAN = new TownPlan("sumika", CX, CZ, G);

    private SumikaLayout() {}

    private static List<Hut> huts() {
        // 後ろの 2 つは村の作り込みで足した小屋(依頼者の決定 2026-11-13)
        int[][] at = {{-13, -23}, {13, -23}, {-27, -10}, {27, -10}, {-27, 15}, {27, 15}, {-24, -20}, {24, -20}};
        List<Hut> out = new ArrayList<>();
        for (int[] p : at) {
            Kiln near = KILNS.get(0);
            for (Kiln k : KILNS) if (Math.hypot(k.u() - p[0], k.v() - p[1]) < Math.hypot(near.u() - p[0], near.v() - p[1])) near = k;
            int du = near.u() - p[0], dv = near.v() - p[1];
            int door = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? 1 : 3) : (dv > 0 ? 2 : 0);
            out.add(new Hut(p[0], p[1], door));
        }
        return List.copyOf(out);
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    // ---- 形

    /** 空き地の縁の半径(雑音で出入り)。 */
    private static double clearEdge(int u, int v) {
        return CLEAR_R + 6 * (Noise.fbm(u / 11.0, v / 11.0, 2, SEED + 1) - 0.5);
    }

    /** 入口の道(南の縁から広場まで)。 */
    private static boolean road(int u, int v) {
        return Math.abs(u) <= 1 && v > 0 && v <= R;
    }

    /** 広場から窯への小道。 */
    private static boolean spoke(int u, int v) {
        for (Kiln k : KILNS) {
            double len = Math.hypot(k.u(), k.v()), t = (u * k.u() + v * k.v()) / (len * len);
            if (t < 0 || t > 1) continue;
            double d = Math.abs(u * k.v() - v * k.u()) / len;
            if (d <= 1.0 && Math.hypot(u - k.u(), v - k.v()) > KILN_R + 0.5) return true;
        }
        return false;
    }

    private static boolean woodpile(int u, int v) {
        for (int[] w : WOODPILES) if (u >= w[0] && u <= w[2] && v >= w[1] && v <= w[3]) return true;
        return false;
    }

    /** 何かが建っている所(伐り株や草花を置かない)。 */
    private static boolean occupied(int u, int v) {
        if (road(u, v) || spoke(u, v) || woodpile(u, v) || Math.hypot(u, v) <= PLAZA_R + 1) return true;
        for (Kiln k : KILNS) if (Math.hypot(u - k.u(), v - k.v()) <= SCORCH_R) return true;
        for (Hut h : HUTS) if (Math.hypot(u - h.u(), v - h.v()) <= HUT_R + 2) return true;
        for (Building b : BUILDINGS) if (u >= b.u0() - 3 && u <= b.u1() + 3 && v >= b.v0() - 3 && v <= b.v1() + 3) return true;
        return false;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static BlockState log(Block b, Direction.Axis axis) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), DIRT = of(Blocks.DIRT), PATH = of(Blocks.DIRT_PATH),
            COARSE = of(Blocks.COARSE_DIRT), PODZOL = of(Blocks.PODZOL), ROOTED = of(Blocks.ROOTED_DIRT), MOSS = of(Blocks.MOSS_BLOCK),
            GRAVEL = of(Blocks.GRAVEL), BLACKSTONE = of(Blocks.BLACKSTONE), COAL = of(Blocks.COAL_BLOCK), PACKED = of(Blocks.PACKED_MUD),
            COBBLE = of(Blocks.MOSSY_COBBLESTONE), STONE_COBBLE = of(Blocks.COBBLESTONE), HAY = of(Blocks.HAY_BLOCK),
            FIRE = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, true),
            PIT_FIRE = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true),
            FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN), LODESTONE = of(Blocks.LODESTONE), GLASS = of(Blocks.GLASS),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), DARK = of(Blocks.DARK_OAK_PLANKS), FERN = of(Blocks.FERN), SHORT_GRASS = of(Blocks.SHORT_GRASS),
            MUSHROOM = of(Blocks.BROWN_MUSHROOM), RED_MUSHROOM = of(Blocks.RED_MUSHROOM), BARREL_LIKE = of(Blocks.COMPOSTER),
            DARK_LEAVES = leaves(Blocks.DARK_OAK_LEAVES), SPRUCE_LEAVES = leaves(Blocks.SPRUCE_LEAVES), OAK_LEAVES = leaves(Blocks.OAK_LEAVES);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.BLACK_WOOL, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.GRAVEL, Blocks.BLACKSTONE, Blocks.COAL_BLOCK, Blocks.PACKED_MUD, Blocks.MOSSY_COBBLESTONE,
            Blocks.COBBLESTONE, Blocks.HAY_BLOCK, Blocks.CAMPFIRE, Blocks.SPRUCE_FENCE, Blocks.LANTERN, Blocks.LODESTONE, Blocks.GLASS,
            Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.COMPOSTER,
            Blocks.DARK_OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.OAK_LEAVES, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_LOG, Blocks.OAK_LOG, Blocks.BIRCH_LOG,
            Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR);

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
        double q = Noise.rand01(x, z, SEED + 3), d = Math.hypot(u, v);
        for (int i = g + 1; i < Math.min(col.length, g + 18); i++) col[i] = AIR;
        // 縁で地面が低い時の下支え
        for (int i = g - 3; i < g; i++) if (col[i].isAir()) col[i] = DIRT;
        boolean clearing = d <= clearEdge(u, v);
        ground(u, v, q, d, clearing, col, g);
        forest(u, v, clearing, col, g);
        if (clearing && !occupied(u, v)) {
            // 伐り株(空き地の縁寄り)と草花
            double f = Noise.rand01(u * 7, v * 3, SEED + 4);
            if (d > 20 && f < 0.045) {
                Block wood = new Block[] {Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_LOG, Blocks.BIRCH_LOG}[Math.floorMod(Noise.hash(u, v, SEED + 5), 4)];
                col[g + 1] = log(wood, Direction.Axis.Y);
                if (f < 0.012) col[g + 2] = f < 0.006 ? MUSHROOM : RED_MUSHROOM;
            } else if (f < 0.13) col[g + 1] = SHORT_GRASS;
            else if (f < 0.17) col[g + 1] = FERN;
        }
        for (Kiln k : KILNS) kiln(k, u, v, col, g);
        if (clearing && !road(u, v) && !spoke(u, v)) Detail.PROPS.draw(u, v, col, g);
        woodpiles(u, v, col, g);
        plaza(u, v, col, g);
        PLAN.apply(x, z, col);
        // 道の灯り(入口の道の両側)
        if (Math.abs(u) == 3 && (v == 12 || v == 30)) {
            col[g + 1] = FENCE;
            col[g + 2] = FENCE;
            col[g + 3] = LANTERN;
        }
    }

    private static void ground(int u, int v, double q, double d, boolean clearing, BlockState[] col, int g) {
        if (road(u, v) || spoke(u, v)) {
            col[g] = q < 0.25 ? COARSE : q < 0.35 ? GRAVEL : PATH;
            return;
        }
        double scorch = Double.MAX_VALUE;
        for (Kiln k : KILNS) scorch = Math.min(scorch, Math.hypot(u - k.u(), v - k.v()));
        if (scorch <= SCORCH_R + 1.5 * (Noise.rand01(u, v, SEED + 6) - 0.5)) {
            // 窯の周りの黒ずんだ地面(灰と炭のかけら)
            col[g] = q < 0.25 ? BLACKSTONE : q < 0.6 ? COARSE : q < 0.75 ? GRAVEL : q < 0.85 ? COAL : DIRT;
            return;
        }
        if (clearing) col[g] = q < 0.30 ? COARSE : q < 0.50 ? PODZOL : q < 0.58 ? ROOTED : q < 0.85 ? GRASS : DIRT;
        else col[g] = q < 0.45 ? PODZOL : q < 0.7 ? GRASS : q < 0.85 ? MOSS : COARSE;
    }

    /** 外周の森(格子ごとに 1 本。濃い樫と唐檜)。 */
    private static void forest(int u, int v, boolean clearing, BlockState[] col, int g) {
        int cell = 5, cu = Math.floorDiv(u, cell), cv = Math.floorDiv(v, cell);
        for (int a = cu - 1; a <= cu + 1; a++) {
            for (int b = cv - 1; b <= cv + 1; b++) {
                int h = Noise.hash(a, b, SEED + 7);
                int tu = a * cell + Math.floorMod(h, 4), tv = b * cell + Math.floorMod(h >> 3, 4);
                double td = Math.hypot(tu, tv);
                if (td > R - 3 || td <= clearEdge(tu, tv) + 1 || Math.abs(tu) <= 4 && tv > 0 || occupied(tu, tv)) continue;
                boolean spruce = Math.floorMod(h >> 6, 3) == 0;
                int top = g + 6 + Math.floorMod(h >> 9, 4);
                int du = u - tu, dv = v - tv;
                if (du == 0 && dv == 0) {
                    if (clearing) continue;
                    for (int i = g + 1; i <= top; i++) col[i] = log(spruce ? Blocks.SPRUCE_LOG : Blocks.DARK_OAK_LOG, Direction.Axis.Y);
                    col[top + 1] = spruce ? SPRUCE_LEAVES : DARK_LEAVES;
                    continue;
                }
                for (int i = top - 3; i <= top + 1; i++) {
                    int dy = i - top;
                    double rr = spruce ? 2.6 - (dy + 3) * 0.45 : dy == 1 ? 1.5 : 2.6;
                    if (du * du + dv * dv <= rr * rr && col[i].isAir()) col[i] = spruce ? SPRUCE_LEAVES : Noise.rand01(u + i, v, SEED + 8) < 0.8 ? DARK_LEAVES : OAK_LEAVES;
                }
            }
        }
    }

    /** 炭窯(土をかぶせたドーム)。 */
    private static void kiln(Kiln k, int u, int v, BlockState[] col, int g) {
        int du = u - k.u(), dv = v - k.v();
        double d = Math.hypot(du, dv);
        // 風よけの編み垣(焼いている窯の西)
        if (k.state() == KilnState.BURNING && du == -(int) KILN_R - 2 && Math.abs(dv) <= 2) {
            col[g + 1] = FENCE;
            col[g + 2] = FENCE;
        }
        if (d > KILN_R) return;
        double r01 = Noise.rand01(u * 5, v * 11, SEED + 9);
        switch (k.state()) {
            case BURNING -> {
                int h = (int) Math.round(4.5 * Math.sqrt(Math.max(0, 1 - (d / KILN_R) * (d / KILN_R))));
                for (int i = g + 1; i <= g + h; i++) col[i] = i == g + h ? (r01 < 0.35 ? COARSE : r01 < 0.6 ? MOSS : r01 < 0.8 ? ROOTED : PODZOL) : DIRT;
                // てっぺんの煙
                if (du == 0 && dv == 0) col[g + h + 1] = FIRE;
            }
            case BUILDING -> {
                // 中心の柱の周りに薪を立てて積み、下半分だけ土をかぶせた所
                int h = (int) Math.round(4.0 * Math.sqrt(Math.max(0, 1 - (d / KILN_R) * (d / KILN_R))));
                Block wood = Noise.rand01(u, v * 3, SEED + 11) < 0.6 ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
                for (int i = g + 1; i <= g + h; i++) col[i] = i - g <= 2 && d > KILN_R - 2.2 ? (r01 < 0.5 ? DIRT : COARSE) : log(wood, Direction.Axis.Y);
                if (du == 0 && dv == 0) {
                    col[g + h + 1] = FENCE;
                    col[g + h + 2] = FENCE;
                }
            }
            case OPENED -> {
                // 崩した炭の山(低く黒い)と袋
                int h = (int) Math.round(2.2 * Math.sqrt(Math.max(0, 1 - (d / KILN_R) * (d / KILN_R))));
                for (int i = g + 1; i <= g + h; i++) col[i] = r01 < 0.55 ? COAL : r01 < 0.85 ? BLACKSTONE : GRAVEL;
            }
        }
    }

    /** 芝をかぶせた円錐の小屋(枝の骨組み、口は近い窯の方、てっぺんに骨組みの先と煙の抜け)。 */
    /** 物の置き場(登録の後に初めて作る)。 */
    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    /** 入口の見張りの焚き火、窯の脇の炭の袋と薪割り台、空き地に荷車・斧掛け・木箱。 */
    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        p.add(new TownDetail.Prop(TownDetail.Type.WATCH_FIRE, -6, 31, 0, 1));
        // 窯の脇(焼いた炭を詰めた袋)
        for (int[] c : new int[][] {{7, -13}, {-13, 9}, {13, 9}}) p.add(new TownDetail.Prop(TownDetail.Type.CHARCOAL, c[0], c[1], 0, c[0] * 3 + c[1]));
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            double d = Math.hypot(u, v);
            return d <= clearEdge(u, v) - 3 && !occupied(u, v);
        };
        TownDetail.fill(p, CLEAR_R, 6, SEED + 40, free, new TownDetail.Type[] {TownDetail.Type.CHARCOAL, TownDetail.Type.CHOP_BLOCK, TownDetail.Type.CART,
                TownDetail.Type.AXE_RACK, TownDetail.Type.CRATES, TownDetail.Type.WOODPILE});
        return p;
    }

    /** 薪の山(寝かせた丸太を 2〜3 段)。 */
    private static void woodpiles(int u, int v, BlockState[] col, int g) {
        for (int[] w : WOODPILES) {
            if (u < w[0] || u > w[2] || v < w[1] || v > w[3]) continue;
            Direction.Axis axis = w[4] == 1 ? Direction.Axis.X : Direction.Axis.Z;
            int hgt = 2 + Math.floorMod(Noise.hash(u, v, SEED + 13), 2);
            for (int i = g + 1; i <= g + hgt; i++) {
                double r = Noise.rand01(u + i * 17, v, SEED + 14);
                Block wood = r < 0.4 ? Blocks.OAK_LOG : r < 0.7 ? Blocks.SPRUCE_LOG : r < 0.85 ? Blocks.BIRCH_LOG : Blocks.DARK_OAK_LOG;
                col[i] = log(wood, axis);
            }
        }
    }

    /** 真ん中の広場(焚き火・丸太の腰掛け・転移地点)。 */
    private static void plaza(int u, int v, BlockState[] col, int g) {
        double d = Math.hypot(u, v);
        if (d > PLAZA_R) return;
        double q = Noise.rand01(u * 3, v * 5, SEED + 15);
        col[g] = q < 0.4 ? PACKED : q < 0.7 ? COARSE : GRAVEL;
        int fu = u, fv = v + 2;
        // 焚き火の炉(石の輪)
        if (fu == 0 && fv == 0) col[g + 1] = PIT_FIRE;
        else if (Math.abs(fu) <= 1 && Math.abs(fv) <= 1) col[g] = Noise.rand01(u, v, SEED + 16) < 0.5 ? COBBLE : STONE_COBBLE;
        // 丸太の腰掛け(焚き火の東・西・北)
        if (Math.abs(fu) == 3 && Math.abs(fv) <= 1) col[g + 1] = log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z);
        if (fv == -3 && Math.abs(fu) <= 1) col[g + 1] = log(Blocks.STRIPPED_OAK_LOG, Direction.Axis.X);
        if (u == 0 && v == LODE_V) col[g + 1] = LODESTONE;
    }

    // ---- 建物

    /** 丸太小屋(寝かせた丸太の壁、角は立てた丸太、切妻の屋根)。 */

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
