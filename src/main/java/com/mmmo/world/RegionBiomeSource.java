package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * 地域ごとの生物群系(P3)。場所の地域(Continent.regionAt)の名前で、dimension/world.json の `biomes` から引く。
 * 生物群系は空の色・水の色・雪や雨だけを決める(自然の出現と地物は無い)。
 */
public final class RegionBiomeSource extends BiomeSource {

    public static final MapCodec<RegionBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Biome.CODEC).fieldOf("biomes").forGetter(s -> s.biomes)
    ).apply(i, RegionBiomeSource::new));

    private final Map<String, Holder<Biome>> biomes;
    private final Holder<Biome>[] byRegion;

    @SuppressWarnings("unchecked")
    public RegionBiomeSource(Map<String, Holder<Biome>> biomes) {
        this.biomes = Map.copyOf(biomes);
        if (biomes.isEmpty()) throw new IllegalArgumentException("biomes が空");
        Holder<Biome> fallback = biomes.getOrDefault(Continent.Region.RIEFE.id, biomes.values().iterator().next());
        Continent.Region[] regions = Continent.Region.values();
        this.byRegion = new Holder[regions.length];
        for (Continent.Region r : regions) byRegion[r.ordinal()] = biomes.getOrDefault(r.id, fallback);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return biomes.values().stream();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        return byRegion[Continent.regionAt((qx << 2) + 2, (qz << 2) + 2).ordinal()];
    }
}
