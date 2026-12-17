package com.mmmo.casino.table;

import net.minecraft.util.RandomSource;

/**
 * 宝箱とミミックの決まり(依頼者の選択 2026-11-27「宝箱とミミック」。純関数)。
 * 机の上に宝箱が COUNT 個。うち選んだ数(MIMICS)がミミック。1 つずつ開け、宝箱なら倍率が上がる。いつでも降りて払い戻しを受け取れる。ミミックを開けたら賭けを失う。
 * 倍率 = RETURN ÷(ここまで全部が宝箱である見込み)。どこで降りても払い戻しの割合は RETURN。
 * 開ける前の溜めに箱が揺れる(強いほどミミックの見込みが高い)。金の光が漏れたら宝箱が確定(docs/notes/p4-casino-fx.md の信頼度の考え方)。
 * 枠の場所は机の上の座標(TableSpot の u, v。机は横 COLS × 奥 ROWS)。数値は私の判断の初期値。
 */
public final class MimicChests {

    /** 宝箱の数(横 4 × 奥 2)と、選べるミミックの数。 */
    public static final int COUNT = 8, PER_ROW = 4;
    public static final int[] MIMICS = {2, 3, 4};   // 1〜3 → 2〜4(依頼者の指示 2026-12-17「払い戻し下げて、ミミックを増やして」。最初は真ん中の 3)
    /** 払い戻しの割合(0.98 → 0.90: 依頼者の指示 2026-12-17。魔物レース・闘技は 0.98 のまま)。 */
    public static final double RETURN = 0.90;
    /** 机の大きさ。 */
    public static final int COLS = 4, ROWS = 3;
    /** 枠: 0〜7 = 宝箱、CHIP = チップの切替、MIMIC_BTN = ミミックの数の切替、CASH = 降りる。 */
    public static final int CHIP = COUNT, MIMIC_BTN = COUNT + 1, CASH = COUNT + 2, ZONES = COUNT + 3;
    /** 宝箱の大きさ(机の上の幅 u・奥行き v)と並び(真ん中の v)。 */
    public static final double CHEST_W = 0.62, CHEST_D = 0.46, ROW_V0 = 1.25, ROW_V1 = 2.35, BTN_V0 = 0.1, BTN_V1 = 0.5;
    /** 開ける前の溜め・結果を見せる長さ・次を選ばずに待つ長さ(過ぎたら降りる)(tick)。 */
    public static final int SUSPENSE_TICKS = 26, RESULT_TICKS = 80, PICK_TIMEOUT = 600;
    /** 揺れの強さ(0〜2)の重み: ミミックの時と宝箱の時。金の光(宝箱の時だけ)の割合。 */
    public static final int[] SHAKE_MIMIC = {15, 35, 50}, SHAKE_SAFE = {60, 30, 10};
    public static final double GLOW = 0.06;
    /** 演出の型(揺れの強さ 0〜2、金の光 = GLOW_SIGN)。 */
    public static final int GLOW_SIGN = 3;

    private MimicChests() {}

    /** k 個開けて全部宝箱の時の倍率(m = ミミックの数)。k = 0 は 1。 */
    public static double multiplier(int k, int m) {
        if (k <= 0) return 1;
        double odds = 1;
        for (int i = 0; i < k; i++) odds *= (COUNT - m - i) / (double) (COUNT - i);
        return odds <= 0 ? 0 : RETURN / odds;
    }

    /** k 個開けて降りた時の払い戻し(賭けを含む。コイン)。 */
    public static long payout(long bet, int k, int m) {
        return k <= 0 ? bet : (long) Math.floor(bet * multiplier(k, m) + 1e-9);
    }

    /** 宝箱を全部開けたか。 */
    public static boolean cleared(int opened, int m) {
        return Integer.bitCount(opened) >= COUNT - m;
    }

    /** ミミックの置き場所(COUNT の中から m 個のビット)。 */
    public static int place(RandomSource r, int m) {
        int mask = 0;
        while (Integer.bitCount(mask) < m) mask |= 1 << r.nextInt(COUNT);
        return mask;
    }

    /** 開ける前の溜めの演出(0〜2 = 揺れ、GLOW_SIGN = 金の光)。 */
    public static int sign(RandomSource r, boolean mimic) {
        if (!mimic && r.nextDouble() < GLOW) return GLOW_SIGN;
        int[] w = mimic ? SHAKE_MIMIC : SHAKE_SAFE;
        int roll = r.nextInt(w[0] + w[1] + w[2]);
        return roll < w[0] ? 0 : roll < w[0] + w[1] ? 1 : 2;
    }

    /** 揺れの強さ s の時のミミックの見込み(ミミックの割合 p の時。テストと説明用)。 */
    public static double reliability(int s, double p) {
        double mimic = p * SHAKE_MIMIC[s] / 100.0, safe = (1 - p) * (1 - GLOW) * SHAKE_SAFE[s] / 100.0;
        return mimic / (mimic + safe);
    }

    /** 枠の場所 (u0, v0, u1, v1)。 */
    public static double[] rect(int zone) {
        if (zone < COUNT) {
            double u = zone % PER_ROW + 0.5, v = zone < PER_ROW ? ROW_V0 : ROW_V1;
            return new double[] {u - CHEST_W / 2, v - CHEST_D / 2, u + CHEST_W / 2, v + CHEST_D / 2};
        }
        double u0 = switch (zone) {
            case CHIP -> 0.12;
            case MIMIC_BTN -> 1.5;
            default -> 2.88;
        };
        return new double[] {u0, BTN_V0, u0 + 1.0, BTN_V1};
    }

    /** 机の上の (u, v) の枠(無ければ -1)。 */
    public static int zoneAt(double u, double v) {
        for (int z = 0; z < ZONES; z++) {
            double[] r = rect(z);
            if (u >= r[0] && u <= r[2] && v >= r[1] && v <= r[3]) return z;
        }
        return -1;
    }

    /** 次のミミックの数(切替)。 */
    public static int nextMimics(int m) {
        for (int i = 0; i < MIMICS.length; i++) if (MIMICS[i] == m) return MIMICS[(i + 1) % MIMICS.length];
        return MIMICS[0];
    }
}
