package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * 狩場の出現表(data/mmmo/rpg/spawns/&lt;狩場&gt;.json)。場所は WorldLayout の同じ名前の狩場。
 *
 * @param cap     狩場の中に同時に居る敵の上限
 * @param entries 出る敵(重み・レベルの幅・群れの数の幅)
 */
public record SpawnTable(int cap, List<Entry> entries) {

    public record Entry(ResourceLocation mob, int weight, int levelMin, int levelMax, int groupMin, int groupMax) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("mob").forGetter(Entry::mob),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(Entry::weight),
                Codec.intRange(1, 100).fieldOf("level_min").forGetter(Entry::levelMin),
                Codec.intRange(1, 100).fieldOf("level_max").forGetter(Entry::levelMax),
                Codec.intRange(1, 16).optionalFieldOf("group_min", 1).forGetter(Entry::groupMin),
                Codec.intRange(1, 16).optionalFieldOf("group_max", 1).forGetter(Entry::groupMax)
        ).apply(i, Entry::new));
    }

    public static final Codec<SpawnTable> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 64).fieldOf("cap").forGetter(SpawnTable::cap),
            Entry.CODEC.listOf().fieldOf("entries").forGetter(SpawnTable::entries)
    ).apply(i, SpawnTable::new));
}
