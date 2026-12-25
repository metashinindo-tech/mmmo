package com.mmmo.ui;

import com.mmmo.ui.UiLayout.Rect;

/**
 * タイトル画面「世界の地図に旗」(依頼者の選び 2026-12-24「題4」)の寸法(GUI の単位)。地図は画面を覆うように縮め、はみ出す側を真ん中で切る。
 * 旗 = 札(ボタン)と、その下の竿の先(地図の上の点)。旗の点は地図の絵の上の割合で決める。
 */
public final class TitleLayout {

    public static final int MAP_W = 1280, MAP_H = 720;
    /** 生成りの縁の幅、下の帯の高さ。 */
    public static final int FRAME = 5, FOOT = 14;
    /** 竿の長さ。 */
    public static final int POLE = 13;
    /** 題の札。 */
    public static final Rect LOGO = new Rect(15, 14, 130, 44);

    /** 旗(この順に道でつなぐ): 竿の先の割合と、札の大きさ。 */
    public enum Flag {
        SETTINGS(0.333, 0.80, 54, 16), SOLO(0.485, 0.60, 82, 20), MULTI(0.70, 0.47, 82, 20), MODS(0.665, 0.82, 54, 16), QUIT(0.86, 0.84, 54, 16);

        final double u, v;
        final int w, h;

        Flag(double u, double v, int w, int h) {
            this.u = u;
            this.v = v;
            this.w = w;
            this.h = h;
        }
    }

    private TitleLayout() {}

    /** 地図を描く範囲(画面より大きいか同じ)。 */
    public static double[] map(int screenW, int screenH) {
        double k = Math.max(screenW / (double) MAP_W, screenH / (double) MAP_H), w = MAP_W * k, h = MAP_H * k;
        return new double[] {(screenW - w) / 2, (screenH - h) / 2, w, h};
    }

    /** 一番外の旗の、真ん中からの離れ(割合)。 */
    private static final double SPREAD = 0.36;

    /** 竿の先。画面が狭くて地図の横が切れる時は、一番外の旗まで入るように真ん中へ詰める。 */
    public static int[] point(Flag f, int screenW, int screenH) {
        double[] m = map(screenW, screenH);
        double k = Math.min(1.0, (screenW / 2.0 - Flag.QUIT.w / 2.0 - FRAME - 4) / (m[2] * SPREAD));
        int x = (int) Math.round(screenW / 2.0 + m[2] * (f.u - 0.5) * k), y = (int) Math.round(m[1] + m[3] * f.v);
        return new int[] {x, Math.max(LOGO.bottom() + f.h + POLE + 6, Math.min(screenH - FOOT - 8, y))};
    }

    /** 札。 */
    public static Rect flag(Flag f, int screenW, int screenH) {
        int[] p = point(f, screenW, screenH);
        return new Rect(p[0] - f.w / 2, p[1] - POLE - f.h, f.w, f.h);
    }
}
