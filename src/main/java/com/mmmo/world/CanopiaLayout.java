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
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の樹上の村カノピア(P4。純関数。配置 A「大木の輪」: 依頼者の決定 2026-11-12)。
 * 大木 6 本が輪に立ち、幹の高さ 20 に足場と小屋。隣り合う足場を吊り橋(真ん中が少し垂れる)でつなぎ、輪にする。
 * 南の 2 本は幹の周りの螺旋の階段で地上から登れる。店・宿・転移地点は地上(真ん中の広場と、大木の間)。樹の上は景色と宝箱の場所。
 * 作り直し(依頼者の指示 2026-11-18): 地上の建物は tools/gen_elda_villages.py が書く型({@link #PLAN}。置き場所は {@link #BUILDINGS} のまま、大きさを広げた)。
 * 座標は村の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class CanopiaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("canopia");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲、大木の輪の半径、足場の高さ(地面から)、広場の半径。 */
    public static final int R = 44, RING = 26, PLAT = 20, PLAZA_R = 8;
    /** 幹・足場・手すりの半径、小屋の中心(幹から外へ)と半幅。 */
    public static final double TRUNK = 3.5, DECK = 8.5, HUT_OUT = 6;
    public static final int HUT_HALF = 2;
    /** 螺旋の階段(内と外の半径、1 周の上がり幅)と、階段のある大木(南の 2 本)。 */
    public static final double STAIR_IN = 4, STAIR_OUT = 6.5;
    public static final int RISE = 12;
    public static final int[] STAIR_TREES = {2, 3};
    /** 樹冠の中心の高さ(足場から)と、横・縦の半径。 */
    public static final int CROWN_Y = 10, CROWN_RX = 9, CROWN_RY = 6;
    /** 輪の外の家の半径(中心から)。 */
    public static final int OUTER = 35;
    /** 縄梯子のある大木(地上から足場へ。幹の村の側)と、樹冠の上の見張り台のある大木(足場から梯子で登る)。 */
    public static final int[] LADDER_TREES = {1, 4};
    public static final int WATCH_TREE = 1;
    /** 見張り台の床の高さ(足場から。樹冠の上)と半径。 */
    public static final int WATCH_Y = CROWN_Y + CROWN_RY + 1;
    public static final double WATCH_R = 4.5;

    private static final int SEED = WorldShape.SEED + 1400;

    /** 大木の中心(輪の上、30 度から 60 度ごと)。 */
    public static final int[][] TREES = trees();

    /** 地上の建物(中心・半幅・壁の高さ・扉の向き。扉は広場を向く)。描くのは型({@link #PLAN})。 */
    public record Building(String id, int cu, int cv, int half, int h, int door, int variant) {
        public boolean foot(int u, int v) {
            return Math.abs(u - cu) <= half && Math.abs(v - cv) <= half;
        }

        public boolean roof(int u, int v) {
            return Math.abs(u - cu) <= half + 1 && Math.abs(v - cv) <= half + 1;
        }

        public int[] doorstep() {
            return switch (door) {
                case 0 -> new int[] {cu, cv - half - 2};
                case 1 -> new int[] {cu + half + 2, cv};
                case 2 -> new int[] {cu, cv + half + 2};
                default -> new int[] {cu - half - 2, cv};
            };
        }
    }

    public static final List<Building> BUILDINGS = buildings();
    /** 地上の建物の型(作り直し 2026-11-18: tools/gen_elda_villages.py が書く canopia_*.stamp と canopia.json)。 */
    public static final TownPlan PLAN = new TownPlan("canopia", CX, CZ, G);

    private CanopiaLayout() {}

    private static int[][] trees() {
        int[][] t = new int[6][];
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(30 + 60 * k);
            t[k] = new int[] {(int) Math.round(Math.sin(a) * RING), (int) Math.round(-Math.cos(a) * RING)};
        }
        return t;
    }

    /** 扉の向き: 中心へ向く面。 */
    private static int toward(int cu, int cv) {
        if (Math.abs(cu) >= Math.abs(cv)) return cu > 0 ? 3 : 1;
        return cv > 0 ? 0 : 2;
    }

    private static List<Building> buildings() {
        List<Building> b = new ArrayList<>();
        // 大木の間(0・60・120・240・300 度。180 度は南の入口の道)
        String[] ids = {"shop", "house_0", "inn", null, "house_1", "house_2"};
        for (int k = 0; k < 6; k++) {
            if (ids[k] == null) continue;
            double a = Math.toRadians(60 * k);
            int cu = (int) Math.round(Math.sin(a) * 16), cv = (int) Math.round(-Math.cos(a) * 16);
            // 中に部屋を作るので広げた(作り直し 2026-11-18: 店と宿は半幅 4、家は 3。宿は 2 階)
            int half = ids[k].equals("inn") || ids[k].equals("shop") ? 4 : 3;
            b.add(new Building(ids[k], cu, cv, half, ids[k].equals("inn") ? 8 : 4, toward(cu, cv), Noise.hash(k, 2, SEED)));
        }
        // 輪の外の家 2 軒(村の作り込み: 依頼者の決定 2026-11-13。大木の間の外側、120 度と 240 度)
        for (int k : new int[] {2, 4}) {
            double a = Math.toRadians(60 * k);
            int cu = (int) Math.round(Math.sin(a) * OUTER), cv = (int) Math.round(-Math.cos(a) * OUTER);
            b.add(new Building("house_" + (k == 2 ? 3 : 4), cu, cv, 3, 4, toward(cu, cv), Noise.hash(k, 5, SEED)));
        }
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

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), PODZOL = of(Blocks.PODZOL), MOSS = of(Blocks.MOSS_BLOCK),
            COARSE = of(Blocks.COARSE_DIRT), PATH = of(Blocks.DIRT_PATH), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), COBBLE = of(Blocks.COBBLESTONE),
            LOG = of(Blocks.DARK_OAK_LOG), WOOD = of(Blocks.DARK_OAK_WOOD), SPRUCE = of(Blocks.SPRUCE_PLANKS), SPRUCE_LOG = of(Blocks.SPRUCE_LOG),
            STRIPPED = of(Blocks.STRIPPED_SPRUCE_LOG), DARK = of(Blocks.DARK_OAK_PLANKS), FENCE = of(Blocks.SPRUCE_FENCE),
            SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), CHAIN = of(Blocks.CHAIN),
            DARK_LEAVES = leaves(Blocks.DARK_OAK_LEAVES), OAK_LEAVES = leaves(Blocks.OAK_LEAVES), AZALEA = leaves(Blocks.AZALEA_LEAVES),
            LODESTONE = of(Blocks.LODESTONE), GLASS = of(Blocks.GLASS), FERN = of(Blocks.FERN), SHORT_GRASS = of(Blocks.SHORT_GRASS),
            MUSHROOM = of(Blocks.BROWN_MUSHROOM), LILY = of(Blocks.LILY_OF_THE_VALLEY), MOSS_CARPET = of(Blocks.MOSS_CARPET), BARREL_LIKE = of(Blocks.COMPOSTER);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT, Blocks.DIRT_PATH,
            Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG,
            Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB, Blocks.LANTERN, Blocks.CHAIN,
            Blocks.DARK_OAK_LEAVES, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES, Blocks.LODESTONE, Blocks.GLASS, Blocks.FERN, Blocks.SHORT_GRASS,
            Blocks.BROWN_MUSHROOM, Blocks.LILY_OF_THE_VALLEY, Blocks.MOSS_CARPET, Blocks.COMPOSTER, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_DOOR,
            Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.LADDER);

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

    private static BlockState stair(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    // ---- 形

    /** 大木 k の、外向き(村の中心から)の単位の向き。 */
    private static double[] out(int k) {
        double len = Math.hypot(TREES[k][0], TREES[k][1]);
        return new double[] {TREES[k][0] / len, TREES[k][1] / len};
    }

    /** 大木 k の小屋の中心。 */
    public static int[] hut(int k) {
        double[] o = out(k);
        return new int[] {(int) Math.round(TREES[k][0] + o[0] * HUT_OUT), (int) Math.round(TREES[k][1] + o[1] * HUT_OUT)};
    }

    private static boolean inHut(int k, int u, int v, int extra) {
        int[] h = hut(k);
        return Math.abs(u - h[0]) <= HUT_HALF + extra && Math.abs(v - h[1]) <= HUT_HALF + extra;
    }

    /** 吊り橋(大木 k と k+1 の間)の上の点か。{垂れの量, 橋の中心線からの距離}。橋の外は null。 */
    public static double[] bridge(int k, int u, int v) {
        int[] a = TREES[k], b = TREES[(k + 1) % 6];
        double dx = b[0] - a[0], dz = b[1] - a[1], len = Math.hypot(dx, dz);
        double t = ((u - a[0]) * dx + (v - a[1]) * dz) / (len * len);
        double px = a[0] + t * dx - u, pz = a[1] + t * dz - v, perp = Math.hypot(px, pz);
        double along = t * len;
        if (along < DECK - 1 || along > len - DECK + 1 || perp > 2.5) return null;
        double span = len - 2 * DECK, s = (along - DECK) / span;
        double sag = s <= 0 || s >= 1 ? 0 : Math.round(1.6 * Math.sin(Math.PI * s));
        return new double[] {sag, perp};
    }

    /** 道: 南の入口(u = 0)と、広場から大木の根元へ。 */
    private static boolean path(int u, int v) {
        double r = Math.hypot(u, v);
        if (r <= PLAZA_R) return false;
        if (Math.abs(u) <= 1 && v > 0) return true;
        for (Building b : BUILDINGS) {
            int[] d = b.doorstep();
            double len = Math.hypot(d[0], d[1]);
            double s = (u * d[0] + v * d[1]) / len, perp = Math.abs(u * d[1] - v * d[0]) / len;
            if (perp <= 1 && s > PLAZA_R && s <= len) return true;
        }
        for (int[] t : TREES) {
            double len = Math.hypot(t[0], t[1]);
            double s = (u * t[0] + v * t[1]) / len, perp = Math.abs(u * t[1] - v * t[0]) / len;
            if (perp <= 1.2 && s > PLAZA_R && s < len - 3) return true;
        }
        return false;
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + PLAT + CROWN_Y + CROWN_RY + 3); i++) col[i] = AIR;
        // 地面
        if (r <= PLAZA_R) {
            col[g] = q < 0.4 ? MOSSY_COBBLE : q < 0.7 ? COBBLE : MOSS;
            if (Math.abs(u) == 5 && Math.abs(v) == 5) {
                col[g + 1] = FENCE;
                col[g + 2] = FENCE;
                col[g + 3] = LANTERN;
            }
        } else if (path(u, v)) {
            col[g] = TownDetail.path(x, z, SEED + 30);
        } else {
            col[g] = q < 0.35 ? PODZOL : q < 0.55 ? MOSS : q < 0.65 ? COARSE : GRASS;
            double p = Noise.rand01(u * 3, v * 7, SEED + 4);
            if (p < 0.12) col[g + 1] = FERN;
            else if (p < 0.2) col[g + 1] = SHORT_GRASS;
            else if (p < 0.23) col[g + 1] = MOSS_CARPET;
            else if (p < 0.25) col[g + 1] = MUSHROOM;
            else if (p < 0.27) col[g + 1] = LILY;
        }
        Detail.GROUND.draw(u, v, col, g);
        PLAN.apply(x, z, col);
        for (int k = 0; k < 6; k++) bridgeCol(k, u, v, col, g);
        for (int k = 0; k < 6; k++) tree(k, u, v, col, g);
        if (u == 0 && v == 0) col[g + 1] = LODESTONE;
    }

    private static void bridgeCol(int k, int u, int v, BlockState[] col, int g) {
        double[] br = bridge(k, u, v);
        if (br == null) return;
        int[] a = TREES[k], b = TREES[(k + 1) % 6];
        if (Math.hypot(u - a[0], v - a[1]) <= DECK || Math.hypot(u - b[0], v - b[1]) <= DECK) return;
        int deck = g + PLAT - (int) br[0];
        if (br[1] <= 1.5) {
            col[deck] = SPRUCE;
            for (int i = deck + 1; i <= deck + 3; i++) col[i] = AIR;
            // 橋の下の吊り灯(真ん中)
            if (br[0] >= 1 && br[1] < 0.5 && Math.floorMod(u + v, 4) == 0) {
                col[deck - 1] = CHAIN;
                col[deck - 2] = HANGING;
            }
        } else {
            // 手すり(縄の代わりの柵。4 つごとに 2 段の柱)
            boolean post = Math.floorMod(u * 3 + v * 5, 4) == 0;
            col[deck] = STRIPPED;
            col[deck + 1] = FENCE;
            if (post) col[deck + 2] = FENCE;
        }
    }

    /** 大木 k(幹・根・足場・手すり・小屋・階段・樹冠)。 */
    private static void tree(int k, int u, int v, BlockState[] col, int g) {
        int[] t = TREES[k];
        int du = u - t[0], dv = v - t[1];
        double d = Math.hypot(du, dv);
        if (d > CROWN_RX + 2) return;
        int plat = g + PLAT;
        boolean stairs = k == STAIR_TREES[0] || k == STAIR_TREES[1];
        // 幹と根
        double flare = TRUNK + 1.5;
        if (d <= TRUNK) {
            int top = k == WATCH_TREE ? plat + WATCH_Y - 1 : plat + CROWN_Y + 2;
            for (int i = g + 1; i <= top; i++) col[i] = LOG;
            crown(k, u, v, du, dv, col, plat);
            if (k == WATCH_TREE) watch(u, v, d, col, plat);
            return;
        }
        if (d <= flare && Noise.rand01(u, v, SEED + 7) < 0.6) {
            col[g + 1] = WOOD;
            if (d <= TRUNK + 0.8) col[g + 2] = WOOD;
        }
        // 螺旋の階段(南の 2 本)。始まりは村の中心の向き
        double a = Math.atan2(du, -dv);
        if (a < 0) a += Math.PI * 2;
        double a0 = Math.atan2(-t[0], t[1]) + 0.5;
        double s = ((a - a0) % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2) / (Math.PI * 2);
        double last = (double) PLAT / RISE - PLAT / RISE;
        if (stairs) {
            for (int turn = 0; turn * RISE <= PLAT; turn++) {
                double h = (s + turn) * RISE;
                if (h > PLAT || h < 1) continue;
                int yb = g + (int) Math.floor(h);
                boolean half = h - Math.floor(h) >= 0.5;
                if (d >= STAIR_IN && d < STAIR_OUT) {
                    col[yb] = SPRUCE;
                    int feet = yb + 1;
                    if (half) col[feet++] = SLAB;
                    for (int i = feet; i <= feet + 2 && i < col.length; i++) col[i] = AIR;
                } else if (d >= STAIR_OUT && d < STAIR_OUT + 1 && h >= 2 && yb + 1 < plat) {
                    col[yb + 1] = FENCE;
                }
            }
        }
        // 足場(階段の最後の 3 段の高さの所は穴)と、手すり
        boolean hole = stairs && d >= STAIR_IN && d < STAIR_OUT && s >= last - 0.27 && s <= last + 0.01;
        boolean onBridge = bridge(k, u, v) != null && bridge(k, u, v)[1] <= 2.5 || bridge((k + 5) % 6, u, v) != null && bridge((k + 5) % 6, u, v)[1] <= 2.5;
        if ((d <= DECK || inHut(k, u, v, 0)) && !hole) {
            col[plat] = SPRUCE;
            for (int i = plat + 1; i <= plat + 3; i++) col[i] = AIR;
            // 足場の下の梁と吊り灯
            if (d > DECK - 1 && Math.floorMod(Math.round(Math.toDegrees(a)), 45) < 6) col[plat - 1] = STRIPPED;
            if (Math.abs(d - (DECK - 1.5)) < 0.5 && Math.floorMod(Math.round(Math.toDegrees(a)), 60) < 5) {
                col[plat - 1] = CHAIN;
                col[plat - 2] = HANGING;
            }
        } else if (d > DECK && d <= DECK + 1 && !inHut(k, u, v, 0) && !onBridge) {
            col[plat] = STRIPPED;
            col[plat + 1] = FENCE;
            col[plat + 2] = FENCE;
        }
        // 小屋(足場の外側)
        if (inHut(k, u, v, 1)) hutCol(k, u, v, col, plat);
        // 足場の上の物(干し物・卓・木箱)
        if (d <= DECK - 1 && !inHut(k, u, v, 1)) Detail.DECK.draw(u, v, col, plat);
        // 縄梯子(地上から足場へ。見張り台の木は樹冠の上まで)
        int[] lad = ladder(k);
        if (lad != null && u == lad[0] && v == lad[1]) {
            int top = k == WATCH_TREE ? plat + WATCH_Y : plat;
            BlockState l = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.values()[lad[2]]);
            for (int i = g + 1; i <= top; i++) col[i] = l;
            for (int i = plat + 1; i <= plat + 2; i++) if (k != WATCH_TREE) col[i] = AIR;
        }
        if (k == WATCH_TREE) watch(u, v, d, col, plat);
        crown(k, u, v, du, dv, col, plat);
        // 枝(樹冠の中へ 4 方)
        int cy = plat + CROWN_Y;
        if ((du == 0 || dv == 0) && d <= CROWN_RX - 2 && !(lad != null && u == lad[0] && v == lad[1])) col[cy - 2 + (int) (d / 3)] = WOOD;
    }

    /** 大木 k の縄梯子の列と向き({u, v, Direction の番号})。梯子の無い木は null。幹の村の側(内向き)の、幹のすぐ外。 */
    public static int[] ladder(int k) {
        if (k != LADDER_TREES[0] && k != LADDER_TREES[1]) return null;
        double[] o = out(k);
        int lu = TREES[k][0] - (int) Math.round(o[0] * (TRUNK + 0.5)), lv = TREES[k][1] - (int) Math.round(o[1] * (TRUNK + 0.5));
        // 向き = 幹から梯子の側(大きい方の成分)
        Direction f = Math.abs(o[0]) >= Math.abs(o[1]) ? (o[0] > 0 ? Direction.WEST : Direction.EAST) : (o[1] > 0 ? Direction.NORTH : Direction.SOUTH);
        while (Math.hypot(lu - f.getStepX() - TREES[k][0], lv - f.getStepZ() - TREES[k][1]) > TRUNK) {
            lu -= f.getStepX();
            lv -= f.getStepZ();
        }
        return new int[] {lu, lv, f.ordinal()};
    }

    /** 見張り台(樹冠の上の床・手すり・灯り)。 */
    private static void watch(int u, int v, double d, BlockState[] col, int plat) {
        int wy = plat + WATCH_Y;
        int[] lad = ladder(WATCH_TREE);
        boolean ladderCol = lad != null && u == lad[0] && v == lad[1];
        if (d <= WATCH_R) {
            if (!ladderCol) col[wy] = SPRUCE;
            for (int i = wy + 1; i <= wy + 3; i++) col[i] = AIR;
            if (d < 0.5) col[wy + 1] = LANTERN;
        } else if (d <= WATCH_R + 1) {
            col[wy] = STRIPPED;
            col[wy + 1] = FENCE;
            for (int i = wy + 2; i <= wy + 3; i++) col[i] = AIR;
            if (Math.floorMod(u * 3 + v * 7, 5) == 0) {
                col[wy + 2] = FENCE;
                col[wy + 3] = LANTERN;
            }
        }
    }

    /** 物の置き場(登録の後に初めて作る)。地上の物と、足場の上の物。 */
    private static final class Detail {
        static final TownDetail.Props GROUND = new TownDetail.Props(groundProps());
        static final TownDetail.Props DECK = new TownDetail.Props(deckProps());
    }

    /** 地上の空き地(道・広場・建物・幹と根・階段の外)に、暮らしの物を詰める。建物の扉の脇に薪と物置。 */
    private static List<TownDetail.Prop> groundProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        for (Building b : BUILDINGS) {
            int[] s = b.doorstep();
            int du = b.door() % 2 == 0 ? 3 : 0, dv = b.door() % 2 == 1 ? 3 : 0;
            p.add(new TownDetail.Prop(b.id().equals("shop") ? TownDetail.Type.CRATES : TownDetail.Type.WOODPILE, s[0] - du, s[1] - dv, b.door(), Noise.hash(b.cu(), b.cv(), SEED + 40)));
        }
        java.util.function.BiPredicate<Integer, Integer> free = (u, v) -> {
            double r = Math.hypot(u, v);
            if (r > R - 3 || r <= PLAZA_R + 2 || path(u, v)) return false;
            for (Building b : BUILDINGS) if (Math.abs(u - b.cu()) <= b.half() + 3 && Math.abs(v - b.cv()) <= b.half() + 3) return false;
            for (int k = 0; k < 6; k++) {
                boolean stairs = k == STAIR_TREES[0] || k == STAIR_TREES[1];
                if (Math.hypot(u - TREES[k][0], v - TREES[k][1]) <= (stairs ? STAIR_OUT + 2 : TRUNK + 3)) return false;
            }
            return true;
        };
        TownDetail.fill(p, R - 3, 7, SEED + 41, free, new TownDetail.Type[] {TownDetail.Type.WOODPILE, TownDetail.Type.SHED, TownDetail.Type.FLOWERS,
                TownDetail.Type.GARDEN, TownDetail.Type.CHOP_BLOCK, TownDetail.Type.HAYSTACK, TownDetail.Type.LAUNDRY, TownDetail.Type.CRATES});
        return p;
    }

    /** 足場の上(階段の木と梯子の脇は外す): 内向き 5〜6 の所に干し物・卓・木箱。 */
    private static List<TownDetail.Prop> deckProps() {
        List<TownDetail.Prop> p = new ArrayList<>();
        TownDetail.Type[] kinds = {TownDetail.Type.LAUNDRY, TownDetail.Type.TERRACE, null, null, TownDetail.Type.CRATES, TownDetail.Type.TERRACE};
        for (int k = 0; k < 6; k++) {
            if (kinds[k] == null) continue;
            double[] o = out(k);
            double dist = kinds[k] == TownDetail.Type.LAUNDRY ? 5 : 6.5;
            int cu = TREES[k][0] - (int) Math.round(o[0] * dist), cv = TREES[k][1] - (int) Math.round(o[1] * dist);
            // 干し物の線は、内向きと直角(大きい方の成分の軸と直角)
            int facing = Math.abs(o[0]) >= Math.abs(o[1]) ? 1 : 0;
            int[] lad = ladder(k);
            if (lad != null) {
                // 梯子の出口の横へずらす
                cu += Math.abs(o[0]) >= Math.abs(o[1]) ? 0 : 3;
                cv += Math.abs(o[0]) >= Math.abs(o[1]) ? 3 : 0;
            }
            p.add(new TownDetail.Prop(kinds[k], cu, cv, facing, Noise.hash(k, 9, SEED)));
        }
        return p;
    }

    /** 樹冠(足場より上。小屋の屋根の上にも被さる。木ごとに少し大きさを変える)。 */
    private static void crown(int k, int u, int v, int du, int dv, BlockState[] col, int plat) {
        int rx = CROWN_RX + Math.floorMod(Noise.hash(k, 3, SEED), 3) - 1;
        int cy = plat + CROWN_Y;
        for (int i = cy - CROWN_RY; i <= cy + CROWN_RY && i < col.length; i++) {
            double e = (du * du + dv * dv) / (double) (rx * rx) + (i - cy) * (i - cy) / (double) (CROWN_RY * CROWN_RY);
            if (e > 1 || i <= plat + 3 || !col[i].isAir()) continue;
            if (Noise.fbm((u + i) / 4.0, (v - i) / 4.0, 2, SEED + 9) > 0.78 + 0.2 * e) continue;
            double p = Noise.rand01(u * 7 + i, v, SEED + 10);
            col[i] = p < 0.6 ? DARK_LEAVES : p < 0.85 ? OAK_LEAVES : AZALEA;
        }
    }

    /** 小屋(5×5、壁は皮を剥いだ唐檜の丸太と板、扉は幹の向き、屋根は濃い樫の階段)。 */
    private static void hutCol(int k, int u, int v, BlockState[] col, int plat) {
        int[] h = hut(k);
        int du = u - h[0], dv = v - h[1];
        boolean foot = Math.abs(du) <= HUT_HALF && Math.abs(dv) <= HUT_HALF;
        boolean edge = foot && (Math.abs(du) == HUT_HALF || Math.abs(dv) == HUT_HALF);
        boolean corner = Math.abs(du) == HUT_HALF && Math.abs(dv) == HUT_HALF;
        double[] o = out(k);
        // 扉は幹の側(外向きの逆)
        int door = Math.abs(o[0]) >= Math.abs(o[1]) ? (o[0] > 0 ? 3 : 1) : (o[1] > 0 ? 0 : 2);
        boolean doorHere = switch (door) {
            case 0 -> dv == -HUT_HALF && du == 0;
            case 1 -> du == HUT_HALF && dv == 0;
            case 2 -> dv == HUT_HALF && du == 0;
            default -> du == -HUT_HALF && dv == 0;
        };
        if (edge) {
            for (int i = plat + 1; i <= plat + 3; i++) {
                int y = i - plat;
                if (doorHere && y <= 2) col[i] = door(Blocks.SPRUCE_DOOR, facing(door), y == 2);
                else if (corner) col[i] = SPRUCE_LOG;
                else if (y == 2 && (du == 0 || dv == 0)) col[i] = GLASS;
                else col[i] = Math.floorMod(Noise.hash(k, i, SEED + 11), 2) == 0 ? STRIPPED : SPRUCE;
            }
        } else if (foot && du == 0 && dv == 0) {
            // 宝箱の場所(今は印の箱だけ)と、天井の吊り灯(作り直し 2026-11-18: 照明)
            col[plat + 1] = BARREL_LIKE;
            col[plat + 5] = HANGING;
        } else if (foot) {
            TownDetail.furnish(h[0] - HUT_HALF, h[1] - HUT_HALF, h[0] + HUT_HALF, h[1] + HUT_HALF, door, TownDetail.Role.HOUSE, SEED + 50 + k, u, v, col, plat);
        }
        // 屋根: 四方から上がる(中は板)
        int ring = Math.max(Math.abs(du), Math.abs(dv));
        int y = plat + 4 + (HUT_HALF + 1 - ring);
        if (ring == HUT_HALF + 1) {
            Direction up = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? Direction.WEST : Direction.EAST) : (dv > 0 ? Direction.NORTH : Direction.SOUTH);
            col[plat + 3] = stair(Blocks.DARK_OAK_STAIRS, up);
        } else if (ring == 0) {
            col[y - 1] = DARK;
        } else {
            Direction up = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? Direction.WEST : Direction.EAST) : (dv > 0 ? Direction.NORTH : Direction.SOUTH);
            col[plat + 4 + (HUT_HALF - ring)] = stair(Blocks.DARK_OAK_STAIRS, up);
            for (int i = plat + 4; i < plat + 4 + (HUT_HALF - ring); i++) col[i] = DARK;
        }
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
