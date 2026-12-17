package com.mmmo.casino;

import net.minecraft.util.RandomSource;

/**
 * スロットの演出の脚本(依頼者の指示 2026-11-27「パチンコや演出について調べて理論化し、演出豪華に射幸心を煽るように」。考え方は docs/notes/p4-casino-fx.md)。
 * 出目はレバーで先に決まり(Slots)、演出はその出目を「どう見せるか」だけ。払い戻しと当たりの見込みは変えない。
 * 演出ごとに、出目の種類(外れ・リーチ外れ・当たり・強い絵柄の当たり・最上の絵柄の当たり)で出る重みを変え、
 * 色や段が上がるほど当たりの見込み(信頼度)が上がるようにする。虹は当たりの時だけ(確定)。数値は私の判断(GameTest slotShowReliability で単調さを確かめる)。
 * サーバーが決めて台の様子(SlotStatePayload の show)で送り、長さ(ticks)は両側で同じ式。
 */
public final class SlotShow {

    /** 色の段(予告・カットイン): 無し・青・緑・赤・金・虹。 */
    public static final int NONE = 0, BLUE = 1, GREEN = 2, RED = 3, GOLD = 4, RAINBOW = 5;
    /** リーチの発展: 無し・リーチ・スーパーリーチ・王のリーチ。 */
    public static final int NO_REACH = 0, REACH = 1, SUPER = 2, KING = 3;
    /** 出目の種類。 */
    public static final int LOSE = 0, REACH_LOSE = 1, HIT = 2, BIG_HIT = 3, JACKPOT = 4;

    /** フリーズ(暗転して止まる)の長さと、発展ごとの結果が出るまでの長さ(tick。フリーズの分は別)。 */
    public static final int FREEZE_TICKS = 40;
    public static final int[] DEVELOP_TICKS = {Slots.SPIN_TICKS, Slots.REACH_TICKS, Slots.STRONG_REACH_TICKS, 130};

    /** 変動の始まりの予告(台の灯りの色)の重み [出目の種類][色]。 */
    public static final int[][] NOTICE = {
            {850, 120, 30, 0, 0, 0},
            {450, 300, 180, 67, 3, 0},
            {250, 250, 250, 200, 50, 0},
            {100, 100, 200, 350, 200, 50},
            {0, 0, 0, 300, 400, 300}};
    /** リーチの発展の重み [出目の種類][発展]。リーチは左の 2 つが揃った時だけ。 */
    public static final int[][] DEVELOP = {
            {100, 0, 0, 0},
            {0, 80, 18, 2},
            {0, 35, 50, 15},
            {0, 10, 45, 45},
            {0, 0, 20, 80}};
    /** 群予告(魔物の群れが台の前を横切る。リーチの時だけ)の割合(%)[出目の種類]。 */
    public static final int[] SWARM = {0, 5, 35, 55, 80};
    /** 3 つ目が止まる前のカットインの重み [出目の種類][色]。リーチの時だけ。 */
    public static final int[][] CUTIN = {
            {100, 0, 0, 0, 0, 0},
            {600, 250, 100, 45, 5, 0},
            {200, 100, 250, 300, 150, 0},
            {50, 0, 100, 400, 350, 100},
            {0, 0, 0, 100, 500, 400}};
    /** フリーズ(プレミア。回す前に暗転して止まる)の割合(%)[出目の種類]。 */
    public static final int[] FREEZE = {0, 0, 0, 8, 50};

    private SlotShow() {}

    /** 出目の種類。 */
    public static int kind(int a, int b, int c) {
        if (a != b) return LOSE;
        if (b != c) return REACH_LOSE;
        int top = Slots.SYMBOLS.length - 1;
        if (a == top) return JACKPOT;
        return a >= Slots.STRONG_REACH_FROM ? BIG_HIT : HIT;
    }

    /** 出目の演出を決める(詰めた値)。 */
    public static int plan(int a, int b, int c, RandomSource r) {
        int k = kind(a, b, c);
        int notice = pick(NOTICE[k], r);
        int develop = pick(DEVELOP[k], r);
        boolean reach = develop > NO_REACH;
        boolean swarm = reach && r.nextInt(100) < SWARM[k];
        int cutin = reach ? pick(CUTIN[k], r) : NONE;
        boolean freeze = r.nextInt(100) < FREEZE[k];
        return pack(notice, swarm, develop, cutin, freeze);
    }

    public static int pack(int notice, boolean swarm, int develop, int cutin, boolean freeze) {
        return notice | (swarm ? 1 : 0) << 3 | develop << 4 | cutin << 6 | (freeze ? 1 : 0) << 9;
    }

    public static int notice(int plan) {
        return plan & 7;
    }

    public static boolean swarm(int plan) {
        return (plan >> 3 & 1) != 0;
    }

    public static int develop(int plan) {
        return plan >> 4 & 3;
    }

    public static int cutin(int plan) {
        return plan >> 6 & 7;
    }

    public static boolean freeze(int plan) {
        return (plan >> 9 & 1) != 0;
    }

    /** フリーズの長さ(リールが回り始めるまで)。 */
    public static int pre(int plan) {
        return freeze(plan) ? FREEZE_TICKS : 0;
    }

    /** レバーから結果が出るまで(tick。サーバーの次に回せるまでと、クライアントのリールで同じ)。 */
    public static int ticks(int plan) {
        return pre(plan) + DEVELOP_TICKS[develop(plan)];
    }

    /**
     * 演出の値 value が出た時の、3 つ揃い(当たり)の見込み(全部の出目の重みから。table = NOTICE・DEVELOP・CUTIN のどれか)。値が出ない時は -1。
     * GameTest と notes の信頼度の表に使う。
     */
    public static double reliability(int[][] table, int value) {
        double[] p = kindChances();
        double all = 0, hit = 0;
        for (int k = 0; k < p.length; k++) {
            int sum = 0;
            for (int w : table[k]) sum += w;
            double q = p[k] * table[k][value] / sum;
            all += q;
            if (k >= HIT) hit += q;
        }
        return all <= 0 ? -1 : hit / all;
    }

    /** 群予告・フリーズの見込み(割合の表)。 */
    public static double reliability(int[] percent) {
        double[] p = kindChances();
        double all = 0, hit = 0;
        for (int k = 0; k < p.length; k++) {
            double q = p[k] * percent[k] / 100.0;
            all += q;
            if (k >= HIT) hit += q;
        }
        return all <= 0 ? -1 : hit / all;
    }

    /** 出目の種類ごとの割合(リールの重みから)。 */
    public static double[] kindChances() {
        double[] p = new double[5];
        int n = 0;
        for (int w : Slots.WEIGHTS) n += w;
        for (int a = 0; a < Slots.WEIGHTS.length; a++) for (int b = 0; b < Slots.WEIGHTS.length; b++) for (int c = 0; c < Slots.WEIGHTS.length; c++)
            p[kind(a, b, c)] += (double) Slots.WEIGHTS[a] * Slots.WEIGHTS[b] * Slots.WEIGHTS[c] / ((double) n * n * n);
        return p;
    }

    private static int pick(int[] weights, RandomSource r) {
        int sum = 0;
        for (int w : weights) sum += w;
        int x = r.nextInt(sum);
        for (int i = 0; i < weights.length; i++) {
            x -= weights[i];
            if (x < 0) return i;
        }
        return 0;
    }
}
