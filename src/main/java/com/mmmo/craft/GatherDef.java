package com.mmmo.craft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * 採集ポイント 1種類の取れ高(data/mmmo/rpg/gathering/&lt;ブロック名&gt;.json)。
 *
 * @param drops   取れる物(1つずつ確率で抽選)
 * @param respawn 採ってから戻るまで(tick)
 */
public record GatherDef(List<Drop> drops, int respawn) {

    /** 取れる物 1つ。数は min〜max、出る確率 chance。 */
    public record Drop(ResourceLocation item, int min, int max, double chance) {
        public static final Codec<Drop> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Drop::item),
                Codec.intRange(1, 64).optionalFieldOf("min", 1).forGetter(Drop::min),
                Codec.intRange(1, 64).optionalFieldOf("max", 1).forGetter(Drop::max),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 1.0).forGetter(Drop::chance)
        ).apply(i, Drop::new));
    }

    public static final Codec<GatherDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Drop.CODEC.listOf().fieldOf("drops").forGetter(GatherDef::drops),
            Codec.intRange(20, 72000).optionalFieldOf("respawn", 1200).forGetter(GatherDef::respawn)
    ).apply(i, GatherDef::new));
}
