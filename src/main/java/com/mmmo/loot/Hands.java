package com.mmmo.loot;

import com.mmmo.core.balance.CardSuit;
import java.util.ArrayList;
import java.util.List;

/** 役の判定(純関数)。ジョーカーは数えない。ストレートとフラッシュの系統は、ジョーカーでないカードが 5 枚の時だけ。 */
public final class Hands {

    /** @param suit フラッシュの系統のスート(それ以外の役は JOKER = なし) */
    public record Result(Hand hand, CardSuit suit) {
        public static final Result NONE = new Result(Hand.NONE, CardSuit.JOKER);
    }

    private Hands() {}

    public static Result evaluate(List<CardData> all) {
        List<CardData> cards = new ArrayList<>(5);
        for (CardData c : all) if (!c.joker() && cards.size() < 5) cards.add(c);
        if (cards.size() < 2) return Result.NONE;
        int[] count = new int[CardData.ACE + 1];
        int min = CardData.ACE, max = CardData.MIN_RANK;
        boolean sameSuit = true;
        for (CardData c : cards) {
            count[c.rank()]++;
            min = Math.min(min, c.rank());
            max = Math.max(max, c.rank());
            sameSuit &= c.suit() == cards.get(0).suit();
        }
        int top = 0, second = 0;
        for (int n : count) {
            if (n > top) {
                second = top;
                top = n;
            } else if (n > second) {
                second = n;
            }
        }
        boolean five = cards.size() == 5;
        boolean flush = five && sameSuit;
        // A は 10-J-Q-K-A と A-2-3-4-5 の両方に使える
        boolean wheel = count[CardData.ACE] == 1 && count[2] == 1 && count[3] == 1 && count[4] == 1 && count[5] == 1;
        boolean straight = five && top == 1 && (max - min == 4 || wheel);
        CardSuit suit = flush ? cards.get(0).suit() : CardSuit.JOKER;
        Hand hand;
        if (flush && straight && min == 10) hand = Hand.ROYAL;
        else if (flush && straight) hand = Hand.STRAIGHT_FLUSH;
        else if (top >= 4) hand = Hand.FOUR;
        else if (top == 3 && second >= 2) hand = Hand.FULL_HOUSE;
        else if (flush) hand = Hand.FLUSH;
        else if (straight) hand = Hand.STRAIGHT;
        else if (top == 3) hand = Hand.THREE;
        else if (top == 2 && second == 2) hand = Hand.TWO_PAIR;
        else if (top == 2) hand = Hand.ONE_PAIR;
        else hand = Hand.NONE;
        return new Result(hand, suit);
    }
}
