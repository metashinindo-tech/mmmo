package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.MapBake;
import com.mmmo.world.WorldMap;
import com.mmmo.world.WorldShape;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 焼いた全体地図(MapBake)の答えが、地形の式(WorldMap.computeCellAt)と全く同じこと。
 * -PbakeMap(mmmo.bakeMap)の時は先に焼き直す。地形の版が変わって焼いた地図が古い時は、ゲームは計算に戻るので落とさずに知らせる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MapBakeGameTests {

    /** 比べる画素の数(乱数)。端と角は別に全部比べる。 */
    private static final int SAMPLES = 40000;

    @GameTest(template = "empty", timeoutTicks = 100_000_000, batch = "map_bake")
    public static void mapBakeMatchesWorld(GameTestHelper helper) {
        String out = System.getProperty("mmmo.bakeMap");
        CompletableFuture<String> job = CompletableFuture.supplyAsync(() -> {
            try {
                MapBake.Data d;
                if (out != null && !out.isEmpty()) {
                    long t0 = System.currentTimeMillis();
                    int colors = MapBake.write(Path.of(out));
                    Mmmo.LOGGER.info("全体地図を焼いた: {}(色 {}、{} バイト、{} ms)", out, colors, Files.size(Path.of(out)), System.currentTimeMillis() - t0);
                    try (InputStream in = Files.newInputStream(Path.of(out))) {
                        d = MapBake.read(in);
                    }
                } else {
                    try (InputStream in = MapBake.class.getResourceAsStream(MapBake.RESOURCE)) {
                        if (in == null) return "焼いた全体地図が無い(-PbakeMap で焼く)";
                        d = MapBake.read(in);
                    }
                }
                if (d == null) return "焼いた全体地図が読めない";
                if (d.version() != WorldShape.VERSION) {
                    Mmmo.LOGGER.warn("焼いた全体地図が古い(地形の版 {} → {})。ゲームは計算に戻る。-PbakeMap で焼き直す", d.version(), WorldShape.VERSION);
                    return null;
                }
                int n = WorldMap.SIZE;
                // 焼き直した時は全部の画素を 1 本のスレッドで計算し直して比べる(焼く時は並べて計算するので、食い違いが無いかを確かめる)
                if (out != null && !out.isEmpty()) {
                    for (int bj = 0; bj < d.blocks(); bj++) for (int bi = 0; bi < d.blocks(); bi++) {
                        byte[] b = MapBake.unpack(d, bj * d.blocks() + bi);
                        if (b == null) return "区切りが解けない: " + bi + ", " + bj;
                        for (int j = bj * MapBake.BLOCK; j < Math.min(n, (bj + 1) * MapBake.BLOCK); j++) {
                            for (int i = bi * MapBake.BLOCK; i < Math.min(n, (bi + 1) * MapBake.BLOCK); i++) {
                                int x = WorldMap.MIN_X + i * WorldMap.STEP, z = WorldMap.MIN_Z + j * WorldMap.STEP;
                                if (WorldMap.computeCellAt(x, z) != MapBake.cellOf(d, b, i, j)) return "焼いた地図が地形と違う(全部の比べ): (" + x + ", " + z + ")";
                            }
                        }
                    }
                    Mmmo.LOGGER.info("焼いた全体地図の全部の画素 {} を比べた", (long) n * n);
                }
                Random r = new Random(5);
                for (int s = 0; s < SAMPLES + n * 4; s++) {
                    int i, j;
                    if (s < SAMPLES) {
                        i = r.nextInt(n);
                        j = r.nextInt(n);
                    } else {
                        int e = s - SAMPLES, side = e / n, t = e % n;
                        i = side == 0 ? t : side == 1 ? t : side == 2 ? 0 : n - 1;
                        j = side == 0 ? 0 : side == 1 ? n - 1 : t;
                    }
                    byte[] b = MapBake.unpack(d, (j / MapBake.BLOCK) * d.blocks() + i / MapBake.BLOCK);
                    if (b == null) return "区切りが解けない: " + i + ", " + j;
                    int x = WorldMap.MIN_X + i * WorldMap.STEP, z = WorldMap.MIN_Z + j * WorldMap.STEP;
                    long want = WorldMap.computeCellAt(x, z), got = MapBake.cellOf(d, b, i, j);
                    if (want != got) return "焼いた地図が地形と違う: (" + x + ", " + z + ") " + Long.toHexString(want) + " → " + Long.toHexString(got);
                }
                // 焼いた地図を使う cellAt も同じ(jar の中の地図を使う時だけ)
                if (out == null && MapBake.data() != null) {
                    for (int s = 0; s < 2000; s++) {
                        int x = WorldMap.MIN_X + r.nextInt(n) * WorldMap.STEP, z = WorldMap.MIN_Z + r.nextInt(n) * WorldMap.STEP;
                        if (WorldMap.cellAt(x, z) != WorldMap.computeCellAt(x, z)) return "cellAt が地形と違う: (" + x + ", " + z + ")";
                    }
                    // STEP に乗らない所と外は計算に戻る
                    if (MapBake.cell(WorldMap.MIN_X + 1, WorldMap.MIN_Z) != -1 || MapBake.cell(WorldMap.MIN_X - WorldMap.STEP, WorldMap.MIN_Z) != -1) return "焼いた地図の外で -1 にならない";
                }
                Mmmo.LOGGER.info("焼いた全体地図の確認: 色 {}、比べた画素 {}", d.palette().length, SAMPLES + n * 4);
                return null;
            } catch (Exception e) {
                return "焼いた全体地図の確認で例外: " + e;
            }
        });
        helper.succeedWhen(() -> {
            if (!job.isDone()) throw new GameTestAssertException("焼いた全体地図を確かめ中");
            String err = job.join();
            if (err != null) helper.fail(err);
        });
    }
}
