package com.mmmo.client.ui;

import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.world.RecordPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 地域の記録の画面(依頼者の決定 2026-11-15: 葦の町ヨシカでしかできないこと)。左に頁の題(敵、続いて場所)、右に選んだ頁の行。
 * 左右とも、乗せたまま回すと動く。行は文字ごとに折り返す(UiText)。目録(world/Catalog)も同じ画面。
 * 見やすさ(依頼者の指示 2026-11-25「目録をもっと見やすく」→ 分類のタブ・本文を見出しと箇条に):
 * - 分類のタブ(RecordPayload.tabs が空でない時): 題の下に並べ、左の一覧はそのタブの頁だけ。
 * - 本文の行の種類は文の形から決める(文は変えない): 「▶ ◆ ―」で始まる行 = 見出し(色・上に区切りの線)、
 *   頭の 16 字までに「: 」がある行 = 箇条(先頭に点、「:」までの名前を色つきで)、ほか = 地の文。数(と % 秒 倍)は色を付ける。
 * 依頼者の指示 2026-12-12「目録の文字が見づらい」→ 文字が小さい・本文の色が薄い: 一覧と本文の字を大きく(textScale)、色を濃く。
 */
public class RecordScreen extends MmmoScreen {

    /** 2026-12-12: 字を大きくしたので広げた(画面に入らない時は UiLayout.panel が縮める)。 */
    private static final int W = 440, H = 280, PAD = 10, LIST_W = 140, ROW_H = 12, GAP = 3, TAB_H = 14;
    /** 見出し・箇条の名前・数・地の文の色(2026-12-23: 暗い地に明るい文字へ)。 */
    private static final int HEAD = UiTheme.READ_HEAD, NAME = UiTheme.READ_NAME, NUM = UiTheme.READ_NUM, BULLET = UiTheme.READ_DIM, RULE = UiTheme.READ_RULE, BODY = UiTheme.READ_TEXT;
    /** 字の大きさの目安(GUI の倍率の何倍か)。画面の画素に揃うよう、GUI の倍率に掛けて整数へ丸める(textScale)。 */
    private static final double TEXT_SCALE = 4.0 / 3.0;
    /** 箇条と見る「:」の位置の上限(字)。 */
    private static final int NAME_MAX = 16;

    private final RecordPayload record;
    private int tab, page, listScroll, textScroll;
    /** 一覧と本文の字の倍率(init で GUI の倍率から決める)。 */
    private float k = 1F;

    public RecordScreen(RecordPayload record) {
        super(record.title(), W, H);
        this.record = record;
        List<Integer> v = visible();
        page = v.isEmpty() ? 0 : v.get(0);
    }

    private boolean tabbed() {
        return !record.tabs().isEmpty();
    }

    /** 今のタブの頁(全体の番号)。タブの無い記録は全部。 */
    private List<Integer> visible() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < record.pages().size(); i++) if (!tabbed() || record.pages().get(i).tab() == tab) out.add(i);
        return out;
    }

    private int top() {
        return panel.y() + PAD + 16 + (tabbed() ? TAB_H + 4 : 0);
    }

    private Rect list() {
        return new Rect(panel.x() + PAD, top(), LIST_W, panel.bottom() - PAD - top());
    }

    private Rect body() {
        return new Rect(panel.x() + PAD * 2 + LIST_W, top(), panel.w() - PAD * 3 - LIST_W, panel.bottom() - PAD - top());
    }

    private int rowH() {
        return Math.round(ROW_H * k);
    }

    private int lineH() {
        return Math.round(font.lineHeight * k);
    }

    private int listRows() {
        return (list().h() - 4) / rowH();
    }

    /** 倍率 k で字を書く。返り値は書いた幅(GUI の単位)。 */
    private int text(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1F);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
        return Math.round(font.width(s) * k);
    }

    /** 幅 w(GUI の単位)に、倍率 k の字で収まる幅(字の単位)。 */
    private int inner(int w) {
        return Math.max(1, (int) (w / k));
    }

    @Override
    protected void init() {
        super.init();
        double gs = minecraft == null ? 1 : minecraft.getWindow().getGuiScale();
        k = (float) Math.max(1.0, Math.round(gs * TEXT_SCALE) / gs);
        if (!tabbed()) return;
        int n = record.tabs().size(), gap = 3, tw = (panel.w() - PAD * 2 - (n - 1) * gap) / n, x = panel.x() + PAD;
        for (int i = 0; i < n; i++) {
            int t = i;
            addRenderableWidget(new MmmoButton(x, panel.y() + PAD + 14, tw, TAB_H, record.tabs().get(i), () -> {
                if (tab == t) return;
                tab = t;
                List<Integer> v = visible();
                page = v.isEmpty() ? 0 : v.get(0);
                listScroll = 0;
                textScroll = 0;
                rebuildWidgets();
            })).style(MmmoButton.Style.TAB).selected(i == tab);
            x += tw + gap;
        }
    }

    /** 本文の 1 行(折り返した後)。kind: 0 地の文・1 見出し・2 箇条の 1 行目・3 箇条の続き。name = この行のうち名前の色で書く字の数。 */
    private record Line(String text, int kind, int name) {}

    private static boolean heading(String s) {
        return s.startsWith("▶") || s.startsWith("◆") || s.startsWith("―");
    }

    /** 箇条の名前の長さ(「: 」までの字。箇条でなければ −1)。 */
    static int nameLength(String s) {
        int i = s.indexOf(": ");
        if (i < 0) i = s.indexOf(':');
        if (i <= 0 || i > NAME_MAX) return -1;
        // 「Lv5: 」や時刻のような数の後の「:」は名前と見ない
        return Character.isDigit(s.charAt(i - 1)) ? -1 : i + 1;
    }

    /** 右の行(折り返した後)。null = 行の間の小さな空き。 */
    private List<Line> bodyLines() {
        List<Line> out = new ArrayList<>();
        if (record.pages().isEmpty()) return out;
        RecordPayload.Page p = record.pages().get(page);
        int w = inner(body().w() - 20);
        for (Component c : p.lines()) {
            String s = c.getString().strip();
            if (s.isEmpty()) {
                out.add(null);
                continue;
            }
            if (heading(s)) {
                if (!out.isEmpty()) out.add(null);
                for (String part : UiText.lines(font, s, w)) out.add(new Line(part, 1, 0));
                out.add(null);
                continue;
            }
            int name = nameLength(s);
            if (name > 0) {
                List<String> parts = UiText.lines(font, s, w - 10);      // 先頭の点のぶん詰める
                int left = name;
                for (int i = 0; i < parts.size(); i++) {
                    String part = parts.get(i);
                    out.add(new Line(part, i == 0 ? 2 : 3, Math.max(0, Math.min(part.length(), left))));
                    left -= part.length();
                }
            } else for (String part : UiText.lines(font, s, w)) out.add(new Line(part, 0, 0));
            out.add(null);   // 行の間の小さな空き
        }
        return out;
    }

    @Override
    protected void drawGround(GuiGraphics g) {
        UiDraw.readGround(g, panel);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect l = list(), b = body();
        UiDraw.readInset(g, l);
        UiDraw.readInset(g, b);
        List<Integer> v = visible();
        int rows = listRows();
        int rh = rowH(), lh = lineH();
        String cut = null;
        for (int i = 0; i < rows && listScroll + i < v.size(); i++) {
            int idx = v.get(listScroll + i), y = l.y() + 2 + i * rh;
            boolean sel = idx == page, hover = mouseX >= l.x() && mouseX < l.right() && mouseY >= y && mouseY < y + rh;
            if (sel) g.fill(l.x() + 1, y, l.right() - 1, y + rh, 0x40F0D88C);
            else if (hover) g.fill(l.x() + 1, y, l.right() - 1, y + rh, 0x20FFFFFF);
            String full = record.pages().get(idx).title().getString(), t = UiText.fit(font, full, inner(l.w() - 8));
            text(g, t, l.x() + 4, y + (rh - lh) / 2 + 1, sel ? HEAD : BODY);
            if (hover && !t.equals(full)) cut = full;   // 字を大きくして切れた題は、乗せた時に全文
        }
        if (record.pages().isEmpty() || v.isEmpty()) {
            if (cut != null) g.renderTooltip(font, Component.literal(cut), mouseX, mouseY);
            return;
        }
        RecordPayload.Page p = record.pages().get(page);
        text(g, UiText.fit(font, p.title().getString(), inner(b.w() - 8)), b.x() + 4, b.y() + 4, HEAD);
        g.fill(b.x() + 4, b.y() + 5 + lh, b.right() - 4, b.y() + 6 + lh, RULE);
        List<Line> lines = bodyLines();
        int y = b.y() + 4 + lh + 5, maxY = b.bottom() - 4;
        g.enableScissor(b.x() + 1, y - 1, b.right() - 1, maxY);
        for (int i = textScroll; i < lines.size() && y + lh <= maxY; i++) {
            Line s = lines.get(i);
            if (s == null) {
                y += GAP;
                continue;
            }
            int x = b.x() + 4;
            switch (s.kind) {
                case 1 -> {
                    g.fill(x, y + lh + 1, b.right() - 6, y + lh + 2, RULE);
                    text(g, s.text, x, y, HEAD);
                }
                case 2 -> {
                    text(g, "・", x, y, BULLET);
                    rich(g, s.text, x + Math.round(8 * k), y, s.name);
                }
                case 3 -> rich(g, s.text, x + Math.round(8 * k), y, s.name);
                default -> rich(g, s.text, x, y, 0);
            }
            y += lh + 1;
        }
        g.disableScissor();
        if (cut != null) g.renderTooltip(font, Component.literal(cut), mouseX, mouseY);
    }

    /** 1 行を、名前(頭の name 字)・数・地の文の色に分けて書く。 */
    private void rich(GuiGraphics g, String s, int x, int y, int name) {
        int i = 0;
        float xf = x;
        while (i < s.length()) {
            int color, j = i + 1;
            if (i < name) {
                color = NAME;
                j = name;
            } else if (Character.isDigit(s.charAt(i)) || ((s.charAt(i) == '+' || s.charAt(i) == '−' || s.charAt(i) == '-') && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1)))) {
                color = NUM;
                while (j < s.length() && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.' || s.charAt(j) == '%' || s.charAt(j) == '〜')) j++;
                while (j < s.length() && "秒割倍点段%".indexOf(s.charAt(j)) >= 0) j++;
            } else {
                color = BODY;
                while (j < s.length() && j >= name && !Character.isDigit(s.charAt(j)) && !((s.charAt(j) == '+' || s.charAt(j) == '−') && j + 1 < s.length() && Character.isDigit(s.charAt(j + 1)))) j++;
            }
            String part = s.substring(i, j);
            g.pose().pushPose();
            g.pose().translate(xf, y, 0);
            g.pose().scale(k, k, 1F);
            g.drawString(font, part, 0, 0, color, false);
            g.pose().popPose();
            xf += font.width(part) * k;
            i = j;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Rect l = list();
        if (mouseX >= l.x() && mouseX < l.right() && mouseY >= l.y() + 2 && mouseY < l.bottom()) {
            List<Integer> v = visible();
            int row = listScroll + (int) ((mouseY - l.y() - 2) / rowH());
            if (row >= 0 && row < v.size() && v.get(row) != page) {
                page = v.get(row);
                textScroll = 0;
                play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int d = -(int) Math.signum(scrollY);
        if (mouseX < body().x()) listScroll = Math.max(0, Math.min(Math.max(0, visible().size() - listRows()), listScroll + d));
        else textScroll = Math.max(0, Math.min(Math.max(0, bodyLines().size() - 4), textScroll + d * 2));
        return true;
    }
}
