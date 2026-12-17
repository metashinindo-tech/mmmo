package com.mmmo.casino.table;

/**
 * ルーレットの決まり(依頼者の決定 2026-11-21: 賭け方は基本だけ = 赤/黒・奇数/偶数・前半/後半は 2 倍、数字 1 点は 36 倍、0 は親の総取り。純関数)。
 * 枠の番号: 0〜36 = その数字、LOW〜HIGH = 外側の賭け、CHIP = チップの切替、CLEAR = 賭けの取り消し。枠の場所は机の上の座標(TableSpot の u, v。机は横 6 × 奥 2)。
 * 払い戻しの割合はどの賭けも 36/37(97.3 %)。
 */
public final class Roulette {

    public static final int LOW = 37, EVEN = 38, RED = 39, BLACK = 40, ODD = 41, HIGH = 42, CHIP = 43, CLEAR = 44, ZONES = 45;
    public static final int COLS = 6, ROWS = 2;
    /** 回転盤の並び(ヨーロッパ式。tools/gen_casino.py の WHEEL と揃える。絵は上が 0 番で時計回り)。 */
    public static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    private static final long REDS = bits(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);
    /** 回転盤の中心と半径。 */
    public static final double WHEEL_U = 1.0, WHEEL_V = 1.0, WHEEL_R = 0.9;
    /** 数字の枡(12 列 × 3 段。1 が左手前)、0 の枡、外側の賭けの段、下の段(チップ・取り消し)。 */
    public static final double GRID_U = 2.2, GRID_V = 0.75, CELL = 0.3, ZERO_U = 1.95, OUT_V0 = 0.4, OUT_V1 = 0.72, OUT_W = 0.6, BTN_V0 = 0.06, BTN_V1 = 0.32;
    /** 1 人が 1 つの枠に賭けられる上限と、1 回に賭けられる合計の上限(コイン)。私の判断の初期値。 */
    public static final int ZONE_MAX = 100, TOTAL_MAX = 500;
    /** 受付(最初の賭けから。依頼者の決定 2026-11-23: 7 秒。前は 15 秒)・回る・結果を見せる長さ(tick)。 */
    public static final int BET_TICKS = 140, SPIN_TICKS = 120, RESULT_TICKS = 100;

    private Roulette() {}

    private static long bits(int... ns) {
        long b = 0;
        for (int n : ns) b |= 1L << n;
        return b;
    }

    public static boolean red(int n) {
        return (REDS >> n & 1) != 0;
    }

    /** 回転盤の並びの中の番号(絵の枡の位置)。 */
    public static int pocket(int n) {
        for (int i = 0; i < WHEEL.length; i++) if (WHEEL[i] == n) return i;
        return 0;
    }

    /** 枠の場所 (u0, v0, u1, v1)。 */
    public static double[] rect(int zone) {
        if (zone == 0) return new double[] {ZERO_U, GRID_V, GRID_U, GRID_V + 3 * CELL};
        if (zone <= 36) {
            int col = (zone - 1) / 3, row = (zone - 1) % 3;
            return new double[] {GRID_U + col * CELL, GRID_V + row * CELL, GRID_U + (col + 1) * CELL, GRID_V + (row + 1) * CELL};
        }
        if (zone <= HIGH) {
            int k = zone - LOW;
            return new double[] {GRID_U + k * OUT_W, OUT_V0, GRID_U + (k + 1) * OUT_W, OUT_V1};
        }
        if (zone == CHIP) return new double[] {GRID_U, BTN_V0, GRID_U + 1.0, BTN_V1};
        return new double[] {GRID_U + 12 * CELL - 1.0, BTN_V0, GRID_U + 12 * CELL, BTN_V1};
    }

    /** 机の上の (u, v) の枠(無ければ -1)。 */
    public static int zoneAt(double u, double v) {
        for (int z = 0; z < ZONES; z++) {
            double[] r = rect(z);
            if (u >= r[0] && u < r[2] && v >= r[1] && v < r[3]) return z;
        }
        return -1;
    }

    /**
     * 枠 zone に amount 賭けて result が出た時の払い戻し(賭けた分を含む)。0 が出た時、外の枠(赤黒・偶奇・前後半)は半分が戻る
     * (依頼者の指示 2026-11-27「全体的にもう少し勝ちやすく」。外の枠の払い戻しの割合 97.3 % → 98.6 %。端数は切り捨て)。
     */
    public static long back(int zone, int result, long amount) {
        if (result == 0 && zone > 36 && zone <= HIGH) return amount / 2;
        return amount * pays(zone, result);
    }

    /** 出た数字 result の時の、枠 zone の賭けの払い戻しの倍率(賭けた分を含む。外れは 0)。 */
    public static int pays(int zone, int result) {
        if (zone <= 36) return zone == result ? 36 : 0;
        if (result == 0) return 0;
        boolean hit = switch (zone) {
            case LOW -> result <= 18;
            case HIGH -> result >= 19;
            case EVEN -> result % 2 == 0;
            case ODD -> result % 2 == 1;
            case RED -> red(result);
            case BLACK -> !red(result);
            default -> false;
        };
        return hit ? 2 : 0;
    }
}
