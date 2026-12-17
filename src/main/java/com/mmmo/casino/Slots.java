package com.mmmo.casino;

import net.minecraft.util.RandomSource;

/**
 * スロット(依頼者の決定 2026-11-21)の決まり。3 つのリールは別々に、絵柄の重みで決まる。
 * 2026-11-27: 一番多い絵の 3 つ揃いを 5 → 6 倍(依頼者の指示「全体的にもう少し勝ちやすく」。払い戻しの割合 95 % → 98 %)。
 * 3 つ揃うと賭け × PAY3、左から 2 つだけ揃うと賭け × PAY2(どちらも賭けた分を含む払い戻し)。
 * 数値は私の判断の初期値: 払い戻しの割合は約 94.8%、当たり(払い戻しあり)は約 22%。GameTest が全部の出目を数えて確かめる。
 */
public final class Slots {

    /** 絵柄(弱い順。後ろの 2 つはボス)。絵は textures/gui/casino/symbol_&lt;名前&gt;.png(tools/gen_casino.py の SYMBOLS と同じ並び)。 */
    public static final String[] SYMBOLS = {"meadow_slime", "plains_wolf", "horned_boar", "thorn_spider", "hollow_knight", "moss_wolf_king"};
    /** リールの重み(合わせて 32)。 */
    public static final int[] WEIGHTS = {10, 8, 6, 4, 3, 1};
    /** 3 つ揃いの倍率と、左から 2 つ揃いの倍率。 */
    public static final int[] PAY3 = {6, 10, 20, 50, 150, 500}, PAY2 = {1, 1, 2, 3, 5, 20};
    /** 賭けの下限と上限(コイン)。 */
    public static final int BET_MIN = 1, BET_MAX = 10;
    /** 台を押すたびに切り替わる賭け(依頼者の決定 2026-11-21: 台の本体で賭けを切替)。 */
    public static final int[] BETS = {1, 2, 3, 5, 10};
    /** 回してから次に回せるまで(tick。画面のリールが止まるまで)。 */
    public static final int SPIN_TICKS = 36;
    /** 全員に知らせる当たりの倍率(これ以上)。 */
    public static final int ANNOUNCE = 150;
    /**
     * リーチ(左の 2 つが揃った。3 つ目で揃うかどうか。依頼者の指示 2026-11-26「射幸心を煽るように」)は 3 つ目がゆっくり止まるので、次に回せるまでが長い。
     * 上の 2 つの絵柄(STRONG_REACH_FROM 以上)のリーチは強いリーチで、もっと長い。出目と払い戻しは変えない。長さは私の判断。
     */
    public static final int REACH_TICKS = 64, STRONG_REACH_TICKS = 92, STRONG_REACH_FROM = 4;

    private Slots() {}

    public static int total() {
        int n = 0;
        for (int w : WEIGHTS) n += w;
        return n;
    }

    /** リール 1 本の出目。 */
    public static int roll(RandomSource rand) {
        int r = rand.nextInt(total());
        for (int i = 0; i < WEIGHTS.length; i++) {
            r -= WEIGHTS[i];
            if (r < 0) return i;
        }
        return 0;
    }

    public static int[] spin(RandomSource rand) {
        return new int[] {roll(rand), roll(rand), roll(rand)};
    }

    /** 出目の倍率(外れは 0)。 */
    public static int pay(int a, int b, int c) {
        if (a == b && b == c) return PAY3[a];
        return a == b ? PAY2[a] : 0;
    }

    /** リーチの段: 0 = なし、1 = リーチ、2 = 強いリーチ。 */
    public static int reach(int a, int b) {
        return a != b ? 0 : a >= STRONG_REACH_FROM ? 2 : 1;
    }

    /** 回してから次に回せるまで(tick。最後のリールが止まって結果が出るまで)。 */
    public static int spinTicks(int a, int b) {
        return switch (reach(a, b)) {
            case 1 -> REACH_TICKS;
            case 2 -> STRONG_REACH_TICKS;
            default -> SPIN_TICKS;
        };
    }

    /** 今の賭けの次の値(最後の次は最初)。 */
    public static int nextBet(int bet) {
        for (int i = 0; i < BETS.length; i++) if (BETS[i] == bet) return BETS[(i + 1) % BETS.length];
        return BETS[0];
    }

    /** 払い戻しの割合(全部の出目を数える)。 */
    public static double rtp() {
        long sum = 0;
        for (int a = 0; a < WEIGHTS.length; a++) for (int b = 0; b < WEIGHTS.length; b++) for (int c = 0; c < WEIGHTS.length; c++)
            sum += (long) WEIGHTS[a] * WEIGHTS[b] * WEIGHTS[c] * pay(a, b, c);
        double n = total();
        return sum / (n * n * n);
    }
}
