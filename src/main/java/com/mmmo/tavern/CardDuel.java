package com.mmmo.tavern;

import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.annotation.Nullable;

/**
 * 酒場カードゲーム「星取り」の決まり(依頼者の決定 2026-11-26 で置き換え。純関数でサーバーでもテストできる)。
 * <ul>
 *   <li>デッキは決まった 6 枚(FIXED: A・3・5・9・J・K。A は 1)。自分の持っているカードで組む(スートは問わない)。
 *       ボスカードは 1 枚だけ、6 枚のどれかと入れ替えて入れられる。数字は入れ替えた札の数字を引き継ぐ(deckValues)。</li>
 *   <li>始めから 6 枚全部が手札。両方の残りの札はいつも見える。</li>
 *   <li>星の札 STARS(1・1・2・2・3・3)を混ぜて伏せ、毎ターン 1 枚めくる。そのターンに取れる星の数(前の引き分けの持ち越しを足す)。</li>
 *   <li>前のターンに負けた方が「大が勝つ/小が勝つ」を決める(1 ターン目は乱数、引き分けの後は前と同じ人)。</li>
 *   <li>両方が 1 枚を伏せて出し、同時にめくる。勝った方が星を取る。同じ数字は星を次へ持ち越す。</li>
 *   <li>先に TARGET 個で勝ち。星の札が尽きたら多い方。同じなら引き分け。</li>
 *   <li>ボスカードの効果(地域ごとに 1 種: EFFECTS)。札をめくった時に出る。</li>
 * </ul>
 */
public final class CardDuel {

    public static final int DECK = 6, TARGET = 7;
    /** 決まった 6 枚の数字(A = 1、J = 11、K = 13)。 */
    public static final int[] FIXED = {1, 3, 5, 9, 11, 13};
    /** 星の札。 */
    public static final int[] STARS = {1, 1, 2, 2, 3, 3};
    /** NPC の読み外し(上手な NPC でも、大きな星で捨て札を、小さな星で強い札を出す割合)。 */
    public static final double NPC_BLUFF = 0.25;

    /** ボスカードの効果(依頼者の決定 2026-11-26: 地域ごとに 1 種)。 */
    public enum Effect {
        /** 勝てば星を 2 倍取る。 */
        DOUBLE,
        /** 勝つと、取った星に加えて相手の星を 1 つ奪う。 */
        STEAL,
        /** 負けても星は相手に渡らず、次のターンへ持ち越す。 */
        GUARD,
        /** このターンは大と小が逆になる。 */
        REVERSE,
        /** 次のターンの大か小かを自分が決める(勝ち負けに関わらず)。 */
        FORESIGHT,
        /** 出した後、この札は手札へ戻る(1 勝負に 1 回)。 */
        RECALL;

        public String key() {
            return "mmmo.cards.fx." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** ボス → 効果。リーフェ = 倍取り、エルダ = 呼び戻し、カルム = 横取り、グラシエ = 守り、ノクト = 見通し、アシュヴェル = 逆転。 */
    public static final Map<String, Effect> EFFECTS = Map.ofEntries(
            Map.entry(BossCards.WARDEN, Effect.DOUBLE), Map.entry(BossCards.CHIEF, Effect.DOUBLE), Map.entry(BossCards.WOLF_LORD, Effect.DOUBLE),
            Map.entry(BossCards.BOAR_LORD, Effect.DOUBLE), Map.entry(BossCards.SLIME_LORD, Effect.DOUBLE), Map.entry(BossCards.STAR, Effect.DOUBLE),
            Map.entry(BossCards.KING, Effect.RECALL), Map.entry(BossCards.ANCIENT, Effect.RECALL), Map.entry(BossCards.KNIGHT, Effect.RECALL),
            Map.entry(BossCards.SHADOW, Effect.RECALL), Map.entry(BossCards.OWL, Effect.RECALL),
            Map.entry(BossCards.SERPENT, Effect.STEAL), Map.entry(BossCards.LION, Effect.STEAL), Map.entry(BossCards.QUEEN, Effect.STEAL),
            Map.entry(BossCards.TAX, Effect.STEAL), Map.entry(BossCards.MOTH, Effect.STEAL),
            Map.entry(com.mmmo.loot.GlacieBossCards.LEOPARD, Effect.GUARD), Map.entry(com.mmmo.loot.GlacieBossCards.APE, Effect.GUARD),
            Map.entry(com.mmmo.loot.GlacieBossCards.AGENT, Effect.GUARD),
            Map.entry(BossCards.PROCESSION, Effect.FORESIGHT), Map.entry(BossCards.HERMIT, Effect.FORESIGHT), Map.entry(BossCards.WHALE, Effect.FORESIGHT),
            Map.entry(BossCards.ORCHESTRA, Effect.FORESIGHT),
            Map.entry(BossCards.PHOENIX, Effect.REVERSE), Map.entry(BossCards.ASH_KING, Effect.REVERSE));   // 灰都 = 逆転(灰に沈む王 2026-11-30)

    private CardDuel() {}

    /** 札の数字(A = 1。ボスカードとジョーカーは 0 = デッキの中で決まる)。 */
    public static int value(CardData c) {
        if (c == null || c.joker() || boss(c)) return 0;
        return c.rank() == 14 ? 1 : c.rank();
    }

    /** ボスカードの効果(ボスでなければ null。表に無いボスは逆転)。 */
    @Nullable
    public static Effect effect(CardData c) {
        if (!boss(c)) return null;
        return EFFECTS.getOrDefault(c.boss(), Effect.REVERSE);
    }

    /** デッキの札ごとの数字(ボスカードは入れ替えた札 = 6 枚のうち欠けている数字)。空の枠は 0。 */
    public static int[] deckValues(List<CardData> slots) {
        int[] out = new int[slots.size()];
        List<Integer> left = new ArrayList<>();
        for (int f : FIXED) left.add(f);
        for (int i = 0; i < slots.size(); i++) {
            out[i] = value(slots.get(i));
            if (out[i] > 0) left.remove(Integer.valueOf(out[i]));
        }
        for (int i = 0; i < slots.size(); i++) if (boss(slots.get(i))) out[i] = left.isEmpty() ? 0 : left.get(0);
        return out;
    }

    /** デッキのボスカードの説明(相手に見せる)。無ければ null。 */
    @Nullable
    public static net.minecraft.network.chat.Component bossNotice(List<CardData> deck) {
        int[] v = deckValues(deck);
        for (int i = 0; i < deck.size(); i++) {
            CardData c = deck.get(i);
            if (!boss(c)) continue;
            return net.minecraft.network.chat.Component.translatable("mmmo.cards.rival_boss", net.minecraft.network.chat.Component.translatable("card.mmmo.boss." + c.boss()),
                    label(v[i]), net.minecraft.network.chat.Component.translatable(effect(c).key() + ".desc"));
        }
        return null;
    }

    /** 数字の見せ方(A・J・K)。 */
    public static String label(int v) {
        return switch (v) {
            case 1 -> "A";
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            default -> Integer.toString(v);
        };
    }

    public static boolean boss(CardData c) {
        return c != null && !c.boss().isEmpty();
    }

    /** 置ける札か(決まった 6 枚の数字か、ボスカード)。 */
    public static boolean usable(CardData c) {
        if (boss(c)) return true;
        int v = value(c);
        for (int f : FIXED) if (f == v) return true;
        return false;
    }

    /** デッキとして使えるか(決まった 6 枚、またはそのうち 1 枚をボスカード 1 枚に替えた物)。 */
    public static boolean valid(List<CardData> deck) {
        if (deck.size() != DECK) return false;
        List<Integer> need = new ArrayList<>();
        for (int f : FIXED) need.add(f);
        int bosses = 0;
        for (CardData c : deck) {
            if (boss(c)) {
                bosses++;
                continue;
            }
            if (!need.remove(Integer.valueOf(value(c)))) return false;
        }
        return bosses <= 1 && need.size() == bosses;
    }

    /** 数字だけの勝ち(0 = 席 0、1 = 席 1、-1 = 引き分け)。high = 大きい方が勝つ。 */
    public static int winner(int a, int b, boolean high) {
        if (a == b) return -1;
        return (a > b) == high ? 0 : 1;
    }

    /**
     * 1 ターンの結果。winner = 勝った席(-1 = 引き分け)、gain = 席ごとの星の増減、carry = 次へ持ち越す星、declarer = 次に大小を決める席、
     * recall = 札が手札へ戻る席ごと。
     */
    public record Outcome(int winner, int[] gain, int carry, int declarer, boolean[] recall) {}

    /**
     * 1 ターンを決める。v = 席ごとの数字、e = 席ごとのボスの効果(無ければ null)、pot = 取れる星(めくった星 + 持ち越し)、
     * stars = 今の星、declarer = 今のターンに大小を決めた席、recallUsed = 呼び戻しをもう使った席。
     */
    public static Outcome resolve(int[] v, Effect[] e, boolean high, int pot, int[] stars, int declarer, boolean[] recallUsed) {
        int flips = (e[0] == Effect.REVERSE ? 1 : 0) + (e[1] == Effect.REVERSE ? 1 : 0);
        int w = winner(v[0], v[1], flips % 2 == 1 ? !high : high);
        int[] gain = new int[2];
        int carry = 0, next = declarer;
        if (w < 0) {
            carry = pot;
        } else {
            int l = 1 - w;
            next = l;
            if (e[l] == Effect.GUARD) {
                carry = pot;   // 守り: 星は渡さず次へ
            } else {
                gain[w] += pot * (e[w] == Effect.DOUBLE ? 2 : 1);
                if (e[w] == Effect.STEAL && stars[l] > 0) {
                    gain[w]++;
                    gain[l]--;
                }
            }
        }
        boolean f0 = e[0] == Effect.FORESIGHT, f1 = e[1] == Effect.FORESIGHT;
        if (f0 != f1) next = f0 ? 0 : 1;   // 見通し: 次の大小は自分が決める(両方なら決まりどおり)
        boolean[] recall = {e[0] == Effect.RECALL && !recallUsed[0], e[1] == Effect.RECALL && !recallUsed[1]};
        return new Outcome(w, gain, carry, next, recall);
    }

    /** 勝負が終わったか(誰かが TARGET に届いたか、星の札が尽きた)。 */
    public static boolean over(int[] stars, int starsLeft) {
        return stars[0] >= TARGET || stars[1] >= TARGET || starsLeft <= 0;
    }

    /** 終わった時の勝った席(-1 = 引き分け)。 */
    public static int result(int[] stars) {
        return stars[0] == stars[1] ? -1 : stars[0] > stars[1] ? 0 : 1;
    }

    // ---- NPC の考え方

    /** high の向きでの札の強さ(大きいほど勝ちやすい。逆転の札は向きを逆に見る)。 */
    public static int strength(int v, @Nullable Effect e, boolean high) {
        boolean h = e == Effect.REVERSE ? !high : high;
        return h ? v : 14 - v;
    }

    /**
     * NPC の決める大小(true = 大が勝つ)。skill の割合で「自分の一番強い札が相手の一番強い札をより上回る向き」を選び、残りは乱数。
     * mine・theirs = 残りの札の数字、me・te = その効果。
     */
    public static boolean declare(int[] mine, Effect[] me, int[] theirs, Effect[] te, double skill, Random rnd) {
        if (mine.length == 0 || rnd.nextDouble() >= skill) return rnd.nextBoolean();
        int hi = best(mine, me, true) - best(theirs, te, true), lo = best(mine, me, false) - best(theirs, te, false);
        return hi >= lo;
    }

    private static int best(int[] v, Effect[] e, boolean high) {
        int b = 0;
        for (int i = 0; i < v.length; i++) b = Math.max(b, strength(v[i], e[i], high));
        return b;
    }

    /**
     * NPC の出す札(残りの札の番号)。skill の割合で考えて出し、残りは乱数。
     * 考え方: 取れる星が残りの星の平均以上なら一番強い札、少なければ一番弱い札(捨て札)。NPC_BLUFF の割合で逆にする(読み外し)。
     * 倍取り・横取りは大きな星で強い札に数える。
     */
    public static int choose(int[] mine, Effect[] me, boolean high, int pot, double avgLeft, double skill, Random rnd) {
        if (mine.length == 0) return -1;
        if (rnd.nextDouble() >= skill) return rnd.nextInt(mine.length);
        boolean big = pot >= avgLeft;
        if (rnd.nextDouble() < NPC_BLUFF) big = !big;
        int pick = 0;
        double bestScore = Double.NaN;
        for (int i = 0; i < mine.length; i++) {
            double s = strength(mine[i], me[i], high);
            if (big && (me[i] == Effect.DOUBLE || me[i] == Effect.STEAL)) s += 3;
            double score = big ? s : -s;
            if (Double.isNaN(bestScore) || score > bestScore) {
                bestScore = score;
                pick = i;
            }
        }
        return pick;
    }

    /** 星の札の山を混ぜる。 */
    public static List<Integer> shuffledStars(Random rnd) {
        List<Integer> out = new ArrayList<>();
        for (int s : STARS) out.add(s);
        java.util.Collections.shuffle(out, rnd);
        return out;
    }
}
