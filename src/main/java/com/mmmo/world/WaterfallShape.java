package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;

/**
 * グラシエ山脈の「凍った大滝」(上へ登るダンジョンの 2 つ目。docs/notes/p4-climb.md)の形(純関数。マインクラフトのクラスを使わない)。
 * <p>
 * 雪原にそびえる岩の塔(クラッグ)の南の面が 4 段の段々になっていて、頂の泉から落ちる滝が段ごとに凍りついている。
 * 段の面の前は凍った滝の幕(縦の柱の筋が立つ氷)、段の上は凍った滝壺。滝の幕の裏の岩の中に広間(段ごとに 1 つ)、頂は凍った泉の闘技場、
 * 泉の湧き口の上に氷の祠(宝の間)。段と段の間は、滝の脇の岩の面に刻んだつづら折りの石段で登る(左右交互)。
 * <p>
 * 座標: u = 東、y = 地面からの高さ、v = 南。格子は (u + NX, y + BELOW, v + NZ)。値は材の番号(下位 8 ビット)・向き(8〜9)・上半分(10)。
 */
public final class WaterfallShape {

    public static final int NX = 52, NZ = 54, NY = 140, BELOW = 6;
    public static final int SX = NX * 2 + 1, SZ = NZ * 2 + 1;
    public static final int N = 0, E = 1, S = 2, W = 3, TOP = 1 << 10;

    public static final String[] M_NAMES = {
            "air", "stone", "andesite", "cobbled_deepslate", "tuff", "packed_ice", "blue_ice", "ice", "snow_block", "snow",
            "stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks", "stone_brick_stairs", "polished_andesite", "polished_deepslate",
            "deepslate_tiles", "chain", "lantern", "soul_lantern", "gold_block", "calcite", "diorite", "polished_diorite", "gravel",
            "stone_brick_slab", "stone_brick_wall", "spruce_planks", "spruce_fence", "deepslate_bricks", "light_blue_stained_glass", "sea_lantern",
            "cobblestone", "mossy_stone_bricks", "polished_andesite_stairs", "deepslate_tile_stairs", "spruce_stairs", "stone_brick_slab_top"};
    public static final byte AIR = 0, STONE = 1, ANDESITE = 2, COBBLED_DS = 3, TUFF = 4, PACKED = 5, BLUE = 6, ICE = 7, SNOW_B = 8, SNOW = 9,
            BRICK = 10, CRACKED = 11, CHISEL = 12, BRICK_STAIRS = 13, P_ANDESITE = 14, P_DEEPSLATE = 15, DS_TILES = 16, CHAIN = 17, LANTERN = 18,
            SOUL_LANTERN = 19, GOLD = 20, CALCITE = 21, DIORITE = 22, P_DIORITE = 23, GRAVEL = 24, BRICK_SLAB = 25, BRICK_WALL = 26, PLANKS = 27,
            FENCE = 28, DS_BRICKS = 29, GLASS = 30, SEA_LANTERN = 31, COBBLE = 32, MOSSY = 33, PA_STAIRS = 34, DST_STAIRS = 35, SPRUCE_STAIRS = 36,
            BRICK_SLAB_TOP = 37;

    /** 段の面の高さ(地面から)と、段の面の南の位置(v)。段 k は高さ Y[k]〜Y[k+1] で、面は v = F[k]。頂は Y[4]。 */
    public static final int[] Y = {0, 30, 60, 90, 118};
    public static final int[] F = {20, 10, 0, -10};
    /** 滝の幅の半分(u)。 */
    public static final int FALL_HU = 7;
    /** 広間の半分の幅・奥行き・天井までの空き。闘技場の半径と中心の v、祠。 */
    public static final int HALL_HU = 10, HALL_HV = 5, HALL_AIR = 7, ARENA_R = 10, ARENA_V = -27, SHRINE_V = -41;

    public record Room(String id, DungeonLayout.Kind kind, int u, int v, int hw, int hd, int y, int air) {}

    public record Door(String id, int u0, int v0, int u1, int v1, int y) {}

    /** 外の道の 1 段: 足場の位置・上る向き・氷柱が落ちる所か・区切り。 */
    public record Step(int u, int y, int v, int facing, boolean icicle, String segment) {}

    public record Checkpoint(String id, int u, int y, int v) {}

    public static final List<Room> ROOMS = new ArrayList<>();
    public static final List<Door> DOORS = new ArrayList<>();
    public static final List<Step> STEPS = new ArrayList<>();
    public static final List<Checkpoint> CHECKPOINTS = new ArrayList<>();

    private static volatile short[] grid;
    private static short[] G;
    private static boolean[] keep;

    private WaterfallShape() {}

    public static short[] grid() {
        short[] g = grid;
        if (g == null) {
            synchronized (WaterfallShape.class) {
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

    static void setKeep(int u, int y, int v, int m) {
        if (!ok(u, y, v)) return;
        G[gi(u, y, v)] = (short) m;
        keep[gi(u, y, v)] = true;
    }

    static boolean kept(int u, int y, int v) {
        return ok(u, y, v) && keep[gi(u, y, v)];
    }

    // ---- 揺らぎ

    static double hash3(int x, int y, int z, int seed) {
        return ColossusShape.hash3(x, y, z, seed);
    }

    static double noise3(double x, double y, double z, int seed) {
        return ColossusShape.noise3(x, y, z, seed);
    }

    // ---- 岩の塔

    /** 段 k(高さ y の)。頂の上は 4。 */
    static int tier(int y) {
        for (int k = 3; k >= 0; k--) if (y >= Y[k]) return k;
        return 0;
    }

    /** 岩の塔の中か(揺らぎ込み)。 */
    static boolean rock(int u, int y, int v) {
        if (y > Y[4]) return false;
        int k = Math.min(3, tier(y));
        double front = F[k], back = -50 + y * 0.05, half = 34 - y * 0.14;
        double cv = (front + back) / 2, hv = (front - back) / 2;
        double n = 2.6 * (noise3(u * 0.11, y * 0.07, v * 0.11, 501) - 0.5) * 2;
        // 滝の幕の後ろの面は平らに(段の面の揺らぎを弱く)
        double frontN = Math.abs(u) <= FALL_HU + 2 ? 0.4 * n : n;
        double du = Math.abs(u) / Math.max(1, half + n), dv = Math.abs(v - cv) / Math.max(1, hv + (v > cv ? frontN : n));
        // 角の丸い四角(超楕円)
        return Math.pow(du, 4) + Math.pow(dv, 4) <= 1;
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
        crag();
        falls();
        halls();
        arena();
        climbs();
        descent();
        snowCover();
        return g;
    }

    /** 降り口の向き(闘技場の真ん中から。0 = 東、90 = 南)・台の先・滑空して降り始める所(真ん中からの距離)。2026-11-29(docs/notes/p4-climb.md の「降り道」)。 */
    public static final int DESCENT_DEG = 90, DESCENT_LEDGE = 22, DESCENT_OUT = 57;

    /** 降り口: 凍った泉の南の縁から、石の煉瓦の台を滝の上へ張り出す。両脇に石の柱と海の灯り。 */
    static void descent() {
        Room boss = null;
        for (Room r : ROOMS) if (r.id().equals("boss")) boss = r;
        java.util.List<String> n = java.util.Arrays.asList(M_NAMES);
        DescentLedge.build(WaterfallShape::set, boss.u(), boss.v(), boss.y(), boss.hw(), DESCENT_DEG, DESCENT_LEDGE, n.indexOf("stone_bricks"), n.indexOf("stone_bricks"),
                n.indexOf("stone_brick_wall"), n.indexOf("sea_lantern"));
    }

    /** 岩の塔: 石・安山岩・凝灰岩・深層岩の層(高さで少しずつ変わる縞)、所々に氷の筋。 */
    static void crag() {
        for (int y = -BELOW; y <= Y[4]; y++) for (int v = -NZ; v <= NZ; v++) for (int u = -NX; u <= NX; u++) {
            if (y < 0) {
                set(u, y, v, STONE);
                continue;
            }
            if (!rock(u, y, v)) continue;
            double band = noise3(u * 0.05, y * 0.35, v * 0.05, 507);
            int m = band < 0.3 ? ANDESITE : band < 0.55 ? STONE : band < 0.75 ? TUFF : COBBLED_DS;
            if (noise3(u * 0.2, y * 0.08, v * 0.2, 511) > 0.82) m = PACKED;         // 氷の筋
            set(u, y, v, m);
        }
    }

    /** 凍った滝: 段の面の前の幕(縦の柱の筋)、段の縁から下がる氷柱、段の上の凍った滝壺、頂の泉から落ちる口。 */
    static void falls() {
        for (int k = 0; k < 4; k++) {
            int y0 = Y[k], y1 = Y[k + 1], f = F[k];
            for (int y = y0; y <= y1; y++) for (int u = -FALL_HU - 2; u <= FALL_HU + 2; u++) {
                double edge = FALL_HU + 1.5 * (noise3(u * 0.3, y * 0.15, k, 521) - 0.5) * 2;
                if (Math.abs(u) > edge) continue;
                double t = (y - y0) / (double) (y1 - y0);                       // 0 = 下、1 = 縁
                double rib = 1.2 * Math.sin(u * 1.35 + k) + 0.8 * (noise3(u * 0.5, y * 0.08, k * 3, 523) - 0.5) * 2;
                double depth = 2.0 + 3.2 * (1 - t) + rib - (Math.abs(u) > edge - 1.5 ? 1.5 : 0);
                for (int d = 0; d < Math.ceil(depth); d++) {
                    int v = f + 1 + d;
                    if (get(u, y, v) != AIR) continue;
                    double c = noise3(u * 0.4, y * 0.12, v * 0.4, 527);
                    int m = d >= depth - 1 ? (c > 0.6 ? ICE : PACKED) : (Math.floorMod(u + k, 3) == 0 ? BLUE : PACKED);
                    set(u, y, v, m);
                }
            }
            // 縁(上の段の床の南の端)から下がる氷柱: 1〜5 の長さ、幕の外へ少し張り出す
            for (int u = -FALL_HU - 3; u <= FALL_HU + 3; u++) {
                if (hash3(u, k, 0, 531) < 0.35) continue;
                int len = 1 + (int) (hash3(u, k, 1, 533) * 5);
                int v = f + 1 + (int) Math.round(2.0 + 3.2 * 0.0) + (hash3(u, k, 2, 535) < 0.5 ? 1 : 2);
                for (int t = 1; t <= len; t++) if (get(u, y1 - t, v) == AIR) set(u, y1 - t, v, t == len ? ICE : PACKED);
            }
            // 段の上の凍った滝壺(下の段の床。幕の前に浅い窪み、縁に盛り上がった氷)
            int base = y0;
            int pv0 = f + 3, pv1 = k == 0 ? f + 14 : F[k - 1] - 1;
            for (int u = -FALL_HU - 4; u <= FALL_HU + 4; u++) for (int v = pv0; v <= pv1; v++) {
                double rr = Math.pow(u / (FALL_HU + 4.5), 2) + Math.pow((v - (pv0 + pv1) / 2.0) / ((pv1 - pv0) / 2.0 + 1.5), 2);
                if (rr > 1) continue;
                if (k == 0 && base == 0) {
                    set(u, 0, v, rr > 0.8 ? PACKED : ICE);
                    set(u, -1, v, PACKED);
                } else if (get(u, base, v) == AIR && get(u, base - 1, v) != AIR) {
                    set(u, base - 1, v, rr > 0.8 ? PACKED : ICE);
                }
                if (rr > 0.78 && get(u, base + (k == 0 ? 1 : 0), v) == AIR) set(u, base + (k == 0 ? 1 : 0), v, PACKED);
            }
        }
        // 頂の泉から落ちる口(縁を越えて盛り上がる氷)
        for (int u = -FALL_HU; u <= FALL_HU; u++) for (int v = F[3] - 4; v <= F[3] + 2; v++)
            if (get(u, Y[4] + 1, v) == AIR && Math.abs(u) < FALL_HU - Math.max(0, v - F[3]))
                set(u, Y[4] + 1, v, (u + v) % 3 == 0 ? BLUE : PACKED);
    }

    // ---- 広間

    /** 滝の幕の裏の広間 k(床 Y[k]): 石の煉瓦の内張り・柱・吊り灯り・南の壁は滝が透けて見える氷の窓。 */
    static void halls() {
        for (int k = 0; k < 4; k++) {
            int y = Y[k], cv = F[k] - 2 - HALL_HV, cu = 0;
            Room r = new Room("hall" + k, DungeonLayout.Kind.HALL, cu, cv, HALL_HU, HALL_HV, y, HALL_AIR);
            ROOMS.add(r);
            for (int u = cu - HALL_HU - 1; u <= cu + HALL_HU + 1; u++) for (int v = cv - HALL_HV - 1; v <= cv + HALL_HV + 1; v++) {
                boolean edgeU = Math.abs(u - cu) == HALL_HU + 1, edgeV = Math.abs(v - cv) == HALL_HV + 1;
                for (int yy = y; yy <= y + HALL_AIR + 1; yy++) {
                    if (edgeU || edgeV) {
                        int along = edgeU ? v - cv : u - cu;
                        boolean pil = Math.floorMod(along, 4) == 0;
                        int m = pil ? (yy == y + 1 || yy == y + HALL_AIR ? CHISEL : BRICK) : (hash3(u, yy, v, 541) < 0.2 ? CRACKED : hash3(u, yy, v, 543) < 0.15 ? MOSSY : BRICK);
                        // 南の壁の真ん中は、滝の幕が透ける氷の窓
                        if (edgeV && v > cv && Math.abs(u) <= FALL_HU - 1 && yy > y + 1 && yy < y + HALL_AIR) m = ICE;
                        if (yy == y + HALL_AIR + 1 || yy == y) m = DS_BRICKS;
                        set(u, yy, v, m);
                    } else if (yy == y) {
                        int du = u - cu, dv = v - cv;
                        int m = (Math.floorMod(du, 4) == 0 || Math.floorMod(dv, 4) == 0) ? P_DEEPSLATE : DS_TILES;
                        if (Math.max(Math.abs(du), Math.abs(dv)) <= 1) m = Math.abs(du) + Math.abs(dv) == 0 ? CHISEL : PACKED;
                        setKeep(u, yy, v, m);
                    } else if (yy == y + HALL_AIR + 1) {
                        set(u, yy, v, Math.floorMod(u - cu, 4) == 0 ? DS_BRICKS : P_ANDESITE);
                    } else {
                        setKeep(u, yy, v, AIR);
                    }
                }
            }
            // 柱(4 本)と吊り灯り
            for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
                int pu = cu + su * (HALL_HU - 3), pv = cv + sv * (HALL_HV - 2);
                for (int yy = y + 1; yy <= y + HALL_AIR; yy++) set(pu, yy, pv, yy == y + 1 || yy == y + HALL_AIR ? CHISEL : BRICK);
            }
            for (int du = -6; du <= 6; du += 6) {
                set(cu + du, y + HALL_AIR, cv, CHAIN);
                set(cu + du, y + HALL_AIR - 1, cv, SOUL_LANTERN);
            }
        }
    }

    /**
     * 部屋の南の壁から南へ、外(空き)に出るまでの口(幅 3・高さ 4)。外の端の両脇に柱、上に楣。返すのは外の端の (u, v)。
     */
    static int[] southDoor(String id, Room r, int along) {
        int u = r.u() + along, v = r.v() + r.hd() + 1, v0 = v;
        int steps = 0;
        while (steps < 20) {
            boolean outside = true;
            for (int s = -1; s <= 1; s++) for (int yy = r.y() + 1; yy <= r.y() + 4; yy++) if (get(u + s, yy, v) != AIR) outside = false;
            if (outside && steps >= 2) break;
            for (int s = -1; s <= 1; s++) {
                setKeep(u + s, r.y(), v, steps % 2 == 0 ? DS_BRICKS : P_DEEPSLATE);
                for (int yy = r.y() + 1; yy <= r.y() + 4; yy++) setKeep(u + s, yy, v, AIR);
                set(u + s, r.y() + 5, v, BRICK);
            }
            for (int s = -2; s <= 2; s += 4) for (int yy = r.y() + 1; yy <= r.y() + 5; yy++) if (get(u + s, yy, v) == AIR) set(u + s, yy, v, BRICK);
            v++;
            steps++;
        }
        int ev = v - 1;
        for (int s = -2; s <= 2; s += 4) for (int yy = r.y() + 1; yy <= r.y() + 4; yy++) set(u + s, yy, ev, yy == r.y() + 4 ? CHISEL : BRICK);
        for (int s = -2; s <= 2; s++) set(u + s, r.y() + 5, ev, s == 0 ? CHISEL : BRICK);
        set(u - 2, r.y() + 4, ev + 1, LANTERN);
        set(u + 2, r.y() + 4, ev + 1, LANTERN);
        DOORS.add(new Door(id, u, v0, u, ev, r.y()));
        return new int[] {u, v};
    }

    // ---- 頂: 凍った泉の闘技場と氷の祠

    static void arena() {
        int y = Y[4];
        Room a = new Room("boss", DungeonLayout.Kind.BOSS, 0, ARENA_V, ARENA_R, ARENA_R, y, 12);
        ROOMS.add(a);
        for (int u = -ARENA_R - 3; u <= ARENA_R + 3; u++) for (int v = ARENA_V - ARENA_R - 3; v <= ARENA_V + ARENA_R + 3; v++) {
            double d = Math.sqrt(u * u + (v - ARENA_V) * (v - ARENA_V));
            if (d > ARENA_R + 0.5) continue;
            // 凍った泉: 真ん中は透き通った氷、縁は固い氷、その外は雪を払った石の縁
            int m = d < ARENA_R - 3 ? (hash3(u, 0, v, 551) < 0.25 ? BLUE : ICE) : d < ARENA_R - 1 ? PACKED : P_ANDESITE;
            setKeep(u, y, v, m);
            for (int yy = y - 1; yy > y - 6; yy--) if (get(u, yy, v) == AIR) set(u, yy, v, PACKED);
            for (int yy = y + 1; yy <= y + 12; yy++) setKeep(u, yy, v, AIR);
        }
        // 泉の縁の石の輪と、所々の凍った石の柱(倒れたのも)
        for (int i = 0; i < 12; i++) {
            double t = i * Math.PI / 6;
            int u = (int) Math.round(Math.cos(t) * (ARENA_R + 1.5)), v = ARENA_V + (int) Math.round(Math.sin(t) * (ARENA_R + 1.5));
            if (Math.sin(t) > 0.6) continue;                                    // 南(入口側)は開ける
            int h = 2 + (int) (hash3(i, 0, 0, 553) * 4);
            for (int yy = y + 1; yy <= y + h; yy++) set(u, yy, v, yy == y + h ? CHISEL : (yy % 2 == 0 ? CRACKED : BRICK));
            if (get(u, y + h + 1, v) == AIR) set(u, y + h + 1, v, SNOW);
        }
        // 祠(泉の湧き口の上。氷の丸屋根、南の口、中は金の床)
        Room rw = new Room("reward", DungeonLayout.Kind.REWARD, 0, SHRINE_V, 2, 2, y, 5);
        ROOMS.add(rw);
        for (int u = -6; u <= 6; u++) for (int v = SHRINE_V - 6; v <= SHRINE_V + 6; v++) for (int yy = y - 1; yy <= y + 8; yy++) {
            double d = Math.sqrt(u * u + (v - SHRINE_V) * (v - SHRINE_V) + Math.pow(Math.max(0, yy - y - 1) * 1.15, 2));
            if (d > 5.6) continue;
            if (yy <= y) {
                set(u, yy, v, yy == y ? (Math.abs(u) <= 1 && Math.abs(v - SHRINE_V) <= 1 ? GOLD : P_DIORITE) : PACKED);
                if (yy == y) keep[gi(u, yy, v)] = true;
            } else if (d > 4.4) set(u, yy, v, (yy + u) % 4 == 0 ? BLUE : PACKED);
            else setKeep(u, yy, v, AIR);
        }
        set(0, y + 5, SHRINE_V, CHAIN);
        set(0, y + 4, SHRINE_V, SEA_LANTERN);
        // 闘技場 → 祠の口(北。闘技場の縁から祠の中まで)
        for (int v = ARENA_V - ARENA_R + 1; v >= SHRINE_V + 3; v--) for (int s = -1; s <= 1; s++) {
            setKeep(s, y, v, P_ANDESITE);
            for (int yy = y + 1; yy <= y + 4; yy++) setKeep(s, yy, v, AIR);
        }
        DOORS.add(new Door("reward_in", 0, ARENA_V - ARENA_R + 1, 0, SHRINE_V + 3, y));
    }

    // ---- 外の道

    private static boolean[] pathCell;

    static boolean isPath(int u, int y, int v) {
        return pathCell != null && ok(u, y, v) && pathCell[gi(u, y, v)];
    }

    static int dir(int du, int dv) {
        if (Math.abs(du) >= Math.abs(dv)) return du > 0 ? E : W;
        return dv > 0 ? S : N;
    }

    /** 足場 1 つ(上を 3 空け、下が空いていれば持ち送り、体までの隙間に板)。 */
    static void stepCell(String seg, int u, int y, int v, int m, int facing, boolean icicle) {
        setKeep(u, y, v, m);
        pathCell[gi(u, y, v)] = true;
        for (int yy = y + 1; yy <= y + 3; yy++) if (!(kept(u, yy, v) && get(u, yy, v) != AIR)) setKeep(u, yy, v, AIR);
        if (get(u, y - 1, v) == AIR && !kept(u, y - 1, v)) set(u, y - 1, v, BRICK_STAIRS | (N << 8) | TOP);
        for (int t = 1; t <= 3; t++) {
            if (get(u, y - 1, v - t) != AIR || kept(u, y - 1, v - t)) break;
            set(u, y - 1, v - t, BRICK_SLAB_TOP);
        }
        STEPS.add(new Step(u, y, v, facing, icicle, seg));
    }

    /**
     * 岩の南の面の外を、u の a0 から a1 まで(両端を含む)まっすぐの石段。線は面から 1(+ shift)南。
     * pattern: 's' 石段、'f' 平ら(青い氷 = よく滑る)、'g' 隙間、'i' 氷柱の落ちる石段。y を yMax まで上げたら後は平ら。返すのは最後の足場。
     */
    static int[] flight(String seg, int a0, int a1, int y, int yMax, String pattern, int shift) {
        int along = a1 >= a0 ? 1 : -1;
        int len = Math.abs(a1 - a0) + 1;
        int edge = Integer.MIN_VALUE;
        for (int a = Math.min(a0, a1); a <= Math.max(a0, a1); a++) for (int yy = y + 1; yy <= y + len + 4; yy++)
            for (int v = -NZ; v < NZ; v++) if (isRock(get(a, yy, v)) && !isPath(a, yy, v) && !kept(a, yy, v)) edge = Math.max(edge, v);
        int inner = Math.max(edge + 1, minInner) + shift, outer = inner + 1;
        minInner = Integer.MIN_VALUE;
        int facing = along > 0 ? E : W;
        int n = 0;
        int[] last = null;
        firstCell = new int[] {a0, y, inner};
        for (int a = a0; along > 0 ? a <= a1 : a >= a1; a += along) {
            char k = y < yMax ? pattern.charAt(n++ % pattern.length()) : 'f';
            boolean up = k == 's' || k == 'i';
            if (up) y++;
            if (k == 'g') {
                last = new int[] {a, y, inner};
                continue;
            }
            int m = up ? BRICK_STAIRS | (facing << 8) : BLUE;
            for (int line : new int[] {inner, outer}) stepCell(seg, a, y, line, m, facing, k == 'i');
            last = new int[] {a, y, inner};
        }
        return last;
    }

    static int[] firstCell;
    /** 次の一続きの線をこれより南へ(折り返した段が、下の段の真上に重ならないように)。 */
    static int minInner = Integer.MIN_VALUE;

    /** 岩の塔の材か(滝の氷・雪・道・飾りは数えない)。 */
    static boolean isRock(int m) {
        return m == STONE || m == ANDESITE || m == TUFF || m == COBBLED_DS || m == BRICK || m == CRACKED || m == MOSSY || m == CHISEL || m == DS_BRICKS;
    }

    /** 平らな渡り(幅 3、上を 4 空ける)。 */
    static void bridge(int u0, int v0, int u1, int v1, int y) {
        int n = Math.max(Math.abs(u1 - u0), Math.abs(v1 - v0));
        for (int t = 0; t <= n; t++) {
            int u = u0 + (int) Math.round((u1 - u0) * (double) t / Math.max(n, 1)), v = v0 + (int) Math.round((v1 - v0) * (double) t / Math.max(n, 1));
            boolean alongU = Math.abs(u1 - u0) >= Math.abs(v1 - v0);
            for (int s = -1; s <= 1; s++) {
                int cu = u + (alongU ? 0 : s), cv = v + (alongU ? s : 0);
                if (!kept(cu, y, cv) || get(cu, y, cv) == AIR) setKeep(cu, y, cv, t % 3 == 0 ? CHISEL : BRICK);
                for (int yy = y + 1; yy <= y + 4; yy++) if (!(kept(cu, yy, cv) && get(cu, yy, cv) != AIR)) setKeep(cu, yy, cv, AIR);
                if (get(cu, y - 1, cv) == AIR) set(cu, y - 1, cv, BRICK_STAIRS | (N << 8) | TOP);
            }
        }
    }

    static void landing(String seg, int u0, int v0, int u1, int v1, int y) {
        for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++)
            stepCell(seg, u, y, v, (u + v) % 2 == 0 ? CHISEL : BRICK, N, false);
    }

    static Room room(String id) {
        for (Room r : ROOMS) if (r.id().equals(id)) return r;
        throw new IllegalStateException(id);
    }

    /**
     * 広間 k の出口から、滝の脇の面をつづら折り(外へ → 踊り場 → 内へ)で上の段へ。side = −1 西 / +1 東。上の段に着いたら、上の広間の入口へ渡る。
     */
    static void climb(int k, int side, String seg) {
        Room lower = room("hall" + k);
        int[] out = southDoor("hall" + k + "_out", lower, side * 8);
        int y0 = Y[k], y1 = Y[k + 1], rise = y1 - y0;
        int far = side * 29, near = side * 13;
        int[] f1 = flight(seg, side * 10, far, y0, y0 + rise * 3 / 5, "sssisssfgfsssisss", 0);
        bridge(out[0], out[1], firstCell[0], firstCell[2], y0);
        landing(seg, far + side, Math.min(f1[2], f1[2] + 3), far + 2 * side, f1[2] + 3, f1[1]);
        CHECKPOINTS.add(new Checkpoint(seg + "_turn", far + side, f1[1] + 1, f1[2] + 1));
        minInner = f1[2];
        int[] f2 = flight(seg, far, near, f1[1], y1, "ssisssfgfsss", 2);
        if (k + 1 <= 3) {
            Room upper = room("hall" + (k + 1));
            int[] in = southDoor("hall" + (k + 1) + "_in", upper, side * 8);
            bridge(f2[0], f2[2], in[0], in[1], y1);
            CHECKPOINTS.add(new Checkpoint("hall" + (k + 1), in[0], y1 + 1, in[1]));
        } else {
            // 頂: 縁から闘技場の南の門へ
            Room a = room("boss");
            int gu = side * 4, gv0 = a.v() + a.hd() - 1;
            bridge(f2[0], f2[2], gu, F[3] + 2, y1);
            for (int v = gv0; v <= F[3] + 2; v++) for (int s = -1; s <= 1; s++) {
                setKeep(gu + s, y1, v, P_ANDESITE);
                for (int yy = y1 + 1; yy <= y1 + 4; yy++) setKeep(gu + s, yy, v, AIR);
            }
            for (int s = -2; s <= 2; s += 4) for (int yy = y1 + 1; yy <= y1 + 5; yy++) set(gu + s, yy, F[3] + 1, yy == y1 + 5 ? CHISEL : BRICK);
            DOORS.add(new Door("boss_in", gu, F[3] + 2, gu, gv0, y1));
            CHECKPOINTS.add(new Checkpoint("arena", 0, y1 + 1, a.v() + 4));
        }
    }

    static void climbs() {
        pathCell = new boolean[G.length];
        // 入口: 地面から広間 0 の南の口(東寄り)。前は凍った滝壺の脇の敷石
        Room h0 = room("hall0");
        int[] in0 = southDoor("hall0_in", h0, 8);
        for (int u = 4; u <= 12; u++) for (int v = in0[1]; v <= in0[1] + 12; v++) if (get(u, 0, v) == AIR || get(u, 0, v) == SNOW_B) set(u, 0, v, (u + v) % 3 == 0 ? P_ANDESITE : COBBLE);
        CHECKPOINTS.add(new Checkpoint("ground", in0[0], 1, in0[1] + 2));
        climb(0, -1, "a");
        climb(1, 1, "b");
        climb(2, -1, "c");
        climb(3, 1, "d");
    }

    /** 上向きの面に雪(道と部屋の床と闘技場は除く)。 */
    static void snowCover() {
        for (int v = -NZ + 1; v < NZ; v++) for (int u = -NX + 1; u < NX; u++) {
            for (int y = NY - BELOW - 2; y >= 0; y--) {
                int m = get(u, y, v);
                if (m == AIR || m == CHAIN || m == LANTERN || m == SOUL_LANTERN) continue;
                if (get(u, y + 1, v) != AIR || kept(u, y + 1, v) || kept(u, y, v)) break;
                if (m == ICE || m == BLUE || m == GOLD) break;
                double s = noise3(u * 0.2, y * 0.1, v * 0.2, 561);
                if (m == STONE || m == ANDESITE || m == TUFF || m == COBBLED_DS || m == PACKED) {
                    if (s > 0.35) set(u, y, v, SNOW_B);
                    if (s > 0.55) set(u, y + 1, v, SNOW);
                }
                break;
            }
        }
    }
}
