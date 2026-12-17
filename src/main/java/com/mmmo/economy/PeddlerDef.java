package com.mmmo.economy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 露天商(data/mmmo/rpg/peddlers/&lt;地域&gt;.json。依頼者の決定 2026-11-14: ゲーム内 3 日ごとに場所と品が変わる、知らせない、品は全て一点もの)。
 *
 * @param spots 店を出す場所の候補(高さは地形から)
 * @param count 1 回に並べる品の数
 * @param items 品の候補(形は店と同じ ShopDef.Entry。weight = 選ばれやすさ)
 */
public record PeddlerDef(List<Spot> spots, int count, List<Item> items) {

    public record Spot(int x, int z) {
        public static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Spot::x),
                Codec.INT.fieldOf("z").forGetter(Spot::z)
        ).apply(i, Spot::new));
    }

    public record Item(ShopDef.Entry goods, int weight) {
        public static final Codec<Item> CODEC = RecordCodecBuilder.create(i -> i.group(
                ShopDef.Entry.CODEC.fieldOf("goods").forGetter(Item::goods),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(Item::weight)
        ).apply(i, Item::new));
    }

    public static final Codec<PeddlerDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Spot.CODEC.listOf().fieldOf("spots").forGetter(PeddlerDef::spots),
            Codec.intRange(1, 30).optionalFieldOf("count", 6).forGetter(PeddlerDef::count),
            Item.CODEC.listOf().fieldOf("items").forGetter(PeddlerDef::items)
    ).apply(i, PeddlerDef::new));
}
