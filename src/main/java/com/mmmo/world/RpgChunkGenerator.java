package com.mmmo.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/** 本作の世界の地形の生成。中身は全部 WorldShape.blockAt(純関数)。洞窟・地表の後処理・最初の生き物は無し。 */
public class RpgChunkGenerator extends ChunkGenerator {

    public static final MapCodec<RpgChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)
    ).apply(i, RpgChunkGenerator::new));

    public RpgChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        fill(chunk);
        return CompletableFuture.completedFuture(chunk);
    }

    /**
     * 列の式(WorldShape.column)を区画の断面へ直に書く(2026-12-16。軽量化の案 5)。結果は 1 ブロックずつ chunk.setBlockState と
     * 高さの表の update を呼んでいた時と全く同じ(同じ順に書くので断面の色の表の並びも同じ。RpgFillGameTests が突き合わせる)。
     * 速くなる所: 断面の鍵を掛けない・1 ブロックごとの ProtoChunk の高さの表の更新(4 回)を、列ごとに一番上の 1 回にする。
     * 生成の途中(NOISE)の ProtoChunk の setBlockState は、断面へ書くのと、WG の高さの表 2 つ(OCEAN_FLOOR_WG・WORLD_SURFACE_WG)を
     * 更新するだけ(光は INITIALIZE_LIGHT から。21.1.265 の jar で確かめた)。
     */
    public static void fill(ChunkAccess chunk) {
        int cx = chunk.getPos().getMinBlockX(), cz = chunk.getPos().getMinBlockZ();
        Heightmap h1 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap h2 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        java.util.function.Predicate<BlockState> o1 = Heightmap.Types.OCEAN_FLOOR_WG.isOpaque(), o2 = Heightmap.Types.WORLD_SURFACE_WG.isOpaque();
        int minY = chunk.getMinBuildHeight(), maxY = chunk.getMaxBuildHeight();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                BlockState[] col = WorldShape.column(cx + dx, cz + dz);
                int top1 = Integer.MIN_VALUE, top2 = Integer.MIN_VALUE;
                for (int i = 0; i < WorldShape.HEIGHT; i++) {
                    BlockState s = col[i];
                    if (s.isAir()) continue;
                    int y = WorldShape.MIN_Y + i;
                    if (y < minY || y >= maxY) continue;
                    chunk.getSection(chunk.getSectionIndex(y)).setBlockState(dx, y & 15, dz, s, false);
                    if (o1.test(s)) top1 = y;
                    if (o2.test(s)) top2 = y;
                }
                // 下から順に update していた時の最後の値 = 一番上の当てはまるブロックの 1 つ上。その 1 回だけ update する
                if (top1 != Integer.MIN_VALUE) h1.update(dx, top1, dz, col[top1 - WorldShape.MIN_Y]);
                if (top2 != Integer.MIN_VALUE) h2.update(dx, top2, dz, col[top2 - WorldShape.MIN_Y]);
            }
        }
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return WorldShape.HEIGHT;
    }

    @Override
    public int getSeaLevel() {
        return WorldShape.SEA;
    }

    @Override
    public int getMinY() {
        return WorldShape.MIN_Y;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        BlockState[] col = WorldShape.column(x, z);
        for (int i = WorldShape.HEIGHT - 1; i >= 0; i--) {
            if (type.isOpaque().test(col[i])) return WorldShape.MIN_Y + i + 1;
        }
        return level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] col = WorldShape.column(x, z).clone();
        return new NoiseColumn(WorldShape.MIN_Y, col);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        WorldLayout.Zone z = WorldLayout.zoneAt(pos.getX(), pos.getZ());
        info.add("MMMO: " + (z != null ? z.id() : "-") + " / 地形の版 " + WorldShape.VERSION);
    }
}
