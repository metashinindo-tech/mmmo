package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientWallet;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 所持金(ヴェル)をいつも右上に、墨の紙の帯で出す(依頼者の指示 2026-12-24)。3 桁ごとに区切り、幅に収まらなければ小さい字にする。 */
public final class WalletHud implements HudElement {

    private static final int PAD = 7;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        Rect r = UiLayout.wallet(g.guiWidth(), g.guiHeight(), MinimapHud.shown(mc));
        Component t = Component.translatable("mmmo.vel", String.format(java.util.Locale.ROOT, "%,d", ClientWallet.get()));
        Font font = BookFont.gui(BookFont.TEXT);
        if (font.width(t) + PAD * 2 > r.w()) font = BookFont.gui(BookFont.SMALL);
        int w = font.width(t) + PAD * 2;
        g.blitSprite(UiSprites.STRIP, r.right() + 2 - w, r.y() - 1, w, 13);
        BookFont.light(g, font, t.getString(), r.right() + 2 - w + PAD, r.y() + 1, UiTheme.ON_DARK);
    }
}
