package com.mmmo.casino.table;

import net.minecraft.util.RandomSource;

/** トランプ 52 枚(カジノの机。札は 0〜51 の番号。数字 = 2〜14(14 = A)、印 = 0 ♠・1 ♥・2 ♦・3 ♣)。 */
public final class Deck52 {

    public static final String[] SUITS = {"♠", "♥", "♦", "♣"};
    private static final String[] RANKS = {"2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A"};

    private Deck52() {}

    public static int rank(int card) {
        return card % 13 + 2;
    }

    public static int suit(int card) {
        return card / 13;
    }

    public static int card(int rank, int suit) {
        return suit * 13 + rank - 2;
    }

    public static boolean red(int card) {
        return suit(card) == 1 || suit(card) == 2;
    }

    /** 札の字(例 "A♠")。 */
    public static String label(int card) {
        return RANKS[rank(card) - 2] + SUITS[suit(card)];
    }

    /** よく混ぜた 52 枚。 */
    public static int[] shuffled(RandomSource r) {
        int[] d = new int[52];
        for (int i = 0; i < 52; i++) d[i] = i;
        for (int i = 51; i > 0; i--) {
            int j = r.nextInt(i + 1), t = d[i];
            d[i] = d[j];
            d[j] = t;
        }
        return d;
    }
}
