package com.mmmo.client.ui.menu;

import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiText;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** メニュー「破いた頁」のボタン。 */
final class BookButton extends MmmoButton {

    /** 線の囲み・朱の塗り・下線の字・切替の行(右に四角)・一覧の行(乗せると色が付く)・しおり。 */
    enum Look { LINE, FILL, LINK, CHECK, ROW, RIBBON }

    private final Look look;
    private final Font font, small;
    private boolean on;
    /** 朱の塗りの右の小さな字(残りの点)、しおりのキー。 */
    private Component note = Component.empty();

    BookButton(Look look, Font font, Font small, int x, int y, int w, int h, Component text, Runnable onPress) {
        super(x, y, w, h, text, onPress);
        this.look = look;
        this.font = font;
        this.small = small;
    }

    BookButton on(boolean v) {
        this.on = v;
        return this;
    }

    BookButton note(Component c) {
        this.note = c;
        return this;
    }

    Look look() {
        return look;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), r = x + getWidth(), b = y + getHeight();
        boolean hover = active && isHovered() || isFocused() && look != Look.ROW;
        String text = look == Look.RIBBON ? getMessage().getString() : UiText.fit(font, getMessage().getString(), look == Look.LINK || look == Look.ROW ? getWidth() + 8 : getWidth() - 4);
        int tw = font.width(text), ty = y + (getHeight() - Math.round(textHeight())) / 2;
        switch (look) {
            case RIBBON -> Book.ribbon(g, new Rect(x, y, getWidth(), getHeight()), text, note.getString(), on, hover, font, small);
            case FILL -> {
                g.fill(x, y, r, b, !active ? Book.BAR_BACK : hover ? Book.ACCENT_HOVER : Book.ACCENT);
                boolean noted = !note.getString().isEmpty();
                int tx = noted ? x + 11 : x + (getWidth() - tw) / 2;
                if (active) BookFont.light(g, font, text, tx, ty, Book.ON);
                else g.drawString(font, text, tx, ty, Book.DIM, false);
                if (noted) BookFont.light(g, small, note.getString(), r - 10 - small.width(note), y + (getHeight() - 7) / 2, Book.ON);
            }
            case LINE -> {
                int edge = on ? Book.ACCENT : active ? Book.INK : Book.RULE;
                if (on) g.fill(x, y, r, b, Book.ACCENT);
                else if (hover) g.fill(x, y, r, b, Book.SEL);
                g.fill(x, y, r, y + 1, edge);
                g.fill(x, b - 1, r, b, edge);
                g.fill(x, y + 1, x + 1, b - 1, edge);
                g.fill(r - 1, y + 1, r, b - 1, edge);
                if (on) BookFont.light(g, font, text, x + (getWidth() - tw) / 2, ty, Book.ON);
                else g.drawString(font, text, x + (getWidth() - tw) / 2, ty, active ? Book.INK : Book.DIM, false);
            }
            case LINK -> {
                g.drawString(font, text, x, ty, hover ? Book.ACCENT : Book.SUB, false);
                if (hover) g.fill(x, ty + 9, x + tw, ty + 10, Book.ACCENT);
            }
            case CHECK -> {
                if (hover) g.fill(x - 4, y, r + 4, b - 1, Book.SEL);
                g.drawString(font, text, x, ty, Book.INK, false);
                int s = 8, bx = r - s, by = y + (getHeight() - s) / 2;
                g.fill(bx, by, r, by + s, Book.INK);
                Book.paper(g, bx + 1, by + 1, s - 2, s - 2);
                if (on) g.fill(bx + 2, by + 2, r - 2, by + s - 2, Book.ACCENT);
                g.fill(x, b - 1, r, b, Book.RULE);
            }
            case ROW -> {
                if (hover && !on) g.fill(x, y, r, b, Book.SEL);
            }
        }
    }

    private float textHeight() {
        return font.width("国") * 0.92F;
    }
}
