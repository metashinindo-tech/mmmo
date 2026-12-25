package com.mmmo.client.ui;

import com.mmmo.world.BestiaryPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * 魔物の図録(マイセラとワディア。world/Bestiary が組み立てた行を並べるだけ)。
 * 上に頁の切り替え(魔物・装備の落とし物)、左に名前の一覧、右に選んだ物の中身。一覧と中身はホイールで送る。
 */
public class BestiaryScreen extends MmmoScreen {

    private static final int W = 400, H = 236, PAD = 10, TAB_W = 100, TAB_H = 16, LIST_W = 128, ROW_H = 13;

    private final List<BestiaryPayload.Entry> entries;
    private int tab = com.mmmo.world.Bestiary.MOBS, selected, listScroll, bodyScroll;

    public BestiaryScreen(BestiaryPayload payload) {
        super(payload.title(), W, H);
        this.entries = payload.entries();
        // 釣りの記録(頁が 1 つだけ。頁の切り替えは出さない)
        if (!entries.isEmpty() && entries.stream().allMatch(e -> e.tab() == com.mmmo.world.Bestiary.FISH)) tab = com.mmmo.world.Bestiary.FISH;
    }

    public static void show(BestiaryPayload payload) {
        Minecraft.getInstance().setScreen(new BestiaryScreen(payload));
    }

    private List<BestiaryPayload.Entry> shown() {
        List<BestiaryPayload.Entry> out = new ArrayList<>();
        for (BestiaryPayload.Entry e : entries) if (e.tab() == tab) out.add(e);
        return out;
    }

    private int top() {
        return panel.y() + PAD + 14 + TAB_H + 6;
    }

    /** 下の送りの表示の高さ(枠の線に重ねない)。 */
    private static final int FOOT = 12;

    private int listRows() {
        return (panel.bottom() - PAD - FOOT - top()) / ROW_H;
    }

    @Override
    protected void init() {
        super.init();
        if (tab == com.mmmo.world.Bestiary.FISH) return;
        int y = panel.y() + PAD + 14;
        MmmoButton mobs = addRenderableWidget(new MmmoButton(panel.x() + PAD, y, TAB_W, TAB_H, Component.translatable("bestiary.mmmo.tab.mobs"), () -> turn(com.mmmo.world.Bestiary.MOBS)));
        MmmoButton places = addRenderableWidget(new MmmoButton(panel.x() + PAD + TAB_W + 4, y, TAB_W, TAB_H, Component.translatable("bestiary.mmmo.tab.places"), () -> turn(com.mmmo.world.Bestiary.PLACES)));
        mobs.style(MmmoButton.Style.TAB).active = tab != com.mmmo.world.Bestiary.MOBS;
        places.style(MmmoButton.Style.TAB).active = tab != com.mmmo.world.Bestiary.PLACES;
    }

    private void turn(int t) {
        tab = t;
        selected = 0;
        listScroll = 0;
        bodyScroll = 0;
        rebuildWidgets();
    }

    private List<FormattedCharSequence> body(BestiaryPayload.Entry e, int width) {
        List<FormattedCharSequence> out = new ArrayList<>();
        for (Component line : e.lines()) out.addAll(UiText.split(font, line, width));
        return out;
    }

    private int bodyX() {
        return panel.x() + PAD + LIST_W + 8;
    }

    private int bodyW() {
        return panel.right() - PAD - bodyX();
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        List<BestiaryPayload.Entry> list = shown();
        int top = top(), rows = listRows();
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(panel.x() + PAD, top - 2, LIST_W, rows * ROW_H + 4));
        for (int i = 0; i < rows && listScroll + i < list.size(); i++) {
            int idx = listScroll + i, y = top + i * ROW_H;
            boolean hover = mouseX >= panel.x() + PAD && mouseX < panel.x() + PAD + LIST_W && mouseY >= y && mouseY < y + ROW_H;
            if (idx == selected) g.fill(panel.x() + PAD + 1, y, panel.x() + PAD + LIST_W - 1, y + ROW_H, UiTheme.PICK);
            else if (hover) g.fill(panel.x() + PAD + 1, y, panel.x() + PAD + LIST_W - 1, y + ROW_H, UiTheme.HOVER);
            String name = UiText.fit(font, list.get(idx).name().getString(), LIST_W - 8);
            g.drawString(font, name, panel.x() + PAD + 4, y + 3, idx == selected ? UiTheme.TITLE : UiTheme.TEXT, false);
        }
        if (list.size() > rows) UiDraw.textCentered(g, font, Component.literal((listScroll + 1) + "-" + Math.min(list.size(), listScroll + rows) + " / " + list.size()),
                panel.x() + PAD + LIST_W / 2, panel.bottom() - PAD - 9, UiTheme.TEXT_DIM);
        if (selected >= list.size()) return;
        BestiaryPayload.Entry e = list.get(selected);
        int x = bodyX(), w = bodyW();
        UiDraw.text(g, font, e.name(), x, top, UiTheme.TITLE);
        List<FormattedCharSequence> lines = body(e, w);
        int lineH = font.lineHeight + 2, y0 = top + lineH + 3, visible = (panel.bottom() - PAD - FOOT - y0) / lineH;
        bodyScroll = Mth.clamp(bodyScroll, 0, Math.max(0, lines.size() - visible));
        for (int i = 0; i < visible && bodyScroll + i < lines.size(); i++) g.drawString(font, lines.get(bodyScroll + i), x, y0 + i * lineH, UiTheme.TEXT, false);
        if (lines.size() > visible) UiDraw.textCentered(g, font, Component.translatable("bestiary.mmmo.more", bodyScroll + 1, lines.size() - visible + 1), x + w / 2, panel.bottom() - PAD - 9, UiTheme.TEXT_DIM);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int top = top(), rows = listRows();
        if (button == 0 && mouseX >= panel.x() + PAD && mouseX < panel.x() + PAD + LIST_W && mouseY >= top && mouseY < top + rows * ROW_H) {
            int idx = listScroll + (int) ((mouseY - top) / ROW_H);
            if (idx < shown().size()) {
                selected = idx;
                bodyScroll = 0;
                play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        int step = dy > 0 ? -1 : dy < 0 ? 1 : 0;
        if (mouseX < bodyX()) listScroll = Mth.clamp(listScroll + step, 0, Math.max(0, shown().size() - listRows()));
        else bodyScroll = Math.max(0, bodyScroll + step);
        return true;
    }
}
