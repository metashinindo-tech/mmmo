package com.mmmo.world;

/**
 * カルム荒野の「倒れかけた巨像」の形(純関数。マインクラフトのクラスを使わない: 道具からも絵にできる)。上へ登るダンジョンの 1 つ目(docs/notes/p4-climb.md)。
 * <p>
 * 古い王の戦士の像。台座の上に立ち、左手(東)は地に突いた青銅の大剣の柄に置き、右腕(西)は肘から折れて砂の上に落ちている。
 * 台座の東の半分が沈んで、像は東へ 11°・南へ 4° 傾いている。肌は砂岩、鎧(脛当て・膝当て・腰の垂れ・胸当て・肩当て・籠手)と冠は緑青の銅、
 * 肩から腰へ赤い襷(たすき)。頭は髭を編んだ王の顔、冠は上が平らに開いた器の形で、その上が主の闘技場、背の光輪の中が宝の間。
 * <p>
 * 座標: 格子の (i, j, k) = (東 + NX, 高さ(BASE からの段), 南 + NZ)。体の座標 (bx, by, bz) は台座の上の真ん中が原点、傾ける前(東が +x、上が +y、南が +z)。
 * 格子の値は材の番号(下位 8 ビット)・向き(ビット 8〜9: 0 北 1 東 2 南 3 西)・上半分(ビット 10)。材の番号は {@link #M_NAMES} の順。
 */
public final class ColossusShape {

    // ---- 格子の大きさ
    public static final int NX = 60, NZ = 52, NY = 150;
    public static final int SX = NX * 2 + 1, SZ = NZ * 2 + 1;
    /** 格子の j = 0 の高さは地面 G − BELOW。台座は地面から PLINTH_H 段。 */
    public static final int BELOW = 8, PLINTH_H = 9;
    /** 台座の上の面(像の足の下)の格子の j。 */
    public static final int TOP_J = BELOW + PLINTH_H - 1;
    /** 台座の半分の幅(東西)・奥行き(南北)。 */
    public static final int PL_HX = 25, PL_HZ = 18;
    /** 傾き(東へ・南へ。度)。 */
    public static final double LEAN_E = 11, LEAN_S = 4;

    // ---- 材
    public static final String[] M_NAMES = {
            "air", "sandstone", "smooth_sandstone", "cut_sandstone", "chiseled_sandstone", "sand", "smooth_sandstone_slab", "sandstone_stairs",
            "oxidized_copper", "oxidized_cut_copper", "oxidized_chiseled_copper", "waxed_weathered_copper", "waxed_weathered_cut_copper", "oxidized_copper_grate",
            "red_terracotta", "orange_terracotta", "terracotta", "yellow_terracotta", "shroomlight", "spruce_planks", "spruce_fence", "chain", "lantern",
            "smooth_sandstone_stairs", "cut_sandstone_slab", "red_sand", "dead_bush", "raw_gold_block", "cut_sandstone_slab_top", "brown_terracotta",
            "smooth_sandstone_slab_top", "sandstone_wall", "decorated_pot", "bone_block", "spruce_slab", "spruce_stairs", "ladder", "white_wool",
            "red_wool", "gold_block", "smooth_red_sandstone", "cut_red_sandstone", "chiseled_red_sandstone", "red_sandstone", "barrel", "hay_block",
            "oxidized_cut_copper_stairs", "oxidized_cut_copper_slab", "polished_granite", "coarse_dirt", "packed_mud", "mud_bricks", "mud_brick_stairs"};
    public static final byte AIR = 0, SS = 1, SMOOTH = 2, CUT = 3, CHISEL = 4, SAND = 5, SLAB = 6, SS_STAIRS = 7, CU = 8, CU_CUT = 9, CU_CHISEL = 10,
            CU_W = 11, CU_W_CUT = 12, CU_GRATE = 13, RED_T = 14, ORANGE_T = 15, TERRA = 16, YELLOW_T = 17, GLOW = 18, PLANKS = 19, FENCE = 20, CHAIN = 21,
            LANTERN = 22, SMOOTH_STAIRS = 23, CUT_SLAB = 24, RED_SAND = 25, DEAD_BUSH = 26, RAW_GOLD = 27, CUT_SLAB_TOP = 28, BROWN_T = 29, SLAB_TOP = 30,
            SS_WALL = 31, POT = 32, BONE = 33, SPRUCE_SLAB = 34, SPRUCE_STAIRS = 35, LADDER = 36, WHITE_WOOL = 37, RED_WOOL = 38, GOLD = 39,
            RSMOOTH = 40, RCUT = 41, RCHISEL = 42, RSS = 43, BARREL = 44, HAY = 45, CU_STAIRS = 46, CU_SLAB = 47, GRANITE = 48, COARSE = 49, MUD = 50,
            MUD_BRICK = 51, MUD_STAIRS = 52;
    public static final int N = 0, E = 1, S = 2, W = 3, TOP = 1 << 10;

    // ---- 部位の種類(見える面の材を決める)
    static final int K_SKIN = 0, K_ARMOR = 1, K_CLOTH = 2, K_BEARD = 3, K_CROWN = 4, K_BLADE = 5, K_GUARD = 6, K_GLOW = 7, K_PLEAT = 8, K_BASE = 9;

    private static volatile short[] grid;

    private ColossusShape() {}

    public static short[] grid() {
        short[] g = grid;
        if (g == null) {
            synchronized (ColossusShape.class) {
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

    /** 格子の値(外は空気)。u = 東、y = 地面からの高さ(地面の段 = 0)、v = 南。 */
    public static short at(int u, int y, int v) {
        int i = u + NX, j = y + BELOW, k = v + NZ;
        return in(i, j, k) ? grid()[idx(i, j, k)] : 0;
    }

    // ---- 体の座標と世界(格子)の座標

    private static final double CE = Math.cos(Math.toRadians(LEAN_E)), SE = Math.sin(Math.toRadians(LEAN_E)),
            CS = Math.cos(Math.toRadians(LEAN_S)), SS_ = Math.sin(Math.toRadians(LEAN_S));
    /** 体の原点の格子の高さ(台座の上の面の上)。 */
    static final double OY = TOP_J + 1;

    /** 体 → 格子(i, j, k の実数。ブロックの真ん中は +0.5)。 */
    public static double[] toWorld(double bx, double by, double bz) {
        // 南へ傾ける(x 軸まわり)→ 東へ傾ける(z 軸まわり)
        double y1 = by * CS - bz * SS_, z1 = by * SS_ + bz * CS;
        double x2 = bx * CE + y1 * SE, y2 = -bx * SE + y1 * CE;
        return new double[] {x2 + NX + 0.5, y2 + OY, z1 + NZ + 0.5};
    }

    /** 格子 → 体。 */
    static void toBody(double wi, double wj, double wk, double[] out) {
        double x2 = wi - NX - 0.5, y2 = wj - OY, z1 = wk - NZ - 0.5;
        double bx = x2 * CE - y2 * SE, y1 = x2 * SE + y2 * CE;
        double by = y1 * CS + z1 * SS_, bz = -y1 * SS_ + z1 * CS;
        out[0] = bx;
        out[1] = by;
        out[2] = bz;
    }

    // ---- 形の部品(符号付き距離。負 = 中)

    static double capsule(double px, double py, double pz, double ax, double ay, double az, double bx, double by, double bz, double ra, double rb) {
        double abx = bx - ax, aby = by - ay, abz = bz - az;
        double t = ((px - ax) * abx + (py - ay) * aby + (pz - az) * abz) / (abx * abx + aby * aby + abz * abz);
        t = Math.max(0, Math.min(1, t));
        double dx = px - ax - abx * t, dy = py - ay - aby * t, dz = pz - az - abz * t;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) - (ra + (rb - ra) * t);
    }

    static double sphere(double px, double py, double pz, double cx, double cy, double cz, double r) {
        double dx = px - cx, dy = py - cy, dz = pz - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) - r;
    }

    static double ellipsoid(double px, double py, double pz, double cx, double cy, double cz, double rx, double ry, double rz) {
        double dx = (px - cx) / rx, dy = (py - cy) / ry, dz = (pz - cz) / rz;
        double k = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return (k - 1) * Math.min(rx, Math.min(ry, rz));
    }

    static double box(double px, double py, double pz, double cx, double cy, double cz, double hx, double hy, double hz, double r) {
        double qx = Math.abs(px - cx) - hx + r, qy = Math.abs(py - cy) - hy + r, qz = Math.abs(pz - cz) - hz + r;
        double ox = Math.max(qx, 0), oy = Math.max(qy, 0), oz = Math.max(qz, 0);
        return Math.sqrt(ox * ox + oy * oy + oz * oz) + Math.min(Math.max(qx, Math.max(qy, qz)), 0) - r;
    }

    // ---- 揺らぎ(3 次元の値の揺らぎ)

    static double hash3(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    static double noise3(double x, double y, double z, int seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double fx = x - x0, fy = y - y0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double v = 0;
        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int c = 0; c < 2; c++) {
            double w = (a == 0 ? 1 - fx : fx) * (b == 0 ? 1 - fy : fy) * (c == 0 ? 1 - fz : fz);
            v += w * hash3(x0 + a, y0 + b, z0 + c, seed);
        }
        return v;
    }

    // ---- 体の寸法(体の座標)

    /** 脚の x・足首・膝・股の付け根の高さ(東の脚。西は x を逆に)。 */
    static final double LEG_X = 9.5, ANKLE_Y = 6, KNEE_Y = 32, HIP_Y = 56;
    /** 胴: 腰・腹・胸・肩・頭の中心の高さと肩の x。 */
    static final double PELVIS_Y = 58, WAIST_Y = 66, CHEST_Y = 76.5, SHOULDER_X = 17.5, SHOULDER_Y = 83, HEAD_Y = 98;
    /** 冠: 額の帯・上の面(闘技場の床)の高さ、筒の半径。背の塔(宝の間)の範囲。 */
    public static final double CROWN_BAND_Y = 103.2, CROWN_TOP_Y = 111, CROWN_R = 11.2;
    static final double SHRINE_HX = 4.5, SHRINE_Z0 = -11.8, SHRINE_Z1 = -4.6, SHRINE_TOP = 119;

    /**
     * 体の点の符号付き距離と見える面の種類。out[0] = 距離、out[1] = 種類(中にある部品のうち、面に一番近い物)。
     * 呼ぶ前に out[2] = 1e9、out[3] = −1e9、out[4] = −1。
     */
    static void body(double x, double y, double z, double[] out) {
        double ax = Math.abs(x);
        double d;
        // 足(甲・指・足首)
        d = box(ax, y, z, LEG_X, 2.5, 4.2, 4.9, 2.6, 8.4, 2.0);
        for (int t = 0; t < 4; t++) d = Math.min(d, capsule(ax, y, z, LEG_X - 3.2 + t * 2.1, 1.5, 10.6, LEG_X - 3.4 + t * 2.2, 1.1, 13.2, 1.3, 1.05));
        d = Math.min(d, sphere(ax, y, z, LEG_X, ANKLE_Y, 0, 4.9));
        // 脛・ふくらはぎ・膝・腿
        d = Math.min(d, capsule(ax, y, z, LEG_X, ANKLE_Y, 0, LEG_X + 0.3, KNEE_Y - 1, 0, 5.0, 6.2));
        d = Math.min(d, ellipsoid(ax, y, z, LEG_X, 20, -2.3, 5.0, 8.4, 4.6));
        d = Math.min(d, sphere(ax, y, z, LEG_X + 0.3, KNEE_Y, 0.4, 7.0));
        d = Math.min(d, capsule(ax, y, z, LEG_X + 0.3, KNEE_Y, 0, LEG_X - 0.9, HIP_Y, 0, 7.2, 8.8));
        // 胴
        d = Math.min(d, box(x, y, z, 0, PELVIS_Y, 0, 15.2, 6.5, 9.2, 4.2));
        d = Math.min(d, box(x, y, z, 0, WAIST_Y, 0.4, 12.6, 5.2, 8.2, 4.2));
        double chestHx = 14 + Math.max(0, Math.min(1, (y - 70) / 10)) * 2.6;
        d = Math.min(d, box(x, y, z, 0, CHEST_Y, 0, chestHx, 8, 9.4, 4.8));
        d = Math.min(d, ellipsoid(ax, y, z, 6.6, 78, 5.8, 7.6, 5.6, 4.2));
        d = Math.min(d, sphere(ax, y, z, SHOULDER_X, SHOULDER_Y, 0, 7.2));
        // 首・頭・顎・鼻・小鼻・眉・頬骨・耳
        d = Math.min(d, capsule(x, y, z, 0, 83, 0, 0, 91, 0.6, 4.8, 4.3));
        d = Math.min(d, ellipsoid(x, y, z, 0, HEAD_Y, 1.2, 7.4, 9.0, 8.0));
        d = Math.min(d, box(x, y, z, 0, 93, 2.8, 5.6, 3.0, 5.4, 2.5));
        d = Math.min(d, capsule(x, y, z, 0, 100.6, 8.8, 0, 96.6, 10.8, 1.15, 1.9));
        d = Math.min(d, ellipsoid(ax, y, z, 1.6, 96.8, 9.8, 1.2, 0.9, 0.9));
        d = Math.min(d, capsule(x, y, z, -5.4, 101.7, 7.7, 5.4, 101.7, 7.7, 1.3, 1.3));
        d = Math.min(d, ellipsoid(ax, y, z, 4.2, 98.2, 7.0, 2.4, 1.6, 1.6));
        d = Math.min(d, ellipsoid(ax, y, z, 7.5, 99, 1, 1.1, 2.4, 1.6));
        // 目の窪みと口の溝(彫る)
        d = Math.max(d, -sphere(ax, y, z, 3.0, 99.6, 9.1, 1.7));
        d = Math.max(d, -box(x, y, z, 0, 94.4, 8.4, 2.3, 0.4, 1.2, 0.2));
        // 腕: 東(左手)は大剣の柄に手を置く、西(右手)は肘の上で折れている
        if (x > 0) {
            d = Math.min(d, capsule(x, y, z, SHOULDER_X + 1.2, SHOULDER_Y - 1, 0, 21.5, 63, 3, 5.6, 5.0));
            d = Math.min(d, sphere(x, y, z, 21.5, 63, 3, 5.0));
            d = Math.min(d, capsule(x, y, z, 21.5, 63, 3, 20.5, 47, 12.5, 4.6, 4.0));
            d = Math.min(d, box(x, y, z, 20.5, 44.2, 14, 3.8, 3.0, 3.8, 1.6));
            for (int t = 0; t < 4; t++) d = Math.min(d, capsule(x, y, z, 18.0 + t * 1.7, 42.6, 16.6, 17.8 + t * 1.7, 40.4, 16.2, 1.05, 0.95));
        } else {
            double arm = capsule(x, y, z, -SHOULDER_X - 1.2, SHOULDER_Y - 1, 0, -22, 63, -1, 5.6, 5.0);
            double cut = 68.5 + 2.4 * (noise3(x * 0.7, 0, z * 0.7, 71) - 0.5) * 2;
            if (y < cut) arm = Math.max(arm, cut - y);
            d = Math.min(d, arm);
        }
        trackKind(d, K_SKIN, out);
        // 脛当て(前の 2/3)
        double a = capsule(ax, y, z, LEG_X, ANKLE_Y + 2.5, 0, LEG_X + 0.3, KNEE_Y - 3.5, 0, 5.9, 7.0);
        if (z < -2.2) a = Math.max(a, -2.2 - z + 0.01);
        trackKind(a, K_ARMOR, out);
        // 膝当て
        trackKind(Math.min(sphere(ax, y, z, LEG_X + 0.3, KNEE_Y + 0.6, 4.6, 4.2),
                capsule(ax, y, z, LEG_X + 0.3, KNEE_Y + 4.2, 5.6, LEG_X + 0.3, KNEE_Y - 3.2, 6.4, 1.9, 1.3)), K_ARMOR, out);
        // 腰の垂れ(石の襞。先に銅の飾り)
        trackKind(pteruges(x, y, z), K_PLEAT, out);
        // 帯
        trackKind(box(x, y, z, 0, 62, 0.3, 13.8, 1.8, 9.2, 2.8), K_ARMOR, out);
        // 胸当て(胸の前だけ)
        double cuir = Math.min(box(x, y, z, 0, 76, 1.0, 14.8, 6.4, 9.6, 4.8), ellipsoid(ax, y, z, 6.6, 78, 6.3, 7.8, 5.6, 4.2));
        cuir = Math.max(cuir, 1.0 - z);
        cuir = Math.max(cuir, y - 83.2);
        cuir = Math.max(cuir, 69.2 - y);
        trackKind(cuir, K_ARMOR, out);
        // 肩当て(3 枚)
        for (int t = 0; t < 3; t++) {
            if (x < 0 && t == 2) continue;      // 折れた側は 1 枚落ちている
            double sp = sphere(ax, y, z, SHOULDER_X + 0.8 + t * 0.5, SHOULDER_Y + 2.0 - t * 2.6, 0, 8.3 - t * 0.3);
            sp = Math.max(sp, (SHOULDER_Y - 2.0 - t * 2.6) - y);
            sp = Math.max(sp, 10.5 - ax);
            trackKind(sp, K_ARMOR, out);
        }
        // 籠手(東の前腕)
        if (x > 0) trackKind(capsule(x, y, z, 21.3, 60.5, 4.4, 20.7, 49.5, 11.2, 5.3, 4.7), K_ARMOR, out);
        // 襷
        trackKind(sash(x, y, z), K_CLOTH, out);
        // 目(窪みの奥で光る)
        trackKind(Math.max(sphere(ax, y, z, 3.0, 99.6, 8.0, 1.15), -0.01), K_GLOW, out);
        // 口髭・顎髭(顎の塊と編んだ 3 本)・後ろ髪
        double beard = Math.min(capsule(x, y, z, 0, 95.6, 9.4, 4.4, 94.0, 8.0, 1.0, 0.8), capsule(x, y, z, 0, 95.6, 9.4, -4.4, 94.0, 8.0, 1.0, 0.8));
        beard = Math.min(beard, ellipsoid(x, y, z, 0, 90.6, 6.4, 5.6, 4.0, 3.8));
        for (int t = -1; t <= 1; t++) beard = Math.min(beard, capsule(x, y, z, t * 2.6, 89.0, 8.0, t * 3.0, 81.5, 10.4, 1.75, 1.3));
        trackKind(beard, K_BEARD, out);
        double hair = ellipsoid(x, y, z, 0, 99.5, -2.4, 8.0, 8.8, 7.2);
        for (int t = -1; t <= 1; t++) hair = Math.min(hair, capsule(x, y, z, t * 4.4, 95, -6.8, t * 5.4, 77, -11.0, 2.5, 1.9));
        if (z > 1.5 && y < 104) hair = Math.max(hair, z - 1.5);
        trackKind(hair, K_BEARD, out);
        // 冠・大剣
        trackKind(crown(x, y, z), K_CROWN, out);
        trackKind(blade(x, y, z), K_BLADE, out);
        double guard = Math.min(box(x, y, z, 20.5, 36.6, 15.4, 7.6, 1.2, 1.5, 0.7),
                Math.min(sphere(x, y, z, 20.5, 41.2, 15.4, 2.3), capsule(x, y, z, 20.5, 37, 15.4, 20.5, 40.4, 15.4, 1.4, 1.4)));
        guard = Math.min(guard, Math.min(sphere(x, y, z, 12.9, 37.5, 15.4, 1.5), sphere(x, y, z, 28.1, 37.5, 15.4, 1.5)));
        trackKind(guard, K_GUARD, out);
        out[0] = out[2];
        out[1] = out[4] >= 0 ? out[4] : K_SKIN;
    }

    // out[2] = 全部の最小、out[3] = 中にある物で面に一番近い距離、out[4] = その種類
    private static void trackKind(double a, int kind, double[] out) {
        if (a < out[2]) out[2] = a;
        if (a < 0 && a > out[3]) {
            out[3] = a;
            out[4] = kind;
        }
    }

    /** 腰の垂れ: 腰の楕円の周りに幅 2 の石の襞を 1 つおきに。下へ行くほど少し開き、前と後ろが長い。 */
    static double pteruges(double x, double y, double z) {
        if (y > 61.5 || y < 44) return 9;
        double open = (61.5 - y) * 0.07;
        double rx = 16.4 + open, rz = 10.4 + open;
        double ang = Math.atan2(z / rz, x / rx);
        double r = Math.sqrt((x / rx) * (x / rx) + (z / rz) * (z / rz));
        double radial = (r - 1) * Math.min(rx, rz);
        double per = ang * (rx + rz) / 2;
        double m = ((per % 3.0) + 3.0) % 3.0;
        if (m > 2.05) return 9;
        double low = 44 + Math.abs(Math.cos(ang)) * 5;
        if (y < low) return 9;
        return Math.abs(radial) - 0.6;
    }

    /** 襷: 右肩(西)の上から左(東)の腰へ斜めに、胴の前と背中を一周する帯(幅 4、厚み 1 出る)。 */
    static double sash(double x, double y, double z) {
        double nx = 26, ny = 27;
        double len = Math.sqrt(nx * nx + ny * ny);
        double off = ((x + 14) * nx + (y - 86) * ny) / len;
        if (Math.abs(off) > 2.2) return 9;
        double torso = Math.min(box(x, y, z, 0, WAIST_Y, 0.4, 12.6, 5.2, 8.2, 4.2), box(x, y, z, 0, CHEST_Y, 0, 16.2, 8, 9.4, 4.8));
        torso = Math.min(torso, Math.min(box(x, y, z, 0, PELVIS_Y, 0, 15.2, 6.5, 9.2, 4.2), ellipsoid(Math.abs(x), y, z, 6.6, 78, 5.8, 7.6, 5.6, 4.2)));
        return Math.max(torso - 1.25, -torso - 0.2);
    }

    /**
     * 冠: 城壁の冠(街の守り神の冠の形)。額の帯から短く開いて、縦の壁の筒になる。壁には 8 つの半円の塔の膨らみと門の浮き彫り、上に胸壁。
     * 筒の上の面が主の闘技場、背(北)の塔が宝の間。
     */
    static double crown(double x, double y, double z) {
        double zc = z - 0.8;
        double r = Math.sqrt(x * x + zc * zc);
        double ang = Math.atan2(zc, x);
        // 筒の半径(帯の上で短く開く)
        double rr = y < CROWN_BAND_Y + 1.5 ? 8.4 : 8.4 + (CROWN_R - 8.4) * Math.min(1, (y - CROWN_BAND_Y - 1.5) / 2.5);
        double wall = 9;
        if (y >= CROWN_BAND_Y - 0.5 && y <= CROWN_TOP_Y + 0.5) wall = r - rr;
        // 8 つの塔の膨らみ(壁より 1.3 外。上は壁より 1 段高い)
        double towers = 9;
        for (int i = 0; i < 8; i++) {
            double aa = i * Math.PI / 4 + Math.PI / 8;
            double tx = Math.cos(aa) * (CROWN_R - 0.2), tz = Math.sin(aa) * (CROWN_R - 0.2);
            double t = Math.sqrt((x - tx) * (x - tx) + (zc - tz) * (zc - tz)) - 1.9;
            t = Math.max(t, Math.max(CROWN_BAND_Y + 3 - y, y - (CROWN_TOP_Y + 2.5)));
            towers = Math.min(towers, t);
        }
        // 胸壁(縁に 1 段、凹凸)
        double merlon = (Math.floor((ang + Math.PI) / (Math.PI * 2) * 32) % 2 == 0) ? 1.5 : 0.5;
        double para = Math.max(Math.abs(r - (CROWN_R - 0.5)) - 0.6, Math.max(CROWN_TOP_Y + 0.5 - y, y - (CROWN_TOP_Y + 0.5 + merlon)));
        double shrine = box(x, y, z, 0, (CROWN_TOP_Y + SHRINE_TOP) / 2, (SHRINE_Z0 + SHRINE_Z1) / 2, SHRINE_HX, (SHRINE_TOP - CROWN_TOP_Y) / 2,
                (SHRINE_Z1 - SHRINE_Z0) / 2, 0.6);
        double sm = (Math.floor((x + 20) / 1.0) % 2 == 0) ? 1.2 : 0.2;
        shrine = Math.min(shrine, Math.max(box(x, y, z, 0, SHRINE_TOP + 0.6, (SHRINE_Z0 + SHRINE_Z1) / 2, SHRINE_HX + 0.6, 0.6 + sm * 0.5,
                (SHRINE_Z1 - SHRINE_Z0) / 2 + 0.6, 0.1), -9));
        return Math.min(Math.min(wall, towers), Math.min(para, shrine));
    }

    /** 大剣の刃(柄の下から台座の中へ。先へ細る)。 */
    static double blade(double x, double y, double z) {
        if (y > 35.6 || y < -12) return 9;
        double k = (35.6 - y) / 47.6;
        double hw = 3.0 - 1.5 * k;
        double ridge = 0.95 - 0.3 * Math.abs(x - 20.5) / Math.max(hw, 0.5);
        return Math.max(Math.abs(x - 20.5) - hw, Math.abs(z - 15.4) - ridge);
    }

    // ---- 組み立て

    static short[] build() {
        short[] g = new short[SX * SZ * NY];
        double[] b = new double[3], o = new double[5];
        // 体の箱(格子の範囲を絞る)
        for (int j = TOP_J - 14; j < NY; j++) {
            for (int k = 0; k < SZ; k++) {
                for (int i = 0; i < SX; i++) {
                    toBody(i + 0.5, j + 0.5, k + 0.5, b);
                    if (b[1] < -14 || b[1] > 124 || Math.abs(b[0]) > 36 || Math.abs(b[2]) > 22) continue;
                    // 傾いた上の台(像と一緒に沈んだ。下の台座は水平のまま)
                    if (b[1] >= -BASE_H && b[1] < 0 && Math.abs(b[0]) <= BASE_HX && Math.abs(b[2]) <= BASE_HZ) {
                        g[idx(i, j, k)] = (short) (100 + K_BASE);
                        continue;
                    }
                    o[2] = 1e9;
                    o[3] = -1e9;
                    o[4] = -1;
                    body(b[0], b[1], b[2], o);
                    if (o[0] >= 0) continue;
                    g[idx(i, j, k)] = (short) (100 + (int) o[1]);     // 仮: 100 + 種類。面の材は後で決める
                }
            }
        }
        plinth(g);
        underBase(g);
        surface(g, b);
        Architecture.apply(g);
        sand(g);
        return g;
    }

    /** 傾いた上の台の半分の幅・奥行き・厚み(体の座標)。 */
    static final double BASE_HX = 20.5, BASE_HZ = 14.5, BASE_H = 4.5;

    /** 傾いた上の台の下の隙間(西が浮く)を砂と崩れた石で埋める。 */
    static void underBase(short[] g) {
        for (int k = 0; k < SZ; k++) for (int i = 0; i < SX; i++) {
            int top = -1;
            for (int j = NY - 1; j > TOP_J; j--) if (g[idx(i, j, k)] == 100 + K_BASE) top = j;
            if (top < 0) continue;
            for (int j = top - 1; j > TOP_J; j--) {
                if (g[idx(i, j, k)] != 0) break;
                g[idx(i, j, k)] = hash3(i, j, k, 41) < 0.3 ? SS : SAND;
            }
        }
    }

    /** 台座: 3 段の基壇・本体(帯の浮き彫り・隅の柱)・軒。中は後で部屋を彫る。 */
    static void plinth(short[] g) {
        for (int k = 0; k < SZ; k++) {
            for (int i = 0; i < SX; i++) {
                int u = i - NX, v = k - NZ;
                int au = Math.abs(u), av = Math.abs(v);
                int sink = 0;
                for (int j = 0; j < TOP_J + 1; j++) {
                    int y = j - BELOW;      // 地面 = 0
                    int top = PLINTH_H - 1 - sink;
                    byte m = 0;
                    // 基壇(下 3 段は外へ広い)
                    if (y >= -BELOW && y <= 0 && au <= PL_HX + 3 && av <= PL_HZ + 3) m = CUT;
                    else if (y == 1 && au <= PL_HX + 2 && av <= PL_HZ + 2) m = CUT;
                    else if (y == 2 && au <= PL_HX + 1 && av <= PL_HZ + 1) m = SMOOTH;
                    else if (y >= 3 && y <= top && au <= PL_HX && av <= PL_HZ) {
                        m = SMOOTH;
                        // 帯の浮き彫り(高さ 5〜6)と隅の柱
                        boolean edge = au == PL_HX || av == PL_HZ;
                        if (edge && (y == 5 || y == 6)) m = ((au + av + y) % 4 == 0) ? CHISEL : (y == 5 ? ORANGE_T : TERRA);
                        if (edge && y == top) m = CUT;
                        if (au >= PL_HX - 2 && av >= PL_HZ - 2) m = (y % 3 == 0) ? CHISEL : CUT;
                    }
                    if (m == 0) continue;
                    int id = idx(i, j, k);
                    if (g[id] == 0) g[id] = m;
                }
                // 上の面(軒の外は一回り張り出す)
                int top = TOP_J - sink;
                if (au <= PL_HX + 1 && av <= PL_HZ + 1 && (au == PL_HX + 1 || av == PL_HZ + 1)) {
                    int id = idx(i, top, k);
                    if (g[id] == 0) g[id] = CUT_SLAB_TOP;
                }
            }
        }
    }

    /** 面の材(部位ごと)・削れ・ひび・砂の積もり。 */
    static void surface(short[] g, double[] b) {
        for (int j = 1; j < NY - 1; j++) {
            for (int k = 1; k < SZ - 1; k++) {
                for (int i = 1; i < SX - 1; i++) {
                    int id = idx(i, j, k);
                    int v = g[id];
                    if (v < 100) continue;
                    int kind = v - 100;
                    boolean face = g[idx(i + 1, j, k)] == 0 || g[idx(i - 1, j, k)] == 0 || g[idx(i, j + 1, k)] == 0 || g[idx(i, j - 1, k)] == 0
                            || g[idx(i, j, k + 1)] == 0 || g[idx(i, j, k - 1)] == 0;
                    toBody(i + 0.5, j + 0.5, k + 0.5, b);
                    double n = noise3(i * 0.18, j * 0.18, k * 0.18, 5), fine = hash3(i, j, k, 9);
                    byte m;
                    switch (kind) {
                        case K_ARMOR -> {
                            m = n > 0.62 ? CU_W : CU;
                            double by = b[1];
                            if (Math.floor(by) % 5 == 0) m = n > 0.6 ? CU_W_CUT : CU_CUT;
                            if (fine < 0.035) m = CU_CHISEL;
                        }
                        case K_CLOTH -> m = RED_T;
                        case K_PLEAT -> m = b[1] < 47.5 ? CU_CHISEL : (((int) Math.floor(Math.atan2(b[2], b[0]) * 13.5 / 3.0)) % 2 == 0 ? CUT : SMOOTH);
                        case K_BEARD -> m = ((int) Math.floor(b[1] * 1.0 + b[0] * 0.5) % 2 == 0) ? SS : CUT;
                        case K_CROWN -> {
                            m = n > 0.6 ? CU_W : CU;
                            if (Math.abs(b[1] - (CROWN_BAND_Y + 1.2)) < 0.8) m = CU_CHISEL;
                            if (b[2] < SHRINE_Z1 + 0.5 && b[1] > CROWN_TOP_Y + 0.5 && Math.abs(b[0]) < SHRINE_HX + 1) m = (fine < 0.5 ? CUT : SMOOTH);
                            if (fine < 0.02) m = RAW_GOLD;
                        }
                        case K_BLADE -> m = Math.abs(b[0] - 20.5) > 1.9 - 1.0 * (35.6 - b[1]) / 47.6 ? CU_W_CUT : CU;
                        case K_GUARD -> m = fine < 0.3 ? CHISEL : CUT;
                        case K_GLOW -> m = GLOW;
                        case K_BASE -> {
                            boolean rim = Math.abs(b[0]) > BASE_HX - 1.2 || Math.abs(b[2]) > BASE_HZ - 1.2;
                            boolean corner = Math.abs(b[0]) > BASE_HX - 2.5 && Math.abs(b[2]) > BASE_HZ - 2.5;
                            m = corner ? CHISEL : rim ? (b[1] > -1.5 ? CUT : (b[1] > -3 ? (((int) Math.floor(b[0] + b[2])) % 3 == 0 ? CHISEL : ORANGE_T) : CUT)) : SMOOTH;
                        }
                        default -> {
                            m = n < 0.36 ? SS : SMOOTH;
                            if (fine < 0.015) m = CUT;
                        }
                    }
                    if (!face) m = SS;
                    g[id] = m;
                }
            }
        }
        // 削れ(肌の面だけ。浅い欠け)
        for (int j = 1; j < NY - 1; j++) {
            for (int k = 1; k < SZ - 1; k++) {
                for (int i = 1; i < SX - 1; i++) {
                    int id = idx(i, j, k);
                    int m = g[id];
                    if (m != SS && m != SMOOTH) continue;
                    if (j <= TOP_J) continue;
                    boolean face = g[idx(i + 1, j, k)] == 0 || g[idx(i - 1, j, k)] == 0 || g[idx(i, j, k + 1)] == 0 || g[idx(i, j, k - 1)] == 0;
                    if (!face) continue;
                    double e = noise3(i * 0.3, j * 0.3, k * 0.3, 23);
                    if (e > 0.78) g[id] = AIR;
                }
            }
        }
    }

    /** 砂の積もり: 上が空いて上向きの面に、揺らぎで砂か半ブロック。道と部屋の床(印の付いた所)は積もらせない。 */
    static void sand(short[] g) {
        // 砂の積もり: 上が空いて上向きの面に、揺らぎで砂か半ブロック
        for (int k = 1; k < SZ - 1; k++) {
            for (int i = 1; i < SX - 1; i++) {
                for (int j = NY - 2; j > TOP_J; j--) {
                    int m = g[idx(i, j, k)];
                    if (m == 0 || m == LANTERN || m == CHAIN || Architecture.keep(i, j + 1, k)) continue;
                    if (g[idx(i, j + 1, k)] != 0) continue;
                    int flat = 0;
                    if (g[idx(i + 1, j, k)] != 0) flat++;
                    if (g[idx(i - 1, j, k)] != 0) flat++;
                    if (g[idx(i, j, k + 1)] != 0) flat++;
                    if (g[idx(i, j, k - 1)] != 0) flat++;
                    double s = noise3(i * 0.25, j * 0.1, k * 0.25, 31);
                    if (flat >= 4 && s > 0.45) g[idx(i, j + 1, k)] = s > 0.62 ? SAND : SLAB;
                    else if (flat == 3 && s > 0.6) g[idx(i, j + 1, k)] = SLAB;
                }
            }
        }
    }
}
