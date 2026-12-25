package com.mmmo.client.ui;

import com.mmmo.core.registry.ModSounds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** 専用UIのボタン(色紙の切れ端。押すと決定音)。押した時の処理は合図を送るだけにする。 */
public class MmmoButton extends AbstractButton {

    private final Runnable onPress;
    /** 見た目: 普通のボタン(山吹)・頁の切替(生成り。今の頁は墨)・会話の選択肢(青緑)・一番上の選択肢と決め手のボタン(朱)。 */
    public enum Style { BUTTON, TAB, CHOICE, FIRST }

    private Style style = Style.BUTTON;
    /** 頁の切替で今の頁か、選ぶボタンで選んでいるか。 */
    private boolean selected;

    public MmmoButton style(Style s) {
        this.style = s;
        return this;
    }

    public Style currentStyle() {
        return style;
    }

    public MmmoButton selected(boolean v) {
        this.selected = v;
        return this;
    }

    public MmmoButton(int x, int y, int w, int h, Component text, Runnable onPress) {
        super(x, y, w, h, text);
        this.onPress = onPress;
    }

    @Override
    public void onPress() {
        onPress.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var font = BookFont.gui(BookFont.TEXT);
        boolean hover = active && isHoveredOrFocused();
        var paper = switch (style) {
            case TAB -> selected || !active ? UiSprites.TAB_SELECTED : hover ? UiSprites.CARD_MUSTARD : UiSprites.TAB;
            case CHOICE, FIRST -> !active ? UiSprites.BUTTON_DISABLED : hover ? UiSprites.CHOICE_HOVER : style == Style.FIRST ? UiSprites.CHOICE_FIRST : UiSprites.CHOICE;
            default -> !active ? UiSprites.BUTTON_DISABLED : hover || selected ? UiSprites.BUTTON_HOVER : UiSprites.BUTTON;
        };
        boolean dark = paper == UiSprites.TAB_SELECTED || paper == UiSprites.BUTTON_HOVER || paper == UiSprites.CHOICE_FIRST || paper == UiSprites.CHOICE;
        g.blitSprite(paper, getX(), getY(), getWidth(), getHeight());
        String text = getMessage().getString();
        int x = getX() + (getWidth() - font.width(text)) / 2, y = getY() + (getHeight() - 8) / 2;
        if (dark) BookFont.light(g, font, text, x, y, UiTheme.ON_DARK);
        else g.drawString(font, text, x, y, paper == UiSprites.BUTTON_DISABLED ? UiTheme.BUTTON_TEXT_DISABLED : UiTheme.TEXT, false);
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        sounds.play(SimpleSoundInstance.forUI(ModSounds.UI_CLICK.get(), 1F));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
