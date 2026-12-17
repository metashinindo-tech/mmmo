package com.mmmo.tavern;

import com.mmmo.core.balance.CardSuit;
import com.mmmo.loot.CardData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * カードの卓の相手と掛け金(data/mmmo/rpg/card_tables/&lt;卓&gt;.json。卓の場所は CardTables)。
 *
 * @param skin  相手の NPC の見た目(NPC の絵の名前)
 * @param bet   掛け金(ヴェル。勝てば 2 倍で戻る)
 * @param skill 相手の上手さ(0〜1。一番良い札を出す割合)
 * @param deck  相手のデッキ(決まった 6 枚。ボスカードを 1 枚まで入れ替えて)
 */
public record CardTableDef(String skin, long bet, double skill, List<Card> deck) {

    /** 札(boss があればそのボスカード)。 */
    public record Card(CardSuit suit, int rank, String boss) {
        public static final Codec<Card> CODEC = RecordCodecBuilder.create(i -> i.group(
                CardSuit.CODEC.optionalFieldOf("suit", CardSuit.JOKER).forGetter(Card::suit),
                Codec.INT.optionalFieldOf("rank", 0).forGetter(Card::rank),
                Codec.STRING.optionalFieldOf("boss", "").forGetter(Card::boss)
        ).apply(i, Card::new));
    }

    public static final Codec<CardTableDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("skin").forGetter(CardTableDef::skin),
            Codec.LONG.fieldOf("bet").forGetter(CardTableDef::bet),
            Codec.doubleRange(0, 1).optionalFieldOf("skill", 0.3).forGetter(CardTableDef::skill),
            Card.CODEC.listOf().fieldOf("deck").forGetter(CardTableDef::deck)
    ).apply(i, CardTableDef::new));

    public List<CardData> cards() {
        List<CardData> out = new ArrayList<>();
        for (Card c : deck) out.add(c.boss().isEmpty() ? CardData.of(c.suit(), c.rank(), List.of(), 0F, "") : com.mmmo.loot.BossCards.create(c.boss()));
        return out;
    }
}
