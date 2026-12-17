package com.mmmo.world;

import static com.mmmo.world.ColossusShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 倒れかけた巨像の中と外の造作(純関数。ColossusShape から呼ぶ): 部屋(台座の広間・腰の間・胸の間・頭の間・冠の闘技場・背の塔の宝の間)、
 * 部屋の口(封印の通路)、外を登る道(像の面に沿って巻き上がる石段。持ち送りで支える)、膝と肩の踊り場、台座の柱廊と東の大階段。
 * <p>
 * 座標は u = 東、y = 地面からの高さ(床のブロックの段)、v = 南。格子は (u + NX, y + BELOW, v + NZ)。
 * 部屋の床のブロックは y、立つ所は y + 1。
 */
public final class Architecture {

    private Architecture() {}

    /** 部屋(BOSS は円、それ以外は箱。中心・半分の幅と奥行き(円は半径 = hw)・床の段・天井までの空き)。 */
    public record Room(String id, DungeonLayout.Kind kind, int u, int v, int hw, int hd, int y, int air) {
        public boolean contains(int pu, int pv) {
            if (kind == DungeonLayout.Kind.BOSS) {
                int du = pu - u, dv = pv - v;
                return du * du + dv * dv <= hw * hw;
            }
            return Math.abs(pu - u) <= hw && Math.abs(pv - v) <= hd;
        }
    }

    /** 部屋の口(幅 3 の通路。u か v の向き)。y は床の段。 */
    public record Door(String id, int u0, int v0, int u1, int v1, int y) {}

    /** 外の道の 1 段(足場のブロックの位置)と、上る向き(0 北 1 東 2 南 3 西)・砂の流れる所か。 */
    public record Step(int u, int y, int v, int facing, boolean slide, String segment) {}

    /** 落ちた時に戻す所(踊り場・部屋の口の外)。 */
    public record Checkpoint(String id, int u, int y, int v) {}

    public static final List<Room> ROOMS = new ArrayList<>();
    public static final List<Door> DOORS = new ArrayList<>();
    public static final List<Step> STEPS = new ArrayList<>();
    public static final List<Checkpoint> CHECKPOINTS = new ArrayList<>();

    /** 砂を積もらせない・削らない所(部屋の中・道とその上の空き)。 */
    private static boolean[] keep;

    static boolean keep(int i, int j, int k) {
        return keep != null && in(i, j, k) && keep[idx(i, j, k)];
    }

    // ---- 寸法(地面からの段)

    /** 台座の広間。 */
    public static final int HALL_HU = 17, HALL_HV = 10, HALL_Y = 0, HALL_AIR = 6;
    /** 腰の間・胸の間・頭の間・闘技場・宝の間の床。 */
    public static final int PELVIS_Y = 60, CHEST_Y = 79, HEAD_Y = 100, ARENA_Y = 117, ARENA_R = 9;

    private static short[] G;

    static int gi(int u, int y, int v) {
        return idx(u + NX, y + BELOW, v + NZ);
    }

    static boolean ok(int u, int y, int v) {
        return in(u + NX, y + BELOW, v + NZ);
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

    static void mark(int u, int y, int v) {
        if (ok(u, y, v)) keep[gi(u, y, v)] = true;
    }

    static int dir(int du, int dv) {
        if (Math.abs(du) >= Math.abs(dv)) return du > 0 ? E : W;
        return dv > 0 ? S : N;
    }

    static int opposite(int f) {
        return (f + 2) & 3;
    }

    // ---- 組み立て

    static void apply(short[] g) {
        G = g;
        keep = new boolean[g.length];
        ROOMS.clear();
        DOORS.clear();
        STEPS.clear();
        CHECKPOINTS.clear();
        plinthHall();
        pelvisHall();
        chestHall();
        headHall();
        arena();
        paths();
        grounds();
        descent();
    }

    /** 降り口の向き(真ん中から。0 = 東、90 = 南)・台の先・滑空して降り始める所(真ん中からの距離)。2026-11-29(docs/notes/p4-climb.md の「降り道」)。 */
    public static final int DESCENT_DEG = 120, DESCENT_LEDGE = 14, DESCENT_OUT = 17;

    /** 降り口: 冠の南西の胸壁を抜いて、緑青の板の台を張り出す。両脇に砂岩の柱と灯り。 */
    static void descent() {
        Room boss = null;
        for (Room r : ROOMS) if (r.id().equals("boss")) boss = r;
        java.util.List<String> n = java.util.Arrays.asList(ColossusShape.M_NAMES);
        DescentLedge.build((u, y, v, m) -> {
            if (m == AIR) setKeep(u, y, v, AIR);
            else setKeep(u, y, v, m);
        }, boss.u(), boss.v(), ARENA_Y, ARENA_R, DESCENT_DEG, DESCENT_LEDGE, n.indexOf("oxidized_cut_copper"), n.indexOf("cut_sandstone"),
                n.indexOf("sandstone_wall"), n.indexOf("shroomlight"));
    }

    /** 外回り: 落ちた右の前腕(西の砂の上)・崩れた肩当ての板・瓦礫・台座の南の敷石・西と北に積もった砂丘。 */
    static void grounds() {
        // 敷石(南の柱廊の前から南へ。半分は砂に埋もれる)
        for (int u = -5; u <= 5; u++) for (int v = PL_HZ + 8; v <= PL_HZ + 30; v++) {
            double sandy = hash3(u, 0, v, 77) + (v - PL_HZ - 8) * 0.03;
            if (sandy > 0.95) continue;
            set(u, 0, v, (Math.abs(u) == 5 || Math.floorMod(v, 5) == 0) ? CUT : SMOOTH);
        }
        // 落ちた前腕(肘の折れ口が東、手が西。指は砂を掴む形)
        double ax = -36, ay = 3.2, az = 15, bx = -50, by = 2.2, bz = 27;
        for (int u = -60; u <= -28; u++) for (int v = 5; v <= 40; v++) for (int y = -2; y <= 9; y++) {
            double d = capsule(u, y, v, ax, ay, az, bx, by, bz, 4.6, 4.0);
            // 手(甲と指 4 本)
            d = Math.min(d, box(u, y, v, -53.5, 2.0, 30.5, 3.4, 2.4, 3.2, 1.4));
            for (int t = 0; t < 4; t++) d = Math.min(d, capsule(u, y, v, -55.5 - t * 0.2, 1.6, 27.8 + t * 1.9, -58.2, 0.3, 28.6 + t * 2.0, 1.0, 0.9));
            // 折れ口(ぎざぎざに欠ける)
            double cut = (u - ax) * -0.76 + (v - az) * -0.65;
            if (cut < -0.6 + 1.2 * (hash3(u, y, v, 81) - 0.5)) d = Math.max(d, 0.5);
            if (d >= 0) continue;
            int m = d > -1.1 ? (noise3(u * 0.3, y * 0.3, v * 0.3, 5) < 0.4 ? SS : SMOOTH) : SS;
            if (y >= 4 && d > -1.1 && hash3(u, y, v, 3) < 0.04) m = CUT;
            set(u, y, v, m);
        }
        // 崩れた肩当ての板(銅の曲がった板。西の足の北)
        for (int u = -26; u <= -14; u++) for (int v = -30; v <= -20; v++) for (int y = 0; y <= 5; y++) {
            double sp = sphere(u, y, v, -20, -3, -25, 7.6);
            double shell = Math.max(Math.abs(sp) - 0.6, -(y - 0.5));
            if (shell < 0) set(u, y, v, hash3(u, y, v, 7) < 0.3 ? CU_W : CU);
        }
        // 瓦礫(像から落ちた石の塊)
        int[][] rocks = {{-30, -8, 2}, {-33, 4, 3}, {-27, 24, 2}, {-41, -4, 2}, {31, -22, 2}, {-12, -27, 2}, {36, 14, 2}, {-46, 12, 3}};
        for (int[] r : rocks) for (int u = r[0] - 4; u <= r[0] + 4; u++) for (int v = r[1] - 4; v <= r[1] + 4; v++) for (int y = 0; y <= 5; y++) {
            double d = ellipsoid(u, y, v, r[0], 0.6, r[1], r[2] + 0.6, r[2] * 0.8, r[2] + 0.2) + 0.7 * (hash3(u, y, v, 11) - 0.5);
            if (d < 0 && get(u, y, v) == AIR) set(u, y, v, hash3(u, y, v, 13) < 0.5 ? SS : SMOOTH);
        }
        // 砂丘(西と北西。台座の西の面に吹き寄せる)
        for (int u = -NX + 1; u < NX; u++) for (int v = -NZ + 1; v < NZ; v++) {
            double main = 7.5 * Math.exp(-((u + 33) * (u + 33) / 260.0 + (v + 4) * (v + 4) / 520.0))
                    + 3.0 * Math.exp(-((u + 8) * (u + 8) / 420.0 + (v + 26) * (v + 26) / 90.0));
            // 格子の縁へ向けて 0 に(周りの地面へつなぐ)
            double edge = Math.min(1, Math.min((NX - Math.abs(u)) / 10.0, (NZ - Math.abs(v)) / 10.0));
            double h = main < 0.8 ? 0 : (main + 1.2 * (noise3(u * 0.12, 0, v * 0.12, 91) - 0.5) + 0.5 * Math.sin((u * 0.8 + v * 0.35) * 0.55)) * Math.max(0, edge);
            // 台座の壁際に吹き溜まり
            int du = Math.max(0, Math.abs(u) - PL_HX - 3), dv = Math.max(0, Math.abs(v) - PL_HZ - 3);
            double wall = Math.sqrt(du * du + dv * dv);
            if (wall < 6 && (u < 0 || v < 0)) h = Math.max(h, 2.4 - wall * 0.4 + 0.8 * hash3(u, 0, v, 17));
            int top = (int) Math.floor(h);
            for (int y = 1; y <= top; y++) {
                if (get(u, y, v) != AIR || keep(u + NX, y + BELOW, v + NZ)) break;
                set(u, y, v, SAND);
            }
            if (h - top > 0.5 && get(u, top + 1, v) == AIR && !keep(u + NX, top + 1 + BELOW, v + NZ) && (top >= 1 || get(u, 0, v) == AIR || true)) {
                if (get(u, top, v) != AIR || top == 0) set(u, top + 1, v, SLAB);
            }
            if (top >= 2 && hash3(u, 1, v, 19) < 0.015 && get(u, top + 1, v) == AIR) set(u, top + 1, v, DEAD_BUSH);
        }
    }

    // ---- 部屋

    /** 箱の部屋を彫る: 床(石の格子と真ん中の模様)・壁の内張り(柱型と壁龕)・梁の天井・吊り灯り。 */
    static void boxRoom(String id, int cu, int cv, int hu, int hv, int y, int air, int wallM, boolean pillars) {
        ROOMS.add(new Room(id, id.equals("hall") ? DungeonLayout.Kind.HALL : DungeonLayout.Kind.HALL, cu, cv, hu, hv, y, air));
        for (int u = cu - hu - 1; u <= cu + hu + 1; u++) {
            for (int v = cv - hv - 1; v <= cv + hv + 1; v++) {
                boolean edgeU = Math.abs(u - cu) == hu + 1, edgeV = Math.abs(v - cv) == hv + 1;
                for (int yy = y; yy <= y + air + 1; yy++) {
                    if (edgeU || edgeV) {
                        // 壁の内張り: 4 ごとに柱型(浮き彫りの切り石)
                        int along = edgeU ? v - cv : u - cu;
                        boolean pil = Math.floorMod(along, 4) == 0;
                        int m = pil ? (yy == y + 1 || yy == y + air ? CHISEL : CUT) : wallM;
                        if (yy == y + air + 1 || yy == y) m = CUT;
                        set(u, yy, v, m);
                        continue;
                    }
                    if (yy == y) {
                        // 床: 4 ごとの切り石の格子、真ん中に橙と黄の焼き物の模様
                        int du = u - cu, dv = v - cv;
                        int m = (Math.floorMod(du, 4) == 0 || Math.floorMod(dv, 4) == 0) ? CUT : SMOOTH;
                        int r = Math.max(Math.abs(du), Math.abs(dv));
                        if (r <= 2) m = r == 0 ? CHISEL : (r == 1 ? ORANGE_T : YELLOW_T);
                        setKeep(u, yy, v, m);
                    } else if (yy == y + air + 1) {
                        int du = u - cu, dv = v - cv;
                        set(u, yy, v, Math.floorMod(du, 4) == 0 ? CUT : SMOOTH);
                    } else {
                        setKeep(u, yy, v, AIR);
                    }
                }
            }
        }
        // 柱(角から 3 内側に 4 本、広い部屋は真ん中の列にも)
        if (pillars) {
            for (int su = -1; su <= 1; su += 2) for (int sv = -1; sv <= 1; sv += 2) {
                for (int k = 0; k < 2; k++) {
                    int pu = cu + su * (hu - 3 - k * 6), pv = cv + sv * (hv - 3);
                    if (Math.abs(pu - cu) < 3) continue;
                    for (int yy = y + 1; yy <= y + air; yy++) set(pu, yy, pv, yy == y + 1 || yy == y + air ? CHISEL : CUT);
                }
            }
        }
        // 吊り灯り(天井から鎖 1 と灯り)
        for (int du = -hu + 3; du <= hu - 3; du += 6) for (int dv = -hv + 3; dv <= hv - 3; dv += Math.max(3, hv * 2 - 6)) {
            set(cu + du, y + air, cv + dv, CHAIN);
            set(cu + du, y + air - 1, cv + dv, LANTERN);
        }
    }

    /** 円の部屋を彫る(頭の間)。 */
    static void discRoom(String id, int cu, int cv, int r, int y, int air) {
        ROOMS.add(new Room(id, DungeonLayout.Kind.HALL, cu, cv, r, r, y, air));
        for (int u = cu - r - 1; u <= cu + r + 1; u++) for (int v = cv - r - 1; v <= cv + r + 1; v++) {
            double d = Math.sqrt((u - cu) * (u - cu) + (v - cv) * (v - cv));
            if (d > r + 1.2) continue;
            boolean wall = d > r + 0.4;
            for (int yy = y; yy <= y + air + 1; yy++) {
                if (wall) {
                    if (get(u, yy, v) != GLOW) set(u, yy, v, yy == y + 2 ? CHISEL : CUT);
                } else if (yy == y) setKeep(u, yy, v, d < 1.5 ? CHISEL : (Math.floorMod(u + v, 2) == 0 ? CUT : SMOOTH));
                else if (yy == y + air + 1) set(u, yy, v, SMOOTH);
                else setKeep(u, yy, v, AIR);
            }
        }
    }

    /**
     * 部屋の口を彫る: 部屋の縁から向き f へ、外の空き(像の外)に出るまで幅 3・高さ 4 の通路。出口の両脇に柱、上に楣(まぐさ)。
     * 返すのは外の端(通路の最後の段の 1 つ先)。
     */
    static int[] door(String id, Room r, int f, int along, int y) {
        int du = f == E ? 1 : f == W ? -1 : 0, dv = f == S ? 1 : f == N ? -1 : 0;
        int u = f == E ? r.u() + r.hw() + 1 : f == W ? r.u() - r.hw() - 1 : r.u() + along;
        int v = f == S ? r.v() + r.hd() + 1 : f == N ? r.v() - r.hd() - 1 : r.v() + along;
        int u0 = u, v0 = v;
        int steps = 0;
        while (steps < 24) {
            boolean outside = true;
            for (int s = -1; s <= 1; s++) {
                int cu = u + (du == 0 ? s : 0), cv = v + (dv == 0 ? s : 0);
                for (int yy = y + 1; yy <= y + 4; yy++) if (get(cu, yy, cv) != AIR || keep(cu + NX, yy + BELOW, cv + NZ)) outside = false;
            }
            if (outside && steps >= 2) break;
            for (int s = -1; s <= 1; s++) {
                int cu = u + (du == 0 ? s : 0), cv = v + (dv == 0 ? s : 0);
                setKeep(cu, y, cv, Math.floorMod(steps, 2) == 0 ? CUT : SMOOTH);
                for (int yy = y + 1; yy <= y + 4; yy++) setKeep(cu, yy, cv, AIR);
                set(cu, y + 5, cv, CUT);
            }
            // 両脇の壁
            for (int s = -2; s <= 2; s += 4) {
                int cu = u + (du == 0 ? s : 0), cv = v + (dv == 0 ? s : 0);
                for (int yy = y + 1; yy <= y + 5; yy++) if (get(cu, yy, cv) == AIR && !keep(cu + NX, yy + BELOW, cv + NZ)) set(cu, yy, cv, CUT);
            }
            u += du;
            v += dv;
            steps++;
        }
        // 口の飾り(外の端の両脇に浮き彫りの柱、上に楣)
        int eu = u - du, ev = v - dv;
        for (int s = -2; s <= 2; s += 4) {
            int cu = eu + (du == 0 ? s : 0), cv = ev + (dv == 0 ? s : 0);
            for (int yy = y + 1; yy <= y + 4; yy++) set(cu, yy, cv, yy == y + 4 ? CHISEL : CUT);
        }
        for (int s = -2; s <= 2; s++) {
            int cu = eu + (du == 0 ? s : 0), cv = ev + (dv == 0 ? s : 0);
            set(cu, y + 5, cv, s == 0 ? CHISEL : CUT);
        }
        DOORS.add(new Door(id, u0, v0, eu, ev, y));
        return new int[] {u, v};
    }

    /** 台座の広間(南の柱廊から入り、東の口から外へ)。 */
    static void plinthHall() {
        boxRoom("hall", 0, 0, HALL_HU, HALL_HV, HALL_Y, HALL_AIR, SMOOTH, true);
        Room r = ROOMS.get(ROOMS.size() - 1);
        door("hall_in", r, S, 0, HALL_Y);
        door("hall_out", r, E, 0, HALL_Y);
        portico();
    }

    static void pelvisHall() {
        int[] c = center(0, 58.5, 0);
        boxRoom("pelvis", c[0], c[1], 9, 5, PELVIS_Y, 6, SMOOTH, true);
    }

    static void chestHall() {
        int[] c = center(0, 77.5, 0);
        boxRoom("chest", c[0], c[1] + 2, 10, 4, CHEST_Y, 7, SMOOTH, true);
    }

    static void headHall() {
        int[] c = center(0, 98.5, 1);
        discRoom("head", c[0], c[1], 5, HEAD_Y, 5);
    }

    /** 体の点の真上の格子の (u, v)。 */
    static int[] center(double bx, double by, double bz) {
        double[] w = toWorld(bx, by, bz);
        return new int[] {(int) Math.floor(w[0]) - NX, (int) Math.floor(w[2]) - NZ};
    }

    /** 冠の上を平らに敷いて闘技場に、背の塔の中を宝の間に。 */
    static void arena() {
        int[] c = center(0, CROWN_TOP_Y, 0.8);
        int[] sh = center(0, CROWN_TOP_Y, (SHRINE_Z0 + SHRINE_Z1) / 2);
        int shU0 = sh[0] - 5, shU1 = sh[0] + 5, shV0 = sh[1] - 4, shV1 = sh[1] + 4;
        ROOMS.add(new Room("boss", DungeonLayout.Kind.BOSS, c[0], c[1], ARENA_R, ARENA_R, ARENA_Y, 12));
        for (int u = c[0] - ARENA_R - 2; u <= c[0] + ARENA_R + 2; u++) for (int v = c[1] - ARENA_R - 2; v <= c[1] + ARENA_R + 2; v++) {
            double d = Math.sqrt((u - c[0]) * (u - c[0]) + (v - c[1]) * (v - c[1]));
            boolean tower = u >= shU0 && u <= shU1 && v >= shV0 && v <= shV1;
            if (d > ARENA_R + 0.5 || tower) continue;
            // 床(銅の円の模様と石)・下は冠まで詰める・上は空ける
            int m = d < 1.5 ? CU_CHISEL : (Math.abs(d - 5) < 0.6 || Math.abs(d - ARENA_R + 0.5) < 0.6) ? CU_CUT : (Math.floorMod(u + v, 2) == 0 ? CUT : SMOOTH);
            setKeep(u, ARENA_Y, v, m);
            for (int yy = ARENA_Y - 1; yy > ARENA_Y - 8; yy--) if (get(u, yy, v) == AIR) set(u, yy, v, SS);
            for (int yy = ARENA_Y + 1; yy <= ARENA_Y + 12; yy++) setKeep(u, yy, v, AIR);
        }
        // 宝の間(塔の中)
        Room rw = new Room("reward", DungeonLayout.Kind.REWARD, sh[0], sh[1] - 1, 2, 2, ARENA_Y, 5);
        ROOMS.add(rw);
        for (int u = rw.u() - 3; u <= rw.u() + 3; u++) for (int v = rw.v() - 3; v <= rw.v() + 3; v++) {
            boolean wall = Math.abs(u - rw.u()) == 3 || Math.abs(v - rw.v()) == 3;
            for (int yy = ARENA_Y; yy <= ARENA_Y + 6; yy++) {
                if (wall) set(u, yy, v, yy == ARENA_Y + 2 ? CHISEL : CUT);
                else if (yy == ARENA_Y) setKeep(u, yy, v, (Math.abs(u - rw.u()) <= 1 && Math.abs(v - rw.v()) <= 1) ? GOLD : CUT);
                else if (yy == ARENA_Y + 6) set(u, yy, v, SMOOTH);
                else setKeep(u, yy, v, AIR);
            }
        }
        set(rw.u(), ARENA_Y + 5, rw.v(), CHAIN);
        set(rw.u(), ARENA_Y + 4, rw.v(), LANTERN);
        // 闘技場 → 宝の間の口(塔の南の壁を抜ける。北向き)
        int du = rw.u(), v0 = rw.v() + 3, v1 = Math.max(v0, c[1] - ARENA_R + 1);
        for (int v = rw.v() + 3; v <= v1 + 1; v++) for (int s = -1; s <= 1; s++) {
            setKeep(du + s, ARENA_Y, v, CUT);
            for (int yy = ARENA_Y + 1; yy <= ARENA_Y + 4; yy++) setKeep(du + s, yy, v, AIR);
        }
        DOORS.add(new Door("reward_in", du, v1 + 1, du, rw.v() + 3, ARENA_Y));
    }

    /** 台座の南の柱廊(段と 4 本の柱と楣)。 */
    static void portico() {
        int v0 = PL_HZ + 1;
        for (int u = -6; u <= 6; u++) {
            for (int v = v0; v <= v0 + 6; v++) {
                set(u, 0, v, v == v0 + 6 ? CUT_SLAB : (Math.floorMod(u, 3) == 0 ? CUT : SMOOTH));
                for (int yy = 1; yy <= 7; yy++) if (!(Math.abs(u) <= 1 && yy <= 4)) set(u, yy, v, AIR);
                mark(u, 1, v);
            }
        }
        for (int s = -1; s <= 1; s += 2) for (int t = 0; t < 2; t++) {
            int u = s * (3 + t * 3), v = v0 + 4;
            for (int yy = 1; yy <= 6; yy++) set(u, yy, v, yy == 1 || yy == 6 ? CHISEL : (yy % 2 == 0 ? CUT : SMOOTH));
        }
        for (int u = -7; u <= 7; u++) for (int v = v0 + 3; v <= v0 + 5; v++) set(u, 7, v, Math.abs(u) % 3 == 0 ? CHISEL : CUT);
        for (int u = -6; u <= 6; u++) set(u, 8, v0 + 4, Math.abs(u) <= 1 ? CHISEL : CUT_SLAB);
    }

    // ---- 外の道

    /** 道の 1 本: 軸(高さ → 体の点)に沿って、角度 a0 から ±向きへ巻き上がり、y1 に着いたら角度 aEnd まで平らに。 */
    interface Axis {
        double[] at(int y);
    }

    static Axis bodyAxis(double bx, double bz, double byLow, double byHigh) {
        return y -> {
            // 世界の高さ y に来る体の点を探す(体の y を二分で)
            double lo = byLow, hi = byHigh;
            for (int t = 0; t < 30; t++) {
                double mid = (lo + hi) / 2;
                double[] w = toWorld(bx, mid, bz);
                if (w[1] - BELOW < y + 0.5) lo = mid;
                else hi = mid;
            }
            double[] w = toWorld(bx, (lo + hi) / 2, bz);
            return new double[] {w[0] - NX - 0.5, w[2] - NZ - 0.5};
        };
    }

    /** 軸から角度 a の向きに、高さ y で像の面の外の最初の空き(足場を置く半径)。部屋の中(印の所)は中身として数える。 */
    static double surfaceR(double[] c, double a, int y) {
        double ca = Math.cos(a), sa = Math.sin(a);
        boolean seen = false;
        for (double r = 1; r < 40; r += 0.5) {
            int u = (int) Math.floor(c[0] + ca * r + 0.5), v = (int) Math.floor(c[1] + sa * r + 0.5);
            boolean solid = false;
            for (int yy = y; yy <= y + 3; yy++) if (get(u, yy, v) != AIR || keep(u + NX, yy + BELOW, v + NZ)) solid = true;
            if (solid) seen = true;
            else if (seen) return r;
        }
        return 40;
    }

    /** 平らな渡り(幅 3、上を 4 空ける)。from から to まで(両端を含む)。返すのは to。 */
    static int[] bridge(int u0, int v0, int u1, int v1, int y) {
        int n = Math.max(Math.abs(u1 - u0), Math.abs(v1 - v0));
        for (int t = 0; t <= n; t++) {
            int u = u0 + (int) Math.round((u1 - u0) * (double) t / Math.max(n, 1)), v = v0 + (int) Math.round((v1 - v0) * (double) t / Math.max(n, 1));
            boolean alongU = Math.abs(u1 - u0) >= Math.abs(v1 - v0);
            for (int s = -1; s <= 1; s++) {
                int cu = u + (alongU ? 0 : s), cv = v + (alongU ? s : 0);
                if (!keep(cu + NX, y + BELOW, cv + NZ) || get(cu, y, cv) == AIR) setKeep(cu, y, cv, Math.floorMod(t, 3) == 0 ? CHISEL : CUT);
                for (int yy = y + 1; yy <= y + 4; yy++) if (!isFloor(cu, yy, cv)) setKeep(cu, yy, cv, AIR);
                if (get(cu, y - 1, cv) == AIR) set(cu, y - 1, cv, SS_STAIRS | (N << 8) | TOP);
            }
        }
        return new int[] {u1, v1};
    }

    /** 部屋の床・道の足場(上を空ける時に消さない)。 */
    static boolean isFloor(int u, int y, int v) {
        if (!keep(u + NX, y + BELOW, v + NZ)) return false;
        int m = get(u, y, v);
        return m != AIR;
    }

    /** 軸のまわりの体の広がり(窓の中の中身のセルの最小・最大)。{minU, maxU, minV, maxV}。部屋の中は中身として数える。 */
    static int[] extent(double[] c, int y0, int y1, int wu, int wv) {
        int cu = (int) Math.round(c[0]), cv = (int) Math.round(c[1]);
        int minU = cu, maxU = cu, minV = cv, maxV = cv;
        for (int y = y0; y <= y1; y++) for (int u = cu - wu; u <= cu + wu; u++) for (int v = cv - wv; v <= cv + wv; v++) {
            if (get(u, y, v) == AIR && !keep(u + NX, y + BELOW, v + NZ)) continue;
            if (isPath(u, y, v)) continue;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        return new int[] {minU, maxU, minV, maxV};
    }

    private static boolean[] pathCell;

    static boolean isPath(int u, int y, int v) {
        return pathCell != null && ok(u, y, v) && pathCell[gi(u, y, v)];
    }

    /** 足場を 1 つ置く(上を 3 空け、下が空いていれば持ち送り)。 */
    static void stepCell(String seg, int u, int y, int v, int m, int facing, boolean slide, int inward) {
        setKeep(u, y, v, m);
        pathCell[gi(u, y, v)] = true;
        for (int yy = y + 1; yy <= y + 3; yy++) if (!isFloor(u, yy, v)) setKeep(u, yy, v, AIR);
        if (get(u, y - 1, v) == AIR && !keep(u + NX, y - 1 + BELOW, v + NZ)) set(u, y - 1, v, SS_STAIRS | (inward << 8) | TOP);
        // 体までの隙間に持ち送りの板(足場の下の段を、体に当たるまで 3 つまで)
        int du = inward == E ? 1 : inward == W ? -1 : 0, dv = inward == S ? 1 : inward == N ? -1 : 0;
        for (int t = 1; t <= 3; t++) {
            int cu = u + du * t, cv = v + dv * t;
            if (get(cu, y - 1, cv) != AIR || keep(cu + NX, y - 1 + BELOW, cv + NZ)) break;
            set(cu, y - 1, cv, CUT_SLAB_TOP);
        }
        // 5 つごとに、下の中身まで細い柱(10 段まで)
        if (Math.floorMod(u * 7 + v * 13 + y * 3, 5) == 0) {
            for (int yy = y - 2; yy >= y - 11; yy--) {
                if (get(u, yy, v) != AIR || keep(u + NX, yy + BELOW, v + NZ)) {
                    if (yy < y - 2) for (int y2 = yy + 1; y2 <= y - 2; y2++) set(u, y2, v, SS_WALL);
                    break;
                }
            }
        }
        STEPS.add(new Step(u, y, v, facing, slide, seg));
    }

    /**
     * 四角い螺旋の道: 軸のまわりを、体の面から 1 離して幅 2 の石段で巻き上がる(直線の段と角の踊り場)。
     * cw = 上から見て時計回り(北の面を東へ → 東の面を南へ → …)。startA = 始めの面の上で進む向きの座標(Integer.MIN_VALUE なら角の先から)。
     * y1 に着いたら平らに進み、面 endSide の上で進む向きの座標が endAlong に来たら止める。
     * pattern: 's' 石段、'z' 砂の流れる石段、'f' 平ら、'g' 隙間(跳ぶ)。返すのは最後の足場の (u, y, v)。
     */
    static int[] spiral(String seg, Axis axis, int side, boolean cw, int startA, int y, int y1, int wu, int wv, String pattern, int endSide, int endAlong) {
        int n = 0;
        int a = startA;
        int[] last = null;
        int forcedIn = Integer.MIN_VALUE, forcedOut = 0;
        firstCell = null;
        for (int turn = 0; turn < 40; turn++) {
            int[] ext = extent(axis.at(y), y, y + 14, wu, wv);
            int next = cw ? (side + 1) & 3 : (side + 3) & 3;
            int inner = forcedIn != Integer.MIN_VALUE ? forcedIn : lineOf(side, ext, 1);
            int outer = forcedIn != Integer.MIN_VALUE ? forcedOut : lineOf(side, ext, 2);
            int cIn = lineOf(next, ext, 1), cOut = lineOf(next, ext, 2);
            int along = alongDir(side, cw);
            if (a == Integer.MIN_VALUE) a = lineOf(prevSide(side, cw), ext, 1) + along;
            int facing = facingOf(side, cw);
            int inward = opposite(side);
            for (; along > 0 ? a < cIn : a > cIn; a += along) {
                boolean climbing = y < y1;
                if (!climbing && side == endSide && (along > 0 ? a > endAlong : a < endAlong)) return last;
                char k = climbing ? pattern.charAt(n % pattern.length()) : 'f';
                n++;
                if (k == 's' || k == 'z') y++;
                if (k == 'g') continue;
                int m = (k == 's' || k == 'z') ? ((k == 'z' ? SMOOTH_STAIRS : SS_STAIRS) | (facing << 8)) : CUT;
                if (firstCell == null) firstCell = cell(side, a - along, inner, y - ((k == 's' || k == 'z') ? 1 : 0));
                for (int line : new int[] {inner, outer}) {
                    int[] p = cell(side, a, line, y);
                    stepCell(seg, p[0], y, p[2], m, facing, k == 'z', inward);
                }
                last = cell(side, a, inner, y);
            }
            if (y >= y1 && side == endSide) return last;
            // 角の踊り場(2 × 2)
            for (int line : new int[] {inner, outer}) for (int a2 : new int[] {cIn, cOut}) {
                int[] p = cell(side, a2, line, y);
                stepCell(seg, p[0], y, p[2], turn % 2 == 0 ? CHISEL : CUT, facing, false, inward);
            }
            last = cell(side, cIn, inner, y);
            // 次の面: 線は今の角の列に合わせ、進む向きの始めは今の面の内の列の 1 つ先
            a = inner + alongDir(next, cw);
            forcedIn = cIn;
            forcedOut = cOut;
            side = next;
        }
        return last;
    }

    static int prevSide(int side, boolean cw) {
        return cw ? (side + 3) & 3 : (side + 1) & 3;
    }

    /** 面の線: d = 1 は体に接する列、2 はその外。 */
    static int lineOf(int side, int[] ext, int d) {
        return switch (side) {
            case N -> ext[2] - d;
            case S -> ext[3] + d;
            case E -> ext[1] + d;
            default -> ext[0] - d;
        };
    }

    static int normalOut(int side) {
        return side;
    }

    /** 面の上で進む向き(座標の +1 / −1)。 */
    static int alongDir(int side, boolean cw) {
        int d = switch (side) {
            case N -> 1;      // 北の面を東へ
            case E -> 1;      // 東の面を南へ
            case S -> -1;     // 南の面を西へ
            default -> -1;    // 西の面を北へ
        };
        return cw ? d : -d;
    }

    static int facingOf(int side, boolean cw) {
        int f = switch (side) {
            case N -> E;
            case E -> S;
            case S -> W;
            default -> N;
        };
        return cw ? f : opposite(f);
    }

    static int alongStart(int side, boolean cw, int[] ext) {
        int prev = prevSide(side, cw);
        return lineOf(prev, ext, 1) + alongDir(side, cw) * 2;
    }

    /** 面の上の位置(進む向きの座標 a、面の線 line)のセル (u, y, v)。 */
    static int[] cell(int side, int a, int line, int y) {
        return (side == N || side == S) ? new int[] {a, y, line} : new int[] {line, y, a};
    }

    /**
     * まっすぐの段の一続き: 面 side の外を、進む向きの座標 a0 から a1 まで(両端を含む)。線は体の面から 1(+ shift)離す。
     * 返すのは最後の足場 (u, y, v)。
     */
    static int[] flight(String seg, int side, int a0, int a1, int y, int yMax, String pattern, int shift, double[] c, int depth) {
        int along = a1 >= a0 ? 1 : -1;
        int len = Math.abs(a1 - a0) + 1;
        // 面の線: 進む範囲と高さの範囲で、体の一番外
        int edge = (side == N || side == W) ? Integer.MAX_VALUE : Integer.MIN_VALUE;
        for (int a = Math.min(a0, a1); a <= Math.max(a0, a1); a++) for (int yy = y + 1; yy <= y + len + 4; yy++) {
            for (int dd = 0; dd <= depth; dd++) {
                int u, v;
                if (side == N || side == S) {
                    u = a;
                    v = (int) Math.round(c[1]) + (side == N ? -dd : dd);
                } else {
                    v = a;
                    u = (int) Math.round(c[0]) + (side == W ? -dd : dd);
                }
                if ((get(u, yy, v) != AIR || keep(u + NX, yy + BELOW, v + NZ)) && !isPath(u, yy, v)) {
                    int w = (side == N || side == S) ? v : u;
                    edge = (side == N || side == W) ? Math.min(edge, w) : Math.max(edge, w);
                }
            }
        }
        int out = (side == N || side == W) ? -1 : 1;
        int inner = edge + out * (1 + shift), outer = inner + out;
        int facing = (side == N || side == S) ? (along > 0 ? E : W) : (along > 0 ? S : N);
        int n = 0;
        int[] last = null;
        firstCell = cell(side, a0, inner, y);
        for (int a = a0; along > 0 ? a <= a1 : a >= a1; a += along) {
            char k = y < yMax ? pattern.charAt(n++ % pattern.length()) : 'f';
            if (k == 's' || k == 'z') y++;
            if (k == 'g') {
                last = cell(side, a, inner, y);
                continue;
            }
            int m = (k == 's' || k == 'z') ? ((k == 'z' ? SMOOTH_STAIRS : SS_STAIRS) | (facing << 8)) : CUT;
            for (int line : new int[] {inner, outer}) {
                int[] p = cell(side, a, line, y);
                stepCell(seg, p[0], y, p[2], m, facing, k == 'z', opposite(side));
            }
            last = cell(side, a, inner, y);
        }
        return last;
    }

    /** 最後に作った一続きの最初の足場の列(u, y = 始めの高さ, v)。 */
    static int[] firstCell;

    /** 踊り場(四角、上を 4 空ける)。 */
    static void landing(String seg, int u0, int v0, int u1, int v1, int y) {
        for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++)
            stepCell(seg, u, y, v, Math.floorMod(u + v, 2) == 0 ? CHISEL : CUT, N, false, N);
    }

    /**
     * 体の中の四角い螺旋階段の竪穴(中心 (cu, cv)。床 y0 から y1 まで)。真ん中は 3 × 3 の親柱(灯りを埋める)、段は外の 1 列(16 段で 1 周)を
     * (cu + 1, cv + 2) から反時計回りに上がる。入口と出口は南の真ん中 (cu, cv + 2)。外へ出そうな壁は銅の格子窓。
     */
    static void shaft(int cu, int cv, int y0, int y1) {
        int[][] ring = new int[16][];
        int n = 0;
        // 南の列の東 → 東の列を北へ → 北の列を西へ → 西の列を南へ → 南の列を東へ
        for (int du = 1; du <= 2; du++) ring[n++] = new int[] {cu + du, cv + 2};
        for (int dv = 1; dv >= -2; dv--) ring[n++] = new int[] {cu + 2, cv + dv};
        for (int du = 1; du >= -2; du--) ring[n++] = new int[] {cu + du, cv - 2};
        for (int dv = -1; dv <= 2; dv++) ring[n++] = new int[] {cu - 2, cv + dv};
        for (int du = -1; du <= 0; du++) ring[n++] = new int[] {cu + du, cv + 2};
        int steps = y1 - y0;
        for (int y = y0; y <= y1 + 4; y++) for (int u = cu - 3; u <= cu + 3; u++) for (int v = cv - 3; v <= cv + 3; v++) {
            int c = Math.max(Math.abs(u - cu), Math.abs(v - cv));
            if (c == 3) {
                if (keep(u + NX, y + BELOW, v + NZ)) continue;
                boolean exposed = get(u, y, v) == AIR;
                set(u, y, v, exposed ? CU_GRATE : (Math.floorMod(y, 4) == 0 ? CHISEL : CUT));
            } else if (c <= 1) {
                set(u, y, v, (u == cu && v == cv && Math.floorMod(y - y0, 6) == 3) ? GLOW : (c == 0 ? CUT : (Math.floorMod(y, 4) == 0 ? CHISEL : SMOOTH)));
            } else if (y == y0) {
                setKeep(u, y, v, CUT);
            } else if (y == y1 + 4) {
                set(u, y, v, SMOOTH);
            } else {
                setKeep(u, y, v, AIR);
            }
        }
        for (int i = 0; i < steps; i++) {
            int[] p = ring[i % 16], q = ring[(i + 1) % 16];
            int y = y0 + 1 + i;
            setKeep(p[0], y, p[1], SS_STAIRS | (dir(q[0] - p[0], q[1] - p[1]) << 8));
            pathCell[gi(p[0], y, p[1])] = true;
        }
        // 上の踊り場(最後の 3 段の上は空ける)
        for (int i = 0; i < 16; i++) {
            boolean over = false;
            for (int t = steps - 4; t < steps; t++) if (t >= 0 && t % 16 == i) over = true;
            if (!over) setKeep(ring[i][0], y1, ring[i][1], CUT);
        }
    }

    /** 道を全部。 */
    static void paths() {
        pathCell = new boolean[G.length];
        // 東の口の外 → 台座の東の大階段(北へ 8 段)→ 台座の上
        for (int t = 0; t < 8; t++) {
            int v = -2 - t;
            for (int u = PL_HX + 1; u <= PL_HX + 3; u++) {
                setKeep(u, t + 1, v, SS_STAIRS | (N << 8));
                for (int yy = t + 2; yy <= t + 5; yy++) setKeep(u, yy, v, AIR);
                for (int yy = 0; yy <= t; yy++) if (get(u, yy, v) == AIR) set(u, yy, v, CUT);
            }
        }
        for (int u = PL_HX + 1; u <= PL_HX + 3; u++) for (int v = -2; v <= 1; v++) setKeep(u, 0, v, CUT);
        CHECKPOINTS.add(new Checkpoint("hall_out", PL_HX + 2, 1, 0));
        // A + B: 東の脚を四角い螺旋で(北の面を西へ → 西 → 南 → 東 …)腰の高さまで。途中の膝の高さに踊り場
        Axis legE = bodyAxis(LEG_X + 0.3, 0, -2, 62);
        int[] a = spiral("a", legE, N, false, 20, PLINTH_H - 1, 37, 7, 10, "sssssssfgfsssssss", N, 14);
        bridge(PL_HX + 1, -10, firstCell[0], firstCell[2], PLINTH_H - 1);
        CHECKPOINTS.add(new Checkpoint("knee", a[0], a[1] + 1, a[2]));
        Room pelvis = room("pelvis");
        int[] b = spiral("b", legE, N, false, a[0] - 1, a[1], PELVIS_Y, 7, 10, "sszzzzssssfgfs", S, pelvis.u() + 4);
        bridge(a[0], a[2], firstCell[0], firstCell[2], a[1]);
        int[] pin = door("pelvis_in", pelvis, S, 4, PELVIS_Y);
        bridge(b[0], b[2], pin[0], pin[1], PELVIS_Y);
        // C: 腰の間の北の口 → 背中をつづら折り(西へ → 東へ)→ 胸の間の北の口
        int[] pout = door("pelvis_out", pelvis, N, -3, PELVIS_Y);
        Axis torso = bodyAxis(0, 0, 40, 104);
        double[] tc = torso.at(64);
        int[] c1 = flight("c", N, pout[0], pout[0] - 9, PELVIS_Y, PELVIS_Y + 9, "sssszzzss", 0, tc, 14);
        bridge(pout[0], pout[1], firstCell[0], firstCell[2], PELVIS_Y);
        landing("c", c1[0] - 2, c1[2] - 3, c1[0] - 1, c1[2] + 0, c1[1]);
        int[] c2 = flight("c", N, c1[0] - 1, c1[0] + 12, c1[1], CHEST_Y, "sszfgfzsss", 2, torso.at(72), 14);
        landing("c", c1[0] - 2, Math.min(c1[2], firstCell[2]) - 1, c1[0] - 1, Math.max(c1[2], firstCell[2]) + 1, c1[1]);
        Room chest = room("chest");
        int[] cin = door("chest_in", chest, N, Math.max(-chest.hw() + 2, Math.min(0, c2[0] - chest.u())), CHEST_Y);
        bridge(c2[0], c2[2], cin[0], cin[1], CHEST_Y);
        CHECKPOINTS.add(new Checkpoint("chest_in", cin[0], CHEST_Y + 1, cin[1]));
        // D: 胸の間の北の口(東寄り)→ 背中の中の螺旋階段 → 頭の間の北の口
        Room head = room("head");
        int scu = head.u(), scv = chest.v() - chest.hd() - 4;   // 竪穴の南の真ん中 = (scu, scv + 2)
        shaft(scu, scv, CHEST_Y, HEAD_Y);
        for (int v = chest.v() - chest.hd() - 1; v >= scv + 3; v--) for (int s2 = -1; s2 <= 1; s2++) {
            setKeep(scu + s2, CHEST_Y, v, CUT);
            for (int yy = CHEST_Y + 1; yy <= CHEST_Y + 4; yy++) setKeep(scu + s2, yy, v, AIR);
        }
        DOORS.add(new Door("chest_out", scu, chest.v() - chest.hd() - 1, scu, scv + 2, CHEST_Y));
        for (int v = head.v() - head.hd() - 1; v >= scv + 3; v--) for (int s2 = -1; s2 <= 1; s2++) {
            setKeep(scu + s2, HEAD_Y, v, CUT);
            for (int yy = HEAD_Y + 1; yy <= HEAD_Y + 4; yy++) setKeep(scu + s2, yy, v, AIR);
        }
        DOORS.add(new Door("head_in", scu, scv + 2, scu, head.v() - head.hd() - 1, HEAD_Y));
        // E: 頭の間の東の口 → 冠を四角い螺旋で → 前(南)の闘技場の門
        int[] hout = door("head_out", head, E, 0, HEAD_Y);
        CHECKPOINTS.add(new Checkpoint("head_out", hout[0], HEAD_Y + 1, hout[1]));
        Axis crownAx = bodyAxis(0, 0.8, 92, 125);
        Room arena = room("boss");
        int[] e = spiral("e", crownAx, E, true, hout[1] + 1, HEAD_Y, ARENA_Y, 13, 13, "sssssfgfsss", S, arena.u());
        bridge(hout[0], hout[1], firstCell[0], firstCell[2], HEAD_Y);
        // 門: 南の胸壁を抜いて外の足場から闘技場へ
        int gu = arena.u(), gv0 = arena.v() + ARENA_R - 1;
        int gv1 = Math.max(gv0 + 2, e[2]);
        for (int v = gv0; v <= gv1; v++) for (int s2 = -1; s2 <= 1; s2++) {
            setKeep(gu + s2, ARENA_Y, v, CUT);
            for (int yy = ARENA_Y + 1; yy <= ARENA_Y + 4; yy++) setKeep(gu + s2, yy, v, AIR);
        }
        bridge(e[0], e[2], gu, gv1, ARENA_Y);
        DOORS.add(new Door("boss_in", gu, gv1, gu, gv0, ARENA_Y));
        // 冠の上(闘技場)の踊り場: 主に外へ飛ばされて落ちても冠の上へ戻す(ColossusClimb。闘技場の円の中にいる間は覚える。いつも最後の踊り場)
        CHECKPOINTS.add(new Checkpoint("arena", arena.u(), ARENA_Y + 1, arena.v() + 3));
    }

    static Room room(String id) {
        for (Room r : ROOMS) if (r.id().equals(id)) return r;
        throw new IllegalStateException(id);
    }
}
