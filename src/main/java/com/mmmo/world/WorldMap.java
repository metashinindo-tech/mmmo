package com.mmmo.world;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * 全体地図の絵(純関数。クライアントが地形の式から描く。サーバーの通信は要らない)。1 画素 = STEP ブロック、範囲は見えない壁の少し外まで。
 * 色は一番上のブロックの地図の色に、高さの陰りを掛ける。町と道はブロックの色のまま見える。
 */
public final class WorldMap {

    /** 1 画素 = STEP ブロック(4 → 2: 依頼者 2026-12-07「解像度と立体度を上げて」)。色は COLOR_STEP ごとに柱から取り、起伏は STEP ごとの高さから付ける。 */
    public static final int HALF = Continent.BARRIER + 10, STEP = 2, SIZE = HALF * 2 / STEP;
    public static final int COLOR_STEP = 4, CSIZE = HALF * 2 / COLOR_STEP;
    /** 起伏の陰(光は北西の上から): 光の向き(度)・高さ(度)・起伏の誇張・影の暗さ・影の届く画素・光の当たらない面の明るさ。 */
    public static final double LIGHT_ALT = 35, EXAGGERATE = 1.8, SHADOW = 0.68, AMBIENT = 0.48;
    public static final int SHADOW_STEPS = 48;
    /** 地図の左上(北西の角)のブロックの座標。世界の中心は原点ではない(Continent)。 */
    public static final int MIN_X = Continent.CX - HALF, MIN_Z = Continent.CZ - HALF;

    private WorldMap() {}

    /** 粗い画素 (i, j)(COLOR_STEP ごと)の色(0xRRGGBB)。水なら 1 << 24 を立てる(深さの色)。 */
    public static int rgb(int i, int j) {
        return (int) cell(i, j);
    }

    /** 粗い画素の色(下の 32 ビット)と、一番上のブロックの高さ(上の 32 ビット。建物と木も含む: 起伏に使う)。 */
    public static long cell(int i, int j) {
        return cellAt(MIN_X + i * COLOR_STEP, MIN_Z + j * COLOR_STEP);
    }

    /** 列 (x, z) の色と高さ(cell と同じ形。斜めの地図の細かい区画で使う 2026-12-13)。焼いた地図(MapBake)にあればそれを使う(答えは同じ)。 */
    public static long cellAt(int x, int z) {
        long baked = MapBake.cell(x, z);
        return baked >= 0 ? baked : computeCellAt(x, z);
    }

    /** cellAt を地形の式から計算する(焼いた地図を使わない)。 */
    public static long computeCellAt(int x, int z) {
        BlockState[] col = WorldShape.column(x, z);
        int rgb = 0, top = 0;
        for (int k = WorldShape.HEIGHT - 1; k >= 0; k--) {
            if (col[k].is(net.minecraft.world.level.block.Blocks.BARRIER)) {
                // 見えない壁は描かない(海の中の壁は水の色)
                if (col[k].getFluidState().isEmpty()) continue;
                rgb = 1 << 24 | MapColor.WATER.col;
                top = k;
                break;
            }
            if (col[k].is(net.minecraft.world.level.block.Blocks.WATER)) {
                // 水は深さで色を変える(浅瀬は明るく、沖は濃く)
                int depth = 1;
                while (k - depth > 0 && col[k - depth].is(net.minecraft.world.level.block.Blocks.WATER)) depth++;
                float t = Math.min(1F, depth / 22F);
                int r0 = (int) (86 - 54 * t), g0 = (int) (150 - 82 * t), b0 = (int) (222 - 70 * t);
                return (long) (k - depth + 1) << 32 | (1 << 24 | (r0 << 16) | (g0 << 8) | b0);   // 高さは水の底
            }
            if (!col[k].isAir()) {
                MapColor c = col[k].getMapColor(null, null);
                rgb = c == null ? 0 : c.col;
                top = k;
                break;
            }
        }
        return (long) top << 32 | (rgb & 0xFFFFFFFFL);   // 陰は all() が付ける(水は 1 << 24 つき)
    }

    /** 全部の画素(行は z、列は x)。重いので、クライアントでは別のスレッドで1回だけ作る。 */
    public static int[] all() {
        return all(new float[CSIZE * CSIZE]);
    }

    /** all と同じ。ch に粗い画素ごとの一番上の高さを書く(斜めの地図の柱に使う 2026-12-13)。 */
    public static int[] all(float[] ch) {
        int[] coarse = new int[CSIZE * CSIZE];
        for (int j = 0; j < CSIZE; j++) for (int i = 0; i < CSIZE; i++) {
            long c = cell(i, j);
            coarse[j * CSIZE + i] = (int) c;
            ch[j * CSIZE + i] = (float) (c >> 32);
        }
        // 細かい高さ: 粗い高さを 2 方向に滑らかにつなぐ(柱は重いので細かくは取らない。2500×2500 の高さを式から取ると 1 分を超えた)
        int k2 = COLOR_STEP / STEP;
        float[] h = new float[SIZE * SIZE];
        for (int j = 0; j < SIZE; j++) {
            float fy = Math.min(CSIZE - 1.001F, j / (float) k2);
            int y0 = (int) fy;
            float ty = fy - y0;
            for (int i = 0; i < SIZE; i++) {
                float fx = Math.min(CSIZE - 1.001F, i / (float) k2);
                int x0 = (int) fx;
                float tx = fx - x0;
                float a = ch[y0 * CSIZE + x0] * (1 - tx) + ch[y0 * CSIZE + x0 + 1] * tx, b = ch[(y0 + 1) * CSIZE + x0] * (1 - tx) + ch[(y0 + 1) * CSIZE + x0 + 1] * tx;
                h[j * SIZE + i] = a * (1 - ty) + b * ty;
            }
        }
        int[] out = new int[SIZE * SIZE];
        boolean[] water = new boolean[SIZE * SIZE];
        for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) {
            int c = coarse[Math.min(CSIZE - 1, j / k2) * CSIZE + Math.min(CSIZE - 1, i / k2)];
            boolean w = (c & (1 << 24)) != 0;
            float hh = h[j * SIZE + i];
            // 岸を細かく: 粗い画素が水でも細かい高さが海より上なら陸(隣の陸の色)、陸でも海より下で隣が水なら水
            if (w && hh > WorldShape.SEA + 1) {
                int land = landNeighbor(coarse, i / k2, j / k2);
                if (land >= 0) {
                    c = land;
                    w = false;
                }
            } else if (!w && hh < WorldShape.SEA - 1 && waterNeighbor(coarse, i / k2, j / k2)) {
                float t = Math.min(1F, (WorldShape.SEA - hh) / 22F);
                c = 1 << 24 | ((int) (86 - 54 * t) << 16) | ((int) (150 - 82 * t) << 8) | (int) (222 - 70 * t);
                w = true;
            }
            water[j * SIZE + i] = w;
            out[j * SIZE + i] = c & 0xFFFFFF;
        }
        // 起伏: 水は平ら(海の高さ)。法線の陰・投げる影・高さの明るさ・粒の揺らぎ
        for (int k = 0; k < h.length; k++) if (water[k]) h[k] = Math.max(h[k], WorldShape.SEA);
        double alt = Math.toRadians(LIGHT_ALT), lx = -Math.cos(alt) / Math.sqrt(2), lz = lx, ly = Math.sin(alt);
        double rise = Math.tan(alt) * STEP * Math.sqrt(2);
        for (int j = 1; j < SIZE - 1; j++) for (int i = 1; i < SIZE - 1; i++) {
            int k = j * SIZE + i;
            int c = out[k];
            double shade;
            if (water[k]) {
                boolean shore = !water[k - 1] || !water[k + 1] || !water[k - SIZE] || !water[k + SIZE];
                shade = shore ? 1.25 : 1.0;
            } else {
                double dx = (h[k + 1] - h[k - 1]) * EXAGGERATE / (2.0 * STEP), dz = (h[k + SIZE] - h[k - SIZE]) * EXAGGERATE / (2.0 * STEP);
                double len = Math.sqrt(dx * dx + 1 + dz * dz);
                double diffuse = Math.max(0, (-dx * lx + ly - dz * lz) / len);
                shade = AMBIENT + (1 - AMBIENT) * diffuse / ly;
                // 投げる影(北西の高い所が光を遮る)
                double top = h[k];
                for (int s = 1; s <= SHADOW_STEPS; s++) {
                    int ii = i - s, jj = j - s;
                    if (ii < 0 || jj < 0) break;
                    top += rise;
                    if (h[jj * SIZE + ii] > top) {
                        shade *= SHADOW;
                        break;
                    }
                }
                shade *= 0.94 + 0.12 * Math.max(0, Math.min(1, (h[k] - WorldShape.SEA) / 90.0));   // 高い所は少し明るい
                shade *= 0.97 + 0.06 * (((i * 73856093) ^ (j * 19349663)) & 255) / 255.0;            // ブロックの粒
            }
            shade = Math.max(0.35, Math.min(1.4, shade));
            int r = Math.min(255, (int) (((c >> 16) & 255) * shade)), g = Math.min(255, (int) (((c >> 8) & 255) * shade)), b = Math.min(255, (int) ((c & 255) * shade));
            out[k] = (r << 16) | (g << 8) | b;
        }
        return out;
    }

    /** 粗い画素の周り 8 つのうち、陸の色(無ければ -1)。 */
    private static int landNeighbor(int[] coarse, int ci, int cj) {
        for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) {
            int i = ci + di, j = cj + dj;
            if (i < 0 || j < 0 || i >= CSIZE || j >= CSIZE) continue;
            int c = coarse[j * CSIZE + i];
            if ((c & (1 << 24)) == 0) return c;
        }
        return -1;
    }

    private static boolean waterNeighbor(int[] coarse, int ci, int cj) {
        for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) {
            int i = ci + di, j = cj + dj;
            if (i < 0 || j < 0 || i >= CSIZE || j >= CSIZE) continue;
            if ((coarse[j * CSIZE + i] & (1 << 24)) != 0) return true;
        }
        return false;
    }

    /** 霧の色(暗い灰青)と、元の色の残り具合(依頼者の指示 2026-11-15: その章にならないと地図が見えない)。 */
    public static final int FOG = 0x1C2028;
    public static final float FOG_KEEP = 0.12F;

    /** 画素ごとの地域(Continent.Region の番号)。 */
    public static byte[] regionGrid() {
        byte[] out = new byte[SIZE * SIZE];
        for (int j = 0; j < SIZE; j++) for (int i = 0; i < SIZE; i++) out[j * SIZE + i] = (byte) Continent.regionAt(MIN_X + i * STEP, MIN_Z + j * STEP).ordinal();
        return out;
    }

    /** 地域がまだ見えないか(地域の章が今の章より先)。 */
    public static boolean locked(Continent.Region region, int chapter) {
        return region.chapter() > chapter;
    }

    /** 画素の色(0xRRGGBB)を、章 chapter で霧を掛けた色にする。 */
    public static int fogged(int rgb, int regionOrdinal, int chapter) {
        if (!locked(Continent.Region.values()[regionOrdinal], chapter)) return rgb;
        int r = (int) (((rgb >> 16) & 255) * FOG_KEEP + ((FOG >> 16) & 255) * (1 - FOG_KEEP));
        int g = (int) (((rgb >> 8) & 255) * FOG_KEEP + ((FOG >> 8) & 255) * (1 - FOG_KEEP));
        int b = (int) ((rgb & 255) * FOG_KEEP + (FOG & 255) * (1 - FOG_KEEP));
        return (r << 16) | (g << 8) | b;
    }

    /** 世界の座標 x → 地図の横の割合(0〜1)。 */
    public static double u(double x) {
        return (x - MIN_X) / (HALF * 2.0);
    }

    /** 世界の座標 z → 地図の縦の割合(0〜1)。 */
    public static double v(double z) {
        return (z - MIN_Z) / (HALF * 2.0);
    }
}
