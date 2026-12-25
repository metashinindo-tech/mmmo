package com.mmmo.ui;

import com.mmmo.ui.UiLayout.Rect;

/** 箱の画面(倉庫・銀行・ポーチ・宝箱。依頼者の選び 2026-12-24)の寸法(GUI の単位): 左の紙 = 箱、右の紙 = 持ち物、右下の墨の紙 = 乗せた物の一言。 */
public record BoxLayout(int rows) {

    public static final int W = 366, CELL = 18, PAPER_W = 180, TOP = 8;
    /** この幅より狭い画面ではバニラの画面のまま。 */
    public static final int MIN_SCREEN_W = W + 4;

    public Rect box() {
        return new Rect(0, TOP, PAPER_W, rows * CELL + 28);
    }

    public Rect bag() {
        return new Rect(W - PAPER_W, TOP, PAPER_W, 4 * CELL + 5 + 28);
    }

    public Rect note() {
        return new Rect(W - PAPER_W, bag().bottom() + 5, PAPER_W, 50);
    }

    public int height() {
        return Math.max(box().bottom(), note().bottom());
    }

    /** 画面の枠 index の物の左上(箱 → 持ち物 27 → 手元 9 の順)。 */
    public int[] slot(int index) {
        int n = rows * 9;
        if (index < n) return new int[] {box().x() + 10 + index % 9 * CELL, box().y() + 16 + index / 9 * CELL};
        int k = index - n;
        return new int[] {bag().x() + 10 + k % 9 * CELL, bag().y() + 16 + k / 9 * CELL + (k >= 27 ? 5 : 0)};
    }
}
