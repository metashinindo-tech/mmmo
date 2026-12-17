package com.mmmo.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** 案内本の画面。頁は言語の guide.mmmo.page&lt;N&gt;.title / .body(N = 1〜PAGES)。前後のボタンでめくる。 */
public class GuideScreen extends MmmoScreen {

    public static final int PAGES = 25;   // 冒険者の心得の頁(依頼者の指示 2026-11-23。2026-12-08 に作り直し)
    private static final int W = 300, H = 214, PAD = 12, BUTTON_W = 60, BUTTON_H = 18;

    /** デザリアの頁(デザリアを止めている間は飛ばす。2026-12-08)。 */
    private static final java.util.Set<Integer> DESARIA_PAGES = java.util.Set.of(3, 17, 18, 19, 20);
    /** 出す頁の番号(言語の N)。 */
    private static final java.util.List<Integer> SHOWN = java.util.stream.IntStream.rangeClosed(1, PAGES).boxed()
            .filter(n -> com.mmmo.desaria.Desarias.ON || !DESARIA_PAGES.contains(n)).toList();

    /** 出している頁(SHOWN の何番目。1 から)。 */
    private int page = 1;

    public GuideScreen() {
        super(Component.translatable("item.mmmo.guide_book"), W, H);
    }

    @Override
    protected void init() {
        super.init();
        int y = panel.bottom() - PAD - BUTTON_H;
        MmmoButton prev = addRenderableWidget(new MmmoButton(panel.x() + PAD, y, BUTTON_W, BUTTON_H, Component.translatable("mmmo.guide.prev"), () -> turn(-1)));
        MmmoButton next = addRenderableWidget(new MmmoButton(panel.right() - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H, Component.translatable("mmmo.guide.next"), () -> turn(1)));
        prev.active = page > 1;
        next.active = page < SHOWN.size();
    }

    private void turn(int d) {
        page = Math.max(1, Math.min(SHOWN.size(), page + d));
        rebuildWidgets();
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int n = SHOWN.get(page - 1);
        Component title = Component.translatable("guide.mmmo.page" + n + ".title");
        UiDraw.textCentered(g, font, title, panel.centerX(), panel.y() + PAD + 12, UiTheme.TITLE);
        int y = panel.y() + PAD + 28;
        for (FormattedCharSequence line : com.mmmo.client.ui.UiText.split(font, Component.translatable("guide.mmmo.page" + n + ".body"), panel.w() - PAD * 2)) {
            g.drawString(font, line, panel.x() + PAD, y, UiTheme.TEXT, false);
            y += font.lineHeight + 2;
        }
        UiDraw.textCentered(g, font, Component.literal(page + " / " + SHOWN.size()), panel.centerX(), panel.bottom() - PAD - 13, UiTheme.TEXT_DIM);
    }
}
