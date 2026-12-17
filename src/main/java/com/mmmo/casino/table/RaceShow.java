package com.mmmo.casino.table;

/**
 * 魔物レースの走りの筋(依頼者の指示 2026-11-27「競馬なら逆転まくり」。純関数。サーバーで決めた着順 script はそのまま、途中の見せ方だけ)。
 * 枠ごとに脚質(逃げ・先行・差し・追い込み)を種から決め、走る速さ = 脚質の傾き + 揺れ。速さを積み上げた進みを、その着順のゴールの時刻にちょうど 1 になるよう割る
 * (着順と着く時刻は変わらない。速さは常に正なので後ろへは戻らない)。1 着は 7 割が追い込み・3 割が差しで、途中は後ろに居て最後に抜く。
 * 逃げと先行は前半に飛ばして後半に垂れる。数値は私の判断(GameTest raceShowReverses で、先頭が何度も替わり、1 着が半ばで先頭に居ない事が多いのを確かめる)。
 */
public final class RaceShow {

    public static final int ESCAPE = 0, FRONT = 1, STALK = 2, CLOSER = 3;
    /** 脚質ごとの速さ = a + b × 進んだ割合(s)。 */
    private static final double[][] STYLE = {{1.25, -0.5}, {1.1, -0.2}, {0.92, 0.16}, {0.75, 0.5}};
    /** 揺れの大きさ(ゆっくりした波と、細かい波)。速さの一番低い所は 0.2(後ろへは戻らない)。 */
    private static final double WOBBLE = 0.4, WOBBLE2 = 0.15;

    private RaceShow() {}

    private static int rank(int[] script, int lane) {
        for (int k = 0; k < PoolZones.RUNNERS; k++) if (script[k] == lane) return k;
        return 0;
    }

    private static int hash(int[] script, int lane) {
        int h = (script[PoolZones.RUNNERS] * 31 + lane * 977 + 12345) * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & 0x7FFFFFFF;
    }

    /** 枠 lane の脚質。 */
    public static int style(int[] script, int lane) {
        int h = hash(script, lane);
        if (rank(script, lane) == 0) return h % 10 < 7 ? CLOSER : STALK;
        return h % 4;
    }

    /** 枠 lane の魔物の進み(0 = スタート、1 = ゴール)。t = 走り始めてからの tick。 */
    public static double progress(int[] script, int lane, double t) {
        int rank = rank(script, lane), h = hash(script, lane), st = style(script, lane);
        double end = RaceTable.WIN_TICKS + rank * RaceTable.GAP_TICKS;
        double s = Math.max(0, Math.min(1, t / end));
        double f = 1.5 + 0.5 * ((h >> 4) % 3), phi = (h >> 8) % 628 / 100.0, f2 = 5 + (h >> 12) % 2, phi2 = (h >> 16) % 628 / 100.0;
        double[] k = STYLE[st];
        return integral(k[0], k[1], f, phi, f2, phi2, s) / integral(k[0], k[1], f, phi, f2, phi2, 1);
    }

    private static double integral(double a, double b, double f, double phi, double f2, double phi2, double s) {
        double w = 2 * Math.PI * f, w2 = 2 * Math.PI * f2;
        return a * s + b * s * s / 2 + WOBBLE * (Math.cos(phi) - Math.cos(w * s + phi)) / w + WOBBLE2 * (Math.cos(phi2) - Math.cos(w2 * s + phi2)) / w2;
    }

    /** t の時の先頭の枠。 */
    public static int leader(int[] script, double t) {
        int best = 0;
        double top = -1;
        for (int i = 0; i < PoolZones.RUNNERS; i++) {
            double p = progress(script, i, t);
            if (p > top + 1e-9) {
                top = p;
                best = i;
            }
        }
        return best;
    }
}
