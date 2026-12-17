package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 本作の世界の次元(data/mmmo/dimension/world.json、dimension_type/world.json、worldgen/biome/riefe_plains.json)。 */
public final class ModDimensions {

    public static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, Mmmo.id("world"));
    /** レイドの専用の場(依頼者の決定 2026-11-25: 別の次元。data/mmmo/dimension/raid.json。何も無い空に、ボスごとの場を world/RaidArenas が建てる)。 */
    public static final ResourceKey<Level> RAID = ResourceKey.create(Registries.DIMENSION, Mmmo.id("raid"));

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, Mmmo.MOD_ID);
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<RpgChunkGenerator>> RPG = GENERATORS.register("rpg", () -> RpgChunkGenerator.CODEC);

    public static final DeferredRegister<MapCodec<? extends net.minecraft.world.level.biome.BiomeSource>> BIOME_SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, Mmmo.MOD_ID);
    /** 地域ごとの生物群系(P3)。 */
    public static final DeferredHolder<MapCodec<? extends net.minecraft.world.level.biome.BiomeSource>, MapCodec<RegionBiomeSource>> REGIONS =
            BIOME_SOURCES.register("regions", () -> RegionBiomeSource.CODEC);

    private ModDimensions() {}

    public static boolean isWorld(Level level) {
        return level.dimension() == WORLD;
    }

    public static boolean isRaid(Level level) {
        return level.dimension() == RAID;
    }
}
