package com.mmmo.client.ui;

import com.mmmo.core.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** 専用UIのボタン(九分割の絵。押すと決定音)。押した時の処理は合図を送るだけにする。 */
public class MmmoButton extends AbstractButton {

    private final Runnable onPress;
    /** 見た目: 普通のボタン・頁の切替・会話の選択肢(依頼者の指示 2026-11-17「見た目の質感」)。 */
    public enum Style { BUTTON, TAB, CHOICE, MENU_TAB, MENU }   // MENU_* = メニュー(冒険の記録)の石と鉄の見た目(2026-11-24)

    private Style style = Style.BUTTON;
    /** 頁の切替で、今の頁か。 */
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

    /** キーの印(名前の後ろに弱い色で書く。理論書 P3「ボタンにキーヒント併記」。空なら書かない)。 */
    private Component hint = Component.empty();

    public MmmoButton hint(Component key) {
        this.hint = key;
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
        var font = Minecraft.getInstance().font;
        switch (style) {
            case TAB -> {
                g.blitSprite(selected ? UiSprites.TAB_SELECTED : UiSprites.TAB, getX(), getY(), getWidth(), getHeight());
                int color = selected ? UiTheme.RIBBON : isHoveredOrFocused() ? UiTheme.BUTTON_TEXT : UiTheme.TAB_TEXT;
                g.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2, getY() + (getHeight() - 8) / 2, color, selected);
            }
            case CHOICE -> {
                g.blitSprite(isHoveredOrFocused() ? UiSprites.CHOICE_HOVER : UiSprites.CHOICE, getX(), getY(), getWidth(), getHeight());
                int color = isHoveredOrFocused() ? UiTheme.RIBBON : UiTheme.BUTTON_TEXT;
                g.drawString(font, getMessage(), getX() + 9, getY() + (getHeight() - 8) / 2, color, false);
            }
            case MENU_TAB -> {
                boolean hover = isHoveredOrFocused() && !selected;
                g.blitSprite(selected ? UiSprites.MENU_TAB_SELECTED : hover ? UiSprites.MENU_TAB_HOVER : UiSprites.MENU_TAB, getX(), getY(), getWidth(), getHeight());
                int tw = font.width(getMessage()), hw = hint.getString().isEmpty() ? 0 : font.width(hint) + 4;
                int gem = selected ? 6 : 0;
                int x = getX() + (getWidth() - tw - hw - gem) / 2 + gem, y = getY() + (getHeight() - 8) / 2 + 1;
                if (selected) {   // 選んでいる頁の印: 赤い宝石(理論書 P10「状態・選択 = 宝石」)
                    int gx = x - 6, gy = y + 2;
                    g.fill(gx + 1, gy, gx + 3, gy + 4, UiTheme.MENU_GEM);
                    g.fill(gx, gy + 1, gx + 4, gy + 3, UiTheme.MENU_GEM);
                    g.fill(gx + 1, gy + 1, gx + 2, gy + 2, UiTheme.MENU_GEM_LIGHT);
                }
                g.drawString(font, getMessage(), x, y, selected ? UiTheme.TEXT : UiTheme.MENU_ON_STONE, !selected);
                if (hw > 0) g.drawString(font, hint, x + tw + 4, y, selected ? UiTheme.MENU_DIM : UiTheme.MENU_KEY_ON_STONE, !selected);
            }
            case MENU -> {
                g.blitSprite(!active ? UiSprites.MENU_BUTTON_DISABLED : isHoveredOrFocused() ? UiSprites.MENU_BUTTON_HOVER : UiSprites.MENU_BUTTON, getX(), getY(), getWidth(), getHeight());
                int color = active ? UiTheme.TEXT : 0xFF5A4C3A;   // 金の板の上は墨の字(対比 6 以上。2026-11-24: 鉄 → 金)
                int gem = selected ? 6 : 0;   // 選んでいる印: 赤い宝石(理論書 P10。2026-11-25: メニューの切替のボタン)
                int x = getX() + (getWidth() - font.width(getMessage()) - gem + 1) / 2 + gem, y = getY() + (getHeight() - 8) / 2 + 1;
                if (selected) {
                    int gx = x - 6, gy = y + 2;
                    g.fill(gx + 1, gy, gx + 3, gy + 4, UiTheme.MENU_GEM);
                    g.fill(gx, gy + 1, gx + 4, gy + 3, UiTheme.MENU_GEM);
                    g.fill(gx + 1, gy + 1, gx + 2, gy + 2, UiTheme.MENU_GEM_LIGHT);
                }
                g.drawString(font, getMessage(), x, y, color, false);
            }
            default -> {
                g.blitSprite(!active ? UiSprites.BUTTON_DISABLED : isHoveredOrFocused() ? UiSprites.BUTTON_HOVER : UiSprites.BUTTON, getX(), getY(), getWidth(), getHeight());
                int color = active ? UiTheme.BUTTON_TEXT : UiTheme.BUTTON_TEXT_DISABLED;
                g.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2, getY() + (getHeight() - 8) / 2, color, false);
            }
        }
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
