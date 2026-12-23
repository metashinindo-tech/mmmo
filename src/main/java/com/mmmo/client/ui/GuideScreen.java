package com.mmmo.client.ui;

import com.mmmo.npc.GuidePages;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 案内本(冒険者の心得)の画面。頁の並びと章は npc/GuidePages、文は言語の guide.mmmo.*。前後のボタンでめくり、「目次」のボタンで目次へ飛ぶ。
 * 目次(2026-12-23)は 2 列。題を押すとその頁へ。地は暗く、文字は明るく(UiTheme.READ_*)。
 */
public class GuideScreen extends MmmoScreen {

    private static final int W = 340, H = 226, PAD = 14, BUTTON_W = 60, BUTTON_H = 18, TITLE_TOP = 24, BODY_TOP = 40;
    /** 目次の 1 行の高さの上限・章の間の空き・列の間。 */
    private static final int ROW_MAX = 11, SECTION_GAP = 4, COL_GAP = 10;

    private final List<Integer> order = GuidePages.order();
    /** 出している頁(order の何番目。1 から)。 */
    private int page = 1;

    /** 目次の 1 行。page = 飛ぶ先(order の何番目。章の題は 0)。 */
    private record Row(Rect at, Component text, int page) {}

    public GuideScreen() {
        super(Component.translatable("item.mmmo.guide_book"), W, H);
    }

    @Override
    protected void init() {
        super.init();
        int y = panel.bottom() - PAD - BUTTON_H + 2;
        MmmoButton prev = addRenderableWidget(new MmmoButton(panel.x() + PAD, y, BUTTON_W, BUTTON_H, Component.translatable("mmmo.guide.prev"), () -> go(page - 1)));
        MmmoButton toc = addRenderableWidget(new MmmoButton(panel.centerX() - BUTTON_W / 2, y, BUTTON_W, BUTTON_H, Component.translatable("mmmo.guide.toc"),
                () -> go(order.indexOf(GuidePages.TOC) + 1)));
        MmmoButton next = addRenderableWidget(new MmmoButton(panel.right() - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H, Component.translatable("mmmo.guide.next"), () -> go(page + 1)));
        prev.active = page > 1;
        toc.active = order.get(page - 1) != GuidePages.TOC;
        next.active = page < order.size();
    }

    private void go(int to) {
        page = Math.max(1, Math.min(order.size(), to));
        rebuildWidgets();
    }

    @Override
    protected void drawGround(GuiGraphics g) {
        UiDraw.readGround(g, panel);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int n = order.get(page - 1);
        UiDraw.textCentered(g, font, Component.translatable(GuidePages.titleKey(n)), panel.centerX(), panel.y() + TITLE_TOP, UiTheme.READ_HEAD);
        Component count = Component.literal(page + " / " + order.size());
        UiDraw.text(g, font, count, panel.right() - PAD - font.width(count), panel.y() + TITLE_TOP, UiTheme.READ_DIM);
        g.fill(panel.x() + PAD, panel.y() + TITLE_TOP + 11, panel.right() - PAD, panel.y() + TITLE_TOP + 12, UiTheme.READ_RULE);
        if (n == GuidePages.TOC) {
            toc(g, mouseX, mouseY);
            return;
        }
        int y = panel.y() + BODY_TOP;
        for (FormattedCharSequence line : UiText.split(font, Component.translatable(GuidePages.bodyKey(n)), panel.w() - PAD * 2)) {
            g.drawString(font, line, panel.x() + PAD, y, UiTheme.READ_TEXT, false);
            y += font.lineHeight + 2;
        }
    }

    /** 目次の行(左の列から詰め、章を割らずに右の列へ移る)。 */
    private List<Row> rows() {
        List<GuidePages.Section> sections = GuidePages.sections();
        int total = 0;
        for (GuidePages.Section s : sections) total += s.pages().size() + 1;
        // 左の列に入れる章の数: 高い方の列が一番低くなる分け方
        int split = 1, best = Integer.MAX_VALUE, left = 0;
        for (int i = 0; i < sections.size(); i++) {
            left += sections.get(i).pages().size() + 1;
            int high = Math.max(left, total - left);
            if (high < best) {
                best = high;
                split = i + 1;
            }
        }
        int top = panel.y() + BODY_TOP, space = panel.bottom() - PAD - BUTTON_H - top - SECTION_GAP * 2;
        int rh = Math.min(ROW_MAX, space / Math.max(1, best)), cw = (panel.w() - PAD * 2 - COL_GAP) / 2;
        List<Row> out = new ArrayList<>();
        int y = top;
        for (int i = 0; i < sections.size(); i++) {
            GuidePages.Section s = sections.get(i);
            if (i == split) y = top;
            int x = panel.x() + PAD + (i < split ? 0 : cw + COL_GAP);
            out.add(new Row(new Rect(x, y, cw, rh), Component.translatable(GuidePages.sectionKey(s)), 0));
            y += rh;
            for (int n : s.pages()) {
                out.add(new Row(new Rect(x, y, cw, rh), Component.literal(shortTitle(n)), order.indexOf(n) + 1));
                y += rh;
            }
            y += SECTION_GAP;
        }
        return out;
    }

    /** 目次の題: 「はじめの一歩 1: 」のような頭は、章の題と重なるので省く。 */
    private static String shortTitle(int n) {
        String s = Component.translatable(GuidePages.titleKey(n)).getString();
        int i = s.indexOf(": ");
        return i < 0 ? s : s.substring(i + 2);
    }

    private void toc(GuiGraphics g, int mouseX, int mouseY) {
        Component cut = null;
        for (Row r : rows()) {
            Rect at = r.at;
            int ty = at.y() + (at.h() - 8) / 2;
            if (r.page == 0) {
                g.drawString(font, r.text, at.x(), ty, UiTheme.READ_NAME, false);
                continue;
            }
            boolean hover = inside(at, mouseX, mouseY);
            if (hover) g.fill(at.x(), at.y(), at.right(), at.bottom(), 0x40F0D88C);
            String no = String.valueOf(r.page), full = r.text.getString(), t = UiText.fit(font, full, at.w() - 10 - font.width("00") - 4);
            g.drawString(font, t, at.x() + 8, ty, hover ? UiTheme.READ_HEAD : UiTheme.READ_TEXT, false);
            g.drawString(font, no, at.right() - 2 - font.width(no), ty, UiTheme.READ_DIM, false);
            if (hover && !t.equals(full)) cut = r.text;   // 切れた題は、乗せた時に全文
        }
        if (cut != null) g.renderTooltip(font, cut, mouseX, mouseY);
    }

    private static boolean inside(Rect r, double x, double y) {
        return x >= r.x() && x < r.right() && y >= r.y() && y < r.bottom();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && order.get(page - 1) == GuidePages.TOC) for (Row r : rows()) {
            if (r.page == 0 || !inside(r.at, mouseX, mouseY)) continue;
            play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
            go(r.page);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
