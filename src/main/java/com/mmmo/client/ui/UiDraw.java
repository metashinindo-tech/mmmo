package com.mmmo.client.ui;

import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** 専用UIの描画の部品。画面も HUD も、枠・ゲージ・文字は必ずここを通して様式を揃える。 */
public final class UiDraw {

    /** ゲージの枠の太さ(素材 gauge_frame の縁の内側まで)。 */
    public static final int GAUGE_BORDER = 2;

    private UiDraw() {}

    /** 大きな枠。 */
    public static void panel(GuiGraphics g, Rect r) {
        g.blitSprite(UiSprites.PANEL, r.x(), r.y(), r.w(), r.h());
    }

    /** 内側の沈んだ枠(項目の背景)。 */
    public static void inset(GuiGraphics g, Rect r) {
        g.blitSprite(UiSprites.INSET, r.x(), r.y(), r.w(), r.h());
    }

    /** ゲージ。ratio は 0〜1、rgb は中身の色(0xRRGGBB)。 */
    public static void gauge(GuiGraphics g, Rect r, float ratio, int rgb) {
        g.blitSprite(UiSprites.GAUGE_FRAME, r.x(), r.y(), r.w(), r.h());
        int inner = r.w() - 2 * GAUGE_BORDER;
        int fill = Math.round(inner * Mth.clamp(ratio, 0F, 1F));
        if (fill <= 0 || r.h() <= 2 * GAUGE_BORDER) return;
        g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, 1F);
        g.blitSprite(UiSprites.GAUGE_FILL, r.x() + GAUGE_BORDER, r.y() + GAUGE_BORDER, fill, r.h() - 2 * GAUGE_BORDER);
        g.setColor(1F, 1F, 1F, 1F);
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
