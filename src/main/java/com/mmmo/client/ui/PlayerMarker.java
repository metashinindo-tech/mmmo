package com.mmmo.client.ui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 地図とミニマップの自分の印(依頼者の指示 2026-11-13: 見やすく)。向いている方を指す矢じり。黄色の中身に黒い縁。
 */
public final class PlayerMarker {

    public static final int FILL = 0xFFFFD84A, EDGE = 0xFF101014, CORE = 0xFFFFFFFF;

    private PlayerMarker() {}

    /** (cx, cy) を中心に、半径 r の矢じりを描く。yawDeg = Minecraft の体の向き(0 = 南 = 画面の下)。 */
    public static void draw(GuiGraphics g, int cx, int cy, float yawDeg, int r) {
        double yaw = Math.toRadians(yawDeg);
        double fx = -Math.sin(yaw), fy = Math.cos(yaw);  // 前(画面)
        int n = r + 2;
        for (int dy = -n; dy <= n; dy++)
            for (int dx = -n; dx <= n; dx++) {
                int c;
                if (inside(dx, dy, fx, fy, r)) c = inside(dx, dy, fx, fy, r * 0.35) ? CORE : FILL;
                else if (near(dx, dy, fx, fy, r)) c = EDGE;
                else continue;
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
            }
    }

    private static boolean near(int dx, int dy, double fx, double fy, double r) {
        for (int oy = -1; oy <= 1; oy++)
            for (int ox = -1; ox <= 1; ox++) if ((ox != 0 || oy != 0) && inside(dx + ox, dy + oy, fx, fy, r)) return true;
        return false;
    }

    /** 画素 (dx, dy) の真ん中が矢じりの中か(先 = 前へ r、後ろの角 = 後ろへ 0.75r・横へ 0.8r、切れ込み = 後ろへ 0.3r)。 */
    static boolean inside(double dx, double dy, double fx, double fy, double r) {
        double f = dx * fx + dy * fy, s = dx * -fy + dy * fx;
        double[] tip = {r, 0}, right = {-0.75 * r, 0.8 * r}, notch = {-0.3 * r, 0}, left = {-0.75 * r, -0.8 * r};
        return tri(f, s, tip, right, notch) || tri(f, s, tip, notch, left);
    }

    private static boolean tri(double x, double y, double[] a, double[] b, double[] c) {
        double d1 = (x - b[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (y - b[1]);
        double d2 = (x - c[0]) * (b[1] - c[1]) - (b[0] - c[0]) * (y - c[1]);
        double d3 = (x - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (y - a[1]);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0, pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }
}
