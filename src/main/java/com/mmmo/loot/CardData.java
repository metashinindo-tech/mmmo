package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * カード 1 枚の記録(P2c。アイテム mmmo:card のデータコンポーネント mmmo:card と、装備の記録 mmmo:gear の card)。
 * 属性は無い(依頼者の決定 2026-11-12)。持つのは「スート・数字・効果の行の種類」だけで、値は基準表の式から出す。
 *
 * @param suit  スート(その系統の効果の行が出やすい)
 * @param rank  数字(2〜10、J = 11、Q = 12、K = 13、A = 14。ジョーカーは 0)。強さを決める
 * @param lines 効果の行(手に入れた時に抽選)
 * @param power ジョーカーの強さ(A = 1 に対する倍率。ジョーカーでなければ使わない)
 * @param boss  ボスカードの元のボス("" = 普通のカード。P2c は仕組みだけで、中身は無い)
 */
public record CardData(CardSuit suit, int rank, List<CardStat> lines, float power, String boss) {

    public static final int MIN_RANK = 2, ACE = 14;
    /** 行の数の上限(壊れたデータへの備え)。 */
    public static final int MAX_LINES = 8;

    public static final Codec<CardData> CODEC = RecordCodecBuilder.create(i -> i.group(
            CardSuit.CODEC.fieldOf("suit").forGetter(CardData::suit),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(CardData::rank),
            CardStat.CODEC.listOf().optionalFieldOf("lines", List.of()).forGetter(CardData::lines),
            Codec.FLOAT.optionalFieldOf("power", 0F).forGetter(CardData::power),
            Codec.STRING.optionalFieldOf("boss", "").forGetter(CardData::boss)
    ).apply(i, CardData::of));

    public static final StreamCodec<ByteBuf, CardData> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    /** 値を安全な範囲へ直して作る。 */
    public static CardData of(CardSuit suit, int rank, List<CardStat> lines, float power, String boss) {
        boolean joker = suit == CardSuit.JOKER;
        List<CardStat> fixed = new ArrayList<>(lines.size() > MAX_LINES ? lines.subList(0, MAX_LINES) : lines);
        return new CardData(suit, joker ? 0 : Math.max(MIN_RANK, Math.min(ACE, rank)), List.copyOf(fixed),
                joker && Float.isFinite(power) ? Math.max(0F, power) : 0F, boss);
    }

    public boolean joker() {
        return suit == CardSuit.JOKER;
    }

    /** 強さ(A = 1)。 */
    public double strength(BaselineData d) {
        return joker() ? power : Baseline.cardRank(d, rank);
    }

    /** 行 1 つの値(割合)。 */
    public double value(BaselineData d, CardStat stat) {
        return d.cards().value(stat) * strength(d);
    }

    public static String rankLabel(int rank) {
        return switch (rank) {
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            case ACE -> "A";
            default -> Integer.toString(rank);
        };
    }

    /** 名前(「スペードの A」「ジョーカー」)。 */
    public MutableComponent name() {
        if (!boss.isEmpty()) return Component.translatable("card.mmmo.boss." + boss);
        if (joker()) return Component.translatable("card.mmmo.joker");
        return Component.translatable("card.mmmo.name", Component.translatable("card.mmmo.suit." + suit.getSerializedName()), rankLabel(rank));
    }

    /** 割合の表示(2% → "2"、0.25% → "0.25")。 */
    public static String percent(double value) {
        String s = String.format(java.util.Locale.ROOT, "%.2f", value * 100);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    /** 効果の行の表示。 */
    public List<Component> describe(BaselineData d) {
        List<Component> out = new ArrayList<>(lines.size());
        for (CardStat s : lines) out.add(Component.translatable(s.nameKey(), percent(value(d, s))));
        if (!boss.isEmpty()) out.add(Component.translatable("card.mmmo.boss." + boss + ".effect"));
        return out;
    }
}
