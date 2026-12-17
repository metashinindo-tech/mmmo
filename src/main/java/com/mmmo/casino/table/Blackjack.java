package com.mmmo.casino.table;

import java.util.List;

/**
 * ブラックジャックの決まり(依頼者の決定 2026-11-21: 引く・止める・倍賭け。純関数)。絵札は 10、A は 11 か 1。配り手は 17 以上で止まる。
 * 払い戻し(賭けた分を含む): 最初の 2 枚で 21(ブラックジャック)= 3 倍(2026-11-27 に 2.5 倍から)、勝ち = 2 倍、同じ = 賭けが戻る。
 */
public final class Blackjack {

    public static final int DEALER_STAND = 17;

    private Blackjack() {}

    public static int total(List<Integer> cards) {
        int sum = 0, aces = 0;
        for (int c : cards) {
            int r = Deck52.rank(c);
            if (r == 14) {
                aces++;
                sum += 11;
            } else {
                sum += Math.min(r, 10);
            }
        }
        while (sum > 21 && aces-- > 0) sum -= 10;
        return sum;
    }

    public static boolean natural(List<Integer> cards) {
        return cards.size() == 2 && total(cards) == 21;
    }

    /** 払い戻し(コイン)。playerNatural・dealerNatural = 最初の 2 枚で 21。 */
    public static long payout(int bet, List<Integer> player, List<Integer> dealer) {
        int p = total(player), d = total(dealer);
        if (p > 21) return 0;
        boolean pn = natural(player), dn = natural(dealer);
        if (pn || dn) return pn && dn ? bet : pn ? bet * 3L : 0;   // ブラックジャックは 3 倍(2026-11-27「全体的にもう少し勝ちやすく」。前は 2.5 倍)
        if (d > 21 || p > d) return bet * 2L;
        return p == d ? bet : 0;
    }
}
