package com.mmmo.world;

/**
 * 大陸アルディアの枠(P3。純関数)。世界の大きさ、6 つの地域の区分け、海岸、川、山脈。
 * 今の島(リーフェ平原)の座標はそのまま南の半島として残し、北に本土を足した(世界の中心は原点ではない)。
 * 並び: リーフェ(南の半島)→ 西 エルダ → 北西 カルム → 北東 グラシエ → 東 ノクト → 真ん中の大きな湖に灰都の島。
 * 地域の境に壁は無い(依頼者の決定 2026-11-12)。地形は境の両側でなだらかに混ざり、川と山脈が自然の区切りになる。
 */
public final class Continent {

    /** 世界の中心と、外周の見えない壁(中心からの距離)。壁の手前は必ず海。 */
    public static final int CX = 0, CZ = -1700, BARRIER = 2490;
    /** 灰都の湖(中心と、湖の地域の半径)。 */
    public static final int AX = 0, AZ = -1675, LAKE_R = 760;
    /** 地域を分ける線(ゆらす前の座標): 西の線・東の線・北の線。 */
    public static final int WEST = -750, EAST = 750, NORTH = -2600;
    /** 地域の境で、両側の地形を混ぜる幅(片側)。 */
    public static final double BLEND = 110;
    /** リーフェの半島(P1 の島)の海岸の目安(原点からの距離)。 */
    public static final int LOBE = 750;
    /** 本土の形(中心と、東西・南北の半分の幅)。 */
    public static final int MAIN_Z = -2150, MAIN_A = 2050, MAIN_B = 1780;

    private static final double WARP = 420, WARP_SCALE = 700;
    private static final int SEED = WorldShape.SEED;

    public enum Region {
        RIEFE("riefe_plains", -330, 620), ELDA("elda_forest", -1700, -1450), CALM("calm_wastes", -1750, -3500),
        GLACIE("glacie_mountains", 1750, -2850), NOCTE("nocte_marsh", 1900, -1150), ASHVEL("ashvel", 0, -2250);

        public final String id;

        /** 地域の章(序章 0 〜 終章 5。rpg/regions の chapter と同じ。地図はこの章になると見える)。 */
        public int chapter() {
            return switch (this) {
                case RIEFE -> 0;
                case ELDA -> 1;
                case CALM -> 2;
                case GLACIE -> 3;
                case NOCTE -> 4;
                case ASHVEL -> 5;
            };
        }

        /** 全体地図に名前を書く場所。 */
        public final int labelX, labelZ;

        Region(String id, int labelX, int labelZ) {
            this.id = id;
            this.labelX = labelX;
            this.labelZ = labelZ;
        }
    }

    private Continent() {}

    /** 世界の中心からの距離(四角)。 */
    public static int ring(int x, int z) {
        return Math.max(Math.abs(x - CX), Math.abs(z - CZ));
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ---- 地域

    /** ゆらした後の座標(u, w)を out に入れる。地域の区分けは、この座標で決める(境の線が自然にうねる)。 */
    public static void warp(double x, double z, double[] out) {
        // リーフェの半島の中と、灰都の湖の辺りはほとんどゆらさない(P1 の町・狩場・地形と、湖の島・都・堤の位置を保つ)
        double amp = 60 + (WARP - 60) * Math.min(smooth((Math.hypot(x, z) - 800) / 500), smooth((Math.hypot(x - AX, z - AZ) - 950) / 500));
        out[0] = x + amp * 2 * (Noise.fbm(x / WARP_SCALE, z / WARP_SCALE, 3, SEED + 101) - 0.5);
        out[1] = z + amp * 2 * (Noise.fbm(x / WARP_SCALE + 50, z / WARP_SCALE + 50, 3, SEED + 103) - 0.5);
    }

    /** ゆらした後の座標での地域。 */
    public static Region regionW(double u, double w) {
        double du = u - AX, dw = w - AZ, lr = lakeR(u, w);
        if (du * du + dw * dw < lr * lr) return Region.ASHVEL;
        return outside(u, w);
    }

    /** その向きでの湖の地域の半径(岸が真円にならないように、雑音で出入りを付ける)。 */
    public static double lakeR(double u, double w) {
        return LAKE_R + 150 * (Noise.fbm(u / 240.0, w / 240.0, 2, SEED + 105) - 0.5);
    }

    /** 湖の岸の外側の地域(湖の地域の中の、水から出ている岸辺の地面と木に使う)。 */
    public static Region shore(double u, double w) {
        return outside(u, w);
    }

    /** 湖を無いものとした時の地域(湖の岸がどの地域か)。 */
    private static Region outside(double u, double w) {
        if (w < NORTH || (Math.abs(u) <= EAST && w < AZ)) return u < 0 ? Region.CALM : Region.GLACIE;
        if (u < WEST) return Region.ELDA;
        if (u > EAST) return Region.NOCTE;
        return Region.RIEFE;
    }

    private static final ThreadLocal<double[]> TMP = ThreadLocal.withInitial(() -> new double[2]);

    /** ブロックの位置 (x, z) の地域(海の上も、近い地域になる)。 */
    public static Region regionAt(double x, double z) {
        double[] t = TMP.get();
        warp(x, z, t);
        return regionW(t[0], t[1]);
    }

    // ---- 境(地形を混ぜるための距離)

    /** 湖の円が西の線・東の線と交わる所(線の上の w)。 */
    private static final double CUT = Math.sqrt((double) LAKE_R * LAKE_R - (double) EAST * EAST);
    private static final double FAR = 1.0e6;

    /** 境の線(ゆらした後の座標の線分)と、その両側の地域。最後の 1 つ(添字 LAKE)は湖の円。 */
    private static final double[][] SEGS = {
            {WEST, AZ + CUT, WEST, FAR},        // リーフェ | エルダ
            {EAST, AZ + CUT, EAST, FAR},        // リーフェ | ノクト
            {WEST, NORTH, WEST, AZ - CUT},      // エルダ | カルム
            {EAST, NORTH, EAST, AZ - CUT},      // ノクト | グラシエ
            {-FAR, NORTH, WEST, NORTH},         // エルダ | カルム
            {EAST, NORTH, FAR, NORTH},          // ノクト | グラシエ
            {0, -FAR, 0, AZ - LAKE_R}};         // カルム | グラシエ
    private static final Region[][] PAIRS = {
            {Region.RIEFE, Region.ELDA}, {Region.RIEFE, Region.NOCTE}, {Region.ELDA, Region.CALM}, {Region.NOCTE, Region.GLACIE},
            {Region.ELDA, Region.CALM}, {Region.NOCTE, Region.GLACIE}, {Region.CALM, Region.GLACIE}};
    public static final int LAKE = SEGS.length;

    private static double segDist(double[] s, double u, double w) {
        double dx = s[2] - s[0], dz = s[3] - s[1], len2 = dx * dx + dz * dz;
        double t = Math.max(0, Math.min(1, ((u - s[0]) * dx + (w - s[1]) * dz) / len2));
        double qx = s[0] + t * dx - u, qz = s[1] + t * dz - w;
        return Math.sqrt(qx * qx + qz * qz);
    }

    /** 一番近い境までの距離(ゆらした後の座標)を out[0] に、その境の番号を out[1] に入れる(LAKE = 湖の円)。 */
    public static void border(double u, double w, double limit, double[] out) {
        double best = Math.abs(Math.hypot(u - AX, w - AZ) - lakeR(u, w));
        int idx = LAKE;
        if (Math.abs(u - WEST) < limit || Math.abs(u - EAST) < limit || Math.abs(u) < limit || Math.abs(w - NORTH) < limit) {
            for (int i = 0; i < SEGS.length; i++) {
                double d = segDist(SEGS[i], u, w);
                if (d < best) {
                    best = d;
                    idx = i;
                }
            }
        }
        out[0] = best;
        out[1] = idx;
    }

    /** 境 idx の両側の地域(湖の円の時は、灰都と、その外側の地域)。 */
    public static Region[] sides(int idx, double u, double w) {
        if (idx != LAKE) return PAIRS[idx];
        double du = u - AX, dw = w - AZ, r = Math.max(1, Math.hypot(du, dw)), k = (LAKE_R + 2) / r;
        return new Region[] {Region.ASHVEL, outside(AX + du * k, AZ + dw * k)};
    }

    // ---- 川と山脈(折れ線。場所は決め打ち、うねりは雑音)

    /**
     * 折れ線の地形。pts = x0, z0, x1, z1, …。half = 川なら川幅の半分、山脈なら裾までの幅。lift = 山脈の高さ(川は 0)。
     */
    public static final class Line {
        public final String id;
        public final double half, lift;
        public final int[] pts;
        private final double minX, maxX, minZ, maxZ;

        Line(String id, double half, double lift, int... pts) {
            this.id = id;
            this.half = half;
            this.lift = lift;
            this.pts = pts;
            double a = Double.MAX_VALUE, b = -Double.MAX_VALUE, c = Double.MAX_VALUE, d = -Double.MAX_VALUE;
            for (int i = 0; i + 1 < pts.length; i += 2) {
                a = Math.min(a, pts[i]);
                b = Math.max(b, pts[i]);
                c = Math.min(c, pts[i + 1]);
                d = Math.max(d, pts[i + 1]);
            }
            minX = a;
            maxX = b;
            minZ = c;
            maxZ = d;
        }

        /** 点から折れ線までの距離。 */
        public double dist(double x, double z) {
            double best = Double.MAX_VALUE;
            for (int i = 0; i + 3 < pts.length; i += 2) {
                double x0 = pts[i], z0 = pts[i + 1], dx = pts[i + 2] - x0, dz = pts[i + 3] - z0, len2 = dx * dx + dz * dz;
                double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - x0) * dx + (z - z0) * dz) / len2));
                double qx = x0 + t * dx - x, qz = z0 + t * dz - z;
                best = Math.min(best, qx * qx + qz * qz);
            }
            return Math.sqrt(best);
        }

        /** 折れ線を囲む四角(余白つき)の外か(手早い除外)。 */
        public boolean far(double x, double z, double margin) {
            return x < minX - margin || x > maxX + margin || z < minZ - margin || z > maxZ + margin;
        }
    }

    /** 川(全部、海面の高さを流れる。高い土地では谷や峡谷になる)。 */
    public static final java.util.List<Line> RIVERS = java.util.List.of(
            // リーフェ川: 灰都の湖から平原を南へ流れて、町の西を通って海へ
            new Line("riefe_river", 5, 0, -30, -930, -140, -640, -150, -300, -110, -80, -105, 150, -165, 400, -205, 600, -240, 770),
            // エルダの川: 分水嶺の南から森を抜けて、リーフェとの間の湾へ
            new Line("elda_river", 9, 0, -1250, -2400, -1080, -1750, -930, -1050, -900, -520, -960, -240, -1010, -60),
            // 大河: 灰都の湖から南東へ流れ出て、リーフェとノクトの間の湾へ
            new Line("great_river", 13, 0, 520, -1130, 760, -900, 800, -500, 860, -260, 910, -60),
            // 氷河の川: 氷河の湖から谷を下って、灰都の湖へ
            new Line("glacier_river", 8, 0, 520, -2900, 480, -2700, 280, -2480, 150, -2300),
            // カルムの峡谷: 湖の北西の泉から荒野を横切って、北の海へ
            new Line("calm_canyon", 10, 0, -330, -2880, -800, -3100, -1000, -3420, -1230, -3800, -1300, -4150),
            // ノクトの川: 沼の水を集めて、東の海へ
            new Line("nocte_river", 10, 0, 1250, -2250, 1560, -1850, 1900, -1500, 2300, -1350));

    /** 山脈(グラシエの山塊とは別の、地域を分ける尾根)。 */
    public static final java.util.List<Line> RANGES = java.util.List.of(
            // エルダとカルムの間の分水嶺(街道は峠を越える)
            new Line("divide", 190, 105, -2350, -2500, -1750, -2660, -1150, -2590, -800, -2420));

    /** 川の岸からの距離(うねりつき。負 = 川の中)。近くに川が無ければ大きな値。 */
    public static double riverDist(double x, double z, double limit) {
        double best = Double.MAX_VALUE;
        double mx = Double.NaN, mz = 0;
        for (Line r : RIVERS) {
            if (r.far(x, z, limit + r.half + 40)) continue;
            if (Double.isNaN(mx)) {
                mx = x + 150 * (Noise.fbm(x / 170.0, z / 170.0, 2, SEED + 331) - 0.5);
                mz = z + 150 * (Noise.fbm(x / 170.0 + 40, z / 170.0 + 40, 2, SEED + 333) - 0.5);
            }
            best = Math.min(best, r.dist(mx, mz) - r.half);
        }
        return best;
    }

    /** 山脈の持ち上げ(0〜lift。裾へ向けてなだらか、尾根は雑音でぎざぎざ)。 */
    public static double rangeLift(double x, double z) {
        double sum = 0;
        for (Line r : RANGES) {
            if (r.far(x, z, r.half)) continue;
            double d = r.dist(x, z);
            if (d >= r.half) continue;
            double ridged = 1 - Math.abs(2 * Noise.fbm(x / 150.0, z / 150.0, 3, SEED + 341) - 1);
            sum += r.lift * smooth(1 - d / r.half) * (0.4 + 0.6 * ridged);
        }
        return sum;
    }

    // ---- 海岸

    /**
     * リーフェの半島の海岸までの距離(正 = 陸)。大きな岬と湾、入り江、細かい出入りを重ねた形。
     * 南は外周の壁が近いので、南へ行くほど陸を削る。町・狩場・拠点の周りは WorldShape.coast が必ず陸にする。
     */
    public static double lobe(double x, double z) {
        double edge = 700 + 700 * (Noise.fbm(x / 420.0, z / 420.0, 3, SEED + 361) - 0.5) + 320 * (Noise.fbm(x / 150.0, z / 150.0, 3, SEED + 363) - 0.5)
                + 30 * (Noise.fbm(x / 120.0, z / 120.0, 3, SEED + 7) - 0.5) - Math.max(0, z - 450) * 0.6;
        return edge - Math.hypot(x, z + 60);
    }

    /** 本土の海岸までの距離(正 = 陸)。大きな湾と岬、中くらいの入り江、細かい出入りを重ねる。 */
    public static double mainland(double x, double z) {
        double dx = Math.abs(x - CX) / MAIN_A, dz = Math.abs(z - MAIN_Z) / MAIN_B;
        double r = Math.cbrt(dx * dx * dx + dz * dz * dz);
        return (1 - r) * 1900
                + 900 * (Noise.fbm(x / 900.0, z / 900.0, 3, SEED + 321) - 0.5)
                + 420 * (Noise.fbm(x / 300.0, z / 300.0, 3, SEED + 323) - 0.5)
                + 90 * (Noise.fbm(x / 110.0, z / 110.0, 3, SEED + 325) - 0.5);
    }
}
