package com.mmmo.client.ui;

import com.mmmo.playerclass.CharacterSelectPayload;
import com.mmmo.playerclass.CharacterStatePayload;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * キャラを選ぶ画面(依頼者の指示 2026-11-29。ユラとの会話から開く)。枠ごとにクラス(上級職)とレベルを見せ、「このキャラに替わる」で決める。
 * 判定と入れ替えはサーバー(Characters.select)。下に、共有の物とキャラごとの物を書く。
 */
public class CharacterScreen extends MmmoScreen {

    private static final int W = 300, H = 178, PAD = 14, GAP = 10, CARD_H = 92, BTN_H = 18, NOTE_LINES = 3;
    private final CharacterStatePayload state;

    public CharacterScreen(CharacterStatePayload state) {
        super(Component.translatable("mmmo.chara.title"), W, H);
        this.state = state;
    }

    private Rect card(int i) {
        int n = Math.max(1, state.slots().size());
        int cw = (panel.w() - PAD * 2 - GAP * (n - 1)) / n;
        return new Rect(panel.x() + PAD + i * (cw + GAP), panel.y() + 28, cw, CARD_H);
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < state.slots().size(); i++) {
            Rect c = card(i);
            int slot = i;
            MmmoButton b = new MmmoButton(c.x() + 6, c.bottom() - 6 - BTN_H, c.w() - 12, BTN_H,
                    Component.translatable(i == state.active() ? "mmmo.chara.active" : "mmmo.chara.pick"), () -> {
                PacketDistributor.sendToServer(new CharacterSelectPayload(slot));
                onClose();
            });
            b.active = i != state.active();
            addRenderableWidget(b);
        }
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        for (int i = 0; i < state.slots().size(); i++) {
            CharacterStatePayload.Slot s = state.slots().get(i);
            Rect c = card(i);
            UiDraw.inset(g, c);
            int x = c.x() + 8, w = c.w() - 16, y = c.y() + 8;
            UiDraw.text(g, font, Component.translatable("mmmo.chara.slot", i + 1), x, y, UiTheme.TITLE);
            if (i == state.active()) {
                Component now = Component.translatable("mmmo.chara.now");
                UiDraw.text(g, font, now, c.right() - 8 - font.width(now), y, UiTheme.TEXT_DONE);
            }
            if (s.classId().isEmpty()) {
                UiDraw.text(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.chara.new").getString(), w)), x, y + 16, UiTheme.TEXT);
                UiDraw.text(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.chara.no_class").getString(), w)), x, y + 28, UiTheme.TEXT_DIM);
                UiDraw.text(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.chara.no_class_hint").getString(), w)), x, y + 40, UiTheme.TEXT_DIM);
            } else {
                Component name = Component.translatable(s.job().isEmpty() ? "class.mmmo." + s.classId() : "job.mmmo." + s.job());
                UiDraw.text(g, font, Component.literal(UiText.fit(font, name.getString(), w)), x, y + 16, UiTheme.TEXT);
                UiDraw.text(g, font, Component.translatable("mmmo.chara.level", s.level()), x, y + 28, UiTheme.TEXT_DIM);
            }
        }
        int x = panel.x() + PAD, y = panel.y() + 28 + CARD_H + 8, w = panel.w() - PAD * 2;
        for (FormattedCharSequence line : UiText.clamp(font, Component.translatable("mmmo.chara.note"), w, NOTE_LINES)) {
            g.drawString(font, line, x, y, UiTheme.MENU_DIM, false);
            y += 10;
        }
    }
}
