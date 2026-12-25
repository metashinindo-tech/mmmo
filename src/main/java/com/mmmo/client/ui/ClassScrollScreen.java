package com.mmmo.client.ui;

import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.playerclass.ClassScroll;
import com.mmmo.playerclass.ClassScrollPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 転職の巻物の画面(依頼者の決定 2026-11-24)。基本クラスを 1 つ選び、「転職する」で決める(取り消せないので 2 段: 理論書 P9)。
 * 上に失う物(レベル・振った点・上級職)を書く。判定と巻物を減らすのはサーバー(ClassScroll.change)。
 */
public class ClassScrollScreen extends MmmoScreen {

    private static final int W = 280, H = 214, PAD = 16, BTN_H = 18, GAP = 6;
    private String chosen = "";

    public ClassScrollScreen() {
        super(Component.translatable("item.mmmo.class_scroll"), W, H);
    }

    private int top() {
        return panel.y() + 28 + 3 * 11 + 6;
    }

    @Override
    protected void init() {
        super.init();
        String now = ClientPlayerRpg.get().classId();
        int bw = (panel.w() - PAD * 2 - GAP) / 2;
        for (int i = 0; i < ClassScroll.CLASSES.size(); i++) {
            String id = ClassScroll.CLASSES.get(i);
            int x = panel.x() + PAD + (i % 2) * (bw + GAP), y = top() + (i / 2) * (BTN_H + 4);
            Component label = id.equals(now) ? Component.translatable("mmmo.class_scroll.current", Component.translatable("class.mmmo." + id))
                    : Component.translatable("class.mmmo." + id);
            MmmoButton b = new MmmoButton(x, y, bw, BTN_H, label, () -> {
                chosen = id;
                rebuildWidgets();
            }).style(MmmoButton.Style.TAB).selected(id.equals(chosen));
            b.active = !id.equals(now);
            addRenderableWidget(b);
        }
        int cw = 110;
        MmmoButton go = new MmmoButton(panel.centerX() - cw / 2, panel.bottom() - PAD - BTN_H, cw, BTN_H, Component.translatable("mmmo.class_scroll.confirm"), () -> {
            if (chosen.isEmpty()) return;
            PacketDistributor.sendToServer(new ClassScrollPayload(chosen));
            onClose();
        });
        go.active = !chosen.isEmpty();
        addRenderableWidget(go);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = panel.x() + PAD, y = panel.y() + 28, w = panel.w() - PAD * 2;
        int level = ClientPlayerRpg.get().level();
        UiDraw.text(g, font, Component.translatable("mmmo.class_scroll.warn1"), x, y, UiTheme.TEXT);
        UiDraw.text(g, font, Component.translatable("mmmo.class_scroll.warn2", level, ClassScroll.levelAfter(level), ClassScroll.LEVEL_DOWN), x, y + 11, UiTheme.TITLE);
        UiDraw.text(g, font, Component.translatable("mmmo.class_scroll.warn3"), x, y + 22, UiTheme.TEXT);
        // 選んだクラスの特性
        int ty = top() + 3 * (BTN_H + 4) + 4;
        if (!chosen.isEmpty()) {
            UiDraw.text(g, font, Component.translatable("class.mmmo." + chosen + ".trait"), x, ty, UiTheme.TITLE);
            int ly = ty + 11;
            for (FormattedCharSequence line : UiText.clamp(font, Component.translatable("class.mmmo." + chosen + ".trait.desc"), w, 3)) {
                g.drawString(font, line, x, ly, UiTheme.TEXT_DIM, false);
                ly += 10;
            }
        } else {
            UiDraw.text(g, font, Component.translatable("mmmo.class_scroll.pick"), x, ty, UiTheme.TEXT_DIM);
        }
    }
}
