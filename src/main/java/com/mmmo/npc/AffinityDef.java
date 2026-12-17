package com.mmmo.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * NPC との親交の好み(data/mmmo/rpg/affinity/&lt;NPC&gt;.json。書くのは tools/gen_affinity.py)。
 *
 * @param loved    大好きな品
 * @param liked    好きな品
 * @param disliked 苦手な品
 * @param returns  段が上がった時のお返し(段 1〜4 の順。足りなければ最後の物)
 */
public record AffinityDef(List<ResourceLocation> loved, List<ResourceLocation> liked, List<ResourceLocation> disliked, List<Gift> returns) {

    public record Gift(ResourceLocation item, int count) {
        public static final Codec<Gift> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Gift::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Gift::count)
        ).apply(i, Gift::new));
    }

    public static final Codec<AffinityDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("loved", List.of()).forGetter(AffinityDef::loved),
            ResourceLocation.CODEC.listOf().optionalFieldOf("liked", List.of()).forGetter(AffinityDef::liked),
            ResourceLocation.CODEC.listOf().optionalFieldOf("disliked", List.of()).forGetter(AffinityDef::disliked),
            Gift.CODEC.listOf().optionalFieldOf("returns", List.of()).forGetter(AffinityDef::returns)
    ).apply(i, AffinityDef::new));
}
