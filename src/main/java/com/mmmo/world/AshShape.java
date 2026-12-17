package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;

/**
 * 灰都アシュヴェルの「浮き島の連なり」(上へ登るダンジョンの 5 つ目。docs/notes/p4-climb.md)の形(純関数。マインクラフトのクラスを使わない)。
 * <p>
 * 火山の島の北の灰の海の上に、灰都の古い宮殿が砕けて浮き上がった島が、輪を描きながら段々に浮かぶ。島の下は黒い岩が垂れ、溶岩の筋と
 * 島を浮かべる泣く黒曜石の核が光り、切れた鎖が垂れる。島の上には宮殿の間(黒石の煉瓦の楕円の壁・金の縁・円屋根)、島と島の間は崩れた回廊
 * (黒石の橋。手すりの欠け・橋脚の折れた残り)で渡り、途中に小さな浮き岩の踊り場。回廊のひびの入った所は乗ると崩れ、灰の風が外へ吹く。
 * 一番上の島が闘技場、その外の小島の四阿が宝の間。南の岸から石の土手道で一番下の島へ渡る。
 * <p>
 * 座標: u = 東、y = 海面の上の高さ(0 = 海面の 1 段上)、v = 南。格子は (u + NX, y + BELOW, v + NZ)。値は材の番号(下位 8 ビット)・向き(8〜9)・上半分(10)。
 */
public final class AshShape {

    public static final int NX = 60, NZ = 68, NY = 150, BELOW = 10;
    public static final int SX = NX * 2 + 1, SZ = NZ * 2 + 1;
    public static final int N = 0, E = 1, S = 2, W = 3, TOP = 1 << 10;

    public static final String[] M_NAMES = {
            "air", "blackstone", "basalt", "tuff", "smooth_basalt", "coarse_dirt", "dead_bush", "magma_block", "crying_obsidian", "obsidian",
            "polished_blackstone", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "chiseled_polished_blackstone", "gilded_blackstone",
            "polished_blackstone_brick_stairs", "polished_blackstone_brick_slab", "polished_blackstone_brick_wall", "blackstone_stairs", "chain", "lantern",
            "soul_lantern", "gold_block", "polished_tuff", "tuff_bricks", "chiseled_tuff", "water", "stone_bricks", "stone_brick_stairs", "cobblestone",
            "polished_blackstone_brick_slab_top", "deepslate_tiles", "cobbled_deepslate", "polished_basalt", "tuff_brick_wall", "fire", "netherrack",
            "chiseled_tuff_bricks", "polished_tuff_slab", "gray_wool", "lantern_floor", "soul_lantern_floor"};
    public static final byte AIR = 0, BLACKSTONE = 1, BASALT = 2, TUFF = 3, S_BASALT = 4, COARSE = 5, DEAD_BUSH = 6, MAGMA = 7, CRYING = 8, OBSIDIAN = 9,
            P_BLACK = 10, BRICKS = 11, CRACKED = 12, CH_BLACK = 13, GILDED = 14, B_STAIRS = 15, B_SLAB = 16, B_WALL = 17, BS_STAIRS = 18, CHAIN = 19,
            LANTERN = 20, SOUL_LANTERN = 21, GOLD = 22, P_TUFF = 23, TUFF_BRICKS = 24, CH_TUFF = 25, WATER = 26, STONE_BRICKS = 27, SB_STAIRS = 28,
            COBBLE = 29, B_SLAB_TOP = 30, DS_TILES = 31, COBBLED_DS = 32, P_BASALT = 33, TUFF_WALL = 34, FIRE = 35, NETHERRACK = 36, CH_TUFF_BRICKS = 37,
            P_TUFF_SLAB = 38, GRAY_WOOL = 39, LANTERN_F = 40, SOUL_LANTERN_F = 41;

    /** 階の床の高さ(海面の上)。0〜3 = 島の上の宮殿の間、4 = 一番上の島の闘技場。 */
    public static final int[] Y = {0, 30, 60, 90, 118};
    public static final int HALL_HU = 10, HALL_HV = 5, HALL_AIR = 7, ARENA_R = 10;
    static final double OU = 14, OV = 7.5;
    /** 島が並ぶ輪の半径、島ごとの角度(南 0、東へ +。度)。 */
    public static final double RC = 32;
    public static final double[] ANGLE = {0, 150, 300, 450, 600};
    /** 島の上の楕円の半径(東西・南北)と、下へ垂れる深さ。 */
    static final double[] TOP_A = {19, 19, 19, 19, 15}, TOP_B = {15, 15, 15, 15, 15}, DEPTH = {24, 28, 28, 28, 30};

    public record Room(String id, DungeonLayout.Kind kind, int u, int v, int hw, int hd, int y, int air) {}

    public record Door(String id, int u0, int v0, int u1, int v1, int y) {}

    /** 外の足場の 1 マス: 位置・上る向き・崩れる板の番号(−1 = 崩れない)と順・風の吹く区切りか・区切り。 */
    public record Step(int u, int y, int v, int facing, int crumble, int order, boolean gust, String segment) {}

    public record Checkpoint(String id, int u, int y, int v) {}

    public static final List<Room> ROOMS = new ArrayList<>();
    public static final List<Door> DOORS = new ArrayList<>();
    public static final List<Step> STEPS = new ArrayList<>();
    public static final List<Checkpoint> CHECKPOINTS = new ArrayList<>();
    public static int crumbles;

    private static volatile short[] grid;
    private static short[] G;
    private static boolean[] keep;

    private AshShape() {}

    public static short[] grid() {
        short[] g = grid;
        if (g == null) {
            synchronized (AshShape.class) {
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

    static double hash3(int x, int y, int z, int seed) {
        return ColossusShape.hash3(x, y, z, seed);
    }

    static double noise3(double x, double y, double z, int seed) {
        return ColossusShape.noise3(x, y, z, seed);
    }

    /** 島 k の真ん中 {u, v}。 */
    public static int[] center(int k) {
        double a = Math.toRadians(ANGLE[k]);
        return new int[] {(int) Math.round(RC * Math.sin(a)), (int) Math.round(RC * Math.cos(a))};
    }

    interface Mat {
        int at(int u, int y, int v);
    }

    static void capsule(double ax, double ay, double az, double bx, double by, double bz, double ra, double rb, Mat m) {
        double r = Math.max(ra, rb) + 1;
        for (int y = (int) Math.floor(Math.min(ay, by) - r); y <= Math.ceil(Math.max(ay, by) + r); y++)
            for (int v = (int) Math.floor(Math.min(az, bz) - r); v <= Math.ceil(Math.max(az, bz) + r); v++)
                for (int u = (int) Math.floor(Math.min(ax, bx) - r); u <= Math.ceil(Math.max(ax, bx) + r); u++)
                    if (ColossusShape.capsule(u, y, v, ax, ay, az, bx, by, bz, ra, rb) <= 0) put(u, y, v, m.at(u, y, v));
    }

    /** 岩の材: 黒石・玄武岩・凝灰岩の層(高さで縞)。 */
    static int rock(int u, int y, int v) {
        double n = noise3(u * 0.12, y * 0.3, v * 0.12, 1101);
        return n < 0.3 ? BLACKSTONE : n < 0.55 ? TUFF : n < 0.75 ? S_BASALT : BASALT;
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
        crumbles = 0;
        sea();
        for (int k = 0; k <= 4; k++) island(k);
        for (int k = 0; k <= 3; k++) hall(k);
        arena();
        climbs();
        descent();
        return g;
    }

    /** 降り口の向き(闘技場の真ん中から。0 = 東、90 = 南)・台の先・滑空して降り始める所(真ん中からの距離)。2026-11-29(docs/notes/p4-climb.md の「降り道」)。 */
    public static final int DESCENT_DEG = 90, DESCENT_LEDGE = 12, DESCENT_OUT = 53;

    /** 降り口: 頂の島の南の縁から、黒石の煉瓦の台を灰の海の上へ張り出す。両脇に黒石の柱と魂の灯り。 */
    static void descent() {
        Room boss = null;
        for (Room r : ROOMS) if (r.id().equals("boss")) boss = r;
        java.util.List<String> n = java.util.Arrays.asList(M_NAMES);
        DescentLedge.build(AshShape::set, boss.u(), boss.v(), boss.y(), boss.hw(), DESCENT_DEG, DESCENT_LEDGE, n.indexOf("polished_blackstone_bricks"), n.indexOf("polished_blackstone_bricks"),
                n.indexOf("polished_blackstone_brick_wall"), n.indexOf("soul_lantern_floor"));
    }

    /** 灰の海: 海面の下(y < 0)は水、底は黒い砂利の代わりの凝灰岩。南の岸(火山の島の北の浜)は格子の南の端。 */
    static void sea() {
        for (int v = -NZ; v <= NZ; v++) for (int u = -NX; u <= NX; u++) {
            set(u, -BELOW, v, TUFF);
            for (int y = -BELOW + 1; y < 0; y++) set(u, y, v, WATER);
        }
    }

    // ---- 島

    /**
     * 島 k: 上の面は楕円(縁は欠け、灰の土と枯れ草)、下は黒い岩が深さ DEPTH まで尖って垂れ、溶岩の筋と、底の近くに島を浮かべる泣く黒曜石の核。
     * 縁から切れた鎖が垂れる。一番下の島(0)は海から立ち上がる岩。
     */
    static void island(int k) {
        int[] c = center(k);
        int top = Y[k] - 1;
        double a = TOP_A[k] + 1.5, b = TOP_B[k] + 1.5, depth = k == 0 ? top + BELOW : DEPTH[k];
        int seed = 1103 + k * 17;
        for (int d = 0; d <= depth; d++) {
            double t = d / depth;
            double sh = k == 0 ? 1 - 0.25 * t : Math.pow(Math.max(0, 1 - Math.pow(t, 1.25)), 0.75);
            int y = top - d;
            for (int v = (int) (c[1] - b - 3); v <= c[1] + b + 3; v++) for (int u = (int) (c[0] - a - 3); u <= c[0] + a + 3; u++) {
                double du = (u - c[0]) / a, dv = (v - c[1]) / b;
                double rr = Math.sqrt(du * du + dv * dv);
                double n = 0.18 * (noise3(u * 0.18, y * 0.12, v * 0.18, seed) - 0.5) * 2;
                double lim = sh * (1 + n) * (d == 0 ? 1 - 0.08 * noise3(u * 0.3, 0, v * 0.3, seed + 1) : 1);
                if (rr > lim) continue;
                int m = d == 0 ? (hash3(u, y, v, seed + 2) < 0.3 ? COARSE : TUFF) : rock(u, y, v);
                if (d > 2 && noise3(u * 0.2, y * 0.2, v * 0.2, seed + 3) > 0.83) m = MAGMA;             // 溶岩の筋
                if (k > 0 && t > 0.55 && rr < 0.35 * sh + 0.15) m = t > 0.8 ? CRYING : OBSIDIAN;        // 浮かべる核
                put(u, y, v, m);
            }
        }
        // 上の面の飾り: 枯れ草、崩れた柱(縁の近く)
        for (int v = (int) (c[1] - b); v <= c[1] + b; v++) for (int u = (int) (c[0] - a); u <= c[0] + a; u++) {
            if (get(u, top, v) == AIR || get(u, top + 1, v) != AIR) continue;
            if (hash3(u, top, v, seed + 4) < 0.05) put(u, top + 1, v, DEAD_BUSH);
        }
        for (int i = 0; i < 6; i++) {
            double ang = (i + hash3(k, i, 0, seed + 5) * 0.5) * Math.PI / 3;
            int pu = c[0] + (int) Math.round(Math.sin(ang) * (a - 2.5)), pv = c[1] + (int) Math.round(Math.cos(ang) * (b - 2.5));
            if (get(pu, top, pv) == AIR) continue;
            int h = 2 + (int) (hash3(k, i, 1, seed + 6) * 5);
            for (int y = top + 1; y <= top + h; y++) put(pu, y, pv, y == top + 1 ? CH_TUFF : y == top + h ? CRACKED : TUFF_BRICKS);
        }
        // 下に垂れる岩の棘
        if (k > 0) for (int i = 0; i < 14; i++) {
            int pu = c[0] + (int) Math.round((hash3(k, i, 3, seed + 8) - 0.5) * a * 1.4), pv = c[1] + (int) Math.round((hash3(k, i, 4, seed + 9) - 0.5) * b * 1.4);
            int yb = top;
            while (yb > top - depth - 2 && get(pu, yb, pv) != AIR) yb--;
            if (yb >= top - 1) continue;
            int len = 3 + (int) (hash3(k, i, 5, seed + 10) * 7);
            for (int t = 0; t < len; t++) {
                double w = 1.4 * (1 - t / (double) len);
                for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++)
                    if (du * du + dv * dv <= w * w + 0.01) put(pu + du, yb - t, pv + dv, t > len - 3 && du == 0 && dv == 0 ? MAGMA : rock(pu, yb - t, pv));
            }
        }
        // 縁から垂れる切れた鎖
        if (k > 0) for (int i = 0; i < 5; i++) {
            double ang = i * Math.PI * 2 / 5 + k;
            int pu = c[0] + (int) Math.round(Math.sin(ang) * (a - 4)), pv = c[1] + (int) Math.round(Math.cos(ang) * (b - 4));
            int yb = top;
            while (yb > top - depth && get(pu, yb, pv) != AIR) yb--;
            int len = 4 + (int) (hash3(k, i, 2, seed + 7) * 10);
            for (int t = 0; t < len; t++) put(pu, yb - t, pv, CHAIN);
        }
    }

    // ---- 宮殿の間

    static int oval(double du, double dv) {
        if (Math.pow(du / OU, 2) + Math.pow(dv / OV, 2) < 1) return 0;
        if (Math.pow(du / (OU + 1.6), 2) + Math.pow(dv / (OV + 1.6), 2) <= 1) return 1;
        return 2;
    }

    /** 灰都の古い宮殿の間: 黒石の煉瓦の楕円の壁(ひび・金の縁・彫りの柱)、円屋根、床の金の輪、吊り灯り。 */
    static void hall(int k) {
        int[] c = center(k);
        int y = Y[k];
        Room r = new Room("hall" + k, DungeonLayout.Kind.HALL, c[0], c[1], HALL_HU, HALL_HV, y, HALL_AIR);
        ROOMS.add(r);
        for (int u = c[0] - 17; u <= c[0] + 17; u++) for (int v = c[1] - 10; v <= c[1] + 10; v++) {
            int du = u - c[0], dv = v - c[1];
            int o = oval(du, dv);
            if (o == 2) continue;
            double e = Math.sqrt(Math.pow(du / OU, 2) + Math.pow(dv / OV, 2));
            int ceil = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.min(1, e)));
            double ang = Math.atan2(dv / OV, du / OU);
            boolean pil = o == 1 && Math.abs(Math.sin(ang * 4)) < 0.2;
            put(u, y - 1, v, BLACKSTONE);
            if (o == 1) {
                for (int yy = y; yy <= ceil + 1; yy++) {
                    int m = yy == y ? P_BLACK : yy == y + 1 || yy == y + HALL_AIR ? GILDED : hash3(u, yy, v, 1111) < 0.25 ? CRACKED : BRICKS;
                    if (pil) m = yy == y + 1 || yy == y + HALL_AIR ? GILDED : CH_BLACK;
                    put(u, yy, v, m);
                }
                continue;
            }
            double rr = Math.sqrt(du * du * 0.25 + dv * dv);
            int m = e > 0.86 ? BRICKS : Math.abs(rr - 3.0) < 0.5 ? GILDED : Math.abs(Math.sin(ang * 4)) < 0.1 && e > 0.3 ? CH_BLACK : P_BLACK;
            if (rr < 1.2) m = CH_BLACK;
            setKeep(u, y, v, m);
            for (int yy = y + 1; yy < ceil; yy++) setKeep(u, yy, v, AIR);
            // 円屋根: 金の縁の段、所々崩れて穴が開く
            boolean hole = e < 0.8 && e > 0.25 && noise3(u * 0.35, k, v * 0.35, 1115) > 0.8;
            if (!hole) {
                put(u, ceil, v, hash3(u, ceil, v, 1113) < 0.2 ? CRACKED : BRICKS);
                put(u, ceil + 1, v, Math.abs(e - 0.55) < 0.06 ? GILDED : BLACKSTONE);
            } else if (get(u, y + 1, v) == AIR) setKeep(u, y + 1, v, hash3(u, y, v, 1117) < 0.5 ? CRACKED : AIR);   // 落ちた瓦礫
        }
        // 外の控え壁(8 本。金の頂)と、屋根の頂の小さな灯り塔
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4;
            int bu = c[0] + (int) Math.round(Math.cos(ang) * (OU + 2.6)), bv = c[1] + (int) Math.round(Math.sin(ang) * (OV + 2.6));
            if (kept(bu, y + 1, bv)) continue;
            for (int yy = y; yy <= y + HALL_AIR + 1; yy++) put(bu, yy, bv, yy == y + HALL_AIR + 1 ? GILDED : yy == y ? P_BLACK : CH_BLACK);
            put(bu, y + HALL_AIR + 2, bv, B_SLAB);
        }
        int top = y + HALL_AIR + 4;
        for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) {
            boolean corner = du != 0 && dv != 0;
            put(c[0] + du, top, c[1] + dv, corner ? GILDED : du == 0 && dv == 0 ? SOUL_LANTERN : B_WALL);
            put(c[0] + du, top + 1, c[1] + dv, B_SLAB);
        }
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
            int pu = c[0] + su * (HALL_HU - 3), pv = c[1] + sv * (HALL_HV - 2);
            for (int yy = y + 1; yy <= y + HALL_AIR + 1; yy++) setKeep(pu, yy, pv, yy == y + 1 || yy == y + HALL_AIR ? GILDED : P_BASALT);
            setKeep(c[0] + su * 12, y + 1, c[1] + sv * 2, B_WALL);
            setKeep(c[0] + su * 12, y + 2, c[1] + sv * 2, LANTERN_F);
        }
        for (int du = -6; du <= 6; du += 6) {
            int cc = y + HALL_AIR + 1 + (int) Math.round(2.4 * (1 - Math.abs(du) / OU));
            setKeep(c[0] + du, cc - 1, c[1], CHAIN);
            setKeep(c[0] + du, cc - 2, c[1], du == 0 ? SOUL_LANTERN : LANTERN);
        }
    }

    // ---- 口

    static final int[][] DV = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /**
     * 口(幅 3・高さ 4)を from から dir の向きへ len マス。両脇に壁、上に屋根、外の端に金の縁の門。返すのは外の端の {u, v}。
     * Door は (内の端 → 外の端)。
     */
    static int[] passage(String id, int u0, int v0, int dir, int len, int y) {
        int du = DV[dir][0], dv = DV[dir][1], pu = -dv, pv = du;    // pu, pv: 横
        int u = u0, v = v0;
        for (int i = 0; i < len; i++, u += du, v += dv) {
            for (int s = -1; s <= 1; s++) {
                int cu = u + pu * s, cv = v + pv * s;
                setKeep(cu, y, cv, i % 2 == 0 ? BRICKS : P_BLACK);
                for (int yy = y + 1; yy <= y + 4; yy++) setKeep(cu, yy, cv, AIR);
                put(cu, y + 5, cv, s == 0 ? GILDED : BRICKS);
                if (get(cu, y - 1, cv) == AIR) put(cu, y - 1, cv, B_STAIRS | (dir << 8) | TOP);
            }
            for (int s = -2; s <= 2; s += 4) for (int yy = y; yy <= y + 5; yy++) put(u + pu * s, yy, v + pv * s, yy == y + 2 && i % 3 == 0 ? CRACKED : BRICKS);
        }
        int eu = u - du, ev = v - dv;
        for (int s = -2; s <= 2; s += 4) for (int yy = y + 1; yy <= y + 5; yy++) put(eu + pu * s, yy, ev + pv * s, yy == y + 5 ? GILDED : CH_BLACK);
        for (int s = -2; s <= 2; s++) put(eu + pu * s, y + 6, ev + pv * s, Math.abs(s) == 2 ? GILDED : BRICKS);
        put(eu + pu * -2, y + 7, ev + pv * -2, LANTERN_F);
        put(eu + pu * 2, y + 7, ev + pv * 2, LANTERN_F);
        DOORS.add(new Door(id, u0, v0, eu, ev, y));
        return new int[] {eu, ev};
    }

    static Room room(String id) {
        for (Room r : ROOMS) if (r.id().equals(id)) return r;
        throw new IllegalStateException(id);
    }

    /** 進む向き(角度が増える向き)の 4 方向。 */
    static int tangentDir(double angDeg) {
        double a = Math.toRadians(angDeg);
        double tu = Math.cos(a), tv = -Math.sin(a);
        if (Math.abs(tu) >= Math.abs(tv)) return tu > 0 ? E : W;
        return tv > 0 ? S : N;
    }

    /** 島 k の広間の口(dir の向き): 部屋の中の端から、島の縁の 1 つ外まで。 */
    static int[] hallDoor(String id, int k, int dir) {
        Room r = room("hall" + k);
        boolean ew = dir == E || dir == W;
        int start = ew ? HALL_HU + 1 : HALL_HV + 1, edge = (int) Math.ceil(ew ? TOP_A[k] : TOP_B[k]) + 2;
        int u0 = r.u() + DV[dir][0] * start, v0 = r.v() + DV[dir][1] * start;
        return passage(id, u0, v0, dir, edge - start + 1, r.y());
    }

    // ---- 頂: 一番上の島の闘技場と外の小島の四阿

    static void arena() {
        int[] c = center(4);
        int y = Y[4];
        Room a = new Room("boss", DungeonLayout.Kind.BOSS, c[0], c[1], ARENA_R, ARENA_R, y, 12);
        ROOMS.add(a);
        for (int u = c[0] - ARENA_R - 1; u <= c[0] + ARENA_R + 1; u++) for (int v = c[1] - ARENA_R - 1; v <= c[1] + ARENA_R + 1; v++) {
            double d = Math.hypot(u - c[0], v - c[1]);
            if (d > ARENA_R + 0.5) continue;
            int m = Math.abs(d - 4) < 0.5 || Math.abs(d - 8.5) < 0.5 ? GILDED : d < 1.5 ? CH_TUFF : (Math.floorMod(u + v, 2) == 0 ? P_TUFF : TUFF_BRICKS);
            setKeep(u, y, v, m);
            for (int yy = y + 1; yy <= y + 12; yy++) setKeep(u, yy, v, AIR);
        }
        // 縁の折れた柱 8 本(口の所は開ける)と、柱の上の火
        for (int i = 0; i < 8; i++) {
            double t = i * Math.PI / 4 + Math.PI / 8;
            int pu = c[0] + (int) Math.round(Math.sin(t) * (ARENA_R + 2)), pv = c[1] + (int) Math.round(Math.cos(t) * (ARENA_R + 2));
            int h = 3 + (int) (hash3(i, 0, 0, 1121) * 5);
            for (int yy = y; yy <= y + h; yy++) put(pu, yy, pv, yy == y ? GILDED : yy == y + h ? CRACKED : P_BASALT);
            if (i % 2 == 0) {
                put(pu, y + h + 1, pv, NETHERRACK);
                put(pu, y + h + 2, pv, FIRE);
            }
        }
        // 外(島の輪の外)の小島の四阿(宝の間)
        double out = Math.toRadians(ANGLE[4]);
        int dir = Math.abs(Math.sin(out)) >= Math.abs(Math.cos(out)) ? (Math.sin(out) > 0 ? E : W) : (Math.cos(out) > 0 ? S : N);
        int ru = c[0] + DV[dir][0] * 22, rv = c[1] + DV[dir][1] * 22;
        Room rw = new Room("reward", DungeonLayout.Kind.REWARD, ru, rv, 2, 2, y, 5);
        ROOMS.add(rw);
        for (int d = 0; d <= 9; d++) {
            double rr = 6.5 * Math.pow(1 - d / 9.0, 0.8);
            for (int u = ru - 7; u <= ru + 7; u++) for (int v = rv - 7; v <= rv + 7; v++) {
                double dd = Math.hypot(u - ru, v - rv);
                if (dd > rr) continue;
                put(u, y - 1 - d, v, d > 6 && dd < 1.5 ? CRYING : rock(u, y - 1 - d, v));
            }
        }
        for (int u = ru - 6; u <= ru + 6; u++) for (int v = rv - 6; v <= rv + 6; v++) {
            double dd = Math.hypot(u - ru, v - rv);
            if (dd > 5.6) continue;
            setKeep(u, y, v, Math.abs(u - ru) <= 1 && Math.abs(v - rv) <= 1 ? GOLD : dd > 4.6 ? GILDED : P_TUFF);
            for (int yy = y + 1; yy <= y + 6; yy++) setKeep(u, yy, v, AIR);
        }
        // 四阿: 4 本の柱と、金の縁の屋根(段の付いた低い角錐)
        for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2)
            for (int yy = y + 1; yy <= y + 5; yy++) setKeep(ru + su * 3, yy, rv + sv * 3, yy == y + 5 ? GILDED : CH_BLACK);
        for (int l = 0; l <= 3; l++) for (int u = ru - 4 + l; u <= ru + 4 - l; u++) for (int v = rv - 4 + l; v <= rv + 4 - l; v++)
            put(u, y + 6 + l, v, l == 0 && (Math.abs(u - ru) == 4 || Math.abs(v - rv) == 4) ? GILDED : BRICKS);
        setKeep(ru, y + 5, rv, CHAIN);
        setKeep(ru, y + 4, rv, SOUL_LANTERN);
        // 闘技場 → 四阿の口
        int startA = ARENA_R - 1, len = 22 - 3 - startA + 1;
        passage("reward_in", c[0] + DV[dir][0] * startA, c[1] + DV[dir][1] * startA, dir, len, y);
    }

    // ---- 外の足場(崩れた回廊)

    private static boolean[] pathCell;

    static boolean isPath(int u, int y, int v) {
        return pathCell != null && ok(u, y, v) && pathCell[gi(u, y, v)];
    }

    static void stepCell(String seg, int u, int y, int v, int m, int facing, int crumble, int order, boolean gust, int inward) {
        setKeep(u, y, v, m);
        pathCell[gi(u, y, v)] = true;
        for (int yy = y + 1; yy <= y + 3; yy++) if (!(kept(u, yy, v) && get(u, yy, v) != AIR)) setKeep(u, yy, v, AIR);
        if (get(u, y - 1, v) == AIR && !kept(u, y - 1, v)) set(u, y - 1, v, B_STAIRS | (inward << 8) | TOP);
        STEPS.add(new Step(u, y, v, facing, crumble, order, gust, seg));
    }

    interface Out {
        int at(int u, int v, int facing);
    }

    /** 輪の外へ(島の輪の真ん中 (0, 0) から離れる 4 方向)。 */
    static final Out RADIAL = (u, v, f) -> {
        if (f == E || f == W) return v >= 0 ? S : N;
        return u >= 0 ? E : W;
    };

    static int opposite(int f) {
        return (f + 2) & 3;
    }

    /**
     * 点を順に 4 方向で結ぶ回廊(幅 2)。y0 から y1 まで、上る段を一様に散らす。crumble = {始めの割合, 長さ} のひびの入った所(乗ると崩れる)。
     * gust = 風の吹く区切り。返すのは最後のマス {u, y, v}。
     */
    static int[] leg(String seg, List<int[]> pts, int y0, int y1, double[][] crumble, boolean gust) {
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
        for (double[] g : crumble) {
            int s0 = (int) Math.round(g[0] * n), id = crumbles++;
            for (int i = s0, o = 0; i < s0 + (int) g[1] && i < n - 3; i++, o++) {
                run[i] = id;
                ord[i] = o;
            }
        }
        List<Integer> elig = new ArrayList<>();
        for (int i = 1; i < n - 2; i++) if (run[i] < 0) elig.add(i);
        int rise = y1 - y0;
        if (rise > elig.size()) throw new IllegalStateException(seg + ": 段が足りない " + rise + " > " + elig.size());
        boolean[] up = new boolean[n];
        for (int j = 0; j < rise; j++) up[elig.get((int) ((j + 0.5) * elig.size() / rise))] = true;
        int y = y0;
        int[] last = {cu, y0, cvv};
        for (int i = 0; i < n; i++) {
            int u = cells.get(i)[0], v = cells.get(i)[1], f = cells.get(i)[2];
            if (up[i]) y++;
            int o = RADIAL.at(u, v, f);
            int m = run[i] >= 0 ? CRACKED : up[i] ? B_STAIRS | (f << 8) : hash3(u, y, v, 1131) < 0.2 ? P_BLACK : BRICKS;
            int ou = u + DV[o][0], ov = v + DV[o][1];
            stepCell(seg, u, y, v, m, f, run[i], ord[i], gust, opposite(o));
            stepCell(seg, ou, y, ov, m, f, run[i], ord[i], gust, opposite(o));
            // 手すり(内側に低い壁。所々欠ける)と、橋脚の折れた残り
            int iu = u - DV[o][0], iv = v - DV[o][1];
            if (!up[i] && run[i] < 0 && hash3(u, y, v, 1133) < 0.55 && !kept(iu, y + 1, iv) && !isPath(iu, y, iv) && get(iu, y + 1, iv) == AIR)
                set(iu, y + 1, iv, B_WALL);
            if (i % 7 == 3 && run[i] < 0) {
                int len = 2 + (int) (hash3(u, y, v, 1135) * 4);
                for (int t = 1; t <= len; t++) if (get(u, y - 1 - t, v) == AIR && !kept(u, y - 1 - t, v)) set(u, y - 1 - t, v, t == len ? CRACKED : P_BASALT);
            }
            if (i % 14 == 7 && !up[i] && run[i] < 0) {
                int lu = ou + DV[o][0], lv = ov + DV[o][1];
                if (!kept(lu, y, lv) && !kept(lu, y + 1, lv)) {
                    set(lu, y, lv, BRICKS);
                    set(lu, y + 1, lv, B_WALL);
                    set(lu, y + 2, lv, LANTERN_F);
                }
            }
            last = new int[] {u, y, v};
        }
        if (y != y1) throw new IllegalStateException(seg + ": 高さが合わない " + y + " != " + y1);
        return last;
    }

    /** 輪(半径 RC)の上の弧の点(角度は度)。 */
    static List<int[]> arc(double a0, double a1) {
        List<int[]> out = new ArrayList<>();
        int n = (int) Math.max(2, Math.ceil(Math.abs(a1 - a0) / 5));
        for (int i = 0; i <= n; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / n);
            out.add(new int[] {(int) Math.round(RC * Math.sin(a)), (int) Math.round(RC * Math.cos(a))});
        }
        return out;
    }

    static double angleDeg(int u, int v, double near) {
        double a = Math.toDegrees(Math.atan2(u, v));
        while (a < near - 180) a += 360;
        while (a > near + 180) a -= 360;
        return a;
    }

    /** 浮き岩の踊り場(半径 4 の小島と 3 × 3 の石畳)。 */
    static void islet(String seg, int u, int v, int y) {
        for (int d = 0; d <= 7; d++) {
            double rr = 4.2 * Math.pow(1 - d / 7.0, 0.7);
            for (int du = -5; du <= 5; du++) for (int dv = -5; dv <= 5; dv++)
                if (Math.hypot(du, dv) <= rr + 0.3 * noise3((u + du) * 0.4, d, (v + dv) * 0.4, 1141)) put(u + du, y - 1 - d, v + dv, d > 4 && du == 0 && dv == 0 ? CRYING : rock(u + du, y - d, v + dv));
        }
        for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) stepCell(seg, u + du, y, v + dv, (du + dv) % 2 == 0 ? CH_TUFF : P_TUFF, N, -1, 0, false, N);
        put(u + 2, y + 1, v + 2, B_WALL);
        put(u + 2, y + 2, v + 2, SOUL_LANTERN_F);
    }

    /**
     * 島 k の口から、輪の上を角度の増える向きへ、途中の浮き岩の踊り場を経て、島 k + 1 の口へ。後の半分は灰の風が吹く。
     * 最後(k = 3)は一番上の島の闘技場の口へ。
     */
    static void climb(int k, String seg, double[][] c1, double[][] c2) {
        int y0 = Y[k], y1 = Y[k + 1], mid = y0 + (y1 - y0) / 2;
        int out = tangentDir(ANGLE[k]);
        int[] o = hallDoor("hall" + k + "_out", k, out);
        double am = (ANGLE[k] + ANGLE[k + 1]) / 2;
        int iu = (int) Math.round(RC * Math.sin(Math.toRadians(am))), iv = (int) Math.round(RC * Math.cos(Math.toRadians(am)));
        List<int[]> p1 = new ArrayList<>();
        p1.add(o);
        p1.addAll(arc(angleDeg(o[0], o[1], ANGLE[k]), am - 6));
        p1.add(new int[] {iu, iv});
        leg(seg, p1, y0, mid, c1, false);
        islet(seg, iu, iv, mid);
        CHECKPOINTS.add(new Checkpoint(seg + "_islet", iu, mid + 1, iv));
        int in = opposite(tangentDir(ANGLE[k + 1]));
        int[] e;
        if (k + 1 <= 3) e = hallDoor("hall" + (k + 1) + "_in", k + 1, in);
        else {
            int[] c = center(4);
            int start = ARENA_R - 1, edge = (int) Math.ceil(TOP_B[4]) + 2;
            e = passage("boss_in", c[0] + DV[in][0] * start, c[1] + DV[in][1] * start, in, edge - start + 1, y1);
        }
        List<int[]> p2 = new ArrayList<>();
        p2.add(new int[] {iu, iv});
        p2.addAll(arc(am + 6, angleDeg(e[0], e[1], ANGLE[k + 1])));
        p2.add(e);
        leg(seg, p2, mid, y1, c2, true);
        if (k + 1 <= 3) CHECKPOINTS.add(new Checkpoint("hall" + (k + 1), e[0] - DV[in][0], y1 + 1, e[1] - DV[in][1]));
        else CHECKPOINTS.add(new Checkpoint("arena", center(4)[0], y1 + 1, center(4)[1]));
    }

    /** 南の岸から一番下の島へ渡る石の土手道(海の上。橋脚と灯り)。 */
    static void causeway() {
        int[] e = hallDoor("hall0_in", 0, S);
        for (int v = e[1] + 1; v <= NZ - 2; v++) for (int u = e[0] - 2; u <= e[0] + 2; u++) {
            boolean edge = Math.abs(u - e[0]) == 2;
            setKeep(u, 0, v, edge ? STONE_BRICKS : (v + u) % 3 == 0 ? COBBLE : STONE_BRICKS);
            for (int y = -BELOW + 1; y < 0; y++) if ((v % 6 == 0 || edge) && get(u, y, v) == WATER) set(u, y, v, STONE_BRICKS);
            if (!edge) for (int yy = 1; yy <= 4; yy++) setKeep(u, yy, v, AIR);
            if (edge && v % 6 == 0) {
                set(u, 1, v, B_WALL);
                set(u, 2, v, LANTERN_F);
            }
        }
        CHECKPOINTS.add(new Checkpoint("ground", e[0], 1, NZ - 6));
    }

    static void climbs() {
        pathCell = new boolean[G.length];
        causeway();
        climb(0, "a", new double[][] {{0.55, 3}}, new double[][] {{0.4, 3}});
        climb(1, "b", new double[][] {{0.4, 4}}, new double[][] {{0.35, 3}, {0.7, 3}});
        climb(2, "c", new double[][] {{0.35, 4}, {0.7, 3}}, new double[][] {{0.4, 4}});
        climb(3, "d", new double[][] {{0.4, 4}}, new double[][] {{0.3, 4}, {0.7, 3}});
    }
}
