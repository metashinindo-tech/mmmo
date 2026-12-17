package com.mmmo.world;

import com.mmmo.Mmmo;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import javax.annotation.Nullable;

/**
 * 焼いた全体地図(2026-12-16。軽量化の案 4)。世界は WorldShape の式で決まり壊せないので、全体地図の細かい画素(STEP ごと)の
 * WorldMap.computeCellAt の答えを前もって計算して jar に入れる。地図を開く度に地形を計算し直さずに済む(全体の絵だけで 30 秒ほどかかっていた)。
 * 答えは計算と全く同じ(色の表 + 高さ)。ファイルが無い・地形の版(WorldShape.VERSION)や地図の大きさが違う時は使わず、今まで通り計算する。
 * 焼き直し: ./gradlew runGameTestServer -PbakeMap(MapBakeGameTests が書く)。この仕組みを止めるにはファイルを消せばよい。
 */
public final class MapBake {

    private MapBake() {}

    public static final String RESOURCE = "/assets/mmmo/map/world.bin";
    static final int MAGIC = 0x4D4D4D42, FORMAT = 1;
    public static final int BLOCK = 64;
    /** 解いた区切りを覚える数(1 つ 8 KB)。全体の絵は区切りの横 1 列(40)を順に使うので、それより多く。 */
    static final int CACHE_BLOCKS = 64;

    /** 焼いた中身。packed は区切りごとに縮めた [色の番号 BLOCK² バイト][高さ BLOCK² バイト]。 */
    public record Data(int version, int[] palette, int blocks, int[] offsets, byte[] packed) {}

    private static volatile boolean loaded;
    @Nullable
    private static Data data;
    private static final Map<Integer, byte[]> CACHE = new LinkedHashMap<>(CACHE_BLOCKS, 0.75F, true);

    /** 列 (x, z) の WorldMap.computeCellAt の答え。焼いた中に無い(区切りの外・STEP に乗らない・ファイルが使えない)時は -1。 */
    public static long cell(int x, int z) {
        Data d = data();
        if (d == null) return -1;
        int dx = x - WorldMap.MIN_X, dz = z - WorldMap.MIN_Z;
        if (dx < 0 || dz < 0 || dx % WorldMap.STEP != 0 || dz % WorldMap.STEP != 0) return -1;
        int i = dx / WorldMap.STEP, j = dz / WorldMap.STEP;
        if (i >= WorldMap.SIZE || j >= WorldMap.SIZE) return -1;
        byte[] b = block(d, (j / BLOCK) * d.blocks() + i / BLOCK);
        if (b == null) return -1;
        int k = (j % BLOCK) * BLOCK + i % BLOCK;
        return (long) (b[BLOCK * BLOCK + k] & 0xFF) << 32 | (d.palette()[b[k] & 0xFF] & 0xFFFFFFFFL);
    }

    /** jar の中の焼いた地図(使えなければ null)。初めて呼んだ時に読む。 */
    @Nullable
    public static Data data() {
        if (!loaded) {
            synchronized (MapBake.class) {
                if (!loaded) {
                    data = loadResource();
                    loaded = true;
                }
            }
        }
        return data;
    }

    @Nullable
    private static Data loadResource() {
        try (InputStream in = MapBake.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                Mmmo.LOGGER.info("焼いた全体地図が無い(地図は地形から計算する)");
                return null;
            }
            Data d = read(in);
            if (d == null) return null;
            if (d.version() != WorldShape.VERSION) {
                Mmmo.LOGGER.warn("焼いた全体地図の地形の版 {} が今の版 {} と違う(地図は地形から計算する。-PbakeMap で焼き直す)", d.version(), WorldShape.VERSION);
                return null;
            }
            return d;
        } catch (IOException | RuntimeException e) {
            Mmmo.LOGGER.warn("焼いた全体地図が読めない(地図は地形から計算する)", e);
            return null;
        }
    }

    /** 焼いた地図を読む。地図の大きさが今と違えば null。 */
    @Nullable
    public static Data read(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
            Mmmo.LOGGER.warn("焼いた全体地図の形が違う(地図は地形から計算する)");
            return null;
        }
        int version = in.readInt(), size = in.readInt(), step = in.readInt(), minX = in.readInt(), minZ = in.readInt(), block = in.readInt();
        if (size != WorldMap.SIZE || step != WorldMap.STEP || minX != WorldMap.MIN_X || minZ != WorldMap.MIN_Z || block != BLOCK) {
            Mmmo.LOGGER.warn("焼いた全体地図の大きさが今と違う(地図は地形から計算する。-PbakeMap で焼き直す)");
            return null;
        }
        int[] palette = new int[in.readInt()];
        for (int p = 0; p < palette.length; p++) palette[p] = in.readInt();
        int blocks = in.readInt();
        int[] offsets = new int[blocks * blocks + 1];
        for (int o = 0; o < offsets.length; o++) offsets[o] = in.readInt();
        byte[] packed = in.readNBytes(offsets[offsets.length - 1]);
        if (packed.length != offsets[offsets.length - 1]) throw new IOException("焼いた全体地図が途中で切れている");
        return new Data(version, palette, blocks, offsets, packed);
    }

    /** 区切り n を解いた物(覚えておく)。 */
    @Nullable
    private static byte[] block(Data d, int n) {
        synchronized (CACHE) {
            byte[] b = CACHE.get(n);
            if (b != null) return b;
        }
        byte[] b = unpack(d, n);
        if (b == null) return null;
        synchronized (CACHE) {
            CACHE.put(n, b);
            if (CACHE.size() > CACHE_BLOCKS) CACHE.remove(CACHE.keySet().iterator().next());
        }
        return b;
    }

    /** 区切り n を解く(覚えない。試験から直に使う)。 */
    @Nullable
    public static byte[] unpack(Data d, int n) {
        Inflater inf = new Inflater();
        try {
            inf.setInput(d.packed(), d.offsets()[n], d.offsets()[n + 1] - d.offsets()[n]);
            byte[] b = new byte[BLOCK * BLOCK * 2];
            int got = 0;
            while (got < b.length && !inf.finished()) got += inf.inflate(b, got, b.length - got);
            return got == b.length ? b : null;
        } catch (DataFormatException e) {
            Mmmo.LOGGER.warn("焼いた全体地図の区切り {} が壊れている(そこは地形から計算する)", n, e);
            return null;
        } finally {
            inf.end();
        }
    }

    /** 焼いた地図の d から、細かい画素 (i, j) の答え(試験用。覚えない)。 */
    public static long cellOf(Data d, byte[] block, int i, int j) {
        int k = (j % BLOCK) * BLOCK + i % BLOCK;
        return (long) (block[BLOCK * BLOCK + k] & 0xFF) << 32 | (d.palette()[block[k] & 0xFF] & 0xFFFFFFFFL);
    }

    /** 全部の細かい画素を WorldMap.computeCellAt で計算して焼く。色の数を返す。 */
    public static int write(OutputStream out) throws IOException {
        int n = WorldMap.SIZE, blocks = (n + BLOCK - 1) / BLOCK;
        long[] cells = new long[n * n];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) cells[j * n + i] = WorldMap.computeCellAt(WorldMap.MIN_X + i * WorldMap.STEP, WorldMap.MIN_Z + j * WorldMap.STEP);
        });
        Map<Integer, Integer> index = new LinkedHashMap<>();
        for (long c : cells) {
            int top = (int) (c >>> 32);
            if (top < 0 || top > 255) throw new IllegalStateException("高さが 1 バイトに入らない: " + top);
            index.computeIfAbsent((int) c, k -> index.size());
        }
        if (index.size() > 256) throw new IllegalStateException("色が 256 を超えた: " + index.size());
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int[] offsets = new int[blocks * blocks + 1];
        Deflater def = new Deflater(Deflater.BEST_COMPRESSION);
        byte[] raw = new byte[BLOCK * BLOCK * 2], buf = new byte[BLOCK * BLOCK * 2 + 64];
        for (int bz = 0; bz < blocks; bz++) {
            for (int bx = 0; bx < blocks; bx++) {
                java.util.Arrays.fill(raw, (byte) 0);
                for (int y = 0; y < BLOCK; y++) {
                    int j = bz * BLOCK + y;
                    if (j >= n) break;
                    for (int x = 0; x < BLOCK; x++) {
                        int i = bx * BLOCK + x;
                        if (i >= n) break;
                        long c = cells[j * n + i];
                        raw[y * BLOCK + x] = (byte) (int) index.get((int) c);
                        raw[BLOCK * BLOCK + y * BLOCK + x] = (byte) (c >>> 32);
                    }
                }
                def.reset();
                def.setInput(raw);
                def.finish();
                while (!def.finished()) body.write(buf, 0, def.deflate(buf));
                offsets[bz * blocks + bx + 1] = body.size();
            }
        }
        def.end();
        DataOutputStream o = new DataOutputStream(out);
        o.writeInt(MAGIC);
        o.writeInt(FORMAT);
        o.writeInt(WorldShape.VERSION);
        o.writeInt(n);
        o.writeInt(WorldMap.STEP);
        o.writeInt(WorldMap.MIN_X);
        o.writeInt(WorldMap.MIN_Z);
        o.writeInt(BLOCK);
        o.writeInt(index.size());
        for (int c : index.keySet()) o.writeInt(c);
        o.writeInt(blocks);
        for (int off : offsets) o.writeInt(off);
        body.writeTo(o);
        o.flush();
        return index.size();
    }

    /** write をファイルへ。 */
    public static int write(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        try (OutputStream out = new java.io.BufferedOutputStream(Files.newOutputStream(path))) {
            return write(out);
        }
    }
}
