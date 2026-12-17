package com.mmmo.world;

import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 木の立体の形(依頼者の指示 2026-11-27「木をリアルな造形にしたい」→ 選択「枝ぶりのある木」)。
 * 1 本ごとに、幹・根の張り・枝(斜めに伸びる丸太)・枝先ごとの葉の塊を、小さな箱(幅 W、高さ H)に描く。WorldShape が列ごとに引く。
 * 形は種類ごとに実在の木の考え方を借りた(樫 = 太い幹から横へ張る枝と丸い塊の集まり、白樺 = 細く高く縦長の葉、桜 = 低く分かれて平たい傘、
 * 唐檜 = 段の付いた円錐、椰子 = 曲がった幹と垂れる葉、マングローブ = 支柱の根、大木 = 太い幹と板根と大きな枝)。数値は私の判断。
 * 同じ木は何度引いても同じ形(種から決める)。作った形は覚えておく(多くなったら捨てる)。
 */
public final class TreeShapes {

    /** 箱の半径(幹から横へ)と高さ。 */
    public static final int R = 7, W = 2 * R + 1, H = 34;
    /** 箱の中身: 無し・丸太(縦・東西・南北)・葉・てっぺんの灯り。 */
    public static final byte NONE = 0, LOG_Y = 1, LOG_X = 2, LOG_Z = 3, LEAF = 4, LIGHT = 5;

    public enum Style { OAK, TALL_OAK, GREAT_OAK, DARK_OAK, GIANT, BIRCH, CHERRY, BLOSSOM, SPRUCE, MANGROVE, PALM, DEAD, MUSHROOM }

    private static final ConcurrentHashMap<Long, byte[]> CACHE = new ConcurrentHashMap<>();
    private static final int CACHE_MAX = 6000;

    private TreeShapes() {}

    /** 箱の中の (dx, y, dz) の中身(dx, dz は幹から、y は地面の上の 1 段目が 0)。 */
    public static byte at(byte[] g, int dx, int y, int dz) {
        if (dx < -R || dx > R || dz < -R || dz > R || y < 0 || y >= H) return NONE;
        return g[index(dx, y, dz)];
    }

    private static int index(int dx, int y, int dz) {
        return ((y * W) + dx + R) * W + dz + R;
    }

    /** 木の形(style、種 seed、幹の高さの目安 height)。 */
    public static byte[] get(Style style, long seed, int height) {
        long key = seed * 31 + style.ordinal() * 1_000_003L + height;
        byte[] g = CACHE.get(key);
        if (g != null) return g;
        if (CACHE.size() > CACHE_MAX) CACHE.clear();
        g = build(style, new Random(seed ^ 0x5DEECE66DL), height);
        CACHE.put(key, g);
        return g;
    }

    /** 一番上の葉・丸太の高さ(地面の上の段の数)。 */
    public static int top(byte[] g) {
        for (int y = H - 1; y >= 0; y--) for (int i = 0; i < W * W; i++) if (g[y * W * W + i] != NONE) return y + 1;
        return 0;
    }

    // ---- 描く道具

    private static void put(byte[] g, int dx, int y, int dz, byte v, boolean over) {
        if (dx < -R || dx > R || dz < -R || dz > R || y < 0 || y >= H) return;
        int i = index(dx, y, dz);
        if (g[i] == NONE || over && v != LEAF) g[i] = v;
    }

    /** 丸太の線(向きで丸太の軸を変える)。 */
    private static void branch(byte[] g, double x0, double y0, double z0, double x1, double y1, double z1) {
        double lx = x1 - x0, ly = y1 - y0, lz = z1 - z0;
        int n = (int) Math.ceil(Math.max(Math.abs(lx), Math.max(Math.abs(ly), Math.abs(lz)))) * 2;
        if (n == 0) n = 1;
        byte axis = Math.abs(ly) >= Math.max(Math.abs(lx), Math.abs(lz)) ? LOG_Y : Math.abs(lx) >= Math.abs(lz) ? LOG_X : LOG_Z;
        for (int k = 0; k <= n; k++) {
            double t = k / (double) n;
            put(g, (int) Math.round(x0 + lx * t), (int) Math.round(y0 + ly * t), (int) Math.round(z0 + lz * t), axis, true);
        }
    }

    /** 葉の塊(楕円。縁は少し欠ける)。 */
    private static void blob(byte[] g, Random r, double cx, double cy, double cz, double rx, double ry) {
        int ix = (int) Math.ceil(rx), iy = (int) Math.ceil(ry);
        for (int y = -iy; y <= iy; y++) for (int x = -ix; x <= ix; x++) for (int z = -ix; z <= ix; z++) {
            double px = Math.round(cx) + x - cx, py = Math.round(cy) + y - cy, pz = Math.round(cz) + z - cz;
            double d = px * px / (rx * rx) + py * py / (ry * ry) + pz * pz / (rx * rx);
            if (d > 1.0 || d > 0.72 && r.nextDouble() < 0.45) continue;
            put(g, (int) Math.round(cx) + x, (int) Math.round(cy) + y, (int) Math.round(cz) + z, LEAF, false);
        }
    }

    /** 幹(太さ thick = 1 か 2。2 は 2 × 2)。 */
    private static void trunk(byte[] g, int h, int thick) {
        for (int y = 0; y < h; y++) for (int a = 0; a < thick; a++) for (int b = 0; b < thick; b++) put(g, a, y, b, LOG_Y, true);
    }

    /** 根の張り(幹の 4 方へ、地面の高さで横向きの丸太を 1〜len 本。根元の 1 本目は 2 段)。 */
    private static void flare(byte[] g, Random r, int thick, int len) {
        for (int side = 0; side < 4; side++) {
            int n = 1 + r.nextInt(len), along = r.nextInt(thick);
            for (int k = 0; k < n; k++) {
                int x = side == 0 ? -1 - k : side == 1 ? thick + k : along, z = side == 2 ? -1 - k : side == 3 ? thick + k : along;
                byte axis = side < 2 ? LOG_X : LOG_Z;
                put(g, x, 0, z, axis, true);
                if (k == 0) put(g, x, 1, z, axis, true);
            }
        }
    }

    /** 枝: 幹の高さ y0 から、角度 ang へ長さ len、1 進むごとに rise 上がる。枝先に葉の塊。枝先の位置を返す。 */
    private static double[] limb(byte[] g, Random r, double ox, double oz, double y0, double ang, double len, double rise, double rx, double ry, boolean leaves) {
        double x1 = ox + Math.cos(ang) * len, z1 = oz + Math.sin(ang) * len, y1 = y0 + rise * len;
        // 途中で少し曲がる(2 本の線)
        double mx = ox + Math.cos(ang) * len * 0.55, mz = oz + Math.sin(ang) * len * 0.55, my = y0 + rise * len * 0.4;
        branch(g, ox, y0, oz, mx, my, mz);
        branch(g, mx, my, mz, x1, y1, z1);
        if (leaves) blob(g, r, x1, y1 + ry * 0.35, z1, rx, ry);
        return new double[] {x1, y1, z1};
    }

    private static byte[] build(Style s, Random r, int h) {
        byte[] g = new byte[W * W * H];
        switch (s) {
            case OAK, BLOSSOM -> {
                int th = Math.max(4, h);
                trunk(g, th, 1);
                int n = 3 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.8;
                    limb(g, r, 0, 0, th * (0.55 + r.nextDouble() * 0.3), ang, 2 + r.nextDouble() * 1.5, 0.55, 2.2 + r.nextDouble() * 0.5, 1.7, true);
                }
                blob(g, r, 0, th + 0.5, 0, 2.6, 2.0);
            }
            case TALL_OAK -> {
                int th = Math.max(6, h);
                trunk(g, th, 1);
                int n = 4 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.7;
                    limb(g, r, 0, 0, th * (0.5 + r.nextDouble() * 0.4), ang, 2.5 + r.nextDouble() * 1.5, 0.6, 2.3, 1.8, true);
                }
                blob(g, r, 0, th + 0.5, 0, 2.5, 2.2);
            }
            case GREAT_OAK -> {
                int th = Math.max(7, h);
                trunk(g, th, 2);
                flare(g, r, 2, 2);
                int n = 5 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.6;
                    limb(g, r, 0.5, 0.5, th * (0.45 + r.nextDouble() * 0.35), ang, 3.8 + r.nextDouble() * 1.8, 0.45, 2.8 + r.nextDouble() * 0.5, 2.0, true);
                }
                blob(g, r, 0.5, th + 1, 0.5, 3.2, 2.4);
            }
            case DARK_OAK -> {
                int th = Math.max(5, h - 1);
                trunk(g, th, 2);
                flare(g, r, 2, 1);
                int n = 4 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.6;
                    limb(g, r, 0.5, 0.5, th * (0.6 + r.nextDouble() * 0.25), ang, 3 + r.nextDouble() * 1.5, 0.3, 3.0, 1.6, true);
                }
                blob(g, r, 0.5, th + 0.5, 0.5, 3.3, 1.8);
            }
            case GIANT -> {
                int th = Math.max(13, h);
                trunk(g, th, 2);
                flare(g, r, 2, 3);
                int n = 6 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.5;
                    double[] tip = limb(g, r, 0.5, 0.5, th * (0.5 + r.nextDouble() * 0.35), ang, 4.2 + r.nextDouble() * 1.6, 0.4, 3.0, 2.2, true);
                    // 枝分かれ
                    if (r.nextBoolean()) limb(g, r, tip[0], tip[2], tip[1], ang + (r.nextBoolean() ? 0.9 : -0.9), 1.5, 0.6, 2.2, 1.8, true);
                }
                blob(g, r, 0.5, th + 1.5, 0.5, 3.6, 2.8);
            }
            case BIRCH -> {
                int th = Math.max(7, h + 2);
                trunk(g, th, 1);
                for (int i = 0; i < 4; i++) {
                    double ang = r.nextDouble() * Math.PI * 2;
                    limb(g, r, 0, 0, th * (0.45 + 0.13 * i), ang, 1.2 + r.nextDouble(), 1.0, 1.8, 2.2, true);
                }
                blob(g, r, 0, th - 1, 0, 2.3, 3.8);
            }
            case CHERRY -> {
                // 低い所で 2〜3 本に分かれ、横へ広がって平たい傘
                int th = Math.max(2, h - 3);
                trunk(g, th, 1);
                int n = 2 + r.nextInt(2);
                double a0 = r.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double ang = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.5;
                    double[] tip = limb(g, r, 0, 0, th - 1, ang, 3.5 + r.nextDouble(), 0.75, 0, 0, false);
                    blob(g, r, tip[0], tip[1] + 0.8, tip[2], 3.0, 1.5);
                    // 垂れる花
                    for (int k = 0; k < 5; k++) {
                        int px = (int) Math.round(tip[0] + (r.nextDouble() - 0.5) * 5), pz = (int) Math.round(tip[2] + (r.nextDouble() - 0.5) * 5);
                        int py = (int) Math.round(tip[1]) - 1;
                        if (r.nextBoolean()) put(g, px, py, pz, LEAF, false);
                    }
                }
            }
            case SPRUCE -> {
                int th = Math.max(9, h + 4);
                trunk(g, th, 1);
                // 下から 3 段目から、2 段ごとに広い段と狭い段。上ほど細い
                for (int y = 3; y <= th; y++) {
                    double frac = (double) (y - 3) / Math.max(1, th - 3);
                    double rad = (1 - frac) * 3.4 + 0.6;
                    if ((y - th) % 2 != 0) rad *= 0.6;
                    for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
                        double d = Math.sqrt(x * x + z * z);
                        if (d <= rad && !(d > rad - 0.8 && r.nextDouble() < 0.4)) put(g, x, y, z, LEAF, false);
                    }
                }
                put(g, 0, th, 0, LEAF, false);
                put(g, 0, th + 1, 0, LEAF, false);
            }
            case MANGROVE -> {
                int lift = 2, th = Math.max(5, h + 1);
                for (int y = lift; y < lift + th; y++) put(g, 0, y, 0, LOG_Y, true);
                // 支柱の根: 幹の根元から斜め下へ
                int n = 4 + r.nextInt(2);
                for (int i = 0; i < n; i++) {
                    double ang = i * Math.PI * 2 / n + r.nextDouble() * 0.6;
                    branch(g, 0, lift, 0, Math.cos(ang) * 2.4, 0, Math.sin(ang) * 2.4);
                    put(g, (int) Math.round(Math.cos(ang) * 2.4), 0, (int) Math.round(Math.sin(ang) * 2.4), LOG_Y, true);
                }
                for (int i = 0; i < 3; i++) limb(g, r, 0, 0, lift + th * 0.7, r.nextDouble() * Math.PI * 2, 2.2, 0.5, 2.4, 1.6, true);
                blob(g, r, 0, lift + th + 0.5, 0, 2.8, 1.8);
            }
            case PALM -> {
                // 曲がって傾いた幹と、てっぺんから垂れる葉
                int th = Math.max(7, h + 3);
                double ang = r.nextDouble() * Math.PI * 2, lean = 1.8 + r.nextDouble();
                double tx = 0, tz = 0;
                for (int y = 0; y < th; y++) {
                    double t = (double) y / th;
                    tx = Math.cos(ang) * lean * t * t;
                    tz = Math.sin(ang) * lean * t * t;
                    put(g, (int) Math.round(tx), y, (int) Math.round(tz), LOG_Y, true);
                }
                int top = th;
                put(g, (int) Math.round(tx), top, (int) Math.round(tz), LEAF, false);
                int fronds = 7 + r.nextInt(2);
                for (int i = 0; i < fronds; i++) {
                    double fa = i * Math.PI * 2 / fronds + r.nextDouble() * 0.3;
                    double len = 3.8 + r.nextDouble() * 1.2;
                    for (double k = 1; k <= len; k += 0.5) {
                        double drop = k < 1.5 ? 0 : (k - 1.5) * 0.7;
                        put(g, (int) Math.round(tx + Math.cos(fa) * k), (int) Math.round(top - drop), (int) Math.round(tz + Math.sin(fa) * k), LEAF, false);
                    }
                }
            }
            case DEAD -> {
                int th = Math.max(5, h);
                trunk(g, th, 1);
                int n = 3 + r.nextInt(2);
                for (int i = 0; i < n; i++) limb(g, r, 0, 0, th * (0.45 + r.nextDouble() * 0.45), r.nextDouble() * Math.PI * 2, 1.5 + r.nextDouble() * 2, 0.8, 0, 0, false);
                put(g, 0, th, 0, LIGHT, false);
            }
            case MUSHROOM -> {
                int th = Math.max(4, h);
                trunk(g, th, 1);
                for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                    int ax = Math.abs(x), az = Math.abs(z), far = Math.max(ax, az);
                    if (far <= 2 && !(ax == 2 && az == 2)) put(g, x, th, z, LEAF, false);
                    if (far == 3 && ax + az <= 4) put(g, x, th - 1, z, LEAF, false);
                }
            }
        }
        return g;
    }
}
