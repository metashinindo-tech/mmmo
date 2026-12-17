package com.mmmo.client.diegesis;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * 3D の台(料理・調合)の案内の描き方: 始める前の遊び方の札と、今さわる物を指す矢印(依頼者の指示 2026-12-12「何してるか何をしていいのか分かりづらい」)。
 */
final class StationGuide {

    static final int CARD_W = 280;

    private StationGuide() {}

    /** 次にすること(場面の物の id・画面の点・言葉・急ぎか)。 */
    record Pointer(String node, float x, float y, Component label, boolean warn) {}

    /** 始める前の札: 題・番号つきの手順・始め方。 */
    static void card(GuiGraphics g, Font font, int sw, int sh, Component title, List<Component> steps, int age) {
        int pad = 10, w = Math.min(CARD_W, sw - 20), inner = w - 2 * pad - 14;
        int lines = 0;
        for (Component s : steps) lines += UiText.split(font, s, inner).size();
        int h = 30 + lines * 11 + steps.size() * 4 + 26;
        int x = sw / 2 - w / 2, y = sh / 2 - h / 2;
        g.fill(0, 0, sw, sh, 0x60000000);
        g.fill(x, y, x + w, y + h, 0xF0140C08);
        g.fill(x, y, x + w, y + 1, 0xFFF0C040);
        g.fill(x, y + h - 1, x + w, y + h, 0xFFF0C040);
        UiDraw.textCentered(g, font, title, sw / 2, y + 9, 0xFFF0C040);
        int ly = y + 26;
        for (int k = 0; k < steps.size(); k++) {
            g.fill(x + pad, ly, x + pad + 10, ly + 10, 0xFF8A2E14);
            UiDraw.textCentered(g, font, Component.literal((k + 1) + ""), x + pad + 5, ly + 1, 0xFFFFF6DC);
            for (FormattedCharSequence line : UiText.split(font, steps.get(k), inner)) {
                g.drawString(font, line, x + pad + 14, ly + 1, 0xFFF2E6CC, false);
                ly += 11;
            }
            ly += 4;
        }
        boolean blink = (age / 10) % 2 == 0;
        UiDraw.textCentered(g, font, Component.translatable("mmmo.station3d.begin"), sw / 2, y + h - 16, blink ? 0xFFFFF6DC : 0xFFA89880);
    }

    /** 言葉の帯の下端から画面の下端まで(下のボタンと「やめる」の注意の上)。 */
    static final int BAND_BOTTOM = 50;

    /**
     * 今さわる物の上に弾む矢印、言葉は画面の下の帯に出す
     * (依頼者の指示 2026-12-17: 物の上の言葉が場面に被って邪魔)。
     */
    static void pointer(GuiGraphics g, Font font, Pointer p, int age) {
        int cx = Math.round(p.x()), cy = Math.round(p.y());
        int bob = Math.round(2.5F * Mth.sin(age * 0.35F));
        int color = p.warn() ? 0xFFFF6040 : 0xFFF0D050;
        int ay = cy - 6 - bob;
        for (int r = 0; r < 5; r++) g.fill(cx - 4 + r, ay - 5 + r, cx + 5 - r, ay - 4 + r, color);   // ▼
        g.fill(cx - 1, ay - 11, cx + 2, ay - 5, color);
        String text = p.label().getString();
        int tw = font.width(text), bx = Mth.clamp(g.guiWidth() / 2 - tw / 2 - 4, 2, g.guiWidth() - tw - 10), by = g.guiHeight() - BAND_BOTTOM - 12;
        g.fill(bx, by, bx + tw + 8, by + 12, p.warn() ? 0xE09A2A14 : 0xE0201408);
        g.fill(bx, by + 11, bx + tw + 8, by + 12, color);
        g.drawString(font, text, bx + 4, by + 2, 0xFFFFF6DC, false);
    }

    /** 1 画素の輪。 */
    static void ring(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            int inner = Math.abs(dy) >= r - 1 ? -1 : (int) Math.round(Math.sqrt(Math.max(0, (r - 1) * (r - 1) - dy * dy)));
            if (inner < 0) {
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
            } else {
                g.fill(cx - half, cy + dy, cx - inner, cy + dy + 1, color);
                g.fill(cx + inner + 1, cy + dy, cx + half + 1, cy + dy + 1, color);
            }
        }
    }

    /** 2 点の間の点線(印から紋へ)。 */
    static void dotted(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        float d = (float) Math.hypot(x1 - x0, y1 - y0);
        int n = Math.max(1, (int) (d / 6));
        for (int k = 1; k < n; k++) {
            int x = Math.round(x0 + (x1 - x0) * k / n), y = Math.round(y0 + (y1 - y0) * k / n);
            g.fill(x - 1, y - 1, x + 1, y + 1, color);
        }
    }
}
