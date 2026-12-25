package com.mmmo.ui;

import com.mmmo.ui.UiLayout.Rect;

/**
 * メニュー「冒険の記録」の見た目「破いた頁」の寸法(依頼者の選び 2026-12-24「2 とあ」)。左に破いた紙の頁、右に版画、上から下がるしおり、右下に札。
 * 座標はメニューの単位(1 単位 = pixels の実の画素)。GUI の倍率に関わらず同じ見え方にする。
 */
public final class MenuBookLayout {

    /** 文字の倍率 1 の時の画面の高さと、これより狭くしない幅・高さ(単位)。 */
    public static final int BASE_H = 360, MIN_W = 480, MIN_H = 270;
    /** 左の頁: 破れた縁のあたり・縁と後ろの紙と影を含めた右端・中身の左端と幅・見出しの上端。 */
    public static final int EDGE = 224, SHEET_RIGHT = 238, LEFT = 23, COL_W = 176, TITLE_Y = 16;
    /** 右の余白・下の余白・下の小さな段(目録など)の下端からの高さ。 */
    public static final int RIGHT_PAD = 18, BOTTOM_PAD = 13, FOOT = 21;
    /** しおり: 幅・間・長さ(選んでいない・いる)・尾の切れ込み。 */
    public static final int RIBBON_W = 26, RIBBON_GAP = 5, RIBBON_H = 83, RIBBON_SEL_H = 108, RIBBON_TAIL = 8;
    /** 札: 望む幅・しおりとの間。状態の頁の札(スキル・能力値)の幅と高さ。 */
    public static final int SLIP_W = 243, SLIP_GAP = 10, SKILLS_W = 226, VALUES_W = 150, CARD_H = 61, SKILLS_H = 67;

    private MenuBookLayout() {}

    /**
     * 1 単位の実の画素。画面の高さを BASE_H に分けた値へ文字の倍率を掛け、0.5 刻みへ寄せる(半分は小さい方)。
     * 狭くなりすぎる時は、入る所まで小さくする。
     */
    public static double pixels(int winW, int winH, double want) {
        double max = Math.min(winW / (double) MIN_W, winH / (double) MIN_H);
        double p = Math.ceil(winH / (double) BASE_H * want * 2 - 0.5) / 2;
        if (p > max) p = Math.floor(max * 2) / 2;
        return p < 1 ? Math.max(0.25, max) : p;
    }

    /** i 番目のしおり(右から)。 */
    public static Rect ribbon(int i, int w, boolean selected) {
        return new Rect(w - RIGHT_PAD - RIBBON_W - i * (RIBBON_W + RIBBON_GAP), 0, RIBBON_W, selected ? RIBBON_SEL_H : RIBBON_H);
    }

    /** 右下の札が使える一番大きい高さ(しおりに掛からない)。 */
    public static int slipMaxH(int h) {
        return h - BOTTOM_PAD - RIBBON_SEL_H - SLIP_GAP;
    }

    /** 右下の札(中身の高さに合わせる)。 */
    public static Rect slip(int w, int h, int wantH) {
        int sw = Math.min(SLIP_W, w - RIGHT_PAD - SHEET_RIGHT), sh = Math.min(wantH, slipMaxH(h));
        return new Rect(w - RIGHT_PAD - sw, h - BOTTOM_PAD - sh, sw, sh);
    }

    /** 状態の頁で、スキルと能力値の札が横に並ぶか。 */
    public static boolean wide(int w) {
        return w - RIGHT_PAD - SHEET_RIGHT >= SKILLS_W + SLIP_GAP / 2 + VALUES_W;
    }

    /** 状態の頁のスキルの札。 */
    public static Rect skills(int w, int h) {
        int x = wide(w) ? w - RIGHT_PAD - VALUES_W - SLIP_GAP / 2 - SKILLS_W : w - RIGHT_PAD - Math.min(SKILLS_W, w - RIGHT_PAD - SHEET_RIGHT);
        return new Rect(x, h - BOTTOM_PAD - SKILLS_H, Math.min(SKILLS_W, w - RIGHT_PAD - SHEET_RIGHT), SKILLS_H);
    }

    /** 状態の頁の能力値の札(狭い画面ではスキルの札の上)。 */
    public static Rect values(int w, int h) {
        return new Rect(w - RIGHT_PAD - VALUES_W, h - BOTTOM_PAD - CARD_H - (wide(w) ? 0 : SKILLS_H + 6), VALUES_W, CARD_H);
    }

    /** 地図を描く所(左端は破れた縁の下に隠れる)。 */
    public static Rect map(int w, int h) {
        return new Rect(EDGE - 14, 0, w - EDGE + 14, h);
    }

    /** 左の頁の一覧(top から、下の小さな段の上まで)。 */
    public static Rect list(int h, int top) {
        return new Rect(LEFT, top, COL_W, h - FOOT - 5 - top);
    }
}
