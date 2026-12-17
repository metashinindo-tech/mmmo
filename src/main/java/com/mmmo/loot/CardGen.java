package com.mmmo.loot;

import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/** カードを乱数で作る(パックの中身)。確率と行の数は基準表の cards。 */
public final class CardGen {

    private static final CardSuit[] SUITS = {CardSuit.SPADE, CardSuit.CLUB, CardSuit.HEART, CardSuit.DIAMOND};

    private CardGen() {}

    /** 1 枚。ジョーカーは jokerChance、他は 4 つのスートが同じ確率。数字は rankWeights の重み。 */
    public static CardData random(BaselineData d, RandomSource rnd) {
        BaselineData.Cards c = d.cards();
        if (rnd.nextDouble() < c.jokerChance()) {
            float power = (float) (c.jokerMin() + (c.jokerMax() - c.jokerMin()) * rnd.nextDouble());
            return CardData.of(CardSuit.JOKER, 0, lines(c, CardSuit.JOKER, rnd), power, "");
        }
        CardSuit suit = SUITS[rnd.nextInt(SUITS.length)];
        return CardData.of(suit, rank(c, rnd), lines(c, suit, rnd), 0F, "");
    }

    /** 数字(2〜A)。 */
    public static int rank(BaselineData.Cards c, RandomSource rnd) {
        double total = 0;
        for (double w : c.rankWeights()) total += w;
        double roll = rnd.nextDouble() * total;
        for (int k = 0; k < c.rankWeights().size(); k++) {
            roll -= c.rankWeights().get(k);
            if (roll < 0) return Math.min(CardData.ACE, CardData.MIN_RANK + k);
        }
        return CardData.MIN_RANK;
    }

    /** 効果の行(同じ種類は 1 枚に 1 つまで)。スートの系統が suitBias の確率で出る。ジョーカーは全種類から同じ確率。 */
    public static List<CardStat> lines(BaselineData.Cards c, CardSuit suit, RandomSource rnd) {
        List<CardStat> own = new ArrayList<>(), other = new ArrayList<>();
        for (CardStat s : CardStat.values()) (s.suit() == suit ? own : other).add(s);
        List<CardStat> out = new ArrayList<>();
        int n = Math.min(c.lines(), CardStat.values().length);
        while (out.size() < n) {
            List<CardStat> pool = !own.isEmpty() && (other.isEmpty() || rnd.nextDouble() < c.suitBias()) ? own : other;
            out.add(pool.remove(rnd.nextInt(pool.size())));
        }
        return out;
    }
}
