package com.mmmo.casino.table;

import net.minecraft.util.RandomSource;

/**
 * ポーカーの役と決まり(依頼者の決定: 配り手と 5 枚、1 回だけ替える。純関数)。
 * 勝ち負け: 配り手より上の役なら勝ちで、払い戻しは役の倍率(PAY。賭けた分を含む)。同じ役で札が強いか全く同じなら賭けが戻る。それ以外は負け。
 * 倍率は、決まった替え方(hold)どうしで 20 万回試して払い戻しの割合が 97 % 前後になるよう決めた(GameTest pokerPays)。
 * 2026-11-27: 同じ役で数字が上なら勝ちにした(倍率はそのまま: 依頼者の決定)。払い戻しの割合は 111 % 前後。
 */
public final class PokerHands {

    public static final int HIGH = 0, PAIR = 1, TWO_PAIR = 2, TRIPS = 3, STRAIGHT = 4, FLUSH = 5, FULL = 6, QUADS = 7, STRAIGHT_FLUSH = 8;
    /** 役ごとの払い戻しの倍率(役なしでは勝てない)。私の判断の初期値。 */
    public static final int[] PAY = {0, 2, 2, 3, 3, 3, 5, 10, 50};

    private PokerHands() {}

    /** 手の強さ(大きいほど強い。上の桁が役、下が比べる札)。 */
    public static long score(int[] hand) {
        int[] count = new int[15];
        boolean flush = true;
        for (int c : hand) {
            count[Deck52.rank(c)]++;
            flush &= Deck52.suit(c) == Deck52.suit(hand[0]);
        }
        // 枚数の多い順、同じなら数字の大きい順に並べる
        long order = 0;
        int most = 0, second = 0, distinct = 0;
        for (int n = 4; n >= 1; n--) for (int r = 14; r >= 2; r--) {
            if (count[r] != n) continue;
            order = order * 15 + r;
            distinct++;
            if (most == 0) most = n;
            else if (second == 0) second = n;
        }
        boolean straight = false;
        int high = 0;
        if (distinct == 5) {
            int max = 0, min = 15;
            for (int r = 2; r <= 14; r++) if (count[r] > 0) {
                max = Math.max(max, r);
                min = Math.min(min, r);
            }
            if (max - min == 4) {
                straight = true;
                high = max;
            } else if (count[14] > 0 && count[5] > 0 && count[4] > 0 && count[3] > 0 && count[2] > 0) {
                straight = true;
                high = 5;
            }
        }
        int cat = straight && flush ? STRAIGHT_FLUSH : most == 4 ? QUADS : most == 3 && second == 2 ? FULL : flush ? FLUSH : straight ? STRAIGHT
                : most == 3 ? TRIPS : most == 2 && second == 2 ? TWO_PAIR : most == 2 ? PAIR : HIGH;
        return cat * 1_000_000L + (straight ? high : order);
    }

    public static int category(long score) {
        return (int) (score / 1_000_000L);
    }

    /** 払い戻し(コイン)。 */
    public static long payout(int bet, int[] player, int[] dealer) {
        long a = score(player), b = score(dealer);
        int ca = category(a), cb = category(b);
        // 同じ役で数字が上なら勝ち(倍率はそのまま。依頼者の決定 2026-11-27「ディーラー強くない？」。前は賭けが戻るだけ)。役なしどうしは今まで通り戻るだけ
        if (ca > cb || (ca == cb && ca > HIGH && a > b)) return (long) bet * PAY[ca];
        return ca == cb && a >= b ? bet : 0;
    }

    /**
     * 配り手の替え方(残す札 = true): 出来ている役(ストレート以上)は全部残す。同じ数字の組は残す。同じ印 4 枚か、両端の空いた続き 4 枚はそれを残す。
     * どれも無ければ J 以上を残し、それも無ければ一番大きい 1 枚を残す。
     */
    public static boolean[] hold(int[] hand) {
        boolean[] keep = new boolean[5];
        int cat = category(score(hand));
        if (cat >= STRAIGHT) {
            java.util.Arrays.fill(keep, true);
            return keep;
        }
        int[] count = new int[15], suits = new int[4];
        for (int c : hand) {
            count[Deck52.rank(c)]++;
            suits[Deck52.suit(c)]++;
        }
        if (cat >= PAIR) {
            for (int i = 0; i < 5; i++) keep[i] = count[Deck52.rank(hand[i])] >= 2;
            return keep;
        }
        for (int s = 0; s < 4; s++) if (suits[s] == 4) {
            for (int i = 0; i < 5; i++) keep[i] = Deck52.suit(hand[i]) == s;
            return keep;
        }
        for (int drop = 0; drop < 5; drop++) {
            int min = 15, max = 0;
            for (int i = 0; i < 5; i++) if (i != drop) {
                min = Math.min(min, Deck52.rank(hand[i]));
                max = Math.max(max, Deck52.rank(hand[i]));
            }
            // 役なしなので 4 枚は全部違う数字。幅が 3 で、両端(2 と A)に掛からなければ両側が空いている
            if (max - min == 3 && min > 2 && max < 14) {
                for (int i = 0; i < 5; i++) keep[i] = i != drop;
                return keep;
            }
        }
        boolean any = false;
        int best = 0;
        for (int i = 0; i < 5; i++) {
            keep[i] = Deck52.rank(hand[i]) >= 11;
            any |= keep[i];
            if (Deck52.rank(hand[i]) > Deck52.rank(hand[best])) best = i;
        }
        if (!any) keep[best] = true;
        return keep;
    }

    /** 払い戻しの割合の見積もり(客も配り手も hold の替え方で n 回)。 */
    public static double rtp(RandomSource r, int n) {
        long back = 0;
        for (int k = 0; k < n; k++) {
            int[] d = Deck52.shuffled(r);
            int[] p = new int[5], q = new int[5];
            System.arraycopy(d, 0, p, 0, 5);
            System.arraycopy(d, 5, q, 0, 5);
            int pos = 10;
            for (int[] h : new int[][] {p, q}) {
                boolean[] keep = hold(h);
                for (int i = 0; i < 5; i++) if (!keep[i]) h[i] = d[pos++];
            }
            back += payout(1, p, q);
        }
        return back / (double) n;
    }
}
