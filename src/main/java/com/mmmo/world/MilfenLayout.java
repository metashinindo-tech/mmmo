package com.mmmo.world;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 交易都市ミルフェン(リーフェの大都市。依頼者の参考画像 docs/ref/leafe/IMG_0786・0787・0788 を写す。純関数)。
 * 外から順に: 円い城壁(暗い石の壁・桃色の台・金の柵、20 度ごとに金の冠の塔)→ 水路の輪 → 島(南と東は砂浜、西と北は灰色の岩山)。
 * 島の北西の高台に城(型 `milfen_castle`、正面は南)。真ん中の広場と転移地点は今のまま(WorldShape.plaza)。
 * 街道の 2 か所(北北東・西南西)に、水路を渡る石の橋と城壁の門。広場の西から、高台の南の縁に沿う坂で城の前の段へ。
 * 高台の西・北・東は岩の裾(崖と岩肌)。島の家は STAMPS の家の型を、平らな所へ広場を向けて置く(houses())。
 * 町の家・施設・像の塔の像は後で足す(このファイルの STAMPS)。
 */
public final class MilfenLayout {

    private MilfenLayout() {}

    public static final WorldLayout.City CITY = WorldLayout.city("milfen");
    public static final int CX = CITY.x(), CZ = CITY.z(), G = CITY.y();

    /** 半径: 描く範囲・城壁の外・城壁の内・水路の内(= 島の縁)・砂浜の始まり。 */
    public static final int R = 140, WALL_OUT = 136, WALL_IN = 132, MOAT_IN = 112, BEACH = 104;
    /** 水路の水面と底(地面からの高さ)。城壁の上と塔の上。 */
    public static final int WATER = -1, BED = -7, WALL_TOP = 6, TOWER_TOP = 14, TOWER_HALF = 4;
    /** 城の高台(地面からの高さと範囲。広場の北西)。 */
    public static final int PLATEAU = 20, P_U0 = -80, P_U1 = 4, P_V0 = -80, P_V1 = -8;
    /** 城へ上る坂(高台の南の縁に沿って、広場の西から西へ 2 マスで 1 段。上り切った所から高台の城の前の段へ)。 */
    public static final int RAMP_U0 = -8, RAMP_U1 = -56, RAMP_V0 = -7, RAMP_V1 = -2;
    /** 街道の向き(広場から、北北東 = ノクトへ、西南西 = 最初の町へ)。 */
    static final double[][] GATES = {norm(140, -550), norm(-160, 80)};
    /** 道の半分の幅。 */
    public static final double ROAD_HALF = 2.5;

    private static final int SEED = WorldShape.SEED + 4100;

    /** 町(広場の周りの平らな所)の道と建物(tools/gen_milfen.py。作り直し: 依頼者の指示 2026-11-18)。 */
    public static final TownPlan PLAN = new TownPlan("milfen", CX, CZ, G);
    /** 町の所の半径。 */
    public static final int TOWN_R = 90;
    /** 前の家と施設の型(版 66 まで)。作り直しで前の建物の残りを消すため、地形のブロックの一覧へ入れる。 */
    private static final List<String> LEGACY_STAMPS = List.of("milfen_house", "milfen_house_turret", "milfen_mansion", "milfen_hall", "milfen_guild",
            "milfen_inn", "milfen_shop", "milfen_bank", "milfen_smithy");

    /**
     * 町の所(高さ 0 にそろえ、道と建物は PLAN)。高台・坂・岩山・畑・入江から離れた、広場の周りの所。tools/gen_milfen.py の town と同じ式(雑音は使わない)。
     */
    public static boolean town(int u, int v) {
        double r = Math.hypot(u, v);
        if (r > TOWN_R || plateauOut(u, v) < 9 || (u < -4 && v < 6)) return false;
        for (int[] p : PEAKS) if (Math.hypot(u - p[0], v - p[1]) < p[3] * 1.25 + 4) return false;
        if (r >= FIELD_R0 - 4) {
            double a = Math.toDegrees(Math.atan2(v, u));
            if (a >= FIELD_A0 - 4 && a <= FIELD_A1 + 4) return false;
        }
        return creekDist(u, v) > CREEK_HALF + 5;
    }

    /** 城。原点 = 型の (0, 0, 0)(正面の左手前の角の床)。 */
    public static final Stamps.Placed CASTLE = new Stamps.Placed("milfen_castle", CX - 4, G + PLATEAU, CZ - 18, 2);
    // 城の中のカジノ(依頼者の決定 2026-11-21。docs/notes/p4-casino.md)。値は城の型の中の位置(tools/gen_builds.py の casino_interior と揃える)。
    // 型は 180 度回して置くので、世界の位置は castleX・castleZ で出す。歩く高さは CASINO_Y
    public static final int CASINO_Y = G + PLATEAU + 1;
    /** スロット台の列(型の z、正面の側 = 人の立つ z、レバーの側 = 台の x に足す値)と、台の x。 */
    public static final int[][] CASINO_SLOT_ROWS = {{31, 30, -1}, {32, 33, 1}, {39, 38, -1}, {40, 41, 1}};
    public static final int[] CASINO_SLOT_XS = {10, 12, 14, 16, 18, 20};
    /** 1 階の右のスロットの島(依頼者の指示 2026-11-22: 広く使う)。 */
    public static final int[][] CASINO_SLOT_ROWS2 = {{31, 30, -1}, {32, 33, 1}};
    public static final int[] CASINO_SLOT_XS2 = {37, 39, 41, 43};
    /** 2 階(依頼者の指示 2026-11-22: 城の 2 階も使って広く)の歩く高さ。1 階の右の奥の大階段(型の x 45〜47、z 30 から奥へ上る)で上がる。 */
    public static final int CASINO_UPPER = 14, CASINO_UPPER_Y = CASINO_Y + CASINO_UPPER;
    /** 両替の係・景品の係の立つ所と、客の立つ所(型の x, z)。 */
    public static final int[] CASINO_CASHIER = {37, 12}, CASINO_CASHIER_FRONT = {34, 12}, CASINO_PRIZE = {27, 47}, CASINO_PRIZE_FRONT = {27, 45};

    /** 遊びの机(② 2026-11-21。本館の右): 種類(TableSpot.Kind の番号)、客から見て左手前のブロックの型の x・z、横の数。奥は CASINO_TABLE_ROWS。型の中では客が東を向く(配り手は x=46)。 */
    // 並び: 種類、x、z、横の数、奥の数、客の向き(0 = 型の東、1 = 型の西)、階(0 = 1 階、1 = 2 階)。2026-11-22: ルーレット・ブラックジャック・ポーカーは 2 階へ移し、2 つずつに
    public static final int[][] CASINO_TABLES = {{0, 9, 28, 6, 2, 0, 1}, {1, 9, 37, 5, 2, 0, 1}, {2, 21, 37, 5, 2, 0, 1},
            // ③ 2026-11-21: 魔物レース(左の翼。客は型の西を向く)と魔物の闘技(右の翼。客は型の東を向く)
            {3, 2, 38, 8, 3, 1, 0}, {4, 53, 36, 5, 3, 0, 0},
            {0, 15, 28, 6, 2, 0, 1}, {1, 15, 37, 5, 2, 0, 1}, {2, 21, 28, 5, 2, 0, 1},
            // 宝箱とミミック(依頼者の選択 2026-11-27。2 階の真ん中の大塔の南。横 4 × 奥 3)
            {5, 30, 36, 4, 3, 0, 1}, {5, 30, 42, 4, 3, 0, 1}};
    /** 配り手の立つ所(型の x, z。机の順。2 つ目の机には配り手を置かない = null)。 */
    public static final int[][] CASINO_DEALERS = {{11, 31}, {11, 39}, {23, 39}, {-1, 34}, {56, 38}, null, null, null, null, null};

    /** パチンコ台(④ 2026-11-21。右の翼の東の壁ぎわ。横 2 × 縦 2): 左下のブロックの型の x・z(型の中で正面は西。もう半分は z + 1)。 */
    public static final int[][] CASINO_PACHINKO = {{61, 29}, {61, 32}, {61, 35}, {61, 38}, {61, 41}, {61, 44}};

    public static int castleX(int lx) {
        return CASTLE.x() - lx;
    }

    public static int castleZ(int lz) {
        return CASTLE.z() - lz;
    }
    /** 家の型(参考 0786・0787 の島の家、0793 の館、0757 の赤い大屋根の館)。 */
    public static final List<String> HOUSE_TYPES = List.of("milfen_house", "milfen_house_turret", "milfen_mansion", "milfen_hall", "milfen_house");

    /** 施設(型と、置きたい向き = 広場からの角度。度、東 = 0・南 = 90)。参考 0793・0757 を写した型。 */
    public static final String[][] FACILITIES = {{"milfen_guild", "90"}, {"milfen_inn", "20"}, {"milfen_shop", "-28"}, {"milfen_bank", "122"},
            {"milfen_smithy", "56"}};
    /** 城壁の塔の上の像(参考 0786・0787)。塔の番号 k(角度 = k × 20 度)と型。 */
    static final Object[][] STATUES = {{-7, "statue_eagle"}, {-5, "statue_angel"}, {-2, "statue_griffon"}, {0, "statue_deer"}, {2, "statue_eagle"},
            {4, "statue_angel"}, {6, "statue_griffon"}, {8, "statue_deer"}};
    /** 木の型(参考の明るい丸い木と暗い針葉樹)。 */
    public static final List<String> TREE_TYPES = List.of("tree_round_a", "tree_round_b", "tree_spruce");
    /** 帆船(参考 0786)。水路の南東。 */
    public static final Stamps.Placed SHIP = new Stamps.Placed("milfen_ship", CX + (int) Math.round(122 * Math.cos(Math.toRadians(75))), G + WATER,
            CZ + (int) Math.round(122 * Math.sin(Math.toRadians(75))), 1);

    /** 置く型のうち、扉の前へ歩いて行ける物(城・施設・家)。初めて使う時に決める(下の岩山の表などを先に読むため)。 */
    public static List<Stamps.Placed> stamps() {
        return Holder.ALL;
    }

    /** 飾り(木・亭)。島の上。 */
    public static List<Stamps.Placed> decor() {
        return Holder.DECOR;
    }

    /** 城壁と水路の上の飾り(像・帆船)。 */
    public static List<Stamps.Placed> outer() {
        return Holder.OUTER;
    }

    private static final class Holder {
        static final Stamps.Placed GAZEBO = gazebo();
        static final List<Stamps.Placed> ALL = build();
        static final List<Stamps.Placed> DECOR = trees(ALL);
        static final List<Stamps.Placed> OUTER = outerBuild();
        static final int[][] BOX_ALL = boxes(ALL), BOX_DECOR = boxes(DECOR), BOX_OUTER = boxes(OUTER);
    }

    /** 島の家(売り家の候補。economy/CityHouses)。作り直した町の家。 */
    public static List<Town1.B> houses() {
        return PLAN.buildings.stream().filter(b -> b.kind().equals("house")).toList();
    }

    private static int[][] boxes(List<Stamps.Placed> l) {
        int[][] b = new int[l.size()][];
        for (int i = 0; i < b.length; i++) b[i] = l.get(i).box();
        return b;
    }

    private static List<Stamps.Placed> build() {
        List<Stamps.Placed> out = new java.util.ArrayList<>();
        out.add(CASTLE);   // 町の施設と家は PLAN(作り直し 2026-11-18)
        return List.copyOf(out);
    }

    private static List<Stamps.Placed> outerBuild() {
        List<Stamps.Placed> out = new java.util.ArrayList<>();
        double mid = (WALL_IN + WALL_OUT) / 2.0;
        for (Object[] s : STATUES) {
            double a = Math.toRadians((Integer) s[0] * 20);
            int tu = (int) Math.round(Math.cos(a) * mid), tv = (int) Math.round(Math.sin(a) * mid);
            // 正面(型の北)を島の真ん中へ向ける
            double fx = -Math.cos(a), fz = -Math.sin(a);
            int rot = Math.abs(fx) > Math.abs(fz) ? (fx > 0 ? 1 : 3) : (fz > 0 ? 2 : 0);
            out.add(new Stamps.Placed((String) s[1], CX + tu, G + TOWER_TOP + 1, CZ + tv, rot));
        }
        out.add(SHIP);
        return List.copyOf(out);
    }

    /** 砂浜の亭(南東の砂浜の上、島の縁に近い所)。 */
    private static Stamps.Placed gazebo() {
        double a = Math.toRadians(GAZEBO_ANG);
        int u = (int) Math.round(GAZEBO_R * Math.cos(a)), v = (int) Math.round(GAZEBO_R * Math.sin(a));
        return new Stamps.Placed("milfen_gazebo", CX + u, G + Math.max(1, height(u, v)), CZ + v, 0);
    }

    /** 亭の角度と半径。 */
    static final int GAZEBO_ANG = 48, GAZEBO_R = 98;

    /**
     * 木を置く(純関数): 7 ブロックの格子の点を雑音でずらし、島の草の所(道・広場・坂・畑・小川・砂浜・建物の近くの外)へ。
     * 高い所と北は針葉樹、ほかは丸い木。
     */
    static List<Stamps.Placed> trees(List<Stamps.Placed> builds) {
        int[][] bx = boxes(builds);
        int[] gz = Holder.GAZEBO.box();
        List<Stamps.Placed> out = new java.util.ArrayList<>();
        for (int u = -105; u <= 105; u += 7) for (int v = -105; v <= 105; v += 7) {
            if (Noise.fbm(u / 23.0, v / 23.0, 2, SEED + 61) < 0.47) continue;
            int tu = u + (int) Math.round((Noise.rand01(u, v, SEED + 63) - 0.5) * 5), tv = v + (int) Math.round((Noise.rand01(v, u, SEED + 65) - 0.5) * 5);
            double r = Math.hypot(tu, tv);
            if (r >= BEACH - 3 || r <= WorldShape.PLAZA_R + 6) continue;
            if (road(tu, tv) || roadDist(tu, tv) <= ROAD_HALF + 2 || ramp(tu, tv) || rampClear(tu, tv) < 3 || field(tu, tv) || creekDist(tu, tv) <= CREEK_HALF + 2) continue;
            if (town(tu, tv) || nearPlan(tu, tv, 5)) continue;   // 町の所の木は PLAN が植える
            int h = height(tu, tv);
            if (h >= 30) continue;
            int slope = Math.max(Math.abs(height(tu + 1, tv) - h), Math.abs(height(tu, tv + 1) - h));
            if (slope > 2) continue;
            int wx = CX + tu, wz = CZ + tv;
            boolean near = false;
            for (int[] b : bx) if (wx >= b[0] - 4 && wx <= b[2] + 4 && wz >= b[1] - 4 && wz <= b[3] + 4) near = true;
            if (wx >= gz[0] - 4 && wx <= gz[2] + 4 && wz >= gz[1] - 4 && wz <= gz[3] + 4) near = true;
            if (near) continue;
            boolean conifer = tv < -40 || h >= 12 || Noise.rand01(tu, tv, SEED + 67) < 0.2;
            String type = conifer ? "tree_spruce" : TREE_TYPES.get(Noise.rand01(tv, tu, SEED + 69) < 0.6 ? 0 : 1);
            out.add(new Stamps.Placed(type, wx, G + h, wz, (int) (Noise.rand01(tu, tv, SEED + 71) * 4)));
        }
        out.add(Holder.GAZEBO);
        return out;
    }

    /** 町の建物の箱から m マス以内か。 */
    private static boolean nearPlan(int u, int v, int m) {
        for (Town1.B b : PLAN.buildings) if (u >= b.u0() - m && u <= b.u1() + m && v >= b.v0() - m && v <= b.v1() + m) return true;
        return false;
    }

    /** 岩山(u, v, 高さ, 半径)。道のそばでは低くする。 */
    private static final int[][] PEAKS = {{-98, -20, 40, 26}, {-94, 22, 30, 22}, {-24, -100, 44, 24}, {34, -90, 34, 24}, {62, -62, 26, 22},
            {-60, -98, 30, 18}, {-104, -60, 36, 18}};

    private static double[] norm(double x, double z) {
        double l = Math.hypot(x, z);
        return new double[] {x / l, z / l};
    }

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= WALL_OUT * WALL_OUT + 2 * WALL_OUT;
    }

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState AIR = of(Blocks.AIR), WATER_S = of(Blocks.WATER), STONE = of(Blocks.STONE), ANDESITE = of(Blocks.ANDESITE), TUFF = of(Blocks.TUFF),
            GRAVEL = of(Blocks.GRAVEL), SAND = of(Blocks.SAND), DIRT = of(Blocks.DIRT), CLAY = of(Blocks.CLAY), STONE_BRICKS = of(Blocks.STONE_BRICKS),
            MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS), DEEP_BRICKS = of(Blocks.DEEPSLATE_BRICKS), DEEP_TILES = of(Blocks.DEEPSLATE_TILES),
            POLISHED_DEEP = of(Blocks.POLISHED_DEEPSLATE), GRANITE = of(Blocks.POLISHED_GRANITE), TERRACOTTA = of(Blocks.TERRACOTTA), GOLD = of(Blocks.RAW_GOLD_BLOCK),
            HONEY = of(Blocks.HONEYCOMB_BLOCK), SHINE = of(Blocks.GOLD_BLOCK), SANDSTONE = of(Blocks.SMOOTH_SANDSTONE), COBBLE = of(Blocks.COBBLESTONE),
            BAMBOO_FENCE = of(Blocks.BAMBOO_FENCE), LANTERN = of(Blocks.LANTERN), GRASS = of(Blocks.GRASS_BLOCK), SHORT = of(Blocks.SHORT_GRASS),
            ANDESITE_ROCK = of(Blocks.POLISHED_ANDESITE), MOSS = of(Blocks.MOSS_BLOCK), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE),
            FARMLAND = Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7),
            WHEAT = Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7),
            CARROTS = Blocks.CARROTS.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7),
            POTATOES = Blocks.POTATOES.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7), COARSE = of(Blocks.COARSE_DIRT),
            SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), OAK_LOG = of(Blocks.OAK_LOG),
            SPRUCE_SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.TOP);

    private static BlockState stair(Block b, Direction f) {
        return b.defaultBlockState().setValue(StairBlock.FACING, f);
    }

    public static final List<Block> BLOCKS = List.of(Blocks.WATER, Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.GRAVEL, Blocks.SAND, Blocks.DIRT, Blocks.CLAY,
            Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_GRANITE,
            Blocks.TERRACOTTA, Blocks.RAW_GOLD_BLOCK, Blocks.HONEYCOMB_BLOCK, Blocks.GOLD_BLOCK, Blocks.SMOOTH_SANDSTONE, Blocks.COBBLESTONE, Blocks.BAMBOO_FENCE,
            Blocks.LANTERN, Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICK_STAIRS,
            Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.FARMLAND, Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.COARSE_DIRT, Blocks.SPRUCE_PLANKS,
            Blocks.SPRUCE_FENCE, Blocks.OAK_LOG, Blocks.SPRUCE_SLAB);

    /** 型を含めた全部のブロック(地形の作り直しの一覧へ)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        java.util.List<String> ids = new java.util.ArrayList<>(HOUSE_TYPES);
        ids.add(CASTLE.id());
        for (String[] f : FACILITIES) ids.add(f[0]);
        for (Object[] st : STATUES) ids.add((String) st[1]);
        ids.addAll(TREE_TYPES);
        ids.add("milfen_gazebo");
        ids.add(SHIP.id());
        ids.addAll(LEGACY_STAMPS);
        out.addAll(Stamps.blocks(ids));
        out.addAll(PLAN.blocks());
        return out;
    }

    // ---- 形(純関数)

    /** 畑(参考 0786 の島の西の段々の畑): 広場からの角度 FIELD_A0〜A1 度・半径 FIELD_R0〜R1 の帯。 */
    static final int FIELD_A0 = 104, FIELD_A1 = 142, FIELD_R0 = 72, FIELD_R1 = 98;

    static boolean field(int u, int v) {
        double r = Math.hypot(u, v);
        if (r < FIELD_R0 || r > FIELD_R1) return false;
        double a = Math.toDegrees(Math.atan2(v, u));
        return a >= FIELD_A0 && a <= FIELD_A1 && roadDist(u, v) > ROAD_HALF + 2;
    }

    /** 小川(参考 0786 の島の中の水と木の橋): 水路から島の東へ入る入江。角度 CREEK_A 度、半径 CREEK_R0 から水路まで。 */
    static final int CREEK_A = -14, CREEK_R0 = 80, CREEK_HALF = 3, BRIDGE_R = 92, BRIDGE_HALF = 1;

    /** 小川の中心線までの距離(入江の奥は丸く閉じる)。 */
    static double creekDist(int u, int v) {
        double a = Math.toRadians(CREEK_A), cu = Math.cos(a), cv = Math.sin(a);
        double t = u * cu + v * cv;
        // 少しうねらせる
        double side = u * cv - v * cu + Math.sin(t / 9.0) * 2;
        if (t >= CREEK_R0) return Math.abs(side);
        return Math.hypot(side, CREEK_R0 - t);
    }

    static boolean creek(int u, int v) {
        return creekDist(u, v) <= CREEK_HALF + (Math.hypot(u, v) - CREEK_R0) / 18.0 && Math.hypot(u, v) < MOAT_IN;
    }

    /** 木の橋の上(小川をまたぐ、半径 BRIDGE_R の所)。 */
    static boolean bridgeDeck(int u, int v) {
        double a = Math.toRadians(CREEK_A);
        double t = u * Math.cos(a) + v * Math.sin(a);
        return Math.abs(t - BRIDGE_R) <= BRIDGE_HALF && creekDist(u, v) <= CREEK_HALF + 4;
    }

    /** 道(広場から門へ)の中心線までの距離(門の向きの半直線)。 */
    static double roadDist(int u, int v) {
        double best = 1e9;
        for (double[] g : GATES) {
            double t = u * g[0] + v * g[1];
            if (t < 0) continue;
            best = Math.min(best, Math.abs(u * g[1] - v * g[0]));
        }
        return best;
    }

    static boolean road(int u, int v) {
        return roadDist(u, v) <= ROAD_HALF && Math.hypot(u, v) > WorldShape.PLAZA_R;
    }

    static boolean plateau(int u, int v) {
        // 西・北・東の縁は雑音でゆらす(岩の高台に見せる)。南の縁(坂と擁壁)はまっすぐ
        int j = (int) Math.round((Noise.fbm(u / 11.0, v / 11.0, 2, SEED + 51) - 0.5) * 10);
        return u >= P_U0 + Math.max(0, j) && u <= P_U1 - Math.max(0, -j) && v >= P_V0 + Math.max(0, j) && v <= P_V1 && Math.hypot(u, v) < MOAT_IN - 4;
    }

    static boolean ramp(int u, int v) {
        return u <= RAMP_U0 && u >= RAMP_U1 && v >= RAMP_V0 && v <= RAMP_V1;
    }

    /** 坂の高さ(u = −8 で 0、西へ 2 マスで 1 段、上は高台の高さ)。 */
    static int rampH(int u) {
        return Math.max(0, Math.min(PLATEAU, (RAMP_U0 - u) / 2));
    }

    /** 坂を上り切った所(高台の柵の切れ目)。 */
    static boolean rampTop(int u) {
        return u <= RAMP_U0 - 2 * PLATEAU && u >= RAMP_U1;
    }

    /** 地面の高さ(G からの差)。島の外は水路の底。 */
    public static int height(int u, int v) {
        double r = Math.hypot(u, v);
        if (r >= MOAT_IN) return BED + (r > WALL_IN - 3 ? 1 : 0);
        if (plateau(u, v)) return PLATEAU;
        if (ramp(u, v)) return rampH(u);
        if (v > P_V1 && v <= RAMP_V1 + 1 && u <= RAMP_U0 && u >= P_U0) return 0;   // 坂の南の縁(広場からの道)
        if (r <= WorldShape.PLAZA_R + 1) return 0;
        if (town(u, v)) return 0;   // 町の所は平ら(作り直し 2026-11-18)
        if (creek(u, v)) return -4;
        double base;
        if (r >= BEACH) base = -2.0 * (r - BEACH) / (MOAT_IN - BEACH);
        else base = 1.2 * (Noise.fbm(u / 40.0, v / 40.0, 2, SEED + 1) - 0.5) * 4 + Math.min(1, r / 30.0) * 1.0;
        double peak = 0;
        double clear = Math.min(roadDist(u, v) - ROAD_HALF - 2, Math.min(rampClear(u, v), plateauClear(u, v)));
        double damp = Math.max(0, Math.min(1, clear / 10.0));
        for (int[] p : PEAKS) {
            double d = Math.hypot(u - p[0], v - p[1]) / p[3];
            if (d >= 1.25) continue;
            double rough = Noise.fbm(u / 9.0, v / 9.0, 3, SEED + 7) - 0.5;
            double hgt = p[2] * Math.pow(Math.max(0, 1 - d * d * 0.7), 1.3) + rough * 10 * Math.max(0, 1 - d);
            peak = Math.max(peak, hgt);
        }
        // 高台の西・北・東の岩の裾(南は坂と石の擁壁)
        double skirt = 0;
        double pc = plateauOut(u, v);
        boolean sw = v > P_V1 && u < RAMP_U1 - 2;   // 坂より西の南の面
        if (pc > 0 && pc <= 16 && (v <= P_V1 || sw)) skirt = PLATEAU - 1.4 * pc + (Noise.fbm(u / 7.0, v / 7.0, 3, SEED + 9) - 0.5) * 8;
        double roadDamp = Math.max(0, Math.min(1, (roadDist(u, v) - ROAD_HALF - 2) / 10.0));
        // 岩の張り出し(高台の縁のすぐ外。道の際まで、急な岩の段): 東と南の面を岩らしく
        double crag = 0;
        if (pc > 0 && pc <= 7 && (v <= P_V1 || sw)) {
            double room = Math.max(0, Math.min(1, (roadDist(u, v) - ROAD_HALF - 0.5) / 2.0));
            crag = (PLATEAU - 2.8 * pc + (Noise.fbm(u / 4.0, v / 4.0, 3, SEED + 57) - 0.5) * 9) * room;
        }
        double h = Math.max(base, Math.max(peak * damp, Math.max(skirt * roadDamp, crag)));
        if (r > BEACH - 6) h = Math.min(h, Math.max(base, 2 + (MOAT_IN - r) * 1.5));
        return (int) Math.round(h);
    }

    private static double rampClear(int u, int v) {
        if (u > RAMP_U0 + 4 || u < RAMP_U1 - 8) return 99;
        return v < RAMP_V0 ? RAMP_V0 - v : v > RAMP_V1 ? v - RAMP_V1 : 0;
    }

    /** 高台の外への距離(中は 0)。 */
    private static double plateauOut(int u, int v) {
        double du = u < P_U0 ? P_U0 - u : u > P_U1 ? u - P_U1 : 0;
        double dv = v < P_V0 ? P_V0 - v : v > P_V1 ? v - P_V1 : 0;
        return Math.hypot(du, dv);
    }

    private static double plateauClear(int u, int v) {
        double du = u < P_U0 ? P_U0 - u : u > P_U1 ? u - P_U1 : 0;
        double dv = v < P_V0 ? P_V0 - v : v > P_V1 ? v - P_V1 : 0;
        return du == 0 && dv == 0 ? 0 : Math.hypot(du, dv) + 4;   // 高台の縁は崖のまま(少しだけ離す)
    }

    // ---- 描く

    public static void overlay(int x, int z, BlockState[] col) {
        int u = x - CX, v = z - CZ, g = G - WorldShape.MIN_Y;
        double r = Math.hypot(u, v);
        for (int i = g - 10; i < Math.min(col.length, g + 120); i++) col[i] = AIR;
        int h = height(u, v);
        int top = g + h;
        for (int i = g - 10; i <= top; i++) col[i] = STONE;
        if (r >= MOAT_IN && r < WALL_IN) {
            // 水路
            col[top] = r < MOAT_IN + 3 ? SAND : (Noise.rand01(x, z, SEED + 3) < 0.3 ? CLAY : GRAVEL);
            for (int i = top + 1; i <= g + WATER; i++) col[i] = WATER_S;
            bridge(u, v, r, col, g);
            apply(x, z, outer(), Holder.BOX_OUTER, col);
            return;
        }
        if (r >= WALL_IN) {
            wall(x, z, u, v, r, col, g);
            apply(x, z, outer(), Holder.BOX_OUTER, col);
            return;
        }
        surface(x, z, u, v, r, h, col, g);
        if (bridgeDeck(u, v) && !creek(u, v) && h <= 1) bridgeAt(u, v, col, g);   // 橋の両岸の取り付き
        apply(x, z, decor(), Holder.BOX_DECOR, col);
        apply(x, z, stamps(), Holder.BOX_ALL, col);
        PLAN.apply(x, z, col);
    }

    private static void apply(int x, int z, List<Stamps.Placed> l, int[][] bx, BlockState[] col) {
        for (int i = 0; i < bx.length; i++) {
            int[] b = bx[i];
            if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) l.get(i).apply(x, z, col);
        }
    }

    private static void surface(int x, int z, int u, int v, double r, int h, BlockState[] col, int g) {
        int top = g + h;
        if (ramp(u, v) && !plateau(u, v)) {
            col[top] = STONE_BRICKS;
            for (int i = g; i < top; i++) col[i] = v == RAMP_V1 ? rock(x, i, z) : STONE_BRICKS;   // 谷側の面は岩
            int next = rampH(u - 1);
            if (next > h && u - 1 >= RAMP_U1) col[top + 1] = stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST);
            if (v == RAMP_V1 && h > 1) {      // 谷側の手すり(南の縁)
                col[top + 1] = BAMBOO_FENCE.setValue(FenceBlock.EAST, true).setValue(FenceBlock.WEST, true);
                if (Math.floorMod(u, 8) == 0) col[top + 2] = LANTERN;
            }
            return;
        }
        if (plateau(u, v)) {
            boolean edge = !plateau(u - 1, v) || !plateau(u + 1, v) || !plateau(u, v - 1) || v == P_V1;
            // 城の前の段と坂からの道は石畳、ほかは草
            boolean walk = v >= P_V1 - 9 || (u <= RAMP_U0 - 2 * PLATEAU + 2 && u >= RAMP_U1);
            col[top] = walk ? ((u + v & 1) == 0 ? STONE_BRICKS : POLISHED_DEEP) : TownDetail.grass(x, z, SEED + 53);
            // 高台の面は岩(参考 0788: 城の下の灰色の岩肌、ところどころ苔)
            for (int i = g - 10; i < top; i++) col[i] = rock(x, i, z);
            if (edge && !(v == P_V1 && rampTop(u))) col[top + 1] = BAMBOO_FENCE;
            return;
        }
        if (road(u, v)) {
            col[top] = TownDetail.path(x, z, SEED + 11);
            return;
        }
        if (creek(u, v)) {
            col[top] = Noise.rand01(x, z, SEED + 73) < 0.4 ? GRAVEL : SAND;
            for (int i = top + 1; i <= g + WATER; i++) col[i] = WATER_S;
            if (bridgeDeck(u, v)) bridgeAt(u, v, col, g);
            return;
        }
        if (field(u, v)) {
            int slope0 = Math.max(Math.abs(height(u + 1, v) - h), Math.abs(height(u, v + 1) - h));
            if (slope0 <= 1 && h >= 0) {
                // 半径 3 ごとの帯で作物を変え、帯の境は土の畝(参考の色違いの段々)
                int band = (int) Math.floor(r / 3.0);
                for (int i = top - 3; i < top; i++) col[i] = DIRT;
                if (Math.floorMod(band, 4) == 3) {
                    col[top] = COARSE;
                } else {
                    col[top] = FARMLAND;
                    col[top + 1] = switch (Math.floorMod(band * 7 + (int) Math.floor(Math.toDegrees(Math.atan2(v, u)) / 8), 3)) {
                        case 0 -> WHEAT;
                        case 1 -> CARROTS;
                        default -> POTATOES;
                    };
                }
                return;
            }
        }
        // 岩山の肌: 急な所と高い所は岩、平らな所は草
        int slope = Math.max(Math.max(Math.abs(height(u + 1, v) - h), Math.abs(height(u - 1, v) - h)),
                Math.max(Math.abs(height(u, v + 1) - h), Math.abs(height(u, v - 1) - h)));
        if (r >= BEACH - 2 && h <= 1) {
            col[top] = SAND;
            col[top - 1] = SAND;
        } else if (slope >= 2 || h >= 14) {
            double q = Noise.rand01(x, z, SEED + 13);
            col[top] = q < 0.45 ? STONE : q < 0.75 ? ANDESITE : q < 0.9 ? TUFF : ANDESITE_ROCK;
            if (slope <= 1 && h >= 14 && Noise.rand01(x, z, SEED + 15) < 0.5) col[top] = GRASS;
        } else {
            col[top] = TownDetail.grass(x, z, SEED + 17);
            for (int i = top - 3; i < top; i++) col[i] = DIRT;
            if (col[top] == GRASS && Noise.rand01(x, z, SEED + 19) < 0.18) col[top + 1] = SHORT;
        }
    }

    /** 木の橋(参考 0786: 小川をまたぐ板の橋。真ん中が少し高い弓なり、両側に柵)。 */
    private static void bridgeAt(int u, int v, BlockState[] col, int g) {
        double d = creekDist(u, v);
        int deck = g + 1 + (d <= CREEK_HALF - 1 ? 1 : 0);
        double a = Math.toRadians(CREEK_A);
        double t = u * Math.cos(a) + v * Math.sin(a);
        boolean rail = Math.abs(t - BRIDGE_R) > BRIDGE_HALF - 0.5;
        for (int i = deck + 1; i <= deck + 3; i++) col[i] = AIR;
        col[deck] = SPRUCE_PLANKS;
        if (col[deck - 1] == AIR || col[deck - 1] == WATER_S) col[deck - 1] = SPRUCE_SLAB_TOP;
        if (rail && d <= CREEK_HALF + 3) {
            col[deck + 1] = SPRUCE_FENCE;
            if (Math.abs(d - (CREEK_HALF + 1)) < 0.6) {
                col[deck + 1] = OAK_LOG;
                col[deck + 2] = LANTERN;
            }
        }
        // 橋脚(小川の両岸の際)
        if (Math.abs(d - CREEK_HALF) < 0.6) for (int i = g + BED + 3; i < deck; i++) col[i] = OAK_LOG;
    }

    /** 岩肌(石・安山岩・凝灰岩・丸石、ところどころ苔)。 */
    private static BlockState rock(int x, int y, int z) {
        double q = Noise.rand01(x * 3 + y * 7, z * 5 - y, SEED + 77);
        double moss = Noise.fbm(x / 6.0, (z + y) / 6.0, 2, SEED + 79);
        if (moss > 0.66) return q < 0.5 ? MOSS : MOSSY_COBBLE;
        return q < 0.35 ? STONE : q < 0.6 ? ANDESITE : q < 0.75 ? TUFF : q < 0.88 ? ANDESITE_ROCK : COBBLE;
    }

    /** 門の向きの近く(城壁と水路を渡る橋の範囲)。 */
    static boolean gateLine(int u, int v, double half) {
        for (double[] gt : GATES) {
            double t = u * gt[0] + v * gt[1];
            if (t > MOAT_IN - 4 && Math.abs(u * gt[1] - v * gt[0]) <= half) return true;
        }
        return false;
    }

    private static void bridge(int u, int v, double r, BlockState[] col, int g) {
        if (!gateLine(u, v, ROAD_HALF + 1)) return;
        boolean rail = !gateLine(u, v, ROAD_HALF);
        col[g] = rail ? STONE_BRICKS : COBBLE;
        // 橋脚(8 ブロックごと)
        if (((int) Math.round(r)) % 8 == 0) for (int i = g + BED; i < g; i++) col[i] = STONE_BRICKS;
        else col[g - 1] = stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH).setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
        if (rail) {
            col[g + 1] = BAMBOO_FENCE;
            if (((int) Math.round(r)) % 8 == 0) {
                col[g + 1] = GOLD;
                col[g + 2] = LANTERN;
            }
        }
    }

    private static void wall(int x, int z, int u, int v, double r, BlockState[] col, int g) {
        if (r >= WALL_OUT) {   // 城壁の外の縁
            col[g] = TownDetail.grass(x, z, SEED + 21);
            for (int i = g - 10; i < g; i++) col[i] = i < g - 3 ? STONE : DIRT;
            for (int i = g + 1; i < col.length && i < g + 120; i++) col[i] = AIR;
            if (gateLine(u, v, ROAD_HALF)) col[g] = TownDetail.path(x, z, SEED + 11);
            return;
        }
        boolean gate = gateLine(u, v, ROAD_HALF);
        // 塔(20 度ごと。門の所は門の塔)
        double ang = Math.atan2(v, u);
        double step = Math.toRadians(20);
        double k = Math.round(ang / step);
        double ta = k * step;
        double tu = Math.cos(ta) * (WALL_IN + WALL_OUT) / 2.0, tv = Math.sin(ta) * (WALL_IN + WALL_OUT) / 2.0;
        boolean nearGate = false;
        for (double[] gt : GATES) if (Math.abs(Math.atan2(Math.sin(ang - Math.atan2(gt[1], gt[0])), Math.cos(ang - Math.atan2(gt[1], gt[0])))) < Math.toRadians(4.5)) nearGate = true;
        boolean tower = Math.abs(u - tu) <= TOWER_HALF && Math.abs(v - tv) <= TOWER_HALF && !nearGate;
        int base = g + BED;
        for (int i = base; i < col.length && i < g + 120; i++) col[i] = AIR;
        for (int i = g - 10; i <= base; i++) col[i] = STONE;
        if (gate) {
            for (int i = base; i < g; i++) col[i] = STONE_BRICKS;
            col[g] = COBBLE;
            boolean side = !gateLine(u, v, ROAD_HALF - 0.5);
            // 門の上のアーチ(高さ 5 から上は壁)
            for (int i = g + 6; i <= g + WALL_TOP + 2; i++) col[i] = i == g + 6 ? stone(u, v, i) : DEEP_BRICKS;
            col[g + WALL_TOP + 3] = GOLD;
            if (side) col[g + 5] = DEEP_BRICKS;
            return;
        }
        if (tower) {
            boolean rim = Math.abs(u - tu) == TOWER_HALF || Math.abs(v - tv) == TOWER_HALF;
            int top = g + TOWER_TOP;
            for (int i = base; i <= top; i++) {
                int y = i - g;
                BlockState s;
                if (y <= 0) s = GRANITE;                                  // 桃色の台
                else if (y <= 2) s = TERRACOTTA;
                else if (y >= TOWER_TOP - 2) s = rim ? GOLD : HONEY;      // 金の冠
                else s = rim ? stone(u, v, i) : AIR;
                col[i] = s;
            }
            col[top] = rim ? GOLD : SANDSTONE;
            if (rim && ((u + v) & 1) == 0) {
                col[top + 1] = GOLD;
                if ((Math.abs(u - (int) tu) == TOWER_HALF) && (Math.abs(v - (int) tv) == TOWER_HALF)) {
                    col[top + 2] = SHINE;
                    col[top + 3] = LANTERN;
                }
            }
            if (!rim) col[top] = SANDSTONE;
            return;
        }
        // 壁: 水路側に桃色の台、上は暗い石、上に金の柵と柱
        int topY = g + WALL_TOP;
        for (int i = base; i <= topY; i++) {
            int y = i - g;
            col[i] = y <= 0 ? (r < WALL_IN + 1 ? GRANITE : STONE_BRICKS) : y == WALL_TOP ? POLISHED_DEEP : stone(u, v, i);
        }
        boolean outer = r >= WALL_OUT - 1, inner = r < WALL_IN + 1;
        if (outer || inner) {
            boolean post = Math.floorMod((int) Math.round(Math.toDegrees(ang) * 2), 6) == 0;
            col[topY + 1] = post ? GOLD : BAMBOO_FENCE;
            if (post) col[topY + 2] = LANTERN;
        }
    }

    private static BlockState stone(int u, int v, int y) {
        double q = Noise.rand01(u * 7 + y, v, SEED + 31);
        return q < 0.6 ? DEEP_BRICKS : q < 0.85 ? DEEP_TILES : POLISHED_DEEP;
    }
}
