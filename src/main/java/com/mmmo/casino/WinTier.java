package com.mmmo.casino;

/**
 * 当たりの段(依頼者の指示 2026-11-26「カジノの演出強化して」「射幸心を煽るように」)。段で演出の大きさを変える(client/casino/CasinoFx・CasinoWinHud)。
 * 払い戻しの決まりそのものは変えない(見せ方だけ)。段の境は私の判断。
 */
public final class WinTier {

    public static final int NONE = 0, SMALL = 1, BIG = 2, JACKPOT = 3;
    /** 賭けの何倍から大当たり・超大当たりか(払い戻し ÷ 賭け)。 */
    public static final int BIG_TIMES = 10, JACKPOT_TIMES = 100;

    private WinTier() {}

    /** 払い戻し win(賭けた分を含む)と賭け bet の段。 */
    public static int of(long win, long bet) {
        if (win <= 0) return NONE;
        if (bet <= 0) return SMALL;
        if (win >= bet * JACKPOT_TIMES) return JACKPOT;
        if (win >= bet * BIG_TIMES) return BIG;
        return SMALL;
    }

    /** スロットの段: 3 つ揃いはいつも大当たり以上(倍率が低い絵柄でも)。 */
    public static int slot(int a, int b, int c, long win, long bet) {
        int tier = of(win, bet);
        return a == b && b == c ? Math.max(tier, BIG) : tier;
    }
}
