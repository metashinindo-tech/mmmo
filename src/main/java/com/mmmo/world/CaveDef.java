package com.mmmo.world;

import com.mmmo.world.cave.TrickDef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * 洞窟の敵と宝(data/mmmo/rpg/caves/&lt;洞窟&gt;.json。場所と形は EldaCaves の同じ名前の洞窟)。
 *
 * @param cap        大部屋と脇の部屋の、それぞれに同時に居る雑魚の上限
 * @param entries    出る雑魚(狩場の出現表と同じ形)
 * @param elite      奥の宝の部屋の精鋭
 * @param eliteLevel 精鋭のレベル(宝の装備のレベルも同じ)
 * @param trick      仕掛け(無くてもよい。進行は cave/CaveTricks)
 */
public record CaveDef(int cap, List<SpawnTable.Entry> entries, ResourceLocation elite, int eliteLevel, Optional<TrickDef> trick) {

    public static final Codec<CaveDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 16).fieldOf("cap").forGetter(CaveDef::cap),
            SpawnTable.Entry.CODEC.listOf().fieldOf("entries").forGetter(CaveDef::entries),
            ResourceLocation.CODEC.fieldOf("elite").forGetter(CaveDef::elite),
            Codec.intRange(1, 100).fieldOf("elite_level").forGetter(CaveDef::eliteLevel),
            TrickDef.CODEC.optionalFieldOf("trick").forGetter(CaveDef::trick)
    ).apply(i, CaveDef::new));

    public SpawnTable table() {
        return new SpawnTable(cap, entries);
    }
}
