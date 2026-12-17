package com.mmmo.casino.table;

/**
 * 魔物レースと魔物の闘技の机の枠の場所(机の上の座標。純関数。サーバーの判定とクライアントの絵の両方が使う)。
 * 枠の番号: 0〜 = 賭ける相手(レースは走る魔物 6、闘技は 2)、CHIP = チップの切替、CLEAR = 賭けの取り消し。
 * レースの机は横 8 × 奥 3(手前に賭ける枠、奥に 6 本の走路)。闘技の机は横 5 × 奥 3(手前に賭ける枠 2 つ、奥に丸い闘技場)。
 */
public final class PoolZones {

    public static final int CHIP = 100, CLEAR = 101;
    public static final int RACE_COLS = 8, ARENA_COLS = 5, ROWS = 3, RUNNERS = 6, FIGHTERS = 2;
    public static final double BTN_V0 = 0.06, BTN_V1 = 0.34, BET_V0 = 0.42, BET_V1 = 0.92;
    /** レース: 賭ける枠の左端と幅、走路(スタートとゴールの u、1 本目の手前の v、1 本の幅)。 */
    public static final double RACE_U0 = 0.7, RACE_BET_W = 1.1, START_U = 0.75, FINISH_U = 7.25, LANE_V0 = 1.08, LANE_H = 0.3;
    /** 闘技: 闘技場の中心と半径、向かい合う 2 体の中心からの距離。 */
    public static final double RING_U = 2.5, RING_V = 1.95, RING_R = 0.95, FIGHT_GAP = 0.42;

    private PoolZones() {}

    public static int options(TableSpot.Kind kind) {
        return kind == TableSpot.Kind.RACE ? RUNNERS : FIGHTERS;
    }

    /** 枠の場所 (u0, v0, u1, v1)。 */
    public static double[] rect(TableSpot.Kind kind, int zone) {
        boolean race = kind == TableSpot.Kind.RACE;
        if (zone == CHIP) return race ? new double[] {RACE_U0, BTN_V0, RACE_U0 + 1.0, BTN_V1} : new double[] {0.5, BTN_V0, 1.5, BTN_V1};
        if (zone == CLEAR) return race ? new double[] {RACE_U0 + RUNNERS * RACE_BET_W - 1.0, BTN_V0, RACE_U0 + RUNNERS * RACE_BET_W, BTN_V1} : new double[] {3.5, BTN_V0, 4.5, BTN_V1};
        if (zone < 0 || zone >= options(kind)) return null;
        if (race) return new double[] {RACE_U0 + zone * RACE_BET_W, BET_V0, RACE_U0 + (zone + 1) * RACE_BET_W, BET_V1};
        return zone == 0 ? new double[] {0.5, BET_V0, 2.3, BET_V1} : new double[] {2.7, BET_V0, 4.5, BET_V1};
    }

    /** 机の上の (u, v) の枠(無ければ -1)。 */
    public static int zoneAt(TableSpot.Kind kind, double u, double v) {
        for (int zone : new int[] {CHIP, CLEAR}) if (in(rect(kind, zone), u, v)) return zone;
        for (int z = 0; z < options(kind); z++) if (in(rect(kind, z), u, v)) return z;
        return -1;
    }

    private static boolean in(double[] r, double u, double v) {
        return r != null && u >= r[0] && u < r[2] && v >= r[1] && v < r[3];
    }

    /** レースの走路 lane の真ん中の v。 */
    public static double laneV(int lane) {
        return LANE_V0 + (lane + 0.5) * LANE_H;
    }
}
