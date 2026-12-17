package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;

/**
 * エルダ大森林の「千年樹の洞」(上へ登るダンジョンの 4 つ目。docs/notes/p4-climb.md)の形(純関数。マインクラフトのクラスを使わない)。
 * <p>
 * 森の真ん中に立つ千年の大樹。根元は板根が四方へ張り出して地面を掴み、幹は縦の筋(畝と溝)がねじれながら上り、苔が北側に厚い。
 * 幹の中は森の民が刳り抜いた洞の間(階ごとに 1 つ)。幹の外を木の棚と階段が巻き、途切れた所は蔓が伸び縮みして橋になる。
 * 幹の頂は折れて平らな受け皿になり、5 本の大枝(後ろの 3 本は低くから、前の左右の 2 本は縁から)が空へ広がって葉の冠を作る。
 * 受け皿が闘技場で、樹冠の主が枝から枝へ糸を張り、繭を吊るしている。北の縁の大きなこぶの中が宝の間。
 * <p>
 * 座標: u = 東、y = 地面からの高さ、v = 南。格子は (u + NX, y + BELOW, v + NZ)。値は材の番号(下位 8 ビット)・向き(8〜9)・上半分(10)。
 */
public final class TreeShape {

    public static final int NX = 58, NZ = 58, NY = 168, BELOW = 8;
    public static final int SX = NX * 2 + 1, SZ = NZ * 2 + 1;
    public static final int N = 0, E = 1, S = 2, W = 3, TOP = 1 << 10;

    public static final String[] M_NAMES = {
            "air", "grass_block", "dirt", "coarse_dirt", "podzol", "moss_block", "moss_carpet", "rooted_dirt", "fern", "brown_mushroom",
            "dark_oak_log", "spruce_log", "oak_log", "stripped_dark_oak_wood", "stripped_spruce_wood", "stripped_oak_log", "oak_wood", "spruce_planks",
            "spruce_stairs", "spruce_slab", "spruce_fence", "oak_planks", "dark_oak_planks", "oak_leaves", "azalea_leaves", "flowering_azalea_leaves",
            "brown_mushroom_block", "mushroom_stem", "shroomlight", "lantern", "chain", "hanging_roots", "cobweb", "white_wool", "gold_block", "water",
            "spruce_slab_top", "mossy_cobblestone", "red_mushroom_block", "white_carpet", "dark_oak_stairs", "mangrove_roots", "muddy_mangrove_roots",
            "stripped_spruce_log", "dark_oak_wood", "lantern_floor", "soul_lantern_floor"};
    public static final byte AIR = 0, GRASS = 1, DIRT = 2, COARSE = 3, PODZOL = 4, MOSS = 5, MOSS_C = 6, ROOTED = 7, FERN = 8, MUSHROOM = 9, DARK_LOG = 10,
            SPRUCE_LOG = 11, OAK_LOG = 12, S_DARK = 13, S_SPRUCE = 14, S_OAK_LOG = 15, OAK_WOOD = 16, PLANKS = 17, STAIRS = 18, SLAB = 19, FENCE = 20,
            OAK_PLANKS = 21, DARK_PLANKS = 22, LEAVES = 23, AZALEA = 24, FLOWERING = 25, SHELF = 26, STEM = 27, SHROOM = 28, LANTERN = 29, CHAIN = 30,
            HROOTS = 31, COBWEB = 32, WOOL = 33, GOLD = 34, WATER = 35, SLAB_TOP = 36, MOSSY_COBBLE = 37, RED_SHELF = 38, CARPET = 39, DARK_STAIRS = 40,
            VINE = 41, VINE_WARN = 42, S_SPRUCE_LOG = 43, DARK_WOOD = 44, LANTERN_F = 45, SOUL_LANTERN_F = 46;

    /** 階の床の高さ(地面から)。0〜3 = 幹の中の洞の間、4 = 幹の頂の受け皿の闘技場。 */
    public static final int[] Y = {0, 30, 60, 90, 118};
    public static final int HALL_HU = 10, HALL_HV = 5, HALL_AIR = 7, ARENA_R = 10;
    static final double OU = 14, OV = 7.5;

    public record Room(String id, DungeonLayout.Kind kind, int u, int v, int hw, int hd, int y, int air) {}

    public record Door(String id, int u0, int v0, int u1, int v1, int y) {}

    /** 外の足場の 1 マス: 位置・上る向き・蔓の橋の番号(−1 = 蔓でない)と根元からの順・区切り。 */
    public record Step(int u, int y, int v, int facing, int vine, int order, String segment) {}

    public record Checkpoint(String id, int u, int y, int v) {}

    public static final List<Room> ROOMS = new ArrayList<>();
    public static final List<Door> DOORS = new ArrayList<>();
    public static final List<Step> STEPS = new ArrayList<>();
    public static final List<Checkpoint> CHECKPOINTS = new ArrayList<>();
    /** 蔓の橋の数。 */
    public static int vines;

    private static volatile short[] grid;
    private static short[] G;
    private static boolean[] keep;

    private TreeShape() {}

    public static short[] grid() {
        short[] g = grid;
        if (g == null) {
            synchronized (TreeShape.class) {
                if (grid == null) grid = build();
                g = grid;
            }
        }
        return g;
    }

    public static int idx(int i, int j, int k) {
        return (j * SZ + k) * SX + i;
    }

    public static boolean in(int i, int j, int k) {
        return i >= 0 && i < SX && j >= 0 && j < NY && k >= 0 && k < SZ;
    }

    static boolean ok(int u, int y, int v) {
        return in(u + NX, y + BELOW, v + NZ);
    }

    static int gi(int u, int y, int v) {
        return idx(u + NX, y + BELOW, v + NZ);
    }

    static int get(int u, int y, int v) {
        return ok(u, y, v) ? G[gi(u, y, v)] & 0xFF : 0;
    }

    static void set(int u, int y, int v, int m) {
        if (ok(u, y, v)) G[gi(u, y, v)] = (short) m;
    }

    static void put(int u, int y, int v, int m) {
        if (ok(u, y, v) && !keep[gi(u, y, v)]) G[gi(u, y, v)] = (short) m;
    }

    static void setKeep(int u, int y, int v, int m) {
        if (!ok(u, y, v)) return;
        G[gi(u, y, v)] = (short) m;
        keep[gi(u, y, v)] = true;
    }

    static boolean kept(int u, int y, int v) {
        return ok(u, y, v) && keep[gi(u, y, v)];
    }

    // ---- 揺らぎと形

    static double hash3(int x, int y, int z, int seed) {
        return ColossusShape.hash3(x, y, z, seed);
    }

    static double noise3(double x, double y, double z, int seed) {
        return ColossusShape.noise3(x, y, z, seed);
    }

    static double clamp01(double t) {
        return Math.max(0, Math.min(1, t));
    }

    /** 幹の芯の v(高さ y の。中ほどで少し南へ反る)。 */
    static double cv(double y) {
        return 2.0 * Math.sin(Math.PI * clamp01(y / 140.0));
    }

    /** 幹の半径(根元は板根へ広がり、上へ細る)。 */
    static double radius(double y) {
        return 20 + 7 * Math.exp(-Math.max(0, y) / 7.0) - 0.03 * y + 0.7 * Math.sin(y / 11.0) + 0.5 * Math.sin(y / 4.3 + 1.0);
    }

    /** 幹の楕円: {東西の半径, 南北の半径, 中心の v}。 */
    static double[] ring(double y) {
        double r = radius(y);
        return new double[] {r * 1.08, r * 0.95, cv(y)};
    }

    /** 樹皮の材: ねじれて上る畝(明るい樹皮)と溝(暗い樹皮)、北側ほど苔。 */
    static int bark(int u, int y, int v, double th) {
        double ridge = Math.sin(th * 15 + y * 0.045 + 0.8 * Math.sin(y * 0.03));
        double n = noise3(u * 0.25, y * 0.12, v * 0.25, 901);
        double north = -Math.cos(th);
        if (north + n * 0.8 > 1.15 && y > 1) return MOSS;
        if (ridge > 0.35) return n > 0.8 ? OAK_LOG : SPRUCE_LOG;
        return DARK_LOG;
    }

    interface Mat {
        int at(int u, int y, int v);
    }

    static final Mat WOOD_M = (u, y, v) -> {
        double n = noise3(u * 0.3, y * 0.3, v * 0.3, 903);
        return n > 0.78 ? MOSS : n > 0.45 ? DARK_WOOD : OAK_WOOD;
    };

    static void capsule(double ax, double ay, double az, double bx, double by, double bz, double ra, double rb, Mat m) {
        double r = Math.max(ra, rb) + 1;
        for (int y = (int) Math.floor(Math.min(ay, by) - r); y <= Math.ceil(Math.max(ay, by) + r); y++)
            for (int v = (int) Math.floor(Math.min(az, bz) - r); v <= Math.ceil(Math.max(az, bz) + r); v++)
                for (int u = (int) Math.floor(Math.min(ax, bx) - r); u <= Math.ceil(Math.max(ax, bx) + r); u++)
                    if (ColossusShape.capsule(u, y, v, ax, ay, az, bx, by, bz, ra, rb) <= 0) put(u, y, v, m.at(u, y, v));
    }

    static void chain(double[][] pts, double r0, double r1, Mat m) {
        for (int i = 0; i + 1 < pts.length; i++) {
            double ta = i / (double) (pts.length - 1), tb = (i + 1) / (double) (pts.length - 1);
            capsule(pts[i][0], pts[i][1], pts[i][2], pts[i + 1][0], pts[i + 1][1], pts[i + 1][2], r0 + (r1 - r0) * ta, r0 + (r1 - r0) * tb, m);
        }
    }

    static void ball(double cx, double cy, double cz, double r, Mat m) {
        for (int y = (int) Math.floor(cy - r); y <= Math.ceil(cy + r); y++) for (int v = (int) Math.floor(cz - r); v <= Math.ceil(cz + r); v++)
            for (int u = (int) Math.floor(cx - r); u <= Math.ceil(cx + r); u++)
                if ((u - cx) * (u - cx) + (y - cy) * (y - cy) + (v - cz) * (v - cz) <= r * r) put(u, y, v, m.at(u, y, v));
    }

    /** 葉の塊: 平たい楕円の中に揺らぎの穴、所々に花の咲いたツツジの葉。下の面に垂れる根。 */
    static void leaves(double cx, double cy, double cz, double r) {
        int seed = (int) (cx * 31 + cy * 17 + cz * 7);
        blob(cx, cy, cz, r * 0.75);
        for (int i = 0; i < 5; i++) {
            double a = hash3(seed, i, 0, 905) * Math.PI * 2, d = r * (0.35 + 0.3 * hash3(seed, i, 1, 906));
            blob(cx + Math.cos(a) * d, cy + (hash3(seed, i, 2, 908) - 0.4) * r * 0.5, cz + Math.sin(a) * d, r * (0.5 + 0.2 * hash3(seed, i, 3, 909)));
        }
    }

    static void blob(double cx, double cy, double cz, double r) {
        for (int y = (int) Math.floor(cy - r * 0.6); y <= Math.ceil(cy + r * 0.6); y++)
            for (int v = (int) Math.floor(cz - r); v <= Math.ceil(cz + r); v++)
                for (int u = (int) Math.floor(cx - r); u <= Math.ceil(cx + r); u++) {
                    double k = Math.pow((u - cx) / r, 2) + Math.pow((y - cy) / (r * 0.6), 2) + Math.pow((v - cz) / r, 2);
                    double n = noise3(u * 0.22, y * 0.22, v * 0.22, 907);
                    if (k > 1 - 0.35 * (n - 0.5) || (k > 0.55 && n < 0.3)) continue;
                    if (get(u, y, v) != AIR) continue;
                    put(u, y, v, n > 0.8 && hash3(u, y, v, 904) < 0.6 ? FLOWERING : n > 0.58 ? AZALEA : LEAVES);
                }
    }

    // ---- 組み立て

    static short[] build() {
        short[] g = new short[SX * SZ * NY];
        G = g;
        keep = new boolean[g.length];
        ROOMS.clear();
        DOORS.clear();
        STEPS.clear();
        CHECKPOINTS.clear();
        vines = 0;
        ground();
        trunk();
        roots();
        limbs();
        fungi();
        halls();
        arena();
        climbs();
        weather();
        descent();
        return g;
    }

    /** 降り口の向き(闘技場の真ん中から。0 = 東、90 = 南)・台の先・滑空して降り始める所(真ん中からの距離)。2026-11-29(docs/notes/p4-climb.md の「降り道」)。 */
    public static final int DESCENT_DEG = 100, DESCENT_LEDGE = 17, DESCENT_OUT = 25;

    /** 降り口: 樹冠の南の枝を抜いて、板の台を森の上へ張り出す。両脇に柵の柱と灯り。 */
    static void descent() {
        Room boss = null;
        for (Room r : ROOMS) if (r.id().equals("boss")) boss = r;
        java.util.List<String> n = java.util.Arrays.asList(M_NAMES);
        DescentLedge.build(TreeShape::set, boss.u(), boss.v(), boss.y(), boss.hw(), DESCENT_DEG, DESCENT_LEDGE, n.indexOf("spruce_planks"), n.indexOf("spruce_log"),
                n.indexOf("spruce_fence"), n.indexOf("lantern_floor"));
    }

    /** 森の床: 草と苔とポドゾル、羊歯と茸、落ちた枝と倒木、小さな水溜まり。 */
    static void ground() {
        for (int v = -NZ; v <= NZ; v++) for (int u = -NX; u <= NX; u++) {
            for (int y = -BELOW; y < 0; y++) set(u, y, v, y >= -3 ? DIRT : ROOTED);
            double n = noise3(u * 0.09, 0, v * 0.09, 911), w = noise3(u * 0.05, 7, v * 0.05, 913);
            double d = Math.hypot(u, v);
            if (w > 0.72 && d > 34) {
                set(u, 0, v, WATER);
                continue;
            }
            set(u, 0, v, d < 30 && n > 0.45 ? PODZOL : n > 0.68 ? MOSS : n < 0.2 ? COARSE : GRASS);
            double h = hash3(u, 1, v, 915);
            if (get(u, 0, v) == GRASS || get(u, 0, v) == MOSS) {
                if (h < 0.12) set(u, 1, v, FERN);
                else if (h < 0.14) set(u, 1, v, MUSHROOM);
                else if (h < 0.2 && get(u, 0, v) == MOSS) set(u, 1, v, MOSS_C);
            }
        }
        // 倒木(苔むした幹と、根の皿)
        double[][] logs = {{-40, -30, 0.6}, {38, 34, 2.3}, {-36, 40, 1.2}};
        for (double[] l : logs) {
            double cx = l[0], cz = l[1], a = l[2];
            capsule(cx - Math.cos(a) * 8, 1.2, cz - Math.sin(a) * 8, cx + Math.cos(a) * 8, 1.0, cz + Math.sin(a) * 8, 1.7, 1.4, (u, y, v) -> y >= 2 && hash3(u, y, v, 917) < 0.6 ? MOSS : OAK_LOG);
            ball(cx - Math.cos(a) * 9, 2.5, cz - Math.sin(a) * 9, 2.6, (u, y, v) -> hash3(u, y, v, 919) < 0.5 ? ROOTED : COARSE);
        }
    }

    // ---- 幹

    static void trunk() {
        for (int y = -2; y <= 121; y++) {
            double[] c = ring(y);
            for (int v = (int) Math.floor(c[2] - c[1] - 3); v <= c[2] + c[1] + 3; v++) for (int u = (int) Math.floor(-c[0] - 3); u <= c[0] + 3; u++) {
                double th = Math.atan2(u / c[0], (v - c[2]) / c[1]);
                double e = Math.sqrt(Math.pow(u / c[0], 2) + Math.pow((v - c[2]) / c[1], 2));
                double rough = 0.045 * Math.sin(th * 15 + y * 0.045 + 0.8 * Math.sin(y * 0.03)) + 0.04 * (noise3(u * 0.2, y * 0.1, v * 0.2, 921) - 0.5) * 2;
                if (e > 1 + rough) continue;
                // 頂: 117 まで中身、上は受け皿の縁(内は空ける。arena())
                if (y > 117) {
                    double rim = 0.72 + 0.08 * Math.sin(th * 7) + 0.06 * noise3(u * 0.3, y, v * 0.3, 923);
                    if (e < rim || y > 117 + 2 + 2 * noise3(u * 0.25, 0, v * 0.25, 925)) continue;
                }
                put(u, y, v, e > 0.9 + rough ? bark(u, y, v, th) : e > 0.8 ? DARK_WOOD : S_DARK);
            }
        }
        // 樹皮の裂け目(縦の深い傷)と節穴
        for (int i = 0; i < 9; i++) {
            double th = hash3(i, 0, 0, 927) * Math.PI * 2, y0 = 12 + hash3(i, 1, 0, 929) * 90, len = 6 + hash3(i, 2, 0, 931) * 10;
            for (double y = y0; y < y0 + len; y += 0.5) {
                double[] c = ring(y);
                double w = Math.sin(Math.PI * (y - y0) / len) * 0.9;
                for (double t = -w; t <= w; t += 0.3) {
                    double a = th + t / c[0];
                    put((int) Math.round(c[0] * 0.97 * Math.sin(a)), (int) Math.round(y), (int) Math.round(c[2] + c[1] * 0.97 * Math.cos(a)), S_SPRUCE);
                }
            }
        }
    }

    /** 板根: 幹から斜めに下りて地面を掴む縦の板と、その先の地を這う根。前の西(登りの始め)と入口は避ける。入口に根の門。 */
    static void roots() {
        double[] angles = {180, 140, -140, 100, 62, -168, 118, 0, 38};
        for (int i = 0; i < angles.length; i++) {
            double a = Math.toRadians(angles[i] + (hash3(i, 0, 0, 933) - 0.5) * 8);
            double r0 = radius(10) * 0.95, len = 15 + hash3(i, 1, 0, 935) * 6, top = 14 + hash3(i, 2, 0, 937) * 4;
            for (double t = 0; t <= 1; t += 0.02) {
                double rr = r0 + len * t, h = top * Math.pow(1 - t, 1.6);
                double cu = rr * Math.sin(a), cvv = cv(0) + rr * Math.cos(a);
                double w = 1.4 - 0.6 * t;
                for (double s = -w; s <= w; s += 0.4) {
                    int u = (int) Math.round(cu + Math.cos(a) * s), v = (int) Math.round(cvv - Math.sin(a) * s);
                    for (int y = -2; y <= h; y++) put(u, y, v, Math.abs(s) > w - 0.5 || y > h - 1 ? bark(u, y, v, a) : DARK_WOOD);
                }
            }
            // 地を這う根(先は土へ潜る)
            double rr = r0 + len;
            double[][] pts = new double[5][];
            for (int k = 0; k < 5; k++) {
                double aa = a + (hash3(i, k, 3, 939) - 0.5) * 0.4, d = rr + k * 4.5;
                pts[k] = new double[] {d * Math.sin(aa), 0.6 - k * 0.35, cv(0) + d * Math.cos(aa)};
            }
            chain(pts, 1.5, 0.7, (u, y, v) -> y > 0 && hash3(u, y, v, 941) < 0.3 ? MOSS : DARK_LOG);
        }
        // 入口の根の門: 東寄りの前で 2 本の根が入口の上に弧を架ける
        double gv = ring(0)[1] + cv(0) + 7;
        chain(new double[][] {{3, -1, gv - 4}, {4, 5, gv - 1}, {7, 8.5, gv}, {10, 7, gv + 1}, {13, 2, gv + 2}, {14, -1, gv + 4}}, 1.6, 1.2,
                (u, y, v) -> hash3(u, y, v, 943) < 0.25 ? MOSS : DARK_LOG);
    }

    /**
     * 枝と樹冠: 後ろの 3 本の大枝は y = 100 から、前の左右の 2 本は頂の縁から空へ広がり、先で 2 つに分かれて葉の塊を付ける。
     * 後ろには低い所にも小枝(葉付き)と折れた枝。
     */
    static void limbs() {
        double[][] big = {{180, 100, 0.62}, {132, 102, 0.62}, {-132, 101, 0.62}, {62, 116, 0.84}, {-62, 116, 0.84}};
        for (int i = 0; i < big.length; i++) {
            double a = Math.toRadians(big[i][0]), y0 = big[i][1], r0 = radius(y0) * big[i][2];
            double drift = (hash3(i, 0, 0, 951) - 0.5) * 0.3;
            double[][] p = new double[5][];
            double[] rad = {7.0, 5.6, 4.4, 3.2, 2.0};
            double[] dist = {r0, r0 + 8, r0 + 15, r0 + 21, r0 + 26};
            double[] hy = {y0, y0 + 9, y0 + 18, y0 + 26, y0 + 32};
            if (y0 > 110) {                                                            // 縁からの枝は急に立ち上がる
                dist = new double[] {r0, r0 + 4, r0 + 9, r0 + 15, r0 + 20};
                hy = new double[] {y0, y0 + 8, y0 + 15, y0 + 21, y0 + 26};
                rad = new double[] {4.6, 4.0, 3.2, 2.4, 1.6};
            }
            for (int k = 0; k < 5; k++) {
                double aa = a + drift * k;
                p[k] = new double[] {dist[k] * Math.sin(aa), hy[k], cv(hy[k]) + dist[k] * Math.cos(aa)};
            }
            for (int k = 0; k < 4; k++) capsule(p[k][0], p[k][1], p[k][2], p[k + 1][0], p[k + 1][1], p[k + 1][2], rad[k], rad[k + 1],
                    (u, y, v) -> bark(u, y, v, Math.atan2(u, v)));
            leaves(p[4][0], p[4][1] + 3, p[4][2], 11);
            // 分かれた枝先(2 段)と葉の塊
            for (int k = 2; k <= 3; k++) for (int s = -1; s <= 1; s += 2) {
                double aa = a + drift * k + s * (0.55 - k * 0.08);
                double len = 10 + 3 * k;
                double[] q = {(dist[k] + len) * Math.sin(aa), hy[k] + 4 + k, cv(hy[k]) + (dist[k] + len) * Math.cos(aa)};
                capsule(p[k][0], p[k][1], p[k][2], q[0], q[1], q[2], rad[k] * 0.65, 1.1, (u, y, v) -> bark(u, y, v, Math.atan2(u, v)));
                leaves(q[0], q[1] + 2, q[2], 8 + k);
                double ab = aa + s * 0.35;
                double[] q2 = {q[0] + 6 * Math.sin(ab), q[1] + 4, q[2] + 6 * Math.cos(ab)};
                capsule(q[0], q[1], q[2], q2[0], q2[1], q2[2], 1.1, 0.7, (u, y, v) -> bark(u, y, v, Math.atan2(u, v)));
                leaves(q2[0], q2[1] + 1.5, q2[2], 7);
            }
            // 枝の下に吊られた繭(糸で巻かれた獲物)と垂れる糸
            if (i < 3) {
                double[] m = p[2];
                int cu = (int) Math.round(m[0]), cy = (int) Math.round(m[1] - rad[2] - 1), cvv = (int) Math.round(m[2]);
                for (int t = 0; t < 3; t++) put(cu, cy - t, cvv, COBWEB);
                ball(cu, cy - 5, cvv, 1.6, (u, y, v) -> hash3(u, y, v, 953) < 0.3 ? COBWEB : WOOL);
            }
        }
        // 後ろの低い小枝(葉付き)と折れた枝
        double[][] small = {{170, 46}, {-160, 70}, {150, 84}, {-175, 30}};
        for (int i = 0; i < small.length; i++) {
            double a = Math.toRadians(small[i][0]), y0 = small[i][1], r0 = radius(y0) * 0.9;
            double[] q = {(r0 + 10) * Math.sin(a), y0 + 6, cv(y0) + (r0 + 10) * Math.cos(a)};
            capsule(r0 * Math.sin(a), y0, cv(y0) + r0 * Math.cos(a), q[0], q[1], q[2], 2.2, 1.0, (u, y, v) -> bark(u, y, v, Math.atan2(u, v)));
            if (i != 3) leaves(q[0], q[1] + 1, q[2], 5);
        }
    }

    /** 幹に生えた棚茸(段になった半月の傘)。所々で足場の脇の飾り。 */
    static void fungi() {
        for (int i = 0; i < 26; i++) {
            double th = hash3(i, 0, 0, 961) * Math.PI * 2, y0 = 6 + hash3(i, 1, 0, 963) * 104;
            int tiers = 1 + (int) (hash3(i, 2, 0, 965) * 3);
            for (int t = 0; t < tiers; t++) {
                double y = y0 + t * 2.5, th2 = th + t * 0.08;
                double[] c = ring(y);
                double size = 2.6 - t * 0.6;
                for (double r = 0; r <= size; r += 0.4) for (double s = -size; s <= size; s += 0.4) {
                    if (r * r + s * s * 0.6 > size * size) continue;
                    double a = th2 + s / c[0];
                    double k = 1 + r / c[0];
                    int u = (int) Math.round(c[0] * k * Math.sin(a)), v = (int) Math.round(c[2] + c[1] * k * Math.cos(a));
                    if (get(u, (int) Math.round(y), v) == AIR) put(u, (int) Math.round(y), v, i % 9 == 4 ? RED_SHELF : SHELF);
                }
            }
        }
    }

    // ---- 洞の間

    static int oval(double du, double dv) {
        if (Math.pow(du / OU, 2) + Math.pow(dv / OV, 2) < 1) return 0;
        if (Math.pow(du / (OU + 1.6), 2) + Math.pow(dv / (OV + 1.6), 2) <= 1) return 1;
        return 2;
    }

    /** 森の民が幹を刳り抜いた洞の間: 年輪の刻まれた壁・自然の柱・床の年輪の輪・光る茸の灯り・天井から垂れる根。 */
    static void hall(int k, int cvv) {
        int y = Y[k];
        Room r = new Room("hall" + k, DungeonLayout.Kind.HALL, 0, cvv, HALL_HU, HALL_HV, y, HALL_AIR);
        ROOMS.add(r);
        for (int u = -17; u <= 17; u++) for (int v = cvv - 10; v <= cvv + 10; v++) {
            int du = u, dv = v - cvv;
            int o = oval(du, dv);
            if (o == 2) continue;
            double e = Math.sqrt(Math.pow(du / OU, 2) + Math.pow(dv / OV, 2));
            int ceil = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.min(1, e)));
            double ang = Math.atan2(dv / OV, du / OU);
            boolean pil = o == 1 && Math.abs(Math.sin(ang * 4)) < 0.2;
            if (o == 1) {
                for (int yy = y; yy <= ceil + 1; yy++) {
                    int m = yy == y ? DARK_PLANKS : (yy - y) % 3 == 0 ? S_SPRUCE : S_DARK;          // 年輪の筋
                    if (pil) m = yy == y + 1 || yy == y + HALL_AIR ? MOSS : OAK_LOG;
                    if (!pil && yy == y + 3 && Math.abs(Math.sin(ang * 4)) > 0.92) m = SHROOM;       // 壁の茸の灯り
                    put(u, yy, v, m);
                }
                continue;
            }
            double rr = Math.sqrt(du * du * 0.25 + dv * dv);
            int m = e > 0.86 ? DARK_PLANKS : Math.abs(Math.sin(rr * 1.6)) < 0.25 ? S_SPRUCE_LOG : PLANKS;   // 床の年輪
            if (rr < 1.2) m = S_OAK_LOG;
            setKeep(u, y, v, m);
            for (int yy = y + 1; yy < ceil; yy++) setKeep(u, yy, v, AIR);
            put(u, ceil, v, S_DARK);
            if (e < 0.85 && hash3(u, ceil - 1, v, 971) < 0.08) setKeep(u, ceil - 1, v, HROOTS);
            if (e > 0.82 && hash3(u, ceil - 1, v, 973) < 0.15) setKeep(u, ceil - 1, v, COBWEB);
        }
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int pu = su * (HALL_HU - 3), pv = cvv + sv * (HALL_HV - 2);
            for (int yy = y + 1; yy <= y + HALL_AIR + 1; yy++) setKeep(pu, yy, pv, yy == y + 1 ? MOSS : OAK_LOG);
            setKeep(su * 12, y + 1, cvv + sv * 2, FENCE);
            setKeep(su * 12, y + 2, cvv + sv * 2, LANTERN_F);
        }
        for (int du = -6; du <= 6; du += 6) {
            int c = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.abs(du) / OU));
            setKeep(du, c - 1, cvv, CHAIN);
            setKeep(du, c - 2, cvv, du == 0 ? SHROOM : LANTERN);
        }
    }

    static void halls() {
        for (int k = 0; k <= 3; k++) hall(k, (int) Math.round(cv(Y[k])));
    }

    // ---- 口

    static double frontV(double u, double y, double d) {
        double[] c = ring(y);
        double a = c[0] + d, b = c[1] + d;
        double t = Math.max(0, 1 - Math.pow(u / a, 2));
        return c[2] + b * Math.sqrt(t);
    }

    /** 口(幅 3・高さ 4)を v0 から v1 まで。幹の中は木の壁のまま、外へ出た所は丸太の門。 */
    static void passage(String id, int u, int v0, int v1, int y) {
        int lo = Math.min(v0, v1), hi = Math.max(v0, v1);
        for (int v = lo; v <= hi; v++) {
            for (int s = -1; s <= 1; s++) {
                setKeep(u + s, y, v, v % 2 == 0 ? PLANKS : DARK_PLANKS);
                for (int yy = y + 1; yy <= y + 4; yy++) setKeep(u + s, yy, v, AIR);
                if (get(u + s, y + 5, v) == AIR) put(u + s, y + 5, v, s == 0 ? OAK_PLANKS : S_DARK);
                if (get(u + s, y - 1, v) == AIR) put(u + s, y - 1, v, STAIRS | (N << 8) | TOP);
            }
            for (int s = -2; s <= 2; s += 4) for (int yy = y; yy <= y + 5; yy++) if (get(u + s, yy, v) == AIR) put(u + s, yy, v, S_DARK);
        }
        int end = v1;
        for (int s = -2; s <= 2; s += 4) for (int yy = y + 1; yy <= y + 5; yy++) put(u + s, yy, end, OAK_LOG);
        for (int s = -2; s <= 2; s++) put(u + s, y + 6, end, Math.abs(s) == 2 ? MOSS : OAK_LOG);
        put(u - 2, y + 7, end, LANTERN_F);
        put(u + 2, y + 7, end, LANTERN_F);
        DOORS.add(new Door(id, u, v0, u, v1, y));
    }

    static Room room(String id) {
        for (Room r : ROOMS) if (r.id().equals(id)) return r;
        throw new IllegalStateException(id);
    }

    static int[] hallDoor(String id, Room r, int u, double d) {
        int v0 = r.v() + HALL_HV + 1;
        int v1 = (int) Math.ceil(frontV(u, r.y(), d));
        passage(id, u, v0, v1, r.y());
        return new int[] {u, v1};
    }

    // ---- 頂: 受け皿の闘技場と北のこぶの宝の間

    static int arenaV() {
        return (int) Math.round(cv(Y[4]));
    }

    static void arena() {
        int y = Y[4], av = arenaV();
        Room a = new Room("boss", DungeonLayout.Kind.BOSS, 0, av, ARENA_R, ARENA_R, y, 12);
        ROOMS.add(a);
        for (int u = -ARENA_R - 1; u <= ARENA_R + 1; u++) for (int v = av - ARENA_R - 1; v <= av + ARENA_R + 1; v++) {
            double d = Math.sqrt(u * u + (v - av) * (v - av));
            if (d > ARENA_R + 0.5) continue;
            // 折れた幹の頂: 真ん中は年輪の木口、外は苔、所々に糸の敷物
            double n = noise3(u * 0.3, 3, v * 0.3, 981);
            int m = d < 4.5 ? (Math.abs(Math.sin(d * 1.8)) < 0.3 ? S_SPRUCE_LOG : S_OAK_LOG) : n > 0.62 ? MOSS : n < 0.25 ? DARK_WOOD : OAK_WOOD;
            setKeep(u, y, v, m);
            for (int yy = y + 1; yy <= y + 12; yy++) setKeep(u, yy, v, AIR);
            if (d > 4.5 && hash3(u, y + 1, v, 983) < 0.1) setKeep(u, y + 1, v, CARPET);
        }
        // 糸: 縁から枝へ張った糸(高い所)と、縁に絡む糸
        for (int i = 0; i < 10; i++) {
            double t = i * Math.PI / 5 + 0.3;
            for (int k = 0; k < 7; k++) {
                double rr = ARENA_R + 1 + k * 1.3;
                int u = (int) Math.round(Math.sin(t) * rr), v = av + (int) Math.round(Math.cos(t) * rr), yy = y + 2 + k;
                if (k >= 2 && get(u, yy, v) == AIR && !kept(u, yy, v) && hash3(u, yy, v, 985) < 0.5) put(u, yy, v, COBWEB);
            }
        }
        // 北の縁の大きなこぶ(中が宝の間)
        int bv = av - 15;
        Room rw = new Room("reward", DungeonLayout.Kind.REWARD, 0, bv, 2, 2, y, 5);
        ROOMS.add(rw);
        for (int u = -8; u <= 8; u++) for (int v = bv - 7; v <= bv + 7; v++) for (int yy = y - 6; yy <= y + 8; yy++) {
            double k = Math.pow(u / 7.0, 2) + Math.pow((yy - y - 1) / 7.0, 2) + Math.pow((v - bv) / 6.5, 2);
            double in = Math.pow(u / 3.6, 2) + Math.pow((yy - y - 2.5) / 3.4, 2) + Math.pow((v - bv) / 3.6, 2);
            if (k > 1) continue;
            if (yy == y && in <= 1.6) setKeep(u, yy, v, Math.abs(u) <= 1 && Math.abs(v - bv) <= 1 ? GOLD : S_SPRUCE_LOG);
            else if (yy > y && in <= 1) setKeep(u, yy, v, AIR);
            else if (!kept(u, yy, v)) put(u, yy, v, k > 0.85 ? bark(u, yy, v, Math.atan2(u, v - bv)) : S_DARK);
        }
        setKeep(0, y + 5, bv, CHAIN);
        setKeep(0, y + 4, bv, SHROOM);
        for (int s = -1; s <= 1; s += 2) setKeep(s * 3, y + 1, bv, LANTERN_F);
        passage("reward_in", 0, bv + 3, av - ARENA_R + 1, y);
    }

    // ---- 外の足場

    private static boolean[] pathCell;

    static boolean isPath(int u, int y, int v) {
        return pathCell != null && ok(u, y, v) && pathCell[gi(u, y, v)];
    }

    static final int[][] DV = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    static void stepCell(String seg, int u, int y, int v, int m, int facing, int vine, int order, int inward) {
        setKeep(u, y, v, m);
        pathCell[gi(u, y, v)] = true;
        for (int yy = y + 1; yy <= y + 3; yy++) if (!(kept(u, yy, v) && get(u, yy, v) != AIR)) setKeep(u, yy, v, AIR);
        if (vine < 0 && get(u, y - 1, v) == AIR && !kept(u, y - 1, v)) set(u, y - 1, v, STAIRS | (inward << 8) | TOP);
        STEPS.add(new Step(u, y, v, facing, vine, order, seg));
    }

    interface Out {
        int at(int u, int v, int facing);
    }

    static Out ringOut(double cvv) {
        return (u, v, f) -> {
            if (f == E || f == W) return v >= cvv ? S : N;
            return u >= 0 ? E : W;
        };
    }

    static int opposite(int f) {
        return (f + 2) & 3;
    }

    /**
     * 点を順に 4 方向で結ぶ道(幅 2)。y0 から y1 まで、上る段を一様に散らす。vine = {始めの割合, 長さ} の蔓の橋(伸び縮みする。BonesClimb の見えない足場の代わり)。
     * 返すのは最後のマス {u, y, v}。
     */
    static int[] leg(String seg, List<int[]> pts, int y0, int y1, double[][] vine, Out out) {
        List<int[]> cells = new ArrayList<>();
        int cu = pts.get(0)[0], cvv = pts.get(0)[1];
        for (int[] p : pts) {
            while (cu != p[0] || cvv != p[1]) {
                int du = p[0] - cu, dv = p[1] - cvv;
                int f = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? E : W) : (dv > 0 ? S : N);
                cu += DV[f][0];
                cvv += DV[f][1];
                cells.add(new int[] {cu, cvv, f});
            }
        }
        int n = cells.size();
        int[] run = new int[n], ord = new int[n];
        java.util.Arrays.fill(run, -1);
        for (double[] g : vine) {
            int s0 = (int) Math.round(g[0] * n), id = vines++;
            for (int i = s0, o = 0; i < s0 + (int) g[1] && i < n - 3; i++, o++) {
                run[i] = id;
                ord[i] = o;
            }
        }
        List<Integer> elig = new ArrayList<>();
        for (int i = 1; i < n - 2; i++) {
            boolean near = run[i] >= 0 || (i > 0 && run[i - 1] >= 0) || (i + 1 < n && run[i + 1] >= 0);
            if (!near) elig.add(i);
        }
        int rise = y1 - y0;
        if (rise > elig.size()) throw new IllegalStateException(seg + ": 段が足りない " + rise + " > " + elig.size());
        boolean[] up = new boolean[n];
        for (int j = 0; j < rise; j++) up[elig.get((int) ((j + 0.5) * elig.size() / rise))] = true;
        int y = y0;
        int[] last = {cu, y0, cvv};
        for (int i = 0; i < n; i++) {
            int u = cells.get(i)[0], v = cells.get(i)[1], f = cells.get(i)[2];
            if (up[i]) y++;
            int o = out.at(u, v, f);
            int m;
            if (run[i] >= 0) m = VINE;
            else if (up[i]) m = STAIRS | (f << 8);
            else if ((i > 0 && run[i - 1] >= 0) || (i + 1 < n && run[i + 1] >= 0)) m = MOSS;    // 蔓の根元の苔の台
            else m = hash3(u, y, v, 991) < 0.2 ? OAK_PLANKS : PLANKS;
            int ou = u + DV[o][0], ov = v + DV[o][1];
            stepCell(seg, u, y, v, m, f, run[i], ord[i], opposite(o));
            stepCell(seg, ou, y, ov, m, f, run[i], ord[i], opposite(o));
            if (run[i] < 0 && i % 4 == 2) strut(u, y - 2, v);
            if (run[i] < 0 && i % 12 == 6 && !up[i]) {
                int lu = ou + DV[o][0], lv = ov + DV[o][1];
                if (!kept(lu, y, lv) && !kept(lu, y + 1, lv)) {
                    set(lu, y, lv, PLANKS);
                    set(lu, y + 1, lv, FENCE);
                    set(lu, y + 2, lv, LANTERN_F);
                }
            }
            last = new int[] {u, y, v};
        }
        if (y != y1) throw new IllegalStateException(seg + ": 高さが合わない " + y + " != " + y1);
        return last;
    }

    static boolean isWood(int m) {
        return m == DARK_LOG || m == SPRUCE_LOG || m == OAK_LOG || m == DARK_WOOD || m == OAK_WOOD || m == S_DARK || m == MOSS || m == S_SPRUCE;
    }

    static void strut(int u, int y, int v) {
        int len = 0;
        while (len < 8 && get(u, y - len, v) == AIR && !kept(u, y - len, v)) len++;
        if (len == 0 || len >= 8) return;
        int c = get(u, y - len, v);
        if (!isWood(c) && c != SHELF && c != RED_SHELF && c != GRASS && c != PODZOL) return;
        for (int t = 0; t < len; t++) set(u, y - t, v, FENCE);
    }

    static List<int[]> arc(double th0, double th1, double d, double y0, double y1) {
        List<int[]> out = new ArrayList<>();
        int n = (int) Math.max(2, Math.ceil(Math.abs(th1 - th0) / Math.toRadians(5)));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, th = th0 + (th1 - th0) * t, y = y0 + (y1 - y0) * t;
            double[] c = ring(y);
            out.add(new int[] {(int) Math.round((c[0] + d) * Math.sin(th)), (int) Math.round(c[2] + (c[1] + d) * Math.cos(th))});
        }
        return out;
    }

    static double angleOf(double u, double v, double y, double d) {
        double[] c = ring(y);
        return Math.atan2(u / (c[0] + d), (v - c[2]) / (c[1] + d));
    }

    static void landing(String seg, int u0, int v0, int u1, int v1, int y) {
        for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++)
            stepCell(seg, u, y, v, (u + v) % 2 == 0 ? MOSS : DARK_PLANKS, N, -1, 0, N);
    }

    static final double D1 = 3, D2 = 6, TURN = Math.toRadians(118);

    /**
     * 洞の間 k の口(side × 8)から、幹の外を side の側へ巻いて上り、折り返しの踊り場、一回り外を戻って上の間の口(side × 8)へ。
     * 最後の階(k = 3)は、上の口の代わりに受け皿の縁から闘技場へ入る口。
     */
    static void climb(int k, int side, String seg, double[][] g1, double[][] g2) {
        Room lower = room("hall" + k);
        int y0 = Y[k], y1 = Y[k + 1], mid = y0 + (y1 - y0) / 2;
        int[] out = hallDoor("hall" + k + "_out", lower, side * 8, D1);
        List<int[]> p1 = new ArrayList<>();
        p1.add(out);
        p1.addAll(arc(angleOf(out[0], out[1], y0, D1), side * TURN, D1, y0, mid));
        int[] f1 = leg(seg, p1, y0, mid, g1, ringOut(ring(y0)[2]));
        double[] c = ring(mid);
        int lu = (int) Math.round((c[0] + D2) * Math.sin(side * TURN)), lv = (int) Math.round(c[2] + (c[1] + D2) * Math.cos(side * TURN));
        List<int[]> pl = new ArrayList<>();
        pl.add(new int[] {f1[0], f1[2]});
        pl.add(new int[] {lu, lv});
        leg(seg, pl, mid, mid, new double[0][], ringOut(c[2]));
        landing(seg, lu - 1, lv - 1, lu + 1, lv + 1, mid);
        CHECKPOINTS.add(new Checkpoint(seg + "_turn", lu, mid + 1, lv));
        int iv = (int) Math.ceil(frontV(side * 8, y1, D2));
        List<int[]> p2 = new ArrayList<>();
        p2.add(new int[] {lu, lv});
        p2.addAll(arc(side * TURN, angleOf(side * 8, iv, y1, D2), D2, mid, y1));
        p2.add(new int[] {side * 8, iv});
        leg(seg, p2, mid, y1, g2, ringOut(c[2]));
        if (k + 1 <= 3) {
            int[] in = hallDoor("hall" + (k + 1) + "_in", room("hall" + (k + 1)), side * 8, D2);
            CHECKPOINTS.add(new Checkpoint("hall" + (k + 1), in[0], y1 + 1, in[1] - 1));
        } else {
            Room a = room("boss");
            passage("boss_in", side * 8, a.v() + (int) Math.round(Math.sqrt(ARENA_R * ARENA_R - 64.0)) - 1, iv, y1);
            CHECKPOINTS.add(new Checkpoint("arena", 0, y1 + 1, a.v() + 3));
        }
    }

    static void climbs() {
        pathCell = new boolean[G.length];
        // 入口: 森の床から根の門をくぐって、幹の前の東寄りの口から洞の間 0 へ。苔の飛び石と丸太の縁
        Room h0 = room("hall0");
        int[] in0 = hallDoor("hall0_in", h0, 8, D1);
        for (int v = in0[1] + 1; v <= in0[1] + 14; v++) for (int u = 6; u <= 10; u++) {
            boolean edge = u == 6 || u == 10;
            setKeep(u, 0, v, edge ? (v % 4 == 0 ? OAK_LOG : MOSS) : (hash3(u, 0, v, 995) < 0.3 ? MOSS : COARSE));
            for (int yy = 1; yy <= 4; yy++) if (!edge) setKeep(u, yy, v, AIR);
            if (edge && v % 4 == 0) {
                set(u, 1, v, FENCE);
                set(u, 2, v, LANTERN_F);
            }
        }
        CHECKPOINTS.add(new Checkpoint("ground", 8, 1, in0[1] + 6));
        climb(0, -1, "a", new double[][] {{0.6, 4}}, new double[][] {{0.45, 4}});
        climb(1, 1, "b", new double[][] {{0.35, 4}, {0.72, 4}}, new double[][] {{0.5, 5}});
        climb(2, -1, "c", new double[][] {{0.3, 5}, {0.7, 4}}, new double[][] {{0.35, 5}, {0.75, 4}});
        climb(3, 1, "d", new double[][] {{0.4, 5}, {0.75, 4}}, new double[][] {{0.45, 5}});
    }

    // ---- 仕上げ

    /** 上向きの樹皮に苔、下向きの枝と棚茸の下に垂れる根、北側の樹皮に苔の絨毯。 */
    static void weather() {
        for (int y = 1; y < NY - BELOW - 1; y++) for (int v = -NZ + 1; v < NZ; v++) for (int u = -NX + 1; u < NX; u++) {
            int m = get(u, y, v);
            if (kept(u, y, v)) continue;
            if ((m == DARK_LOG || m == SPRUCE_LOG || m == OAK_LOG || m == DARK_WOOD || m == OAK_WOOD) && get(u, y + 1, v) == AIR && !kept(u, y + 1, v)) {
                double n = noise3(u * 0.2, y * 0.15, v * 0.2, 997);
                if (n > 0.66) set(u, y + 1, v, MOSS_C);
                else if (n > 0.55) set(u, y, v, MOSS);
            }
            if ((m == SHELF || m == RED_SHELF || m == DARK_LOG) && get(u, y - 1, v) == AIR && !kept(u, y - 1, v) && hash3(u, y, v, 999) < 0.05) set(u, y - 1, v, HROOTS);
        }
    }
}
