package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * エルダ大森林の丘の穴の村ノル(P4。純関数。配置 A「丘に囲まれた広場」: 依頼者の決定 2026-11-12)。
 * 草の丘 4 つが真ん中の池の広場を囲み、丘の内側の斜面に丸い扉の穴の家(前は掘り下げた玄関先、横は石の土留め)。
 * 家の中は丸い部屋(板張り)、丘の上に煙突。東の丘の上に大樹。店・宿・転移地点は広場と穴の家(地上)。
 * 作り直し(依頼者の指示 2026-11-18): 穴の家と草屋根の丸い家は tools/gen_elda_villages.py が書く型({@link #PLAN}。置き場所は前のまま、部屋は丘に覆われる所まで広げた)。
 * 座標は村の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class NollLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("noll");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、池の半径、広場の外の半径、転移地点(v)。 */
    public static final int R = 44, POND_R = 5, PLAZA_R = 9, LODE_V = 7;
    /** 部屋の半径と高さ、玄関先の長さ、扉の枠の半径。 */
    public static final double ROOM_R = 3.5;
    public static final int ROOM_H = 3, PORCH = 3;

    private static final int SEED = WorldShape.SEED + 1500;

    /** 丘(中心・横と縦の半径・高さ)。 */
    public record Hill(int cu, int cv, double rx, double rz, int h) {
        /** 丘の高さ(地面から)。外は 0。 */
        public double height(int u, int v) {
            double du = (u - cu) / rx, dv = (v - cv) / rz, e = du * du + dv * dv;
            return e >= 1 ? 0 : h * Math.sqrt(1 - e);
        }
    }

    public static final List<Hill> HILLS = List.of(
            new Hill(-22, -12, 16, 12, 12),   // 西
            new Hill(22, -12, 16, 12, 12),    // 東(上に大樹)
            new Hill(0, 26, 24, 10, 11),      // 南
            new Hill(0, -32, 15, 8, 9));      // 北

    /** 穴の家: 正面の列 (fu, fv)、外向き(広場の側)の向き door、部屋の半径、材の乱数。 */
    public record Burrow(String id, int fu, int fv, int door, double room, int variant) {
        public int dx() {
            return door == 1 ? 1 : door == 3 ? -1 : 0;
        }

        public int dz() {
            return door == 2 ? 1 : door == 0 ? -1 : 0;
        }

        /** 正面からの外向きの距離(正 = 外)と、横の距離。 */
        public int a(int u, int v) {
            return (u - fu) * dx() + (v - fv) * dz();
        }

        public int b(int u, int v) {
            return (u - fu) * -dz() + (v - fv) * dx();
        }

        /** 部屋の中心。 */
        public int[] center() {
            int back = (int) Math.ceil(room) + 2;
            return new int[] {fu - dx() * back, fv - dz() * back};
        }

        /** 玄関先の外の端(道がつながる所)。 */
        public int[] porch() {
            return new int[] {fu + dx() * (PORCH + 1), fv + dz() * (PORCH + 1)};
        }
    }

    public static final List<Burrow> BURROWS = burrows();

    /** 草屋根の丸い家(丘の外の平地。村の作り込みで足した 2 軒: 依頼者の決定 2026-11-13)。中心・扉の向き(広場の側)。 */
    public record Cottage(String id, int cu, int cv, int door) {
        public int dx() {
            return door == 1 ? 1 : door == 3 ? -1 : 0;
        }

        public int dz() {
            return door == 2 ? 1 : door == 0 ? -1 : 0;
        }

        /** 扉の前(道がつながる所)。 */
        public int[] doorstep() {
            return new int[] {cu + dx() * (COTTAGE_WALL + 2), cv + dz() * (COTTAGE_WALL + 2)};
        }
    }

    /** 丸い家の部屋の半径・壁の半径・屋根の半径。 */
    public static final int COTTAGE_ROOM = 3, COTTAGE_WALL = 4, COTTAGE_ROOF = 5;
    public static final List<Cottage> COTTAGES = List.of(new Cottage("house_7", -31, 19, 1), new Cottage("house_8", 31, 19, 3));

    /** 穴の家と丸い家の型(作り直し 2026-11-18: tools/gen_elda_villages.py が書く noll_*.stamp と noll.json)。 */
    public static final TownPlan PLAN = new TownPlan("noll", CX, CZ, G);

    private NollLayout() {}

    /** 丘の斜面に正面を置く: 広場の側の縁から内へ、丘の高さが 6 を超える所。 */
    private static Burrow burrow(String id, int hill, int lateral, int door, double room) {
        Hill h = HILLS.get(hill);
        int dx = door == 1 ? 1 : door == 3 ? -1 : 0, dz = door == 2 ? 1 : door == 0 ? -1 : 0;
        int u = dx == 0 ? h.cu() + lateral : h.cu(), v = dz == 0 ? h.cv() + lateral : h.cv();
        // 丘の中心から外向きへ歩いて、高さが 6 以下になる手前
        for (int s = 0; s < 40; s++) {
            int nu = u + dx, nv = v + dz;
            if (h.height(nu, nv) < 6.5) break;
            u = nu;
            v = nv;
        }
        return new Burrow(id, u, v, door, room, Noise.hash(u, v, SEED));
    }

    private static List<Burrow> burrows() {
        List<Burrow> b = new ArrayList<>();
        // 部屋の半径は丘に覆われる所まで広げた(作り直し 2026-11-18。tools/gen_elda_villages.py の NOLL_ROOM と同じ)
        b.add(burrow("inn", 2, 0, 0, 5.5));
        b.add(burrow("house_0", 2, -13, 0, 4));
        b.add(burrow("house_1", 2, 13, 0, 4));
        b.add(burrow("shop", 0, -4, 1, 5));
        b.add(burrow("house_2", 0, 6, 1, ROOM_R));
        b.add(burrow("house_3", 1, -4, 3, 4.5));
        b.add(burrow("house_4", 1, 6, 3, ROOM_R));
        b.add(burrow("house_5", 3, -7, 2, ROOM_R));
        b.add(burrow("house_6", 3, 7, 2, ROOM_R));
        return List.copyOf(b);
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
            GRAVEL = of(Blocks.GRAVEL), WATER = of(Blocks.WATER), CLAY = of(Blocks.CLAY), SAND = of(Blocks.SAND), COBBLE = of(Blocks.COBBLESTONE),
            MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), BRICKS = of(Blocks.STONE_BRICKS),
            OAK = of(Blocks.OAK_PLANKS), SPRUCE = of(Blocks.SPRUCE_PLANKS), BIRCH = of(Blocks.BIRCH_PLANKS), STRIPPED_OAK = of(Blocks.STRIPPED_OAK_LOG),
            OAK_LOG = of(Blocks.OAK_LOG), OAK_WOOD = of(Blocks.OAK_WOOD), GLASS = of(Blocks.GLASS), LANTERN = of(Blocks.LANTERN), FENCE = of(Blocks.OAK_FENCE),
            LEAVES = leaves(Blocks.OAK_LEAVES), BLOOM = leaves(Blocks.FLOWERING_AZALEA_LEAVES), AZALEA = leaves(Blocks.AZALEA_LEAVES),
            LODESTONE = of(Blocks.LODESTONE), LILY_PAD = of(Blocks.LILY_PAD), CHIMNEY = of(Blocks.COBBLESTONE_WALL), SHORT_GRASS = of(Blocks.SHORT_GRASS),
            POPPY = of(Blocks.POPPY), DANDELION = of(Blocks.DANDELION), OXEYE = of(Blocks.OXEYE_DAISY), CORNFLOWER = of(Blocks.CORNFLOWER),
            TULIP = of(Blocks.ORANGE_TULIP), PUMPKIN = of(Blocks.PUMPKIN), HAY = of(Blocks.HAY_BLOCK), BARREL_LIKE = of(Blocks.COMPOSTER);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.WATER, Blocks.CLAY,
            Blocks.SAND, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS,
            Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.GLASS, Blocks.LANTERN,
            Blocks.OAK_FENCE, Blocks.OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.AZALEA_LEAVES, Blocks.LODESTONE, Blocks.LILY_PAD,
            Blocks.COBBLESTONE_WALL, Blocks.SHORT_GRASS, Blocks.POPPY, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ORANGE_TULIP,
            Blocks.PUMPKIN, Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR, Blocks.JUNGLE_DOOR);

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

    // ---- 形

    /** 丘の高さ(一番高い丘)。 */
    public static double hill(int u, int v) {
        double h = 0;
        for (Hill x : HILLS) h = Math.max(h, x.height(u, v));
        return h;
    }

    /** 道: 池の周り、東の入口から広場へ、広場から各家の玄関先へ。 */
    private static boolean path(int u, int v) {
        double r = Math.hypot(u, v);
        if (r > POND_R + 0.5 && r <= PLAZA_R) return true;
        if (Math.abs(v - 2) <= 1 && u > 0) return true;
        for (Cottage c : COTTAGES) {
            int[] p = c.doorstep();
            double len = Math.hypot(p[0], p[1]);
            double s = (u * p[0] + v * p[1]) / len, perp = Math.abs(u * p[1] - v * p[0]) / len;
            if (perp <= 1 && s > PLAZA_R - 1 && s <= len) return true;
        }
        for (Burrow b : BURROWS) {
            int[] p = b.porch();
            double len = Math.hypot(p[0], p[1]);
            double s = (u * p[0] + v * p[1]) / len, perp = Math.abs(u * p[1] - v * p[0]) / len;
            if (perp <= 1 && s > PLAZA_R - 1 && s <= len) return true;
        }
        return false;
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + 30); i++) col[i] = AIR;
        // 丘(上は草、中は土)
        int top = g + (int) Math.round(hill(u, v));
        for (int i = g + 1; i < top; i++) col[i] = DIRT;
        col[top] = GRASS;
        col[g] = top > g ? DIRT : GRASS;
        // 池と広場
        if (r <= POND_R) {
            col[g - 2] = q < 0.5 ? CLAY : SAND;
            col[g - 1] = WATER;
            col[g] = WATER;
            if (Noise.rand01(u * 5, v * 3, SEED + 6) < 0.12 && r < POND_R - 1) col[g + 1] = LILY_PAD;
        } else if (r <= POND_R + 1 && top == g) {
            col[g] = q < 0.5 ? MOSSY_COBBLE : COBBLE;
        } else if (path(u, v) && top == g) {
            col[g] = q < 0.2 ? GRAVEL : PATH;
            if (Math.abs(r - PLAZA_R) < 0.5 && Math.floorMod(Math.round(Math.toDegrees(Math.atan2(u, v))), 60) < 6) {
                col[g + 1] = FENCE;
                col[g + 2] = FENCE;
                col[g + 3] = LANTERN;
            }
        } else {
            // 草花(丘の上にも)
            double p = Noise.rand01(u * 3, v * 7, SEED + 4);
            if (col[top + 1].isAir()) {
                if (p < 0.03) col[top + 1] = POPPY;
                else if (p < 0.06) col[top + 1] = DANDELION;
                else if (p < 0.08) col[top + 1] = OXEYE;
                else if (p < 0.09) col[top + 1] = CORNFLOWER;
                else if (p < 0.10) col[top + 1] = TULIP;
                else if (p < 0.15) col[top + 1] = SHORT_GRASS;
            }
            // 丘の上の躑躅の茂み
            if (top > g + 3 && Noise.fbm(u / 4.0, v / 4.0, 2, SEED + 5) > 0.68) {
                col[top + 1] = Noise.rand01(u, v, SEED + 7) < 0.4 ? BLOOM : AZALEA;
            }
        }
        garden(u, v, col, g);
        if (top == g && r > POND_R + 1) Detail.PROPS.draw(u, v, col, g);
        PLAN.apply(x, z, col);
        tree(u, v, col);
        if (u == 0 && v == LODE_V) col[g + 1] = LODESTONE;
    }

    /** 物の置き場(登録の後に初めて作る)。 */
    private static final class Detail {
        static final TownDetail.Props PROPS = new TownDetail.Props(props());
    }

    /** 畑の案山子、広場の脇の井戸、平地の空き地に暮らしの物。 */
    private static List<TownDetail.Prop> props() {
        List<TownDetail.Prop> p = new ArrayList<>();
        for (int[] f : GARDENS) p.add(new TownDetail.Prop(TownDetail.Type.SCARECROW, f[0], f[1], 2, f[0] * 7 + f[1]));
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            double r = Math.hypot(u, v);
            if (r > R - 3 || r <= PLAZA_R + 1 || hill(u, v) >= 0.5 || path(u, v)) return false;
            for (int[] f : GARDENS) if (Math.abs(u - f[0]) <= f[2] + 1 && Math.abs(v - f[1]) <= f[3] + 1) return false;
            for (Cottage c : COTTAGES) if (Math.hypot(u - c.cu(), v - c.cv()) <= COTTAGE_ROOF + 2) return false;
            for (Burrow b : BURROWS) if (b.a(u, v) >= -1 && b.a(u, v) <= PORCH + 2 && Math.abs(b.b(u, v)) <= 5) return false;
            if (Math.hypot(u - 25, v + 14) <= 9) return false;      // 大樹
            return true;
        };
        TownDetail.fill(p, R - 3, 6, SEED + 72, free, new TownDetail.Type[] {TownDetail.Type.WELL, TownDetail.Type.PLANTER, TownDetail.Type.FLOWERS,
                TownDetail.Type.WOODPILE, TownDetail.Type.CHOP_BLOCK, TownDetail.Type.HAYSTACK, TownDetail.Type.BENCH, TownDetail.Type.LAUNDRY});
        return p;
    }

    /** 畑(柵で囲み、かぼちゃと干し草の束)。中心と半幅。 */
    private static final int[][] GARDENS = {{-15, 6, 3, 2}, {15, 8, 3, 2}, {-30, 4, 2, 2}, {30, 8, 2, 2}};

    private static void garden(int u, int v, BlockState[] col, int g) {
        for (int[] f : GARDENS) {
            int du = Math.abs(u - f[0]), dv = Math.abs(v - f[1]);
            if (du > f[2] || dv > f[3]) continue;
            for (int i = g + 1; i < g + 4; i++) col[i] = AIR;
            if (du == f[2] || dv == f[3]) {
                col[g] = GRASS;
                col[g + 1] = du == f[2] && dv == 0 ? AIR : FENCE;
            } else {
                col[g] = DIRT;
                double p = Noise.rand01(u * 5, v * 9, SEED + 13);
                col[g + 1] = p < 0.35 ? PUMPKIN : p < 0.5 ? HAY : AIR;
                if (dv == 0 && du <= 1) col[g + 1] = AIR;      // 案山子の所
            }
        }
    }

    /** 東の丘の上の大樹。 */
    private static void tree(int u, int v, BlockState[] col) {
        int tu = 25, tv = -14, du = u - tu, dv = v - tv;
        if (Math.abs(du) > 8 || Math.abs(dv) > 8) return;
        int base = G - WorldShape.MIN_Y + (int) Math.round(hill(tu, tv));
        double d = Math.hypot(du, dv);
        if (d <= 1.0) for (int i = base + 1; i <= base + 10; i++) col[i] = OAK_LOG;
        else if (d <= 2.0 && Noise.rand01(u, v, SEED + 11) < 0.5) col[base + 1] = OAK_WOOD;
        int cy = base + 11;
        for (int i = cy - 4; i <= cy + 4; i++) {
            double e = d * d / 49.0 + (i - cy) * (i - cy) / 16.0;
            if (e > 1 || !col[i].isAir()) continue;
            if (Noise.fbm((u + i) / 3.0, (v - i) / 3.0, 2, SEED + 12) > 0.75 + 0.2 * e) continue;
            col[i] = LEAVES;
        }
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
