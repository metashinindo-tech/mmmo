package com.mmmo.client.ui;

import net.minecraft.client.gui.GuiGraphics;

/** スキルボードの絵の部品(丸・輪・菱形・線)。GuiGraphics.fill の横の帯で描く(絵を使わず、拡大しても形が崩れない)。 */
public final class BoardDraw {

    private BoardDraw() {}

    /** 塗った丸。 */
    public static void disc(GuiGraphics g, double cx, double cy, double r, int argb) {
        if (r < 1.2) {
            int x = (int) Math.floor(cx), y = (int) Math.floor(cy);
            g.fill(x, y, x + 1, y + 1, argb);
            return;
        }
        int y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        for (int y = y0; y < y1; y++) {
            double dy = y + 0.5 - cy;
            double h = r * r - dy * dy;
            if (h <= 0) continue;
            double w = Math.sqrt(h);
            int xa = (int) Math.round(cx - w), xb = (int) Math.round(cx + w);
            if (xb > xa) g.fill(xa, y, xb, y + 1, argb);
        }
    }

    /** 輪(外の半径 r、太さ t)。 */
    public static void ring(GuiGraphics g, double cx, double cy, double r, double t, int argb) {
        double ri = Math.max(0, r - t);
        int y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        for (int y = y0; y < y1; y++) {
            double dy = y + 0.5 - cy;
            double ho = r * r - dy * dy;
            if (ho <= 0) continue;
            double wo = Math.sqrt(ho), hi = ri * ri - dy * dy;
            int xa = (int) Math.round(cx - wo), xb = (int) Math.round(cx + wo);
            if (hi <= 0) {
                if (xb > xa) g.fill(xa, y, xb, y + 1, argb);
                continue;
            }
            double wi = Math.sqrt(hi);
            int ia = (int) Math.round(cx - wi), ib = (int) Math.round(cx + wi);
            if (ia > xa) g.fill(xa, y, ia, y + 1, argb);
            if (xb > ib) g.fill(ib, y, xb, y + 1, argb);
        }
    }

    /** 塗った菱形(中心から角までの長さ r)。 */
    public static void diamond(GuiGraphics g, double cx, double cy, double r, int argb) {
        int y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        for (int y = y0; y < y1; y++) {
            double w = r - Math.abs(y + 0.5 - cy);
            if (w <= 0) continue;
            int xa = (int) Math.round(cx - w), xb = (int) Math.round(cx + w);
            if (xb > xa) g.fill(xa, y, xb, y + 1, argb);
        }
    }

    /** 菱形の縁(太さ t)。 */
    public static void diamondEdge(GuiGraphics g, double cx, double cy, double r, double t, int argb) {
        double ri = Math.max(0, r - t * 1.41);
        int y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        for (int y = y0; y < y1; y++) {
            double dy = Math.abs(y + 0.5 - cy);
            double wo = r - dy, wi = ri - dy;
            if (wo <= 0) continue;
            int xa = (int) Math.round(cx - wo), xb = (int) Math.round(cx + wo);
            if (wi <= 0) {
                if (xb > xa) g.fill(xa, y, xb, y + 1, argb);
                continue;
            }
            int ia = (int) Math.round(cx - wi), ib = (int) Math.round(cx + wi);
            if (ia > xa) g.fill(xa, y, ia, y + 1, argb);
            if (xb > ib) g.fill(ib, y, xb, y + 1, argb);
        }
    }

    /** 線(太さ w。dash > 0 なら dash 画素ごとに描く・空ける)。 */
    public static void line(GuiGraphics g, double x0, double y0, double x1, double y1, int w, int argb, int dash) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5) return;
        int steps = (int) Math.ceil(len);
        int lo = -(w / 2), hi = lo + w;
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            if (dash > 0 && (i / dash) % 2 == 1) continue;
            int x = (int) Math.round(x0 + dx * i / steps), y = (int) Math.round(y0 + dy * i / steps);
            if (x == lastX && y == lastY) continue;
            lastX = x;
            lastY = y;
            g.fill(x + lo, y + lo, x + hi, y + hi, argb);
        }
    }

    /** 色の明るさを k 倍にして、透明度 a(0〜255)を付ける。 */
    public static int shade(int rgb, double k, int a) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * k), gr = (int) Math.min(255, ((rgb >> 8) & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
        return (Math.max(0, Math.min(255, a)) << 24) | r << 16 | gr << 8 | b;
    }

    /** 2 つの色を t で混ぜる(不透明)。 */
    public static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), gr = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t),
                bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }
}
