package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;

/**
 * ノクト湿地の「立ち上がった巨獣の骸」(上へ登るダンジョンの 3 つ目。docs/notes/p4-climb.md)の形(純関数。マインクラフトのクラスを使わない)。
 * <p>
 * 沼から後ろ脚で立ち上がったまま朽ちた巨獣の骨。骨盤は半ば沼に沈み、膝が水から突き出て、尾の骨が北の泥へ潜る。腰の骨(仙骨)から背骨がまっすぐ立ち、
 * 胸の籠(11 対の肋骨・胸骨・鎖骨・肩甲骨)、首、南を向いて顎を開いた頭骨。西の腕は肩から垂れ、東の腕は肘から折れて沼に落ちている。頭骨の額から
 * 2 本の大角が後ろへ反り上がる。沼の民が骸を祀り、骨盤の盆と肋骨の籠の中に泥煉瓦の祀りの間を組み、籠の外に木と泥の足場を巻いた。
 * 広間 0 は骨盤の中、広間 1〜3 は胸の籠の中(床は籠を横切る泥の床)、闘技場は頭骨の頂の平らな所、宝の間は鼻筋の上の骨の祠。
 * 広間と広間の間は、籠の外を巻く足場で登る(左右交互。外へ出る段 → 折り返しの踊り場 → 一回り外の段で戻る)。足場の板の朽ちた所は見えない足場。
 * <p>
 * 座標: u = 東、y = 地面からの高さ、v = 南。格子は (u + NX, y + BELOW, v + NZ)。値は材の番号(下位 8 ビット)・向き(8〜9)・上半分(10)。
 */
public final class BonesShape {

    public static final int NX = 50, NZ = 54, NY = 152, BELOW = 8;
    public static final int SX = NX * 2 + 1, SZ = NZ * 2 + 1;
    public static final int N = 0, E = 1, S = 2, W = 3, TOP = 1 << 10;

    public static final String[] M_NAMES = {
            "air", "mud", "packed_mud", "mud_bricks", "mud_brick_stairs", "mud_brick_slab", "mud_brick_wall", "bone_block", "calcite", "dripstone_block",
            "diorite", "water", "mangrove_roots", "muddy_mangrove_roots", "mangrove_planks", "mangrove_stairs", "mangrove_slab", "mangrove_fence", "moss_block",
            "moss_carpet", "deepslate_tiles", "polished_deepslate", "deepslate_bricks", "chiseled_deepslate", "chain", "soul_lantern", "cobweb", "barrier",
            "sculk", "soul_soil", "soul_fire", "end_rod", "hanging_roots", "lily_pad", "tuff", "gold_block", "mud_brick_slab_top", "mangrove_log",
            "smooth_basalt", "polished_diorite", "cracked_deepslate_bricks", "lantern_floor", "soul_lantern_floor"};
    public static final byte AIR = 0, MUD = 1, PMUD = 2, MBRICK = 3, MB_STAIRS = 4, MB_SLAB = 5, MB_WALL = 6, BONE = 7, CALCITE = 8, DRIP = 9, DIORITE = 10,
            WATER = 11, ROOTS = 12, MROOTS = 13, PLANKS = 14, M_STAIRS = 15, M_SLAB = 16, FENCE = 17, MOSS = 18, MOSS_C = 19, DS_TILES = 20, P_DS = 21,
            DS_BRICKS = 22, CH_DS = 23, CHAIN = 24, SOUL_LANTERN = 25, COBWEB = 26, BARRIER = 27, SCULK = 28, SOUL_SOIL = 29, SOUL_FIRE = 30, END_ROD = 31,
            HROOTS = 32, LILY = 33, TUFF = 34, GOLD = 35, MB_SLAB_TOP = 36, LOG = 37, BASALT = 38, P_DIORITE = 39, CR_DS = 40, LANTERN_F = 41, SOUL_LANTERN_F = 42;

    /** 階の床の高さ(地面から)。0 = 骨盤の中の広間、1〜3 = 胸の籠の中の広間、4 = 頭骨の頂の闘技場。 */
    public static final int[] Y = {0, 30, 60, 90, 118};
    /** 広間の戦う所の半分の幅・奥行き・天井までの空き。広間の楕円の壁の半径。闘技場の半径と中心、骨の祠の中心。 */
    public static final int HALL_HU = 10, HALL_HV = 5, HALL_AIR = 7, ARENA_R = 10, ARENA_V = 8, SHRINE_V = 26;
    static final double OU = 14, OV = 7.5;
    /** 瘴気が階の床から上がってくる高さ(BonesClimb)。 */
    public static final int MIASMA_RISE = 16;

    public record Room(String id, DungeonLayout.Kind kind, int u, int v, int hw, int hd, int y, int air) {}

    public record Door(String id, int u0, int v0, int u1, int v1, int y) {}

    /** 外の足場の 1 マス: 位置・上る向き・見えない足場か・区切り。 */
    public record Step(int u, int y, int v, int facing, boolean ghost, String segment) {}

    public record Checkpoint(String id, int u, int y, int v) {}

    public static final List<Room> ROOMS = new ArrayList<>();
    public static final List<Door> DOORS = new ArrayList<>();
    public static final List<Step> STEPS = new ArrayList<>();
    public static final List<Checkpoint> CHECKPOINTS = new ArrayList<>();

    private static volatile short[] grid;
    private static short[] G;
    private static boolean[] keep;

    private BonesShape() {}

    public static short[] grid() {
        short[] g = grid;
        if (g == null) {
            synchronized (BonesShape.class) {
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

    /** 守られた所(部屋・口・足場)を上書きしない。 */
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

    static double smooth(double t) {
        t = clamp01(t);
        return t * t * (3 - 2 * t);
    }

    /** 背骨の芯の v(高さ y の)。腰から胸は後ろへ少し反り、首は前(南)へ出る。 */
    static double vs(double y) {
        if (y <= 90) return -10 - 3 * Math.sin(Math.PI * clamp01((y - 6) / 84.0));
        return -10 + Math.min(y - 90, 18) * 0.45;
    }

    /** 胸の籠の楕円(高さ y): {東西の半径, 南北の半径, 中心の v}。背の端は背骨の芯。 */
    static double[] cage(double y) {
        double s = Math.sin(Math.PI * clamp01((y - 28) / 68.0));
        double a = 17 + 6 * s, b = 12 + 3 * s;
        return new double[] {a, b, vs(y) + b - 1};
    }

    /** 足場が巻く楕円(高さ y): 骨盤の所は骨盤の外、胸の所は籠の外。 */
    static double[] ring(double y) {
        double[] p = {27, 17, -3};
        if (y <= 20) return p;
        double[] c = cage(Math.max(28, y));
        double t = smooth((y - 20) / 8.0);
        return new double[] {p[0] + (c[0] - p[0]) * t, p[1] + (c[1] - p[1]) * t, p[2] + (c[2] - p[2]) * t};
    }

    /** 骨の材: 白い骨に、淡い所・灰の所・沼の染み(低い所ほど多い)。 */
    static int bone(int u, int y, int v) {
        double n = noise3(u * 0.21, y * 0.21, v * 0.21, 701);
        double st = noise3(u * 0.08, y * 0.06, v * 0.08, 703) + 0.55 * clamp01((24 - y) / 24.0);
        if (st > 0.97) return DRIP;
        if (n < 0.2) return CALCITE;
        if (n > 0.84) return DIORITE;
        return hash3(u, y, v, 707) < 0.04 ? CALCITE : BONE;
    }

    interface Mat {
        int at(int u, int y, int v);
    }

    static final Mat BONE_M = BonesShape::bone;

    static void capsule(double ax, double ay, double az, double bx, double by, double bz, double ra, double rb, Mat m) {
        double r = Math.max(ra, rb) + 1;
        for (int y = (int) Math.floor(Math.min(ay, by) - r); y <= Math.ceil(Math.max(ay, by) + r); y++)
            for (int v = (int) Math.floor(Math.min(az, bz) - r); v <= Math.ceil(Math.max(az, bz) + r); v++)
                for (int u = (int) Math.floor(Math.min(ax, bx) - r); u <= Math.ceil(Math.max(ax, bx) + r); u++)
                    if (ColossusShape.capsule(u, y, v, ax, ay, az, bx, by, bz, ra, rb) <= 0) put(u, y, v, m.at(u, y, v));
    }

    /** 点を順に結ぶ骨(半径は始めから終わりへ)。 */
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

    static void ellipsoid(double cx, double cy, double cz, double rx, double ry, double rz, Mat m) {
        for (int y = (int) Math.floor(cy - ry); y <= Math.ceil(cy + ry); y++) for (int v = (int) Math.floor(cz - rz); v <= Math.ceil(cz + rz); v++)
            for (int u = (int) Math.floor(cx - rx); u <= Math.ceil(cx + rx); u++) {
                double k = Math.pow((u - cx) / rx, 2) + Math.pow((y - cy) / ry, 2) + Math.pow((v - cz) / rz, 2);
                if (k <= 1) put(u, y, v, m.at(u, y, v));
            }
    }

    static void carve(double cx, double cy, double cz, double r) {
        ball(cx, cy, cz, r, (u, y, v) -> AIR);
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
        swamp();
        pelvis();
        legsAndTail();
        spine();
        ribs();
        shoulders();
        skull();
        halls();
        nest();
        arena();
        climbs();
        weather();
        descent();
        return g;
    }

    /** 降り口の向き(闘技場の真ん中から。0 = 東、90 = 南)・台の先・滑空して降り始める所(真ん中からの距離)。2026-11-29(docs/notes/p4-climb.md の「降り道」)。 */
    public static final int DESCENT_DEG = 150, DESCENT_LEDGE = 15, DESCENT_OUT = 22;

    /** 降り口: 巣の南西の骨の縁を抜いて、泥煉瓦の台を沼の上へ張り出す。両脇に骨の柱と魂の灯り。 */
    static void descent() {
        Room boss = null;
        for (Room r : ROOMS) if (r.id().equals("boss")) boss = r;
        java.util.List<String> n = java.util.Arrays.asList(M_NAMES);
        DescentLedge.build(BonesShape::set, boss.u(), boss.v(), boss.y(), boss.hw(), DESCENT_DEG, DESCENT_LEDGE, n.indexOf("mud_bricks"), n.indexOf("mud_bricks"),
                n.indexOf("bone_block"), n.indexOf("soul_lantern_floor"));
    }

    // ---- 沼

    /** 沼: 泥の地面に水溜まり(睡蓮)、苔、マングローブの根の塊と朽ちた木、半ば沈んだ小さな獣の骨。 */
    static void swamp() {
        for (int v = -NZ; v <= NZ; v++) for (int u = -NX; u <= NX; u++) {
            for (int y = -BELOW; y < 0; y++) set(u, y, v, y >= -2 ? MUD : PMUD);
            double w = noise3(u * 0.07, 0, v * 0.07, 711), m = noise3(u * 0.15, 3, v * 0.15, 713);
            boolean dry = Math.abs(u - 8) <= 4 && v >= 10 && v <= NZ;                  // 入口の板の道
            if (w > 0.6 && !dry) {
                set(u, 0, v, WATER);
                set(u, -1, v, w > 0.7 ? WATER : MUD);
                if (hash3(u, 0, v, 715) < 0.06) set(u, 1, v, LILY);
            } else {
                set(u, 0, v, m > 0.62 ? MOSS : m < 0.25 ? MROOTS : MUD);
                if (m > 0.7 && hash3(u, 1, v, 717) < 0.5) set(u, 1, v, MOSS_C);
            }
        }
        // 根の塊と朽ちたマングローブ(格子の縁の方)
        for (int i = 0; i < 22; i++) {
            double a = hash3(i, 0, 0, 721) * Math.PI * 2, d = 34 + hash3(i, 1, 0, 723) * 14;
            int cu = (int) Math.round(Math.cos(a) * d), cv = (int) Math.round(Math.sin(a) * d);
            if (Math.abs(cu) > NX - 3 || Math.abs(cv) > NZ - 3 || (Math.abs(cu - 8) <= 5 && cv > 8)) continue;
            int h = 1 + (int) (hash3(i, 2, 0, 725) * 3);
            for (int du = -2; du <= 2; du++) for (int dv = -2; dv <= 2; dv++) for (int y = 1; y <= h; y++)
                if (du * du + dv * dv + y * y * 1.5 <= 6 + h && hash3(cu + du, y, cv + dv, 727) < 0.75) set(cu + du, y, cv + dv, y == h ? ROOTS : MROOTS);
            if (i % 3 == 0) {
                int th = 4 + (int) (hash3(i, 3, 0, 729) * 5);
                for (int y = 1; y <= h + th; y++) set(cu, y, cv, LOG);
                for (int k = 0; k < 3; k++) {
                    int bu = k == 0 ? 1 : k == 1 ? -1 : 0, bv = k == 2 ? 1 : 0;
                    set(cu + bu, h + th - 1 - k, cv + bv, LOG);
                    set(cu + 2 * bu, h + th - k, cv + 2 * bv, ROOTS);
                }
                set(cu, h + th - 3, cv - 1, HROOTS);
            }
        }
        // 小さな獣の肋骨が泥から突き出る(5 か所)
        for (int i = 0; i < 5; i++) {
            double a = 0.6 + i * 1.25, d = 38;
            double cu = Math.cos(a) * d, cv = Math.sin(a) * d;
            if (Math.abs(cu - 8) < 6 && cv > 8) continue;
            for (int r = -2; r <= 2; r++) {
                double off = r * 2.2, tu = -Math.sin(a), tv = Math.cos(a);
                double bu = cu + tu * off, bv = cv + tv * off;
                chain(new double[][] {{bu, -1, bv}, {bu + Math.cos(a) * 1.5, 3 - Math.abs(r) * 0.6, bv + Math.sin(a) * 1.5}, {bu + Math.cos(a) * 3.5, 4.5 - Math.abs(r), bv + Math.sin(a) * 3.5}},
                        0.7, 0.45, BONE_M);
            }
        }
    }

    // ---- 骨盤・脚・尾

    static void pelvis() {
        // 仙骨(癒合した 4 つの椎骨。後ろの稜は低い)
        for (int i = 0; i < 4; i++) vertebra(-1 + i * 4, -15 + i, 7.5 - i * 0.2, 4, 3, 3, true);
        for (int s = -1; s <= 1; s += 2) {
            final int sd = s;
            // 腸骨の翼: 楕円の殻の外側だけ(縁の稜は丸く)
            double cx = s * 4, cy = 11, cz = -6, rx = 22, ry = 12.5, rz = 10;
            for (int y = 1; y <= 25; y++) for (int v = -17; v <= 6; v++) for (int u = s * 12; s > 0 ? u <= 27 : u >= -27; u += s) {
                double k = Math.sqrt(Math.pow((u - cx) / rx, 2) + Math.pow((y - cy) / ry, 2) + Math.pow((v - cz) / rz, 2));
                double th = 2.4 / 12 * (1 + 0.25 * (noise3(u * 0.2, y * 0.2, v * 0.2, 731) - 0.5));
                if (k > 1 || k < 1 - th || u * sd < 13) continue;
                put(u, y, v, bone(u, y, v));
            }
            // 仙腸の継ぎ目、腸骨の稜の太い縁
            capsule(s * 6, 9, -15, s * 15, 12, -11, 3.2, 2.6, BONE_M);
            chain(new double[][] {{s * 14, 20, -12}, {s * 21, 23, -9}, {s * 25.5, 20, -4}, {s * 26, 13, 1}}, 1.6, 1.3, BONE_M);
            // 寛骨臼(股の受け皿)と、恥骨・坐骨の輪(閉鎖孔)。前の恥骨は入口の上をまたぐ弧
            ball(s * 18, 5, -2, 4.6, BONE_M);
            carve(s * 19.5, 5, -1.5, 2.6);
            chain(new double[][] {{s * 16, 5, 1}, {s * 13, 8, 6}, {s * 7, 10.5, 10}, {0, 11, 11.5}}, 2.2, 1.9, BONE_M);
            chain(new double[][] {{s * 16, 3, 1}, {s * 14, 1, 6}, {s * 9, 2, 9}, {s * 7, 10.5, 10}}, 1.8, 1.6, BONE_M);
            capsule(s * 15, 3, -6, s * 13, 0, 2, 2.0, 1.8, BONE_M);                              // 坐骨の結節
        }
        ball(0, 11, 11.5, 2.3, (u, y, v) -> CALCITE);                                         // 恥骨の結合(軟骨)
    }

    static void legsAndTail() {
        for (int s = -1; s <= 1; s += 2) {
            // 大腿骨: 骨頭は寛骨臼の中、膝は前の外へ突き出て水の上、脛は泥へ潜る
            ball(s * 18.5, 5, -1.5, 3.4, BONE_M);
            capsule(s * 19, 5, -1, s * 23, 6, 2, 2.8, 2.6, BONE_M);                               // 首
            ball(s * 23.5, 8, 1, 2.6, BONE_M);                                                   // 大転子
            capsule(s * 23, 6, 2, s * 35, 11, 19, 2.9, 2.6, BONE_M);                             // 幹
            ball(s * 35.5, 11, 19.5, 3.6, BONE_M);                                               // 膝の顆
            ball(s * 36.5, 12.5, 23, 1.7, (u, y, v) -> CALCITE);                                 // 膝の皿
            capsule(s * 36, 9, 20, s * 39, -6, 12, 2.6, 2.1, BONE_M);                             // 脛
            capsule(s * 38, 9, 18, s * 41.5, -6, 11, 1.2, 1.0, BONE_M);                           // 腓骨
        }
        // 尾: 仙骨から北へ、泥に潜っては出る(骨が小さくなり、下に血道弓の棘)
        double[][] tail = {{0, 3, -22}, {1, 1, -28}, {3, 0, -33}, {6, 1, -38}, {9, 2, -42}, {11, 0, -46}, {12, -2, -50}};
        for (int i = 0; i + 1 < tail.length; i++) {
            double[] a = tail[i], b = tail[i + 1];
            double r = 4.4 - i * 0.55;
            for (int t = 0; t < 2; t++) {
                double f = t / 2.0;
                double x = a[0] + (b[0] - a[0]) * f, y = a[1] + (b[1] - a[1]) * f, z = a[2] + (b[2] - a[2]) * f;
                ball(x, y, z, r * 0.8, BONE_M);
                capsule(x, y + r * 0.6, z, x, y + r * 0.6 + r * 0.9, z - 1, 0.8, 0.5, BONE_M);   // 背の棘
                capsule(x - r * 0.8, y, z, x - r * 1.6, y + 0.3, z, 0.6, 0.4, BONE_M);
                capsule(x + r * 0.8, y, z, x + r * 1.6, y + 0.3, z, 0.6, 0.4, BONE_M);
            }
            ball(b[0], b[1], b[2], r * 0.55, (u, y, v) -> DRIP);                                  // 継ぎ目
        }
    }

    // ---- 背骨

    /**
     * 椎骨 1 つ: 体(縦の円柱。上下の縁を丸める)・上の椎間板・後ろの神経弓(脊柱管の穴)・棘突起(後ろへ斜め下)・横突起(左右)。
     * fused = 仙骨(椎間板を骨で埋める)。
     */
    static void vertebra(double y0, double vc, double r, double slen, double tlen, double h, boolean fused) {
        int yb = (int) Math.round(y0);
        for (int y = yb; y < yb + (int) h; y++) {
            boolean edge = y == yb || y == yb + (int) h - 1;
            double rr = r - (edge ? 0.7 : 0);
            for (int v = (int) Math.floor(vc - rr); v <= Math.ceil(vc + rr); v++) for (int u = (int) Math.floor(-rr); u <= Math.ceil(rr); u++)
                if (u * u + (v - vc) * (v - vc) <= rr * rr) put(u, y, v, bone(u, y, v));
        }
        int yd = yb + (int) h;
        double rd = r - 0.9;
        for (int v = (int) Math.floor(vc - rd); v <= Math.ceil(vc + rd); v++) for (int u = (int) Math.floor(-rd); u <= Math.ceil(rd); u++)
            if (u * u + (v - vc) * (v - vc) <= rd * rd) put(u, yd, v, fused ? bone(u, yd, v) : (hash3(u, yd, v, 741) < 0.3 ? PMUD : DRIP));
        double ym = yb + h * 0.5;
        // 神経弓: 左右の柄と後ろの板、真ん中は脊柱管
        for (int s = -1; s <= 1; s += 2) capsule(s * r * 0.45, ym, vc - r + 0.6, s * r * 0.4, ym, vc - r - 2.2, 1.0, 1.0, BONE_M);
        capsule(-r * 0.4, ym, vc - r - 2.4, r * 0.4, ym, vc - r - 2.4, 1.1, 1.1, BONE_M);
        for (int y = yb; y < yb + (int) h; y++) put(0, y, (int) Math.round(vc - r - 0.9), AIR);
        // 棘突起(板: 2 本の棒を上下に重ねる)
        if (slen > 0) {
            capsule(0, ym + 0.6, vc - r - 2.4, 0, ym - slen * 0.45 + 0.6, vc - r - 2.4 - slen, 1.3, 0.7, BONE_M);
            capsule(0, ym - 0.7, vc - r - 2.4, 0, ym - slen * 0.45 - 0.7, vc - r - 2.6 - slen * 0.85, 1.1, 0.6, BONE_M);
        }
        if (tlen > 0) for (int s = -1; s <= 1; s += 2)
            capsule(s * (r - 0.8), ym, vc - 1.2, s * (r + tlen), ym + 0.6, vc - 2.4, 1.3, 0.8, BONE_M);
    }

    static void spine() {
        // 腰(3 つ。太く、横突起が長い)
        for (int i = 0; i < 3; i++) {
            double y = 15 + i * 5;
            vertebra(y, vs(y + 2), 7, 6, 7, 4, false);
        }
        // 胸(13。棘突起が長く後ろへ垂れる)
        for (int i = 0; i < 13; i++) {
            double y = 30 + i * 5;
            vertebra(y, vs(y + 2), 6.2 - i * 0.05, 8 - Math.abs(i - 6) * 0.3, 3, 4, false);
        }
        // 首(3。棘突起は短い)
        for (int i = 0; i < 3; i++) {
            double y = 95 + i * 5;
            vertebra(y, vs(y + 2), 5.2, 0, 3, 4, false);
        }
    }

    // ---- 胸の籠

    static int ribGap(int i, int s, double th) {
        // 折れて欠けた肋骨(籠の外から中が見える)
        double d = Math.toDegrees(Math.abs(th));
        if (i == 3 && s < 0 && d > 58 && d < 76) return 1;
        if (i == 6 && s > 0 && d > 38 && d < 52) return 1;
        if (i == 8 && s < 0 && d > 96 && d < 108) return 1;
        if (i == 9 && s > 0 && d > 70 && d < 80) return 1;
        return 0;
    }

    static void ribs() {
        for (int i = 0; i <= 10; i++) {
            double yr = 33 + i * 6;
            double[] c = cage(yr);
            boolean floating = i <= 1;
            for (int s = -1; s <= 1; s += 2) {
                double end = floating ? 58 : 7;
                for (double d = 178; d >= end; d -= 0.7) {
                    double th = Math.toRadians(d) * s;
                    if (ribGap(i, s, th) != 0) continue;
                    double u = c[0] * Math.sin(th), v = c[2] + c[1] * Math.cos(th);
                    double y = yr - 4.5 * Math.pow(1 - d / 180.0, 1.3);                          // 前ほど下がる
                    boolean cart = !floating && d < 34;                                            // 胸骨へ繋ぐ軟骨
                    double r = cart ? 0.95 : floating ? 0.9 + 0.5 * (d - end) / (178 - end) : 1.45 - 0.45 * (1 - d / 180.0);
                    // 折れた端は細く尖る
                    for (int k = -1; k <= 1; k += 2) if (ribGap(i, s, Math.toRadians(d + k * 3) * s) != 0) r *= 0.7;
                    final boolean cc = cart;
                    ball(u, y, v, r, (uu, yy, vv) -> cc ? (hash3(uu, yy, vv, 743) < 0.5 ? CALCITE : P_DIORITE) : bone(uu, yy, vv));
                }
            }
        }
        // 胸骨(節に分かれた縦の板)と、下の剣状突起
        for (double y = 37; y <= 99; y += 0.5) {
            double[] c = cage(Math.min(96, y));
            double v = c[2] + c[1] + 0.3;
            if (Math.floorMod((int) Math.round(y * 2), 14) == 0) continue;
            double r = y < 42 ? 0.9 + (y - 37) * 0.1 : 1.5;
            for (int u = -2; u <= 2; u++) if (Math.abs(u) <= r + 0.3) put(u, (int) Math.round(y), (int) Math.round(v), bone(u, (int) Math.round(y), (int) Math.round(v)));
        }
    }

    // ---- 肩と腕

    static void shoulders() {
        double[] top = cage(96);
        double sv = top[2] + top[1] + 0.3;
        for (int s = -1; s <= 1; s += 2) {
            final int sd = s;
            // 鎖骨: 胸骨の頂から肩へ(広間 3 の屋根の上)
            chain(new double[][] {{s * 1.5, 100, sv - 1}, {s * 9, 102, sv - 5}, {s * 15, 101.5, -2}, {s * 19, 99.5, -9}}, 1.7, 1.4, BONE_M);
            // 肩甲骨: 背に貼りつく三角の板と、その上の稜(肩甲棘)
            double[] p0 = {s * 5, 94, -17}, p1 = {s * 21, 96, -12}, p2 = {s * 12, 68, -19};
            for (double a = 0; a <= 1; a += 0.03) for (double b = 0; a + b <= 1; b += 0.03) {
                double x = p0[0] + (p1[0] - p0[0]) * a + (p2[0] - p0[0]) * b;
                double y = p0[1] + (p1[1] - p0[1]) * a + (p2[1] - p0[1]) * b;
                double z = p0[2] + (p1[2] - p0[2]) * a + (p2[2] - p0[2]) * b;
                double edge = Math.min(Math.min(a, b), 1 - a - b);
                ball(x, y, z - 0.3 * Math.sin(Math.PI * Math.min(1, a + b)), edge < 0.05 ? 1.1 : 0.8, BONE_M);
            }
            chain(new double[][] {{s * 7, 88, -19.5}, {s * 14, 91, -18}, {s * 20, 94, -14}, {s * 21, 96, -10}}, 1.4, 1.2, BONE_M);
            ball(s * 20, 92, -11, 3.6, BONE_M);                                                    // 肩の受け皿と上腕の頭
            if (sd < 0) {
                // 西の腕: 肩から垂れ、指の爪が宙に垂れる
                capsule(-20.5, 90, -12, -26, 63, -20, 3.0, 2.5, BONE_M);
                ball(-26, 62, -20, 3.0, BONE_M);
                capsule(-27.5, 61, -21, -25.5, 37, -17, 1.7, 1.5, BONE_M);                        // 尺骨
                capsule(-24.5, 62, -19, -23, 37, -15, 1.6, 1.4, BONE_M);                          // 橈骨
                capsule(-26.5, 63, -22.5, -27, 59, -23.5, 1.4, 0.8, BONE_M);                      // 肘頭
                ball(-24.5, 35, -16, 2.2, BONE_M);
                for (int f = -1; f <= 2; f++) {
                    double fu = -24.5 + f * 1.4, fv = -16 + Math.abs(f - 0.5) * 0.6;
                    chain(new double[][] {{fu, 34, fv}, {fu - 0.3, 30, fv + 0.8}, {fu - 0.3, 27, fv + 2}}, 0.9, 0.7, BONE_M);
                    chain(new double[][] {{fu - 0.3, 27, fv + 2}, {fu - 0.3, 25, fv + 3.4}, {fu - 0.2, 24.5, fv + 5}}, 0.8, 0.3, (u, y, v) -> BASALT);
                }
            } else {
                // 東の腕: 上腕の半ばで折れ、残りは沼に落ちている
                capsule(20.5, 90, -12, 24, 74, -17, 3.0, 2.7, BONE_M);
                for (int k = 0; k < 5; k++) put((int) Math.round(24 + hash3(k, 0, 0, 745) * 2 - 1), 72 - k % 2, (int) Math.round(-17 + hash3(k, 1, 0, 747) * 2 - 1), CALCITE);
            }
        }
        // 落ちた東の腕: 上腕の下半分・前腕・手と爪(泥に半ば沈む)
        capsule(30, 1, -26, 42, 3, -34, 2.6, 2.3, BONE_M);
        ball(42.5, 3, -34.5, 2.9, BONE_M);
        capsule(42, 2, -32, 40, 2.5, -12, 1.6, 1.4, BONE_M);
        capsule(44, 2, -33, 42.5, 3, -12, 1.5, 1.3, BONE_M);
        ball(41.5, 2.5, -10, 2.2, BONE_M);
        for (int f = -1; f <= 2; f++) {
            double fu = 41.5 + f * 1.6;
            chain(new double[][] {{fu, 2.5, -9}, {fu + f * 0.6, 3.5, -5}, {fu + f * 1.0, 3, -2}}, 0.9, 0.7, BONE_M);
            chain(new double[][] {{fu + f * 1.0, 3, -2}, {fu + f * 1.1, 1.5, 0.5}, {fu + f * 1.1, 0, 1}}, 0.8, 0.3, (u, y, v) -> BASALT);
        }
    }

    // ---- 頭骨

    static double snoutY(double v) {
        return 112 - 5 * clamp01((v - 18) / 28.0);
    }

    static double snoutR(double v) {
        return 8.5 - 3.5 * clamp01((v - 18) / 28.0);
    }

    static void skull() {
        // 脳の殻(上は闘技場で平らに切る。arena())と鼻面
        ellipsoid(0, 113, 8, 15, 10, 16, BONE_M);
        capsule(0, 112, 18, 0, 107, 46, 8.5, 5, BONE_M);
        // 側頭の窪みと頬骨の弓
        for (int s = -1; s <= 1; s += 2) carve(s * 14.5, 110.5, 5, 3.4);
        for (int s = -1; s <= 1; s += 2) chain(new double[][] {{s * 14.5, 108.5, 1}, {s * 16, 108, 8}, {s * 13.5, 108.5, 18}}, 1.5, 1.3, BONE_M);
        // 眉の張り出し
        for (int s = -1; s <= 1; s += 2) capsule(s * 4, 117, 21, s * 13, 116, 17, 2.2, 1.8, BONE_M);
        // 眼窩: 奥に魂の火(青く光る目)
        for (int s = -1; s <= 1; s += 2) {
            carve(s * 10.5, 113, 19.5, 3.6);
            set(s * 10, 110, 18, SOUL_SOIL);
            set(s * 10, 111, 18, SOUL_FIRE);
            set(s * 11, 110, 17, SOUL_SOIL);
            set(s * 11, 111, 17, SOUL_FIRE);
        }
        // 鼻面の脇の窓(前眼窩窓)
        for (int s = -1; s <= 1; s += 2) capsule(s * 7.5, 109.5, 26, s * 6.2, 108.5, 35, 2.0, 1.5, (u, y, v) -> AIR);
        // 鼻の穴と、鼻筋の溝
        for (int s = -1; s <= 1; s += 2) carve(s * 1.6, 108.5, 50, 1.6);
        // 上の歯: 鼻面の下の縁から垂れる(犬歯は長い)
        for (int v = 20; v <= 48; v += 2) for (int s = -1; s <= 1; s += 2) {
            int u = s * (int) Math.round(snoutR(v) * 0.62);
            int y = (int) Math.floor(snoutY(v)) - 1;
            while (y > 90 && get(u, y, v) != AIR) y--;
            boolean canine = v == 42;
            int len = canine ? 5 : 1 + (int) (hash3(u, 0, v, 751) * 2);
            for (int t = 0; t < len; t++) put(u, y - t, v, canine && t < 3 ? CALCITE : END_ROD);
        }
        // 下顎: 開いて垂れる(左右の枝・顎先・筋突起)と、下の歯
        for (int s = -1; s <= 1; s += 2) {
            chain(new double[][] {{s * 12.5, 105, 6}, {s * 11, 101, 18}, {s * 8.5, 96.5, 32}, {s * 6.5, 94, 40}}, 2.7, 2.2, BONE_M);
            capsule(s * 12, 103, 12, s * 11.5, 108, 14, 1.4, 0.9, BONE_M);
            capsule(s * 6.5, 94, 40, 0, 93.5, 43, 2.2, 2.2, BONE_M);
        }
        for (int v = 16; v <= 40; v += 2) for (int s = -1; s <= 1; s += 2) {
            double t = clamp01((v - 6) / 34.0);
            int u = s * (int) Math.round(12.5 - 6 * t);
            int y = (int) Math.round(105 - 11 * t);
            while (y < 110 && get(u, y + 1, v) != AIR) y++;
            if (get(u, y, v) == AIR) continue;
            boolean canine = v == 38;
            int len = canine ? 4 : 1 + (int) (hash3(u, 1, v, 753) * 2);
            for (int t2 = 1; t2 <= len; t2++) put(u, y + t2, v, canine && t2 <= 2 ? CALCITE : END_ROD);
        }
        // 大角: 額の脇から後ろへ反り上がり、先が前へ巻く(輪の筋)
        for (int s = -1; s <= 1; s += 2) {
            double[][] h = {{s * 10, 116, 2}, {s * 13, 120, -3}, {s * 17, 124, -10}, {s * 22, 128, -17}, {s * 26, 133, -21}, {s * 27.5, 138, -20}, {s * 26, 142, -15.5}};
            double[] r = {3.0, 2.7, 2.4, 2.0, 1.6, 1.1, 0.5};
            for (int i = 0; i + 1 < h.length; i++) {
                final int seg = i;
                capsule(h[i][0], h[i][1], h[i][2], h[i + 1][0], h[i + 1][1], h[i + 1][2], r[i], r[i + 1],
                        (u, y, v) -> seg >= 5 ? DRIP : Math.floorMod(u * 3 + y * 5 + v * 7, 11) < 2 ? CALCITE : seg >= 4 ? DIORITE : BONE);
            }
        }
    }

    // ---- 広間

    /** 楕円の中か: 0 = 中、1 = 壁、2 = 外。 */
    static int oval(double du, double dv) {
        if (Math.pow(du / OU, 2) + Math.pow(dv / OV, 2) < 1) return 0;
        if (Math.pow(du / (OU + 1.6), 2) + Math.pow(dv / (OV + 1.6), 2) <= 1) return 1;
        return 2;
    }

    /** 骨があればそれを壁にする(籠の肋骨や腸骨が壁に埋まる)。 */
    static void wall(int u, int y, int v, int m) {
        int c = get(u, y, v);
        if (c == BONE || c == CALCITE || c == DIORITE || c == DRIP) return;
        put(u, y, v, m);
    }

    /**
     * 沼の民の祀りの間(楕円の泥煉瓦の壁・骨の柱・円屋根・床の輪の模様・吊り灯り)。広間 1〜3 は籠を横切る床(2 段)の下に根と鎖が垂れる。
     */
    static void hall(int k, int cv) {
        int y = Y[k];
        Room r = new Room("hall" + k, DungeonLayout.Kind.HALL, 0, cv, HALL_HU, HALL_HV, y, HALL_AIR);
        ROOMS.add(r);
        for (int u = -17; u <= 17; u++) for (int v = cv - 10; v <= cv + 10; v++) {
            int du = u, dv = v - cv;
            int o = oval(du, dv);
            if (o == 2) continue;
            double e = Math.sqrt(Math.pow(du / OU, 2) + Math.pow(dv / OV, 2));
            int ceil = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.min(1, e)));
            double ang = Math.atan2(dv / OV, du / OU);
            boolean pil = o == 1 && Math.abs(Math.sin(ang * 4)) < 0.2;
            // 床の下(広間 1〜3): 2 段の泥の床、下に根
            if (k > 0) {
                put(u, y - 1, v, PMUD);
                put(u, y - 2, v, o == 1 ? MBRICK : PMUD);
                if (o == 0 && hash3(u, y - 3, v, 761) < 0.1 && get(u, y - 3, v) == AIR) put(u, y - 3, v, HROOTS);
            }
            if (o == 1) {
                for (int yy = y; yy <= ceil + 1; yy++) {
                    int m = yy == y ? CH_DS : yy == y + 1 ? P_DS : yy >= y + HALL_AIR ? DS_BRICKS
                            : hash3(u, yy, v, 763) < 0.18 ? PMUD : hash3(u, yy, v, 765) < 0.08 ? CR_DS : MBRICK;
                    if (pil) m = yy == y + 1 || yy == y + HALL_AIR - 1 ? CALCITE : BONE;
                    wall(u, yy, v, m);
                }
                continue;
            }
            // 床: 輪と放射の骨の筋、真ん中に円
            double rr = Math.sqrt(du * du * 0.25 + dv * dv);
            int m = e > 0.86 ? P_DS : Math.abs(Math.sin(ang * 4)) < 0.12 && e > 0.3 ? BONE : Math.abs(rr - 2.5) < 0.5 || Math.abs(e - 0.62) < 0.05 ? P_DS : DS_TILES;
            if (rr < 1.2) m = CH_DS;
            setKeep(u, y, v, m);
            for (int yy = y + 1; yy < ceil; yy++) setKeep(u, yy, v, AIR);
            put(u, ceil, v, Math.floorMod(u, 4) == 0 ? DS_BRICKS : MBRICK);
            put(u, ceil + 1, v, PMUD);
            // 天井の際の蜘蛛の巣
            if (e > 0.82 && hash3(u, ceil - 1, v, 767) < 0.25) setKeep(u, ceil - 1, v, COBWEB);
        }
        // 中の骨の柱 4 本と、壁際の灯りの台 4 つ、吊り灯り 3 つ
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int pu = su * (HALL_HU - 3), pv = cv + sv * (HALL_HV - 2);
            for (int yy = y + 1; yy <= y + HALL_AIR + 1; yy++) setKeep(pu, yy, pv, yy == y + 1 || yy == y + HALL_AIR ? CALCITE : BONE);
            int lu = su * 12, lv = cv + sv * 2;
            setKeep(lu, y + 1, lv, MB_WALL);
            setKeep(lu, y + 2, lv, SOUL_LANTERN_F);
        }
        for (int du = -6; du <= 6; du += 6) {
            int c = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.abs(du) / OU));
            setKeep(du, c - 1, cv, CHAIN);
            setKeep(du, c - 2, cv, SOUL_LANTERN);
        }
        // 床の下の鎖と灯り(籠の中を照らす)
        if (k > 0) for (int du = -8; du <= 8; du += 16) {
            for (int t = 3; t <= 6; t++) put(du, y - t, cv, CHAIN);
            put(du, y - 7, cv, SOUL_LANTERN);
        }
    }

    static void halls() {
        hall(0, -1);
        for (int k = 1; k <= 3; k++) hall(k, (int) Math.round(cage(Y[k])[2] + 3));
    }

    /** 胸の中の、亡霊の巣: 広間 3 の床の下から根で吊られた、根の繭(中に魂の灯り)。 */
    static void nest() {
        double cv = cage(78)[2] + 1;
        for (int y = 71; y <= 87; y++) for (int v = (int) cv - 7; v <= cv + 7; v++) for (int u = -7; u <= 7; u++) {
            double k = Math.sqrt(Math.pow(u / 6.0, 2) + Math.pow((y - 79) / 7.5, 2) + Math.pow((v - cv) / 5.5, 2));
            double n = noise3(u * 0.35, y * 0.3, v * 0.35, 771);
            if (k <= 1 && k > 0.78 && n < 0.68) put(u, y, v, n < 0.35 ? MROOTS : ROOTS);
            else if (k < 0.45 && hash3(u, y, v, 773) < 0.05) put(u, y, v, SCULK);
        }
        put(0, 79, (int) Math.round(cv), SOUL_LANTERN);
        put(0, 80, (int) Math.round(cv), CHAIN);
        put(1, 77, (int) Math.round(cv) + 1, SOUL_LANTERN);
        for (int s = -1; s <= 1; s += 2) for (int y = 86; y <= 88; y++) put(s * 3, y, (int) Math.round(cv), ROOTS);
        for (int y = 69; y <= 71; y++) put(0, y, (int) Math.round(cv), HROOTS);
    }

    // ---- 口(覆いのある渡り)

    /** 足場の楕円の上の点の v(南側)。d = 籠からの離れ。 */
    static double frontV(double u, double y, double d) {
        double[] c = ring(y);
        double a = c[0] + d, b = c[1] + d;
        double t = Math.max(0, 1 - Math.pow(u / a, 2));
        return c[2] + b * Math.sqrt(t);
    }

    /**
     * 部屋の中から南へ、v1 まで(両端を含む)の口(幅 3・高さ 4)。左右に壁、上に屋根(籠の中を渡る覆いのある橋)、外の端に骨の門。
     */
    static void passage(String id, int u, int v0, int v1, int y, int floor) {
        for (int v = v0; v <= v1; v++) {
            for (int s = -1; s <= 1; s++) {
                setKeep(u + s, y, v, floor == 0 ? (v % 2 == 0 ? MBRICK : PMUD) : floor);
                for (int yy = y + 1; yy <= y + 4; yy++) setKeep(u + s, yy, v, AIR);
                put(u + s, y + 5, v, s == 0 ? PLANKS : MBRICK);
                if (get(u + s, y - 1, v) == AIR) put(u + s, y - 1, v, MB_STAIRS | (N << 8) | TOP);
            }
            for (int s = -2; s <= 2; s += 4) for (int yy = y; yy <= y + 5; yy++) put(u + s, yy, v, yy == y + 2 && v % 3 == 0 ? CR_DS : MBRICK);
        }
        for (int s = -2; s <= 2; s += 4) for (int yy = y + 1; yy <= y + 5; yy++) put(u + s, yy, v1, yy == y + 5 ? CALCITE : BONE);
        for (int s = -2; s <= 2; s++) put(u + s, y + 6, v1, Math.abs(s) == 2 ? CALCITE : BONE);
        put(u - 2, y + 7, v1, SOUL_LANTERN_F);
        put(u + 2, y + 7, v1, SOUL_LANTERN_F);
        DOORS.add(new Door(id, u, v0, u, v1, y));
    }

    static Room room(String id) {
        for (Room r : ROOMS) if (r.id().equals(id)) return r;
        throw new IllegalStateException(id);
    }

    /** 広間の南の口: 部屋の中から、籠の外の足場の線(d)まで。返すのは外の端の (u, v)。 */
    static int[] hallDoor(String id, Room r, int u, double d) {
        int v0 = r.v() + HALL_HV + 1;
        int v1 = (int) Math.ceil(frontV(u, r.y(), d));
        passage(id, u, v0, v1, r.y(), 0);
        return new int[] {u, v1};
    }

    // ---- 頂: 頭骨の上の闘技場と鼻筋の上の骨の祠

    static void arena() {
        int y = Y[4];
        Room a = new Room("boss", DungeonLayout.Kind.BOSS, 0, ARENA_V, ARENA_R, ARENA_R, y, 12);
        ROOMS.add(a);
        for (int u = -ARENA_R - 1; u <= ARENA_R + 1; u++) for (int v = ARENA_V - ARENA_R - 1; v <= ARENA_V + ARENA_R + 1; v++) {
            double d = Math.sqrt(u * u + (v - ARENA_V) * (v - ARENA_V));
            if (d > ARENA_R + 0.5) continue;
            // 骨の床: 継ぎ目(縫合)の筋 — 真ん中の縦の筋と、前の弧
            boolean sag = Math.abs(u - Math.round(Math.sin(v * 1.3) * 0.8)) == 0 && d < ARENA_R - 1;
            boolean cor = Math.abs(Math.sqrt(u * u + Math.pow(v - (ARENA_V - 16), 2)) - 19 - Math.sin(u * 1.4) * 0.6) < 0.55;
            int m = sag || cor ? DRIP : bone(u, y, v);
            if (d > ARENA_R - 1.5 && hash3(u, y, v, 781) < 0.35) m = MOSS;
            setKeep(u, y, v, m);
            for (int yy = y - 1; yy > y - 8; yy--) if (get(u, yy, v) == AIR) set(u, yy, v, bone(u, yy, v));
            for (int yy = y + 1; yy <= y + 12; yy++) setKeep(u, yy, v, AIR);
        }
        // 縁の骨の棘(北の口と南の口と角の根元は開ける)
        for (int i = 0; i < 14; i++) {
            double t = i * Math.PI * 2 / 14;
            double cu = Math.cos(t), cvv = Math.sin(t);
            if (Math.abs(cu) > 0.85 || (Math.abs(cvv) > 0.7 && cu < 0.2)) continue;           // 北と南の口・角の根元
            double r0 = ARENA_R + 1.8, r1 = ARENA_R + 3.0;
            double h = 4 + hash3(i, 0, 0, 783) * 3;
            capsule(cvv * r0, y + 1, ARENA_V + cu * r0, cvv * r1, y + h, ARENA_V + cu * r1, 1.3, 0.4, BONE_M);
        }
        // 骨の祠(宝の間): 泥煉瓦の台と低い壁、8 本の骨の弧が頂で合わさる。中は金の床
        Room rw = new Room("reward", DungeonLayout.Kind.REWARD, 0, SHRINE_V, 2, 2, y, 5);
        ROOMS.add(rw);
        for (int i = 0; i < 8; i++) {
            double t = i * Math.PI / 4 + Math.PI / 8;
            double[][] arc = new double[7][];
            for (int j = 0; j < 7; j++) {
                double f = j / 6.0;
                double rr = 5.2 * Math.cos(f * Math.PI / 2), yy = y + 1 + 8.5 * Math.sin(f * Math.PI / 2);
                arc[j] = new double[] {Math.cos(t) * rr, yy, SHRINE_V + Math.sin(t) * rr};
            }
            chain(arc, 0.9, 0.6, BONE_M);
        }
        ball(0, y + 9.6, SHRINE_V, 1.2, (u, yy, v) -> CALCITE);
        for (int u = -6; u <= 6; u++) for (int v = SHRINE_V - 6; v <= SHRINE_V + 6; v++) {
            double d = Math.sqrt(u * u + (v - SHRINE_V) * (v - SHRINE_V));
            if (d > 5.6) continue;
            int m = Math.abs(u) <= 1 && Math.abs(v - SHRINE_V) <= 1 ? GOLD : d > 4.6 ? MBRICK : d > 3.2 ? P_DS : CH_DS;
            setKeep(u, y, v, m);
            for (int yy = y - 1; yy > y - 9; yy--) if (get(u, yy, v) == AIR) set(u, yy, v, yy == y - 1 ? MBRICK : bone(u, yy, v));
            if (d > 4.6) {
                if (!(Math.abs(u) <= 1 && v < SHRINE_V)) {
                    put(u, y + 1, v, MBRICK);
                    put(u, y + 2, v, MB_SLAB);
                }
            } else for (int yy = y + 1; yy <= y + 7; yy++) if (d < 2.2 || yy < y + 4 || get(u, yy, v) == AIR) setKeep(u, yy, v, AIR);
        }
        for (int yy = y + 6; yy <= y + 8; yy++) setKeep(0, yy, SHRINE_V, CHAIN);
        setKeep(0, y + 5, SHRINE_V, SOUL_LANTERN);
        // 闘技場 → 祠の口(南)
        passage("reward_in", 0, ARENA_V + ARENA_R - 1, SHRINE_V - 3, y, BONE);
    }

    // ---- 外の足場

    private static boolean[] pathCell;

    static boolean isPath(int u, int y, int v) {
        return pathCell != null && ok(u, y, v) && pathCell[gi(u, y, v)];
    }

    static int dir(int du, int dv) {
        if (Math.abs(du) >= Math.abs(dv)) return du > 0 ? E : W;
        return dv > 0 ? S : N;
    }

    static final int[][] DV = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /** 足場 1 マス(上を 3 空け、下が空いていれば持ち送り)。 */
    static void stepCell(String seg, int u, int y, int v, int m, int facing, boolean ghost, int inward) {
        setKeep(u, y, v, m);
        pathCell[gi(u, y, v)] = true;
        for (int yy = y + 1; yy <= y + 3; yy++) if (!(kept(u, yy, v) && get(u, yy, v) != AIR)) setKeep(u, yy, v, AIR);
        if (!ghost && get(u, y - 1, v) == AIR && !kept(u, y - 1, v)) set(u, y - 1, v, MB_STAIRS | (inward << 8) | TOP);
        STEPS.add(new Step(u, y, v, facing, ghost, seg));
    }

    /** 外向きの向き(体の中心 (0, cv) から離れる 4 方向)。 */
    interface Out {
        int at(int u, int v, int facing);
    }

    static Out ringOut(double cv) {
        return (u, v, f) -> {
            if (f == E || f == W) return v >= cv ? S : N;
            return u >= 0 ? E : W;
        };
    }

    static int opposite(int f) {
        return (f + 2) & 3;
    }

    /**
     * 点を順に 4 方向で結ぶ道(幅 2: 線の外側にもう 1 マス)。y0 から y1 まで、上る段を一様に散らす。ghost = {始めの割合, 長さ} の見えない所(板が朽ちて落ちた所)。
     * 返すのは最後のマス {u, y, v}。
     */
    static int[] leg(String seg, List<int[]> pts, int y0, int y1, double[][] ghost, Out out) {
        List<int[]> cells = new ArrayList<>();
        int cu = pts.get(0)[0], cv = pts.get(0)[1];
        int lastF = S;
        for (int[] p : pts) {
            while (cu != p[0] || cv != p[1]) {
                int du = p[0] - cu, dv = p[1] - cv;
                int f = Math.abs(du) >= Math.abs(dv) ? (du > 0 ? E : W) : (dv > 0 ? S : N);
                cu += DV[f][0];
                cv += DV[f][1];
                cells.add(new int[] {cu, cv, f});
                lastF = f;
            }
        }
        int n = cells.size();
        boolean[] gh = new boolean[n];
        for (double[] g : ghost) {
            int s0 = (int) Math.round(g[0] * n);
            for (int i = s0; i < s0 + (int) g[1] && i < n - 3; i++) gh[i] = true;
        }
        List<Integer> elig = new ArrayList<>();
        for (int i = 1; i < n - 2; i++) {
            boolean nearGhost = gh[i] || (i > 0 && gh[i - 1]) || (i + 1 < n && gh[i + 1]);
            if (!nearGhost) elig.add(i);
        }
        int rise = y1 - y0;
        if (rise > elig.size()) throw new IllegalStateException(seg + ": 段が足りない " + rise + " > " + elig.size());
        boolean[] up = new boolean[n];
        for (int j = 0; j < rise; j++) up[elig.get((int) ((j + 0.5) * elig.size() / rise))] = true;
        int y = y0;
        int[] last = {cu, y0, cv};
        for (int i = 0; i < n; i++) {
            int u = cells.get(i)[0], v = cells.get(i)[1], f = cells.get(i)[2];
            if (up[i]) y++;
            int o = out.at(u, v, f);
            int m;
            if (gh[i]) m = BARRIER;
            else if (up[i]) m = MB_STAIRS | (f << 8);
            else if ((i > 0 && gh[i - 1]) || (i + 1 < n && gh[i + 1])) m = M_SLAB;
            else m = hash3(u, y, v, 791) < 0.15 ? PMUD : PLANKS;
            int ou = u + DV[o][0], ov = v + DV[o][1];
            stepCell(seg, u, y, v, m, f, gh[i], opposite(o));
            stepCell(seg, ou, y, ov, m, f, gh[i], opposite(o));
            // 支え: 4 マスごとに、外側の下へ柵の柱(下の骨まで 7 マス以内なら)
            if (!gh[i] && i % 4 == 2) strut(u, y - 2, v);
            // 灯り: 12 マスごとに、外へ張り出した台に柵と魂の灯り
            if (!gh[i] && i % 12 == 6 && !up[i]) {
                int lu = ou + DV[o][0], lv = ov + DV[o][1];
                if (!kept(lu, y, lv) && !kept(lu, y + 1, lv)) {
                    set(lu, y, lv, PLANKS);
                    set(lu, y + 1, lv, FENCE);
                    set(lu, y + 2, lv, SOUL_LANTERN_F);
                }
            }
            last = new int[] {u, y, v};
        }
        if (y != y1) throw new IllegalStateException(seg + ": 高さが合わない " + y + " != " + y1);
        return last;
    }

    static void strut(int u, int y, int v) {
        int len = 0;
        while (len < 8 && get(u, y - len, v) == AIR && !kept(u, y - len, v)) len++;
        if (len == 0 || len >= 8) return;
        int c = get(u, y - len, v);
        if (c != BONE && c != CALCITE && c != DIORITE && c != DRIP && c != MUD && c != MOSS && c != MROOTS) return;
        for (int t = 0; t < len; t++) set(u, y - t, v, t == len - 1 ? FENCE : LOG);
    }

    /** 楕円(d)の上の弧の点(角度 th0 から th1、高さは y0 から y1 へ割り振り)。角度は南 0、東 +。 */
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
            stepCell(seg, u, y, v, (u + v) % 2 == 0 ? MBRICK : PMUD, N, false, N);
    }

    static final double D1 = 2, D2 = 5, TURN = Math.toRadians(118);

    /**
     * 広間 k の口(side × 8)から、籠の外を side の側へ巻いて上り(外へ出る段)、折り返しの踊り場、一回り外を戻って上の広間の口(side × 8)へ。
     */
    static void climb(int k, int side, String seg, double[][] g1, double[][] g2) {
        Room lower = room("hall" + k);
        int y0 = Y[k], y1 = Y[k + 1], mid = y0 + (y1 - y0) / 2;
        int[] out = hallDoor("hall" + k + "_out", lower, side * 8, D1);
        List<int[]> p1 = new ArrayList<>();
        p1.add(out);
        p1.addAll(arc(angleOf(out[0], out[1], y0, D1), side * TURN, D1, y0, mid));
        int[] f1 = leg(seg, p1, y0, mid, g1, ringOut(ring(y0)[2]));
        // 折り返しの踊り場: 道の端から外へ 3 × 3
        double[] c = ring(mid);
        int lu = (int) Math.round((c[0] + D2) * Math.sin(side * TURN)), lv = (int) Math.round(c[2] + (c[1] + D2) * Math.cos(side * TURN));
        List<int[]> pl = new ArrayList<>();
        pl.add(new int[] {f1[0], f1[2]});
        pl.add(new int[] {lu, lv});
        leg(seg, pl, mid, mid, new double[0][], ringOut(c[2]));
        landing(seg, lu - 1, lv - 1, lu + 1, lv + 1, mid);
        CHECKPOINTS.add(new Checkpoint(seg + "_turn", lu, mid + 1, lv));
        // 戻り: 一回り外(D2)を上の広間の口の真ん前まで
        Room upper = room("hall" + (k + 1));
        int iv = (int) Math.ceil(frontV(side * 8, y1, D2));
        List<int[]> p2 = new ArrayList<>();
        p2.add(new int[] {lu, lv});
        p2.addAll(arc(side * TURN, angleOf(side * 8, iv, y1, D2), D2, mid, y1));
        p2.add(new int[] {side * 8, iv});
        leg(seg, p2, mid, y1, g2, ringOut(c[2]));
        int[] in = hallDoor("hall" + (k + 1) + "_in", upper, side * 8, D2);
        CHECKPOINTS.add(new Checkpoint("hall" + (k + 1), in[0], y1 + 1, in[1] - 1));
    }

    /** 最後の階: 広間 3 の口(東)から前を東へ、東の脇を北へ(肩の上)、首の後ろを西へ上って、頭骨の後ろの口から闘技場へ。 */
    static void summit(String seg) {
        Room h3 = room("hall3");
        int y0 = Y[3], y1 = Y[4], mid = y0 + 18;
        int[] out = hallDoor("hall3_out", h3, 8, D1);
        int eu = 23, nv = -11;
        List<int[]> p1 = new ArrayList<>();
        p1.add(out);
        p1.add(new int[] {eu, out[1]});
        p1.add(new int[] {eu, nv + 1});
        leg(seg, p1, y0, mid, new double[][] {{0.45, 4}}, (u, v, f) -> f == E || f == W ? S : E);
        landing(seg, eu - 1, nv - 1, eu + 1, nv + 1, mid);
        CHECKPOINTS.add(new Checkpoint(seg + "_turn", eu, mid + 1, nv));
        List<int[]> p2 = new ArrayList<>();
        p2.add(new int[] {eu - 1, nv});
        p2.add(new int[] {1, nv});
        leg(seg, p2, mid, y1, new double[][] {{0.4, 3}}, (u, v, f) -> N);
        // 頭骨の後ろの口(骨の門)から闘技場の縁へ
        Room a = room("boss");
        int v0 = nv, v1 = a.v() - a.hd() + 1;
        for (int v = v0; v <= v1; v++) {
            int band = Math.floorMod(v, 3) == 0 ? CALCITE : BONE;
            for (int s = -1; s <= 1; s++) {
                setKeep(s, y1, v, v == v0 ? PLANKS : bone(s, y1, v));
                for (int yy = y1 + 1; yy <= y1 + 4; yy++) setKeep(s, yy, v, AIR);
                put(s, y1 + 5, v, s == 0 ? band : bone(s, y1 + 5, v));
                if (get(s, y1 - 1, v) == AIR) put(s, y1 - 1, v, MB_STAIRS | (S << 8) | TOP);
            }
            // 壁は肋骨の輪のように: 下は太く、上は内へ丸める
            for (int t = -2; t <= 2; t += 4) for (int yy = y1; yy <= y1 + 4; yy++) put(t, yy, v, yy == y1 + 4 ? band : bone(t, yy, v));
            if (v % 3 == 0) for (int t = -3; t <= 3; t += 6) for (int yy = y1; yy <= y1 + 2; yy++) put(t, yy, v, band);
        }
        DOORS.add(new Door("boss_in", 0, v0, 0, v1, y1));
        CHECKPOINTS.add(new Checkpoint("arena", 0, y1 + 1, a.v() - 3));
    }

    static void climbs() {
        pathCell = new boolean[G.length];
        // 入口: 沼の上の板の道から、骨盤の前の恥骨の弧の下をくぐって広間 0 へ。道の始めに牙の門
        Room h0 = room("hall0");
        int[] in0 = hallDoor("hall0_in", h0, 8, D1);
        for (int v = in0[1] + 1; v <= in0[1] + 16; v++) for (int u = 6; u <= 10; u++) {
            boolean edge = u == 6 || u == 10;
            setKeep(u, 0, v, edge ? (v % 3 == 0 ? LOG : M_SLAB) : PLANKS);
            for (int yy = 1; yy <= 3; yy++) if (!edge) setKeep(u, yy, v, AIR);
            if (edge && v % 3 == 0) {
                set(u, 1, v, FENCE);
                if (v % 6 == 0) set(u, 2, v, SOUL_LANTERN_F);
            }
        }
        int gv = in0[1] + 14;
        for (int s = -1; s <= 1; s += 2)
            chain(new double[][] {{8 + s * 4.5, 0, gv}, {8 + s * 4.8, 4, gv - 0.5}, {8 + s * 3.5, 7.5, gv - 1}, {8 + s * 1.2, 9, gv - 1}}, 1.2, 0.5, BONE_M);
        CHECKPOINTS.add(new Checkpoint("ground", 8, 1, in0[1] + 6));
        climb(0, -1, "a", new double[][] {{0.6, 3}}, new double[][] {{0.45, 3}});
        climb(1, 1, "b", new double[][] {{0.35, 4}, {0.72, 3}}, new double[][] {{0.5, 4}});
        climb(2, -1, "c", new double[][] {{0.3, 4}, {0.7, 4}}, new double[][] {{0.35, 5}, {0.75, 3}});
        summit("d");
    }

    // ---- 風化

    static boolean isBone(int m) {
        return m == BONE || m == CALCITE || m == DIORITE || m == DRIP;
    }

    /** 骨の上に苔(上ほど薄く)、下に垂れる根、籠の内の蜘蛛の巣、所々に魂の腐れ(スカルク)。 */
    static void weather() {
        for (int y = -1; y < NY - BELOW - 1; y++) for (int v = -NZ + 1; v < NZ; v++) for (int u = -NX + 1; u < NX; u++) {
            int m = get(u, y, v);
            if (!isBone(m) || kept(u, y, v)) continue;
            double n = noise3(u * 0.17, y * 0.12, v * 0.17, 795);
            double moss = n + 0.3 * clamp01((30 - y) / 30.0) - 0.1;
            if (get(u, y + 1, v) == AIR && !kept(u, y + 1, v)) {
                if (moss > 0.86) set(u, y, v, MOSS);
                else if (moss > 0.74) set(u, y + 1, v, MOSS_C);
            } else if (n > 0.9 && hash3(u, y, v, 797) < 0.5) set(u, y, v, SCULK);
            if (get(u, y - 1, v) == AIR && !kept(u, y - 1, v) && hash3(u, y, v, 799) < 0.06 && y > 2) set(u, y - 1, v, HROOTS);
        }
        // 籠の内の蜘蛛の巣(肋骨の内側に)
        for (int y = 32; y <= 96; y++) {
            double[] c = cage(y);
            for (int v = (int) (c[2] - c[1]); v <= c[2] + c[1]; v++) for (int u = (int) -c[0]; u <= c[0]; u++) {
                double e = Math.pow(u / c[0], 2) + Math.pow((v - c[2]) / c[1], 2);
                if (e < 0.6 || e > 0.95 || get(u, y, v) != AIR || kept(u, y, v)) continue;
                boolean near = false;
                for (int[] d : DV) if (isBone(get(u + d[0], y, v + d[1]))) near = true;
                if (near && hash3(u, y, v, 801) < 0.07) set(u, y, v, COBWEB);
            }
        }
    }
}
