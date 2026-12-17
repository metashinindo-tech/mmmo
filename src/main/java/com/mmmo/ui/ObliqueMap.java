package com.mmmo.ui;

import java.util.function.DoubleBinaryOperator;

/**
 * 全体地図を斜め上から見た絵にする(純関数。サーバーの GameTest でも確かめられる)。依頼者の決定 2026-12-13: 案2(地形の高さと地図の色から、柱を立てて描く)。
 * 地図の面の座標(ブロック単位): 横 = x、縦 = z × TILT − 持ち上げ(海より上の高さ × LIFT)。北が奥、南が手前。
 */
public final class ObliqueMap {

    /** 奥行きの縮み(真上なら 1)。 */
    public static final double TILT = 0.62;
    /** 高さ 1 ブロックの持ち上げ(横 1 ブロックに対して)。 */
    public static final double LIFT = 0.9;
    /** 持ち上げの基準の高さ(海面。水の底は海面に揃える)。 */
    public static final int BASE = com.mmmo.world.WorldShape.SEA;
    /** 柱の側面の暗さ。 */
    public static final double SIDE = 0.58;
    /** 起伏の陰(光は北西の上から)。 */
    public static final double LIGHT_ALT = 35, EXAGGERATE = 1.8, AMBIENT = 0.5, SHADOW = 0.7;

    private ObliqueMap() {}

    /** 高さ h の持ち上げ(ブロック単位)。 */
    public static double lift(double h) {
        return Math.max(0, h - BASE) * LIFT;
    }

    /** 世界の (z, 高さ) → 地図の面の縦。 */
    public static double py(double z, double h) {
        return z * TILT - lift(h);
    }

    /**
     * 地図の面の点 (x, py) に見えている地面の z。手前(南)から奥へ探し、柱の上面がその点より上に来た最初の z。
     * height: (x, z) → 一番上のブロックの高さ。maxH: 高さの上限。step: 探す間隔(ブロック)。
     */
    public static double pickZ(double x, double py, DoubleBinaryOperator height, double maxH, double step) {
        double back = py / TILT, front = (py + lift(maxH)) / TILT;
        for (double z = front; z >= back; z -= step) {
            if (py(z, height.applyAsDouble(x, z)) <= py) return z;
        }
        return back;
    }

    /** 塗った区画の絵。argb は行ごと(幅 width)。headroom: 上の余白(背の高い柱の分)。 */
    public record Picture(int[] argb, int width, int height, int headroom) {}

    /**
     * 区画を塗る。cells × cells の升(1 升 = blocks ブロック)を、1 ブロック ppb 画素で描く。
     * rgb と top は (cells + 2 × margin) 四方(margin は周りの升。陰と影に使う)。rgb の 1 << 24 は水(海面に揃えて平らにする)。
     * shade: 起伏の陰と影を付けるか(付いた色を渡す時は false)。gi, gj: 升の通し番号の始まり(粒の揺らぎ)。
     */
    public static Picture paint(int cells, int margin, int blocks, double ppb, int[] rgb, int[] top, boolean shade, int gi, int gj) {
        return paint(cells, margin, blocks, ppb, rgb, top, shade, gi, gj, TILT, LIFT);
    }

    /** paint と同じ。奥行きの縮み tilt と持ち上げ lift を選べる(1 と 0 で真上から見た平らな絵。軽い地図とミニマップ 2026-12-14)。 */
    public static Picture paint(int cells, int margin, int blocks, double ppb, int[] rgb, int[] top, boolean shade, int gi, int gj, double tilt, double lift) {
        int n = cells + margin * 2;
        double[] h = new double[n * n];
        boolean[] water = new boolean[n * n];
        double maxLift = 0;
        for (int k = 0; k < h.length; k++) {
            water[k] = (rgb[k] & (1 << 24)) != 0;
            h[k] = water[k] ? Math.max(top[k], BASE) : top[k];
            if (k / n >= margin && k / n < margin + cells && k % n >= margin && k % n < margin + cells) maxLift = Math.max(maxLift, Math.max(0, h[k] - BASE) * lift);
        }
        int headroom = (int) Math.ceil(maxLift * ppb) + 1;
        double cellW = blocks * ppb, cellH = blocks * tilt * ppb;
        int width = (int) Math.round(cells * cellW), height = headroom + (int) Math.ceil(cells * cellH);
        int[] out = new int[width * height];
        double alt = Math.toRadians(LIGHT_ALT), lx = -Math.cos(alt) / Math.sqrt(2), lz = lx, ly = Math.sin(alt);
        double rise = Math.tan(alt) * blocks * Math.sqrt(2);
        for (int j = 0; j < cells; j++) {
            int y0base = headroom + (int) Math.round(j * cellH), y1base = headroom + (int) Math.round((j + 1) * cellH);
            for (int i = 0; i < cells; i++) {
                int k = (j + margin) * n + i + margin;
                int c = rgb[k] & 0xFFFFFF;
                if (shade) c = scale(c, light(h, water, n, k, i + margin, j + margin, lx, ly, lz, rise, blocks) * grain(gi + i, gj + j));
                int x0 = (int) Math.round(i * cellW), x1 = Math.max(x0 + 1, (int) Math.round((i + 1) * cellW));
                int up = (int) Math.round(Math.max(0, h[k] - BASE) * lift * ppb);
                int topY0 = y0base - up, topY1 = Math.max(topY0 + 1, y1base - up);
                // 側面(上面の下から地面の線まで)。北から南へ塗るので、手前の柱が奥の柱の上に重なる
                if (up > 0) fill(out, width, height, x0, topY1, x1, y1base, 0xFF000000 | scale(c, SIDE));
                fill(out, width, height, x0, topY0, x1, topY1, 0xFF000000 | c);
            }
        }
        return new Picture(out, width, height, headroom);
    }

    private static double light(double[] h, boolean[] water, int n, int k, int i, int j, double lx, double ly, double lz, double rise, int blocks) {
        if (water[k]) {
            boolean shore = i > 0 && !water[k - 1] || i < n - 1 && !water[k + 1] || j > 0 && !water[k - n] || j < n - 1 && !water[k + n];
            return shore ? 1.2 : 1.0;
        }
        double l = i > 0 ? h[k - 1] : h[k], r = i < n - 1 ? h[k + 1] : h[k], u = j > 0 ? h[k - n] : h[k], d = j < n - 1 ? h[k + n] : h[k];
        double dx = (r - l) * EXAGGERATE / (2.0 * blocks), dz = (d - u) * EXAGGERATE / (2.0 * blocks);
        double len = Math.sqrt(dx * dx + 1 + dz * dz);
        double shade = AMBIENT + (1 - AMBIENT) * Math.max(0, (-dx * lx + ly - dz * lz) / len) / ly;
        // 投げる影(北西の高い所が光を遮る。周りの升の範囲まで)
        double t = h[k];
        for (int s = 1; i - s >= 0 && j - s >= 0; s++) {
            t += rise;
            if (h[(j - s) * n + i - s] > t) {
                shade *= SHADOW;
                break;
            }
        }
        return Math.max(0.35, Math.min(1.4, shade));
    }

    private static double grain(int i, int j) {
        return 0.97 + 0.06 * (((i * 73856093) ^ (j * 19349663)) & 255) / 255.0;
    }

    private static int scale(int c, double k) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    private static void fill(int[] out, int w, int h, int x0, int y0, int x1, int y1, int argb) {
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++) for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) out[y * w + x] = argb;
    }
}
