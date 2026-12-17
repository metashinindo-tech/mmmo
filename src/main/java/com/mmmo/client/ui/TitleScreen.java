package com.mmmo.client.ui;

import com.mmmo.client.ClientTitles;
import com.mmmo.title.TitleSelectPayload;
import com.mmmo.title.TitleStatePayload;
import com.mmmo.title.Titles;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 称号の画面(依頼者の決定 2026-11-25)。手に入れた称号を並べ、押すと頭上に出す(もう一度押すか「外す」で消す)。
 * 手に入れていない称号は名前も条件も見せず、数だけ(「全部隠す」)。乗せると取った時の条件の文。判定はサーバー(Titles.select)。
 */
public class TitleScreen extends MmmoScreen {

    private static final int W = 300, H = 220, PAD = 16, TOP = 28, ROW = 18, BTN_H = 16, GAP = 6, FOOT = 18;
    private int page, stamp = -1;

    public TitleScreen() {
        super(Component.translatable("mmmo.title.screen"), W, H);
    }

    private int perPage() {
        return Math.max(2, (panel.h() - TOP - 14 - PAD - FOOT) / ROW * 2);
    }

    @Override
    protected void init() {
        super.init();
        stamp = ClientTitles.stamp();
        TitleStatePayload st = ClientTitles.get();
        List<String> earned = st.earned();
        int per = perPage(), pages = Math.max(1, (earned.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        int bw = (panel.w() - PAD * 2 - GAP) / 2, top = panel.y() + TOP + 14;
        for (int i = page * per; i < earned.size() && i < (page + 1) * per; i++) {
            String id = earned.get(i);
            int k = i - page * per;
            int x = panel.x() + PAD + (k % 2) * (bw + GAP), y = top + (k / 2) * ROW;
            boolean on = id.equals(st.selected());
            addRenderableWidget(new MmmoButton(x, y, bw, BTN_H, Component.literal(UiText.fit(font, Component.translatable(Titles.nameKey(id)).getString(), bw - 14)),
                    () -> PacketDistributor.sendToServer(new TitleSelectPayload(on ? "" : id))).style(MmmoButton.Style.MENU).selected(on));
        }
        int fy = panel.bottom() - PAD - BTN_H;
        MmmoButton off = addRenderableWidget(new MmmoButton(panel.right() - PAD - 60, fy, 60, BTN_H, Component.translatable("mmmo.title.off"),
                () -> PacketDistributor.sendToServer(new TitleSelectPayload(""))).style(MmmoButton.Style.MENU));
        off.active = !st.selected().isEmpty();
        if (pages > 1) {
            addRenderableWidget(new MmmoButton(panel.x() + PAD, fy, 20, BTN_H, Component.literal("<"), () -> {
                page--;
                rebuildWidgets();
            }).style(MmmoButton.Style.MENU)).active = page > 0;
            addRenderableWidget(new MmmoButton(panel.x() + PAD + 24, fy, 20, BTN_H, Component.literal(">"), () -> {
                page++;
                rebuildWidgets();
            }).style(MmmoButton.Style.MENU)).active = page < pages - 1;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (stamp != ClientTitles.stamp()) rebuildWidgets();
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        TitleStatePayload st = ClientTitles.get();
        int x = panel.x() + PAD, y = panel.y() + TOP, w = panel.w() - PAD * 2;
        g.drawString(font, Component.translatable("mmmo.title.count", st.earned().size(), st.total()), x, y, UiTheme.TITLE, false);
        Component now = st.selected().isEmpty() ? Component.translatable("mmmo.title.none_selected")
                : Component.translatable("mmmo.title.selected", Component.translatable(Titles.nameKey(st.selected())));
        String nowText = UiText.fit(font, now.getString(), w / 2);
        g.drawString(font, nowText, x + w - font.width(nowText), y, UiTheme.MENU_DIM, false);
        g.fill(x, y + 10, x + w, y + 11, UiTheme.MENU_RULE);
        if (st.earned().isEmpty()) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.title.empty"), panel.centerX(), panel.centerY() - 4, UiTheme.MENU_DIM);
            return;
        }
        int per = perPage(), pages = Math.max(1, (st.earned().size() + per - 1) / per);
        if (pages > 1) g.drawString(font, (page + 1) + " / " + pages, x + 50, panel.bottom() - PAD - BTN_H + 4, UiTheme.MENU_DIM, false);
        // 乗せた称号の取り方(取った後だけ見える)
        int bw = (w - GAP) / 2, top = panel.y() + TOP + 14;
        for (int i = page * per; i < st.earned().size() && i < (page + 1) * per; i++) {
            int k = i - page * per;
            int bx = x + (k % 2) * (bw + GAP), by = top + (k / 2) * ROW;
            if (mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + BTN_H) {
                String id = st.earned().get(i);
                g.renderTooltip(font, UiText.split(font, Component.translatable(Titles.nameKey(id)).append("\n").append(Component.translatable(Titles.nameKey(id) + ".desc")), 200), mouseX, mouseY);
            }
        }
    }
}
