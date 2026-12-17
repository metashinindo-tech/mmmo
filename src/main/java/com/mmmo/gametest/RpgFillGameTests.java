package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.RpgChunkGenerator;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldMap;
import com.mmmo.world.WorldShape;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 地形を区画の断面へ直に書く(RpgChunkGenerator.fill、軽量化の案 5)の結果が、1 ブロックずつ setBlockState していた元の書き方と全く同じこと。
 * 世界じゅうの区画(乱数)と、町・名所のある区画で、断面の中身(色の表の並び・数え・バイト列)と高さの表を突き合わせる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RpgFillGameTests {

    private static final int RANDOM_CHUNKS = 300;

    @GameTest(template = "empty", batch = "rpg_fill")
    public static void directFillMatchesSetBlockState(GameTestHelper helper) {
        Registry<Biome> biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        LevelHeightAccessor height = LevelHeightAccessor.create(WorldShape.MIN_Y, WorldShape.HEIGHT);
        List<ChunkPos> chunks = new ArrayList<>();
        Random r = new Random(17);
        for (int n = 0; n < RANDOM_CHUNKS; n++) {
            chunks.add(new ChunkPos((WorldMap.MIN_X + r.nextInt(WorldMap.SIZE * WorldMap.STEP)) >> 4, (WorldMap.MIN_Z + r.nextInt(WorldMap.SIZE * WorldMap.STEP)) >> 4));
        }
        for (WorldLayout.Site s : WorldLayout.SITES) chunks.add(new ChunkPos(s.x() >> 4, s.z() >> 4));
        long slow = 0, fast = 0;
        for (ChunkPos pos : chunks) {
            ProtoChunk a = new ProtoChunk(pos, UpgradeData.EMPTY, height, biomes, null);
            ProtoChunk b = new ProtoChunk(pos, UpgradeData.EMPTY, height, biomes, null);
            long t0 = System.nanoTime();
            reference(a);
            long t1 = System.nanoTime();
            RpgChunkGenerator.fill(b);
            long t2 = System.nanoTime();
            slow += t1 - t0;
            fast += t2 - t1;
            String err = compare(a, b);
            if (err != null) {
                helper.fail("区画 " + pos + ": " + err);
                return;
            }
        }
        Mmmo.LOGGER.info("区画の直書きの確認: {} 区画が同じ。1 ブロックずつ {} ms、直書き {} ms(どちらも列の式の計算を含む)",
                chunks.size(), slow / 1_000_000, fast / 1_000_000);
        helper.succeed();
    }

    /** 2026-12-16 までの fillFromNoise(1 ブロックずつ setBlockState と高さの表の update)。比べる元。 */
    static void reference(ChunkAccess chunk) {
        int cx = chunk.getPos().getMinBlockX(), cz = chunk.getPos().getMinBlockZ();
        Heightmap h1 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap h2 = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                BlockState[] col = WorldShape.column(cx + dx, cz + dz);
                for (int i = 0; i < WorldShape.HEIGHT; i++) {
                    BlockState s = col[i];
                    if (s.isAir()) continue;
                    int y = WorldShape.MIN_Y + i;
                    chunk.setBlockState(m.set(dx, y, dz), s, false);
                    h1.update(dx, y, dz, s);
                    h2.update(dx, y, dz, s);
                }
            }
        }
    }

    private static String compare(ProtoChunk a, ProtoChunk b) {
        for (int i = 0; i < a.getSectionsCount(); i++) {
            var sa = a.getSection(i);
            var sb = b.getSection(i);
            if (sa.hasOnlyAir() != sb.hasOnlyAir() || sa.isRandomlyTicking() != sb.isRandomlyTicking() || sa.isRandomlyTickingFluids() != sb.isRandomlyTickingFluids()) {
                return "断面 " + i + " の数えが違う";
            }
            FriendlyByteBuf ba = new FriendlyByteBuf(Unpooled.buffer()), bb = new FriendlyByteBuf(Unpooled.buffer());
            sa.write(ba);
            sb.write(bb);
            if (!Arrays.equals(Arrays.copyOf(ba.array(), ba.writerIndex()), Arrays.copyOf(bb.array(), bb.writerIndex()))) return "断面 " + i + " のバイト列が違う";
        }
        for (Heightmap.Types t : List.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG)) {
            if (!Arrays.equals(a.getOrCreateHeightmapUnprimed(t).getRawData(), b.getOrCreateHeightmapUnprimed(t).getRawData())) return "高さの表 " + t + " が違う";
        }
        if (!a.getHeightmaps().stream().map(java.util.Map.Entry::getKey).toList().equals(b.getHeightmaps().stream().map(java.util.Map.Entry::getKey).toList())) return "高さの表の種類が違う";
        return null;
    }
}
