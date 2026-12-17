package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.ui.ObliqueMap;
import com.mmmo.world.WorldMap;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 全体地図の絵(初めて開いた時に別のスレッドで作り、出来たら描画のスレッドで絵にする)。地形の式は固定なので作り直さない。
 * まだその章になっていない地域は霧で塗る(依頼者の指示 2026-11-15: その章にならないと地図が見えない)。章が変わったら塗り直す。
 */
public final class MapTexture {

    public static final ResourceLocation ID = Mmmo.id("world_map");
    @Nullable
    private static CompletableFuture<int[]> pending;
    @Nullable
    private static CompletableFuture<byte[]> regions;
    /** 塗っている途中の絵(画素の変換と霧は別のスレッド。PR #4 の考えを今の霧つきの地図に合わせた: 2026-11-27)と、その章。 */
    @Nullable
    private static CompletableFuture<NativeImage> painting;
    private static int paintingChapter = -1;
    private static boolean ready;
    /** 別のスレッドの仕事が例外で終わった(2026-11-28 の点検: 前は getNow がその例外を描画のスレッドで投げ、ゲームが落ちた。メモリ不足など)。地図の絵は諦める。 */
    private static boolean failed;
    private static int[] base;
    private static byte[] region;
    private static int painted = -1;
    @Nullable
    private static DynamicTexture texture;

    private MapTexture() {}

    /** 絵が出来ていれば ID、まだなら null(作り始める)。描画のスレッドから呼ぶ。章が変わったら、塗り直す間は前の絵を出す。 */
    @Nullable
    public static ResourceLocation get() {
        if (failed) return ready ? ID : null;
        int chapter = com.mmmo.client.ClientQuests.get().chapter();
        if (base == null || region == null) {
            if (pending == null) {
                pending = CompletableFuture.supplyAsync(() -> {
                    float[] ch = new float[WorldMap.CSIZE * WorldMap.CSIZE];
                    int[] rgb = WorldMap.all(ch);
                    tops = ch;
                    return rgb;
                }, Util.backgroundExecutor());
                regions = CompletableFuture.supplyAsync(WorldMap::regionGrid, Util.backgroundExecutor());
            }
            if (!pending.isDone() || !regions.isDone()) return null;
            if (fail(pending) || fail(regions)) return null;
            base = pending.getNow(null);
            region = regions.getNow(null);
            if (base == null || region == null) return null;
        }
        if (painting == null && painted != chapter) {
            int[] b = base;
            byte[] rg = region;
            paintingChapter = chapter;
            painting = CompletableFuture.supplyAsync(() -> paint(b, rg, chapter), Util.backgroundExecutor());
        }
        if (painting != null && painting.isDone()) {
            if (fail(painting)) {
                painting = null;
                return ready ? ID : null;
            }
            NativeImage img = painting.getNow(null);
            painting = null;
            if (img != null) {
                if (texture == null) {
                    texture = new DynamicTexture(img);
                    Minecraft.getInstance().getTextureManager().register(ID, texture);
                } else {
                    texture.setPixels(img);
                    texture.upload();
                }
                painted = paintingChapter;
                ready = true;
            }
        }
        return ready ? ID : null;
    }

    /** 例外で終わった仕事か(そうなら記録して、これからは作らない)。 */
    private static boolean fail(CompletableFuture<?> job) {
        if (!job.isCompletedExceptionally()) return false;
        failed = true;
        Mmmo.LOGGER.error("全体地図の絵を作れない(地図は出さない)", job.handle((v, e) -> e).getNow(null));
        return true;
    }

    // ---- 斜めから見た全体地図(依頼者の決定 2026-12-13: 案2。地形の高さと地図の色から柱を立てて描く) ----

    public static final ResourceLocation OBLIQUE_ID = Mmmo.id("world_map_oblique");
    /** 平らな全体の絵(get)の 1 画素のブロックと大きさ(2 → 4 ブロックに粗くした 2026-12-14: 寄った所は区画の絵を重ねる。25MB → 6MB)。 */
    public static final int FLAT_STEP = WorldMap.COLOR_STEP, FLAT_SIZE = WorldMap.HALF * 2 / FLAT_STEP;
    /** 区画の絵に使ってよいメモリ(バイト。古く使った物から捨てる)。 */
    public static final long TILE_BUDGET = 16L << 20;
    /** 全体の絵の細かさ(1 ブロックの画素)。寄った時は区画の絵(TILE_PPB)を上に重ねる。 */
    public static final double OVERVIEW_PPB = 0.5, TILE_PPB = 2;
    /** 区画: 升(STEP ブロック)の数、周りの升(陰と影の分)、覚えておく区画の数。 */
    public static final int TILE_CELLS = 64, TILE_BLOCKS = TILE_CELLS * WorldMap.STEP, TILE_MARGIN = 16, TILE_QUEUE = 6;
    /** 粗い画素ごとの一番上の高さ(all が書く)。 */
    @Nullable
    private static volatile float[] tops;
    @Nullable
    private static CompletableFuture<ObliqueMap.Picture> overviewJob;
    private static int overviewJobChapter = -1, overviewChapter = -1;
    @Nullable
    private static DynamicTexture overviewTex;
    private static int overviewW, overviewH, overviewHead;

    /** 出来た区画の絵。 */
    public record Tile(ResourceLocation id, int width, int height, int headroom) {}

    private static final java.util.LinkedHashMap<Long, Tile> TILES = new java.util.LinkedHashMap<>(64, 0.75F, true);
    private static final java.util.Map<Long, CompletableFuture<ObliqueMap.Picture>> TILE_JOBS = new java.util.HashMap<>();
    private static int tileChapter = -1;
    /** 区画を作る係(1 本。地形の式の下ごしらえを同時に走らせない)。 */
    private static final java.util.concurrent.ExecutorService TILE_EXEC = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread th = new Thread(r, "mmmo-map-tiles");
        th.setDaemon(true);
        return th;
    });

    /** (x, z) の一番上の高さ(粗い画素。まだなら海面)。印を地面に乗せるのに使う。 */
    public static double height(double x, double z) {
        float[] t = tops;
        if (t == null) return ObliqueMap.BASE;
        int i = net.minecraft.util.Mth.clamp((int) Math.floor((x - WorldMap.MIN_X) / WorldMap.COLOR_STEP), 0, WorldMap.CSIZE - 1);
        int j = net.minecraft.util.Mth.clamp((int) Math.floor((z - WorldMap.MIN_Z) / WorldMap.COLOR_STEP), 0, WorldMap.CSIZE - 1);
        return t[j * WorldMap.CSIZE + i];
    }

    /** 全体の斜めの絵の幅・高さ・上の余白(画素)。 */
    public static int overviewWidth() {
        return overviewW;
    }

    public static int overviewHeight() {
        return overviewH;
    }

    public static int overviewHeadroom() {
        return overviewHead;
    }

    /** 全体の斜めの絵(出来ていなければ null。作り始める)。描画のスレッドから呼ぶ。 */
    @Nullable
    public static ResourceLocation oblique() {
        get();
        int chapter = com.mmmo.client.ClientQuests.get().chapter();
        int[] b = base;
        byte[] rg = region;
        float[] t = tops;
        if (b == null || rg == null || t == null) return null;
        if (overviewJob == null && overviewChapter != chapter && !failed) {
            overviewJobChapter = chapter;
            overviewJob = CompletableFuture.supplyAsync(() -> paintOverview(b, rg, t, chapter), Util.backgroundExecutor());
        }
        if (overviewJob != null && overviewJob.isDone()) {
            CompletableFuture<ObliqueMap.Picture> job = overviewJob;
            overviewJob = null;
            if (!fail(job)) {
                ObliqueMap.Picture pic = job.getNow(null);
                if (pic != null) {
                    if (overviewTex != null) Minecraft.getInstance().getTextureManager().release(OBLIQUE_ID);
                    overviewTex = new DynamicTexture(image(pic));
                    Minecraft.getInstance().getTextureManager().register(OBLIQUE_ID, overviewTex);
                    overviewW = pic.width();
                    overviewH = pic.height();
                    overviewHead = pic.headroom();
                    overviewChapter = overviewJobChapter;
                }
            }
        }
        return overviewTex != null ? OBLIQUE_ID : null;
    }

    /** 立体の全体の絵を手放す(平面の地図へ切り替えた時。また立体にしたら作り直す)。 */
    public static void dropOblique() {
        if (overviewTex != null) Minecraft.getInstance().getTextureManager().release(OBLIQUE_ID);
        overviewTex = null;
        overviewChapter = -1;
    }

    private static ObliqueMap.Picture paintOverview(int[] b, byte[] rg, float[] t, int chapter) {
        int n = WorldMap.CSIZE, k2 = WorldMap.COLOR_STEP / WorldMap.STEP;
        int[] rgb = new int[n * n], top = new int[n * n];
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int f = Math.min(WorldMap.SIZE - 1, j * k2) * WorldMap.SIZE + Math.min(WorldMap.SIZE - 1, i * k2);
            rgb[j * n + i] = WorldMap.fogged(b[f], rg[f], chapter);
            top[j * n + i] = (int) t[j * n + i];
        }
        return ObliqueMap.paint(n, 0, WorldMap.COLOR_STEP, OVERVIEW_PPB, rgb, top, false, 0, 0);
    }

    private static long tileBytes;

    /** 区画 (tx, tz) の絵(無ければ null)。request なら作り始める。区画は北西の角から TILE_BLOCKS ごと。flat: 真上から見た平らな絵(ミニマップと軽い地図)。 */
    @Nullable
    public static Tile tile(int tx, int tz, boolean flat, boolean request) {
        if (tx < 0 || tz < 0 || tx >= tileCount() || tz >= tileCount()) return null;
        long key = (long) tx << 32 | (long) tz << 1 | (flat ? 1 : 0);
        Tile tl = TILES.get(key);
        if (tl != null || !request || region == null || tops == null || failed) return tl;
        if (TILE_JOBS.size() < TILE_QUEUE && !TILE_JOBS.containsKey(key)) {
            byte[] rg = region;
            int chapter = tileChapter;
            TILE_JOBS.put(key, CompletableFuture.supplyAsync(() -> paintTile(tx, tz, rg, chapter, flat), TILE_EXEC));
        }
        return null;
    }

    /** 出来た区画を絵にする・章が変わったら区画を捨てる(毎フレーム、描画のスレッドから)。 */
    public static void pumpTiles() {
        int chapter = com.mmmo.client.ClientQuests.get().chapter();
        var tm = Minecraft.getInstance().getTextureManager();
        if (chapter != tileChapter) {
            for (Tile tl : TILES.values()) tm.release(tl.id());
            TILES.clear();
            tileBytes = 0;
            TILE_JOBS.values().forEach(j -> j.cancel(false));
            TILE_JOBS.clear();
            tileChapter = chapter;
        }
        var it = TILE_JOBS.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (!e.getValue().isDone()) continue;
            it.remove();
            if (e.getValue().isCompletedExceptionally()) {
                Mmmo.LOGGER.error("全体地図の区画を作れない", e.getValue().handle((v, ex) -> ex).getNow(null));
                continue;
            }
            ObliqueMap.Picture pic = e.getValue().getNow(null);
            if (pic == null) continue;
            long key = e.getKey();
            ResourceLocation id = Mmmo.id("world_map_tile/" + (int) (key >> 32) + "_" + (key & 0xFFFFFFFFL));
            tm.register(id, new DynamicTexture(image(pic)));
            TILES.put(key, new Tile(id, pic.width(), pic.height(), pic.headroom()));
            tileBytes += (long) pic.width() * pic.height() * 4;
        }
        while (tileBytes > TILE_BUDGET && TILES.size() > 1) {
            var eldest = TILES.entrySet().iterator().next();
            tm.release(eldest.getValue().id());
            tileBytes -= (long) eldest.getValue().width() * eldest.getValue().height() * 4;
            TILES.remove(eldest.getKey());
        }
    }

    /** 区画の升の数(地図の端まで)。 */
    public static int tileCount() {
        return (WorldMap.SIZE + TILE_CELLS - 1) / TILE_CELLS;
    }

    private static ObliqueMap.Picture paintTile(int tx, int tz, byte[] rg, int chapter, boolean flat) {
        int m = TILE_MARGIN, n = TILE_CELLS + m * 2;
        int[] rgb = new int[n * n], top = new int[n * n];
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int gi = tx * TILE_CELLS + i - m, gj = tz * TILE_CELLS + j - m;
            long c = WorldMap.cellAt(WorldMap.MIN_X + gi * WorldMap.STEP, WorldMap.MIN_Z + gj * WorldMap.STEP);
            int col = (int) c;
            int ri = net.minecraft.util.Mth.clamp(gj, 0, WorldMap.SIZE - 1) * WorldMap.SIZE + net.minecraft.util.Mth.clamp(gi, 0, WorldMap.SIZE - 1);
            rgb[j * n + i] = WorldMap.fogged(col & 0xFFFFFF, rg[ri], chapter) | (col & (1 << 24));
            top[j * n + i] = (int) (c >> 32);
        }
        return ObliqueMap.paint(TILE_CELLS, m, WorldMap.STEP, TILE_PPB, rgb, top, true, tx * TILE_CELLS, tz * TILE_CELLS, flat ? 1 : ObliqueMap.TILT, flat ? 0 : ObliqueMap.LIFT);
    }

    /** ARGB の絵 → NativeImage(ABGR)。 */
    private static NativeImage image(ObliqueMap.Picture pic) {
        NativeImage img = new NativeImage(pic.width(), pic.height(), true);
        int[] a = pic.argb();
        for (int y = 0; y < pic.height(); y++) for (int x = 0; x < pic.width(); x++) {
            int c = a[y * pic.width() + x];
            img.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16 & 0xFF));
        }
        return img;
    }

    /** 霧を掛けた地図の絵を作る(別のスレッド)。 */
    private static NativeImage paint(int[] base, byte[] region, int chapter) {
        NativeImage img = new NativeImage(FLAT_SIZE, FLAT_SIZE, false);
        try {
            int k2 = FLAT_STEP / WorldMap.STEP;
            for (int j = 0; j < FLAT_SIZE; j++) {
                for (int i = 0; i < FLAT_SIZE; i++) {
                    int k = Math.min(WorldMap.SIZE - 1, j * k2) * WorldMap.SIZE + Math.min(WorldMap.SIZE - 1, i * k2), c = WorldMap.fogged(base[k], region[k], chapter);
                    img.setPixelRGBA(i, j, 0xFF000000 | (c & 0xFF) << 16 | (c & 0xFF00) | (c >> 16 & 0xFF));
                }
            }
            return img;
        } catch (RuntimeException | Error e) {
            img.close();
            throw e;
        }
    }
}
