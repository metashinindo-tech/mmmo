package com.mmmo.client.ui;

import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** 専用UIの描画の部品。画面も HUD も、枠・ゲージ・文字は必ずここを通して様式を揃える。 */
public final class UiDraw {

    private UiDraw() {}

    /** 大きな紙。 */
    public static void panel(GuiGraphics g, Rect r) {
        g.blitSprite(UiSprites.PANEL, r.x(), r.y(), r.w(), r.h());
    }

    /** 項目の紙。 */
    public static void inset(GuiGraphics g, Rect r) {
        g.blitSprite(UiSprites.INSET, r.x(), r.y(), r.w(), r.h());
    }

    /** 読み物の画面の地(生成りの紙の上に貼った墨の紙)。 */
    public static void readGround(GuiGraphics g, Rect r) {
        g.blitSprite(UiSprites.READ_GROUND, r.x() + 5, r.y() + 5, r.w() - 11, r.h() - 11);
    }

    /** 読み物の画面の内側の枠(項目の背景)。 */
    public static void readInset(GuiGraphics g, Rect r) {
        g.fill(r.x(), r.y(), r.right(), r.bottom(), UiTheme.READ_EDGE);
        g.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, UiTheme.READ_INSET);
    }

    /** ゲージ(墨の溝に色)。ratio は 0〜1、rgb は中身の色(0xRRGGBB)。 */
    public static void gauge(GuiGraphics g, Rect r, float ratio, int rgb) {
        g.fill(r.x(), r.y(), r.right(), r.bottom(), 0xFF2A2030);
        int inner = r.w() - 2, fill = Math.round(inner * Mth.clamp(ratio, 0F, 1F));
        if (fill > 0 && r.h() > 2) g.fill(r.x() + 1, r.y() + 1, r.x() + 1 + fill, r.bottom() - 1, 0xFF000000 | rgb);
    }

    /** 破れた口の形(1 段ごとの出入り。0〜1)。体力の紙の切れ口(ボスの帯・敵の名札)。 */
    private static final float[] RIP = {0.3F, 0.9F, 0.5F, 1F, 0.1F, 0.6F, 0.2F, 0.8F, 0.4F, 0.95F, 0.25F, 0.7F};

    /** k 段目の破れ(0〜1)。 */
    public static float rip(int k) {
        return RIP[Math.floorMod(k, RIP.length)];
    }

    /**
     * 右の端が破れた紙の帯。x0〜x1(x1 = 破れ口の一番出た所)、段の高さ step、出入りの深さ depth。seed で破れ方をずらす。
     * whole = 右の端まで残っている(破れていない)。left = 左の端も破れている(落ちる切れ端)。
     */
    public static void ripped(GuiGraphics g, float x0, float x1, float y, float h, float step, float depth, int seed, boolean whole, boolean left, int argb, int edge) {
        if (x1 <= x0) return;
        int n = Math.max(1, Math.round(h / step));
        for (int k = 0; k < n; k++) {
            float a = left ? x0 - depth * rip(k + seed) : x0, b = whole ? x1 : Math.max(a, x1 - depth * rip(k + seed)), yy = y + k * step;
            block(g, a, yy, b, yy + step, argb);
            if (!whole && b - a > step) block(g, b - step, yy, b, yy + step, edge);
        }
    }

    /** 小数の位置の四角。 */
    public static void block(GuiGraphics g, float x0, float y0, float x1, float y1, int argb) {
        if (x1 <= x0 || y1 <= y0) return;
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0F);
        g.pose().scale(x1 - x0, y1 - y0, 1F);
        g.fill(0, 0, 1, 1, argb);
        g.pose().popPose();
    }

    /** HUD の文字(景色の上なので影つき)。 */
    public static void hudText(GuiGraphics g, Font font, Component text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, true);
    }

    /** HUD の文字(影つき、中央揃え)。 */
    public static void hudTextCentered(GuiGraphics g, Font font, Component text, int centerX, int y, int argb) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, argb, true);
    }

    /** 文字(羊皮紙の地の上は影なし。2026-11-17)。 */
    public static void text(GuiGraphics g, Font font, Component text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, false);
    }

    /** 文字(中央揃え、影なし)。 */
    public static void textCentered(GuiGraphics g, Font font, Component text, int centerX, int y, int argb) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, argb, false);
    }

    /** 点の線(地図の道しるべ)。step ごとに 2×2 の点、縁取りつき。 */
    public static void dotted(GuiGraphics g, int x0, int y0, int x1, int y1, int color, int step) {
        double len = Math.hypot(x1 - x0, y1 - y0);
        int n = (int) (len / step);
        for (int k = 1; k < n; k++) {
            int x = (int) Math.round(x0 + (x1 - x0) * (double) k / n), y = (int) Math.round(y0 + (y1 - y0) * (double) k / n);
            g.fill(x - 1, y - 1, x + 2, y + 2, 0xC0202028);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
