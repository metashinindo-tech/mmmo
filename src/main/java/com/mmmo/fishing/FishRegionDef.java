package com.mmmo.fishing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 地域の釣り(data/mmmo/rpg/fishing/&lt;地域&gt;.json。tools/gen_fishing.py が書く)。名前は Continent.Region の小文字(riefe など)。
 *
 * @param biome     地域の生物群系
 * @param level     木箱の中身のレベル
 * @param tier      段(珍しい魚に要る運。主は段 + 1)
 * @param fish      地域の魚(主を除く。Tide の魚の名前)
 * @param rare      そのうち珍しい魚
 * @param lord      主の魚
 * @param materials 木箱から出る素材
 */
public record FishRegionDef(String biome, int level, int tier, List<String> fish, List<String> rare, String lord, List<String> materials) {

    public static final Codec<FishRegionDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("biome", "").forGetter(FishRegionDef::biome),
            Codec.intRange(1, 100).optionalFieldOf("level", 1).forGetter(FishRegionDef::level),
            Codec.intRange(0, 10).optionalFieldOf("tier", 0).forGetter(FishRegionDef::tier),
            Codec.STRING.listOf().optionalFieldOf("fish", List.of()).forGetter(FishRegionDef::fish),
            Codec.STRING.listOf().optionalFieldOf("rare", List.of()).forGetter(FishRegionDef::rare),
            Codec.STRING.optionalFieldOf("lord", "").forGetter(FishRegionDef::lord),
            Codec.STRING.listOf().optionalFieldOf("materials", List.of()).forGetter(FishRegionDef::materials)
    ).apply(i, FishRegionDef::new));

    /** 地域の魚を全部(主を含む)。 */
    public List<String> all() {
        List<String> out = new java.util.ArrayList<>(fish);
        if (!lord.isEmpty()) out.add(lord);
        return out;
    }
}
