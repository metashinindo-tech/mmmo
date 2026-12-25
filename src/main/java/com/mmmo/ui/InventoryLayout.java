package com.mmmo.ui;

import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;

/**
 * 持ち物の画面「二枚の紙」(依頼者の選び 2026-12-24)の寸法(GUI の単位。左上が 0)。左の紙 = 人の姿・着けている物・能力値、右の紙 = 持ち物、下の墨の紙 = 乗せた物の一言。
 * 枠の番号はバニラの InventoryMenu(0〜4 作る枠、5〜8 防具、9〜35 持ち物、36〜44 手元、45 左手)。
 */
public final class InventoryLayout {

    public static final int W = 316, H = 190, CELL = 18, GEAR_STEP = 27;
    public static final Rect LEFT = new Rect(0, 6, 130, 182), RIGHT = new Rect(136, 6, 180, 118), NOTE = new Rect(136, 129, 180, 59);
    /** 人の姿の後ろの景色(絵の大きさと同じ)・名前の行・能力値の行の上端。 */
    public static final Rect PRINT = new Rect(33, 17, 64, 104);
    public static final int NAME_Y = 125, STATS_Y = 153;
    /** 作る枠は使わないので画面の外へ。 */
    public static final int AWAY = -4000;

    private InventoryLayout() {}

    /** バニラの枠 index の物の左上。 */
    public static int[] slot(int index) {
        if (index >= 5 && index <= 8) return new int[] {LEFT.x() + 9, LEFT.y() + 11 + (index - 5) * GEAR_STEP};
        if (index == 45) return new int[] {LEFT.x() + 9, LEFT.y() + 11 + 4 * GEAR_STEP};
        if (index >= 9 && index <= 35) return new int[] {RIGHT.x() + 10 + (index - 9) % 9 * CELL, RIGHT.y() + 15 + (index - 9) / 9 * CELL};
        if (index >= 36 && index <= 44) return new int[] {RIGHT.x() + 10 + (index - 36) * CELL, RIGHT.y() + 15 + 3 * CELL + 5};
        return new int[] {AWAY, AWAY};
    }

    /** 装飾品の枠 k(指輪・指輪・首飾り・腕輪の順)の物の左上。 */
    public static int[] accessory(int k) {
        return new int[] {LEFT.right() - 25, LEFT.y() + 11 + k * GEAR_STEP};
    }

    /** 全部の枠(作る枠は除く)。 */
    public static List<Rect> cells(int accessories) {
        List<Rect> out = new ArrayList<>();
        for (int i = 5; i <= 45; i++) out.add(cell(slot(i)));
        for (int k = 0; k < accessories; k++) out.add(cell(accessory(k)));
        return out;
    }

    private static Rect cell(int[] p) {
        return new Rect(p[0] - 1, p[1] - 1, CELL, CELL);
    }
}
