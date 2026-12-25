package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout.Rect;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 紙の札の部品(カジノの台の説明・馬と竜の札。依頼者の選び 2026-12-24): 生成りの紙に、朱の題の札と墨の札を重ねる。 */
final class PaperTag {

    /** 題の札の高さと、紙の上へはみ出す高さ。 */
    static final int TITLE_H = 13, OVER = 7;
    /** 説明の 1 行の高さ。 */
    static final int LINE = 10;

    private PaperTag() {}

    static Font text() {
        return BookFont.gui(7.6F);
    }

    static Font small() {
        return BookFont.gui(6.4F);
    }

    /** 台の説明の紙: 上の左に題、右に賭けとコイン。中身は返す枠の中へ。r の上から始まり、body の高さだけの紙になる。 */
    static Rect sheet(GuiGraphics g, Rect r, int body, Component title, Component status) {
        g.blitSprite(UiSprites.CARD, r.x(), r.y() + OVER, r.w(), body + 8);
        Font font = text();
        int tw = font.width(title) + 16;
        tag(g, UiSprites.TITLE_BAR, r.x() + 8, r.y(), tw, title.getString(), UiTheme.ON_DARK);
        int sw = Math.min(r.w() - tw - 24, font.width(status) + 14);
        tag(g, UiSprites.STRIP, r.right() - 8 - sw, r.y(), sw, status.getString(), 0xFFFFD98A);
        return new Rect(r.x() + 7, r.y() + TITLE_H + 3, r.w() - 14, body - 2);
    }

    /** 色紙の札(字は真ん中)。 */
    static void tag(GuiGraphics g, net.minecraft.resources.ResourceLocation paper, int x, int y, int w, String text, int color) {
        Font font = text();
        g.blitSprite(paper, x, y, w, TITLE_H);
        String t = UiText.fit(font, text, w - 6);
        g.drawString(font, t, x + (w - font.width(t)) / 2, y + 3, color, false);
    }

    /** 説明の行(1 行目は濃く)。 */
    static void lines(GuiGraphics g, Rect in, List<Component> lines, int strong) {
        Font font = text();
        for (int i = 0; i < lines.size(); i++)
            g.drawString(font, UiText.fit(font, lines.get(i).getString(), in.w()), in.x(), in.y() + 1 + i * LINE, i < strong ? UiTheme.TEXT : UiTheme.TEXT_DIM, false);
    }

    /** 乗り物の札: 名前の札・右上の字・棒(名前と割合と色)。 */
    static void ride(GuiGraphics g, Rect r, String name, String right, int rightColor, String[] labels, float[] ratios, int[] colors) {
        Font font = text(), small = small();
        g.blitSprite(UiSprites.CARD, r.x(), r.y() + OVER, r.w(), r.h() - OVER);
        int tw = Math.min(r.w() - small.width(right) - 14, font.width(name) + 14);
        tag(g, UiSprites.TITLE_BAR, r.x() + 4, r.y(), tw, name, UiTheme.ON_DARK);
        g.drawString(small, right, r.right() - 6 - small.width(right), r.y() + OVER + 3, rightColor, false);
        int lw = 0;
        for (String l : labels) lw = Math.max(lw, small.width(l));
        for (int i = 0; i < labels.length; i++) {
            int y = r.y() + TITLE_H + 2 + i * 9;
            g.drawString(small, labels[i], r.x() + 6, y, UiTheme.TEXT_DIM, false);
            float x0 = r.x() + 9 + lw, x1 = r.right() - 7;
            UiDraw.block(g, x0, y + 2.5F, x1, y + 5.5F, 0x552A2030);
            UiDraw.block(g, x0, y + 2.5F, x0 + (x1 - x0) * Math.max(0F, Math.min(1F, ratios[i])), y + 5.5F, colors[i]);
        }
    }
}
