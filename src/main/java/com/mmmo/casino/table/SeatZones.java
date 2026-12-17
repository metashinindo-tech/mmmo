package com.mmmo.casino.table;

/**
 * 札の机(ブラックジャック・ポーカー。横 5 × 奥 2)の枠の場所(机の上の座標。純関数。サーバーの判定と、クライアントの絵・視点の先の枠の両方が使う)。
 * 枠の番号: 席 × 8 + 種類。種類は BET = 賭ける所、ブラックジャックは HIT・STAND・DOUBLE、ポーカーは CONFIRM と CARD + 札の番号(0〜4)。CHIP = チップの切替、CLEAR = 賭けの取り消し。
 */
public final class SeatZones {

    public static final int COLS = 5, ROWS = 2, SEATS = 3;
    public static final int BET = 0, HIT = 1, STAND = 2, DOUBLE = 3, CONFIRM = 1, CARD = 2, CHIP = 100, CLEAR = 101;
    /** 席の中心(u)。 */
    public static final double[] SEAT_U = {1.2, 2.5, 3.8};
    /** 下の段(操作の枠)の奥行き。 */
    public static final double BTN_V0 = 0.06, BTN_V1 = 0.36;
    /** ブラックジャック: 賭ける所と、札を並べる所(1 枚目の中心・間隔・大きさ)。 */
    public static final double BJ_BET_V0 = 0.46, BJ_BET_V1 = 0.86, BJ_CARD_V = 1.18, BJ_CARD_STEP = 0.17;
    /** ポーカー: 賭ける所と、札 5 枚(中心の奥行き・間隔)。 */
    public static final double PK_BET_V0 = 0.42, PK_BET_V1 = 0.74, PK_CARD_V = 1.04, PK_CARD_STEP = 0.25;
    /** 札の大きさ(横・縦)と、配り手の札の奥行き。 */
    public static final double CARD_W = 0.23, CARD_H = 0.34, DEALER_V = 1.7, DEALER_U = 2.5;

    private SeatZones() {}

    public static int seat(int zone) {
        return zone / 8;
    }

    public static int part(int zone) {
        return zone % 8;
    }

    /** 枠の場所 (u0, v0, u1, v1)。その遊びに無い枠は null。 */
    public static double[] rect(TableSpot.Kind kind, int zone) {
        if (zone == CHIP) return new double[] {0.05, BTN_V0, 0.5, BTN_V1};
        if (zone == CLEAR) return new double[] {4.5, BTN_V0, 4.95, BTN_V1};
        int seat = seat(zone), part = part(zone);
        if (seat < 0 || seat >= SEATS) return null;
        double su = SEAT_U[seat];
        if (kind == TableSpot.Kind.BLACKJACK) {
            return switch (part) {
                case BET -> new double[] {su - 0.3, BJ_BET_V0, su + 0.3, BJ_BET_V1};
                case HIT -> new double[] {su - 0.6, BTN_V0, su - 0.22, BTN_V1};
                case STAND -> new double[] {su - 0.19, BTN_V0, su + 0.19, BTN_V1};
                case DOUBLE -> new double[] {su + 0.22, BTN_V0, su + 0.6, BTN_V1};
                default -> null;
            };
        }
        if (part == BET) return new double[] {su - 0.3, PK_BET_V0, su + 0.3, PK_BET_V1};
        if (part == CONFIRM) return new double[] {su - 0.3, BTN_V0, su + 0.3, BTN_V1};
        if (part >= CARD && part < CARD + 5) {
            double cu = su + (part - CARD - 2) * PK_CARD_STEP;
            return new double[] {cu - PK_CARD_STEP / 2, PK_CARD_V - CARD_H / 2, cu + PK_CARD_STEP / 2, PK_CARD_V + CARD_H / 2};
        }
        return null;
    }

    /** 机の上の (u, v) の枠(無ければ -1)。 */
    public static int zoneAt(TableSpot.Kind kind, double u, double v) {
        for (int zone : new int[] {CHIP, CLEAR}) if (in(rect(kind, zone), u, v)) return zone;
        for (int s = 0; s < SEATS; s++) for (int part = 0; part < 8; part++) if (in(rect(kind, s * 8 + part), u, v)) return s * 8 + part;
        return -1;
    }

    private static boolean in(double[] r, double u, double v) {
        return r != null && u >= r[0] && u < r[2] && v >= r[1] && v < r[3];
    }
}
