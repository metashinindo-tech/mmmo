package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * エルダ大森林の茸の町マイセラ(P4。純関数。配置 A「大茸の傘の下」、傘は赤と茶を混ぜる: 依頼者の決定 2026-11-12)。
 * 町の真ん中に町全体を覆う大茸。柄の中は空洞で、1 階がギルド、螺旋の階段で傘の上の見晴らしへ登れる。
 * 傘の裏は灯り(シュルームライト・吊り灯籠)と、光の差す穴。柄の周りが広場(転移地点)、放射の通り 4 本と輪の通り。
 * 家は茸の家(低い丸型・背の高い塔型)、傘は赤(白い斑点)と茶。飾りの強い家は光る斑点。薬師の塔と薬草の庭。
 * 作り直し(依頼者の指示 2026-11-18): 施設・家・通りの灯りと庭は tools/gen_mycela.py が書く型({@link #PLAN})。放射の通りを幅 7 に広げた(輪の通りは幅 5)。
 * 座標は町の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class MycelaLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("mycela");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲(中心からの距離)。 */
    public static final int R = 62;
    /** 大茸: 柄の半径、傘の半径、傘の上の高さ(中心)、傘の裏の高さ(中心)。 */
    public static final double STEM_R = 8, STEM_IN = 6.5, CAP_R = 54;
    public static final int CAP_TOP = 46, CAP_UNDER = 32;
    /** 柄の中の螺旋の階段(内と外の半径、1 周の上がり幅、始まりの向き)と、てっぺんの見晴らしの高さ。 */
    public static final double STAIR_IN = 3.5, STAIR_OUT = 6.5, A0 = Math.PI + 0.3;
    public static final int RISE = 12, DECK = CAP_TOP;
    /** 広場の半径、輪の通り(中心の半径)、放射の通りの半幅(幅 7)、輪の通りの半幅(幅 5)、転移地点(v)。 */
    public static final int PLAZA_R = 16, RING = 34, HALF = 3, RING_HALF = 2, LODE_V = 13;

    private static final int SEED = WorldShape.SEED + 1300;
    /** 光の差す穴(傘の中の位置と半径)。 */
    private static final int[][] HOLES = {{30, -18, 3}, {-26, 24, 3}, {-34, -20, 2}, {22, 34, 2}};

    /** 施設・家・通りの灯りと庭(作り直し 2026-11-18: tools/gen_mycela.py が書く型と mycela.json)。 */
    public static final TownPlan PLAN = new TownPlan("mycela", CX, CZ, G);

    private MycelaLayout() {}

    // ---- 通り

    private static boolean plaza(int u, int v) {
        double r = Math.hypot(u, v);
        return r <= PLAZA_R && r > STEM_R;
    }

    /** 放射の通り(東西南北)と輪の通り。 */
    private static boolean street(int u, int v) {
        double r = Math.hypot(u, v);
        if (r <= PLAZA_R) return false;
        if ((Math.abs(u) <= HALF || Math.abs(v) <= HALF) && r <= R) return true;
        return Math.abs(r - RING) <= RING_HALF;
    }

    /** 型の建物の足元(傘の四角、縁 m を含む)か。 */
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

    /** 茸のブロックの面(全部を「内側」= ひだにするか)。 */
    private static BlockState pores(Block b) {
        return b.defaultBlockState().setValue(HugeMushroomBlock.UP, false).setValue(HugeMushroomBlock.DOWN, false).setValue(HugeMushroomBlock.NORTH, false)
                .setValue(HugeMushroomBlock.SOUTH, false).setValue(HugeMushroomBlock.EAST, false).setValue(HugeMushroomBlock.WEST, false);
    }

    private static final BlockState AIR = of(Blocks.AIR), GRASS = of(Blocks.GRASS_BLOCK), MYCELIUM = of(Blocks.MYCELIUM), PODZOL = of(Blocks.PODZOL),
            MOSS = of(Blocks.MOSS_BLOCK), PATH = of(Blocks.DIRT_PATH), PACKED_MUD = of(Blocks.PACKED_MUD), MUD_BRICKS = of(Blocks.MUD_BRICKS),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), STEM = of(Blocks.MUSHROOM_STEM),
            RED_CAP = of(Blocks.RED_MUSHROOM_BLOCK), BROWN_CAP = of(Blocks.BROWN_MUSHROOM_BLOCK), GILLS = pores(Blocks.RED_MUSHROOM_BLOCK),
            SHROOM = of(Blocks.SHROOMLIGHT), RED_SMALL = of(Blocks.RED_MUSHROOM), BROWN_SMALL = of(Blocks.BROWN_MUSHROOM),
            SPRUCE = of(Blocks.SPRUCE_PLANKS), BIRCH = of(Blocks.BIRCH_PLANKS), CALCITE = of(Blocks.CALCITE), GLASS = of(Blocks.GLASS),
            FENCE = of(Blocks.SPRUCE_FENCE), CHAIN = of(Blocks.CHAIN), LODESTONE = of(Blocks.LODESTONE), LANTERN = of(Blocks.LANTERN),
            HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), ANVIL = of(Blocks.ANVIL),
            CAULDRON = of(Blocks.WATER_CAULDRON), FERN = of(Blocks.FERN), ALLIUM = of(Blocks.ALLIUM), LILY = of(Blocks.LILY_OF_THE_VALLEY),
            AZURE = of(Blocks.AZURE_BLUET), BLUE_ORCHID = of(Blocks.BLUE_ORCHID), SHORT_GRASS = of(Blocks.SHORT_GRASS), ROOTED = of(Blocks.ROOTED_DIRT),
            CHIMNEY = of(Blocks.COBBLESTONE_WALL), TUFF = of(Blocks.TUFF),
            STONE = of(Blocks.STONE), ANDESITE = of(Blocks.ANDESITE), DEEP = of(Blocks.COBBLED_DEEPSLATE), STRIPPED_SPRUCE = of(Blocks.STRIPPED_SPRUCE_LOG),
            AZALEA = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true),
            MOSS_CARPET = of(Blocks.MOSS_CARPET);

    /** このファイルが使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ足す)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.MYCELIUM, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.DIRT_PATH, Blocks.PACKED_MUD,
            Blocks.MUD_BRICKS, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK,
            Blocks.SHROOMLIGHT, Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS, Blocks.CALCITE, Blocks.GLASS,
            Blocks.SPRUCE_FENCE, Blocks.CHAIN, Blocks.LODESTONE, Blocks.LANTERN, Blocks.SPRUCE_SLAB, Blocks.ANVIL, Blocks.WATER_CAULDRON, Blocks.FERN,
            Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.AZURE_BLUET, Blocks.BLUE_ORCHID, Blocks.SHORT_GRASS, Blocks.ROOTED_DIRT,
            Blocks.COBBLESTONE_WALL, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.DARK_OAK_DOOR, Blocks.TUFF, Blocks.STONE, Blocks.ANDESITE,
            Blocks.COBBLED_DEEPSLATE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.AZALEA_LEAVES, Blocks.MOSS_CARPET, Blocks.VINE, Blocks.SPRUCE_STAIRS, Blocks.GLOW_LICHEN);

    // ---- 大茸の形

    /** 傘の上の高さ(r = 中心からの距離)。 */
    public static int capTop(double r) {
        return G + (int) Math.round(CAP_TOP - 26 * (r / CAP_R) * (r / CAP_R));
    }

    /** 傘の裏の高さ(縁は垂れ下がる)。 */
    public static int capUnder(double r) {
        double t = r / CAP_R;
        double y = CAP_UNDER - 10 * t * t * t * t;
        if (r > CAP_R - 4) y -= (r - (CAP_R - 4)) * 2;
        return G + (int) Math.round(y);
    }

    // ---- 苔の崖と洞の家(作り直し 2026-11-15、案 1): 町の北東と北西の外れに苔むした崖。崖の面に掘った家が並ぶ

    /** 崖の面の半径、崖の高さ、崖の弧(北からの角度の幅。北の通りの前は空ける)、洞の家の角度。 */
    public static final double CLIFF_R = 55.5;
    public static final int CLIFF_H = 13, ARC_MIN = 16, ARC_MAX = 80;
    public static final int[] DWELLINGS = {24, 38, 52, 66, -24, -38, -52, -66};
    /** 洞の家の部屋の半幅(弧に沿って)・奥行き・高さ。 */
    public static final int ROOM_HALF = 2, ROOM_DEPTH = 4, ROOM_H = 4;

    /** 北から時計回りの角度(度、−180〜180)。 */
    private static double angle(int u, int v) {
        return Math.toDegrees(Math.atan2(u, -v));
    }

    /** 崖の中か(地面より上を岩で埋める所)。 */
    public static boolean cliffCol(int u, int v) {
        double r = Math.hypot(u, v), a = Math.abs(angle(u, v));
        return r >= CLIFF_R && r <= R + 0.5 && a >= ARC_MIN && a <= ARC_MAX;
    }

    private static BlockState rock(int u, int v, int i) {
        double q = Noise.rand01(u * 7 + i, v * 5 - i, SEED + 80);
        return q < 0.3 ? STONE : q < 0.5 ? MOSSY_COBBLE : q < 0.65 ? TUFF : q < 0.8 ? ANDESITE : q < 0.9 ? DEEP : COBBLE;
    }

    private static void cliff(int u, int v, double r, BlockState[] col, int g) {
        double a = angle(u, v), aa = Math.abs(a);
        // 崖の面の前の 1 マス: 面を這う蔦と光る苔
        if (r >= CLIFF_R - 1 && r < CLIFF_R && aa >= ARC_MIN && aa <= ARC_MAX) {
            Direction toFace = Math.abs(u) >= Math.abs(v) ? (u > 0 ? Direction.EAST : Direction.WEST) : (v > 0 ? Direction.SOUTH : Direction.NORTH);
            // 洞の家の前: 庇と、扉の脇の灯り
            for (int dk : DWELLINGS) {
                double t = (a - dk) * Math.PI / 180 * CLIFF_R;
                if (Math.abs(t) > ROOM_HALF + 1.5) continue;
                if (Math.abs(t) <= ROOM_HALF + 1) col[g + ROOM_H + 1] = Blocks.SPRUCE_STAIRS.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StairBlock.FACING, toFace.getOpposite());
                if ((int) Math.round(Math.abs(t)) == ROOM_HALF + 1) col[g + 1] = LANTERN;
                return;
            }
            if (Noise.rand01(u * 13, v * 11, SEED + 81) < 0.4) {
                int top = g + CLIFF_H - 1, len = 3 + Math.floorMod(Noise.hash(u, v, SEED + 82), 7);
                for (int i = top; i > Math.max(g + 3, top - len); i--) if (col[i].isAir())
                    col[i] = Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(toFace), true);
            }
            return;
        }
        if (!cliffCol(u, v)) return;
        // 高さ: 面から 3.5 マスは平ら、その先は外へ下る。上はでこぼこ
        double out = r - CLIFF_R;
        int bump = (int) Math.round(Noise.fbm(u / 7.0, v / 7.0, 2, SEED + 83) * 4) - 2;
        int h = out < 3.5 ? CLIFF_H + bump : (int) Math.round((CLIFF_H + bump) * Math.max(0, (R + 0.5 - r) / (R + 0.5 - CLIFF_R - 3.5)));
        // 端(弧の両端)はなだらかに
        double edge = Math.min(aa - ARC_MIN, ARC_MAX - aa);
        if (edge < 5) h = (int) Math.round(h * (0.4 + 0.12 * edge));
        for (int i = g + 1; i <= g + h; i++) col[i] = rock(u, v, i);
        if (h > 0) {
            col[g + h] = Noise.rand01(u * 3, v * 7, SEED + 84) < 0.75 ? MOSS : rock(u, v, g + h);
            double p = Noise.rand01(u * 5, v * 9, SEED + 85);
            if (p < 0.18) col[g + h + 1] = AZALEA;
            else if (p < 0.4) col[g + h + 1] = MOSS_CARPET;
            else if (p < 0.45) col[g + h + 1] = FERN;
        }
        // 洞の家
        for (int k = 0; k < DWELLINGS.length; k++) dwelling(k, u, v, r, a, col, g);
    }

    /** 洞の家: 崖の面に掘った部屋。面に木の枠・扉の口・窓・小さな庇と灯り。1 つおきに上に窓と露台。 */
    private static void dwelling(int k, int u, int v, double r, double a, BlockState[] col, int g) {
        double t = (a - DWELLINGS[k]) * Math.PI / 180 * CLIFF_R;  // 弧に沿った距離
        double p = r - CLIFF_R;                                   // 面からの奥行き
        if (Math.abs(t) > ROOM_HALF + 1.5 || p > ROOM_DEPTH + 1) return;
        int at = (int) Math.round(t);
        boolean face = p < 1;
        if (Math.abs(t) <= ROOM_HALF + 0.5 && p < ROOM_DEPTH + 0.5) {
            // 部屋の中(床は板、天井の真ん中に吊り灯り)
            col[g] = SPRUCE;
            for (int i = g + 1; i <= g + ROOM_H; i++) col[i] = AIR;
            if (face) {
                // 面: 枠の柱と梁、扉の口、窓
                for (int y = 1; y <= ROOM_H + 1; y++) {
                    int i = g + y;
                    if (Math.abs(at) == ROOM_HALF + 0 && Math.abs(t) > ROOM_HALF - 0.5) col[i] = STRIPPED_SPRUCE;
                    else if (y == ROOM_H + 1) col[i] = STRIPPED_SPRUCE;
                    else if (at == 0 && y <= 2) col[i] = AIR;
                    else if (Math.abs(at) == 1 && y == 2) col[i] = GLASS;
                    else col[i] = y == ROOM_H ? STRIPPED_SPRUCE : CALCITE;
                }
            } else if (Math.abs(t) < 0.5 && Math.abs(p - ROOM_DEPTH / 2.0) < 0.5) col[g + ROOM_H] = HANGING;
            // 上の窓と露台(1 つおき)
            if (k % 2 == 0 && face) {
                col[g + ROOM_H + 3] = Math.abs(at) <= 1 ? (at == 0 ? GLASS : STRIPPED_SPRUCE) : col[g + ROOM_H + 3];
            }
            return;
        }
    }

    private static boolean hole(int u, int v) {
        for (int[] h : HOLES) if (Math.hypot(u - h[0], v - h[1]) <= h[2]) return true;
        return false;
    }

    // ---- 描く

    /** 列 (x, z) を描く(WorldShape.fill が呼ぶ)。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.hypot(u, v), q = Noise.rand01(x, z, SEED + 3);
        for (int i = g + 1; i < Math.min(col.length, g + CAP_TOP + 8); i++) col[i] = AIR;
        ground(u, v, r, q, col, g);
        cap(u, v, r, col);
        stem(u, v, r, col, g);
        PLAN.apply(x, z, col);
        cliff(u, v, r, col, g);
        if (u == 0 && v == LODE_V) col[g + 1] = LODESTONE;
    }

    private static void ground(int u, int v, double r, double q, BlockState[] col, int g) {
        if (plaza(u, v)) {
            col[g] = q < 0.3 ? MOSSY_COBBLE : q < 0.6 ? PACKED_MUD : MUD_BRICKS;
            // 広場の灯り(茸の柄の柱にシュルームライト)
            if (Math.abs(r - 14.5) < 0.5 && Math.floorMod(Math.round(Math.toDegrees(Math.atan2(u, v))), 45) < 4 && Math.abs(u) > HALF && Math.abs(v) > HALF) {
                col[g + 1] = STEM;
                col[g + 2] = STEM;
                col[g + 3] = SHROOM;
            }
            return;
        }
        if (street(u, v)) {
            boolean edge = (Math.abs(u) == HALF || Math.abs(v) == HALF) || Math.abs(Math.abs(r - RING) - RING_HALF) < 0.5;
            col[g] = edge ? (q < 0.5 ? MOSSY_COBBLE : PACKED_MUD) : q < 0.15 ? ROOTED : TownDetail.path(CX + u, CZ + v, SEED + 32);
            return;
        }
        col[g] = r < CAP_R - 6 ? (q < 0.45 ? MYCELIUM : q < 0.7 ? PODZOL : q < 0.85 ? MOSS : GRASS) : q < 0.3 ? PODZOL : GRASS;
        double p = Noise.rand01(u * 7, v * 3, SEED + 4);
        if (p < 0.05) col[g + 1] = RED_SMALL;
        else if (p < 0.10) col[g + 1] = BROWN_SMALL;
        else if (p < 0.13) col[g + 1] = FERN;
        else if (p < 0.15) col[g + 1] = BLUE_ORCHID;
        else if (p < 0.17) col[g + 1] = ALLIUM;
        else if (p < 0.24 && r > CAP_R - 8) col[g + 1] = SHORT_GRASS;
        // 庭の小さな茸(柄 2 + 小さな傘)
        int gu = Math.floorMod(u, 11), gv = Math.floorMod(v, 11);
        int hh = Noise.hash(Math.floorDiv(u, 11), Math.floorDiv(v, 11), SEED + 5);
        int su = Math.floorMod(hh, 7) + 2, sv = Math.floorMod(hh >> 3, 7) + 2;
        if (Math.floorMod(hh >> 6, 3) == 0 && Math.abs(gu - su) <= 1 && Math.abs(gv - sv) <= 1 && r > PLAZA_R + 3 && r < 56 && !nearRoad(u - (gu - su), v - (gv - sv))) {
            BlockState capB = Math.floorMod(hh >> 9, 2) == 0 ? RED_CAP : BROWN_CAP;
            if (gu == su && gv == sv) {
                col[g + 1] = STEM;
                col[g + 2] = STEM;
            }
            col[g + 3] = capB;
        }
    }

    /** 小さな茸の場所が、通り・広場・建物の近くか。 */
    private static boolean nearRoad(int u, int v) {
        for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) if (street(u + du, v + dv) || plaza(u + du, v + dv)) return true;
        return nearPlan(u, v, 2);
    }

    /** 大茸の傘(上は赤に白い斑点、裏はひだ。灯りと光の穴)。 */
    private static void cap(int u, int v, double r, BlockState[] col) {
        if (r > CAP_R || hole(u, v)) return;
        int top = capTop(r) - WorldShape.MIN_Y, under = capUnder(r) - WorldShape.MIN_Y;
        boolean spot = Noise.fbm(u / 5.0, v / 5.0, 2, SEED + 6) > 0.66;
        for (int i = under; i <= top; i++) col[i] = i == under ? GILLS : i >= top - 1 && spot ? STEM : RED_CAP;
        // 裏の灯り: シュルームライトと吊り灯籠
        if (r > STEM_R + 2) {
            if (Math.floorMod(u, 7) == 3 && Math.floorMod(v, 7) == 3) col[under - 1] = SHROOM;
            else if (Math.floorMod(u + 4, 9) == 0 && Math.floorMod(v + 4, 9) == 0 && under - 4 > WorldShape.MIN_Y) {
                for (int i = under - 3; i < under; i++) col[i] = CHAIN;
                col[under - 4] = HANGING;
            }
        }
    }

    /** 大茸の柄(中は空洞。1 階はギルド、螺旋の階段で傘の上へ)。 */
    private static void stem(int u, int v, double r, BlockState[] col, int g) {
        if (r > STEM_R + 0.5) return;
        int deck = g + DECK;
        // 柄の壁(南に 3 幅の入口、ところどころ窓)
        if (r > STEM_IN) {
            for (int i = g + 1; i < capUnder(r) - WorldShape.MIN_Y; i++) col[i] = STEM;
            if (v > 0 && Math.abs(u) <= 1) for (int i = g + 1; i <= g + 3; i++) col[i] = AIR;
            if ((Math.abs(u) <= 1 || Math.abs(v) <= 1) && !(v > 0 && Math.abs(u) <= 1)) {
                for (int i = g + 6; i < deck - 2; i += 9) col[i] = SHROOM;
            }
            // 傘の上に出た柄の縁(見晴らしの手すり)
            for (int i = capTop(r) - WorldShape.MIN_Y + 1; i <= deck; i++) col[i] = STEM;
            // 柵は 2 段(1 段だと探索が柵の上を歩く)
            col[deck + 1] = FENCE;
            col[deck + 2] = FENCE;
            return;
        }
        // 中: 床、真ん中の柱、螺旋の階段
        col[g] = r < 2.5 ? STEM : SPRUCE;
        for (int i = g + 1; i <= deck + 3 && i < col.length; i++) col[i] = AIR;
        if (r < 2.5) {
            for (int i = g + 1; i < deck; i++) col[i] = Math.floorMod(i - g, 8) == 4 ? SHROOM : STEM;
        }
        double a = Math.atan2(u, -v);
        if (a < 0) a += Math.PI * 2;
        double s = ((a - A0) % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2) / (Math.PI * 2);
        for (int turn = 0; turn * RISE <= DECK; turn++) {
            double h = (s + turn) * RISE;
            if (h > DECK || h < 1) continue;
            int yb = g + (int) Math.floor(h);
            boolean half = h - Math.floor(h) >= 0.5;
            if (r >= STAIR_IN && r < STAIR_OUT) {
                col[yb] = SPRUCE;
                int feet = yb + 1;
                if (half) col[feet++] = SLAB;
                for (int i = feet; i <= feet + 2 && i < col.length; i++) col[i] = AIR;
            }
        }
        // 見晴らしの床(階段の最後の 3 段の高さの所は穴: 床が階段の頭を塞がないように)
        double last = (double) DECK / RISE - DECK / RISE;
        boolean open = r >= STAIR_IN && r < STAIR_OUT && s >= last - 0.27 && s <= last + 0.01;
        if (!open && r >= 2.5) col[deck] = SPRUCE;
        if (r < 2.5) col[deck] = STEM;
        if (r < 1.5) col[deck + 1] = LANTERN;
        // 1 階の受付の机
        if (r >= 2.5 && r < 3.5 && v < 0 && Math.abs(u) <= 2) col[g + 1] = SLAB;
    }

    /** 地形のブロックへ足す物(このファイルの物と型の物)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(PLAN.blocks());
        return out;
    }
}
