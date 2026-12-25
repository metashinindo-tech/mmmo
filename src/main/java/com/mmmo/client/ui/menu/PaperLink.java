package com.mmmo.client.ui.menu;

import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** 紙の上の小さい字だけのボタン。働きは隠したバニラのボタン real のまま(Esc の画面とタイトル画面)。 */
final class PaperLink extends AbstractWidget {

    private final Button real;

    PaperLink(int x, int y, Component text, Button real) {
        super(x, y, font().width(text), 9, text);
        this.real = real;
        this.active = real.active;
    }

    static Font font() {
        return BookFont.gui(6.4F);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.drawString(font(), getMessage(), getX(), getY() + 1, isHoveredOrFocused() ? UiTheme.TITLE : UiTheme.TEXT_DIM, false);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        real.onPress();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
