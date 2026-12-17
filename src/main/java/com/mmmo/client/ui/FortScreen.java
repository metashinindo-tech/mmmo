package com.mmmo.client.ui;

import com.mmmo.client.ClientForts;
import com.mmmo.party.Clans;
import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.world.FortStatePayload;
import com.mmmo.world.SiegeActionPayload;
import com.mmmo.world.Sieges;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 砦の画面(攻城戦。クランの頁の「砦」から)。左に見つけた砦(持ち主・攻められるか・申し込む)、右に攻城の道具(買う)と傭兵(雇う。札で切り替える)、下に決まり。
 * 申し込み・買う・雇うは合図だけ送り、判定はサーバー(Sieges・SiegeUnits)。
 */
public class FortScreen extends MmmoScreen {

    private static final int W = 420, H = 236, PAD = 10, ROW = 24, KIT_ROW = 13, RIGHT_W = 150, BTN_W = 44, RULE_LINES = 3;
    private int scroll, stamp = -1;
    /** 右の欄(傭兵)の一覧の送り。 */
    private int hireScroll;

    public FortScreen() {
        super(Component.translatable("mmmo.fort.title"), W, H);
    }

    private Rect list() {
        return new Rect(panel.x() + PAD, panel.y() + PAD + 16, panel.w() - PAD * 3 - RIGHT_W, panel.h() - PAD * 2 - 16 - RULE_LINES * 10 - 8);
    }

    private Rect kit() {
        Rect l = list();
        return new Rect(l.right() + PAD, l.y(), RIGHT_W, l.h());
    }

    private int rows() {
        return Math.max(1, (list().h() - 4) / ROW);
    }

    /** 右の欄に並ぶ行の数。 */
    private int kitRows() {
        return Math.max(1, (kit().h() - 16) / KIT_ROW);
    }

    @Override
    protected void init() {
        super.init();
        stamp = ClientForts.stamp();
        FortStatePayload st = ClientForts.get();
        Rect l = list(), k = kit();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, st.forts().size() - rows())));
        for (int i = 0; i < rows() && scroll + i < st.forts().size(); i++) {
            FortStatePayload.Entry e = st.forts().get(scroll + i);
            boolean mine = e.id().equals(st.home());
            int y = l.y() + 2 + i * ROW;
            if (mine) {   // 自分のクランの砦: 防衛戦を始める(クランの人なら誰でも。2026-11-25)
                MmmoButton d = addRenderableWidget(new MmmoButton(l.right() - BTN_W - 3, y + 4, BTN_W, 14, Component.translatable("mmmo.fort.defend"),
                        () -> PacketDistributor.sendToServer(new SiegeActionPayload(SiegeActionPayload.DEFEND, e.id()))));
                d.active = e.state() == FortStatePayload.IDLE;
                continue;
            }
            if (!st.staff()) continue;
            MmmoButton b = addRenderableWidget(new MmmoButton(l.right() - BTN_W - 3, y + 4, BTN_W, 14, Component.translatable("mmmo.fort.declare"),
                    () -> PacketDistributor.sendToServer(new SiegeActionPayload(SiegeActionPayload.DECLARE, e.id()))));
            b.active = e.state() == FortStatePayload.IDLE && e.protectMs() <= 0;
        }
        // 右の欄: 傭兵(倒した事のある敵を雇う。攻城の道具は 2026-12-09 に外した)
        hireScroll = Math.max(0, Math.min(hireScroll, Math.max(0, st.hires().size() - kitRows())));
        for (int i = 0; i < kitRows() && hireScroll + i < st.hires().size(); i++) {
            String mob = st.hires().get(hireScroll + i).mob();
            addRenderableWidget(new MmmoButton(k.right() - 30, k.y() + 16 + i * KIT_ROW, 28, 12, Component.translatable("mmmo.fort.hire"),
                    () -> PacketDistributor.sendToServer(new SiegeActionPayload(SiegeActionPayload.HIRE, mob))));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (stamp != ClientForts.stamp()) rebuildWidgets();
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiDraw.textCentered(g, font, title, panel.centerX(), panel.y() + PAD, UiTheme.TITLE);
        FortStatePayload st = ClientForts.get();
        Rect l = list(), k = kit();
        UiDraw.inset(g, l);
        UiDraw.inset(g, k);
        int textW = l.w() - BTN_W - 12;
        if (st.forts().isEmpty()) g.drawString(font, UiText.fit(font, Component.translatable("mmmo.fort.none").getString(), l.w() - 8), l.x() + 4, l.y() + 4, UiTheme.TEXT_DIM, false);
        for (int i = 0; i < rows() && scroll + i < st.forts().size(); i++) {
            FortStatePayload.Entry e = st.forts().get(scroll + i);
            int y = l.y() + 2 + i * ROW;
            boolean mine = e.id().equals(st.home());
            if (i > 0) g.fill(l.x() + 3, y - 1, l.right() - 3, y, 0x30000000);
            Component name = Component.translatable("site.mmmo." + e.id());
            Component owner = e.owner().isEmpty() ? Component.translatable("mmmo.fort.no_owner")
                    : Component.empty().append(Component.literal(Clans.EMBLEM_GLYPHS[Math.floorMod(e.shape(), Clans.EMBLEM_SHAPES)]).withStyle(Clans.EMBLEM_TINTS[Math.floorMod(e.color(), Clans.EMBLEM_COLORS)]))
                            .append(" " + e.owner());
            Component head = Component.empty().append(name).append(Component.literal("  ")).append(owner);
            g.drawString(font, UiText.fit(font, head.getString(), textW), l.x() + 4, y + 2, mine ? UiTheme.TEXT_REPORT : UiTheme.TEXT, false);
            Component status;
            int color = UiTheme.TEXT_DIM;
            if (e.state() == FortStatePayload.SIEGE) {
                status = Component.translatable("mmmo.fort.state.siege", e.attacker());
                color = UiTheme.TITLE;
            } else if (e.state() == FortStatePayload.DEFENSE) {
                status = Component.translatable("mmmo.fort.state.defense");
                color = UiTheme.TITLE;
            } else if (mine) {
                status = e.protectMs() > 0 ? Component.translatable("mmmo.fort.state.mine_protected", hours(e.protectMs()), minutes(e.protectMs())) : Component.translatable("mmmo.fort.state.mine");
                color = UiTheme.TEXT_DONE;
            } else if (e.protectMs() > 0) {
                status = Component.translatable("mmmo.fort.state.protected", hours(e.protectMs()), minutes(e.protectMs()));
            } else {
                status = Component.translatable(e.owner().isEmpty() ? "mmmo.fort.state.guards" : "mmmo.fort.state.open");
            }
            g.drawString(font, UiText.fit(font, status.getString(), textW), l.x() + 4, y + 12, color, false);
        }
        if (st.forts().size() > rows()) {
            String more = (scroll + 1) + "-" + Math.min(st.forts().size(), scroll + rows()) + " / " + st.forts().size();
            g.drawString(font, more, l.right() - font.width(more), panel.y() + PAD, UiTheme.TEXT_DIM, false);
        }
        g.drawString(font, Component.translatable("mmmo.fort.tab.hire"), k.x() + 4, k.y() + 4, UiTheme.TITLE, false);
        if (st.hires().isEmpty()) {
            int hy = k.y() + 18;
            for (FormattedCharSequence s : UiText.clamp(font, Component.translatable("mmmo.fort.hire_none"), k.w() - 8, 8)) {
                g.drawString(font, s, k.x() + 4, hy, UiTheme.TEXT_DIM, false);
                hy += 10;
            }
        }
        String tipRole = null, tipMob = null;
        for (int i = 0; i < kitRows() && hireScroll + i < st.hires().size(); i++) {
            FortStatePayload.Hire h = st.hires().get(hireScroll + i);
            int y = k.y() + 16 + i * KIT_ROW;
            String mark = Component.translatable("mmmo.siege_role." + h.role() + ".mark").getString();
            String line = Component.translatable("mmmo.fort.hire_row", Component.translatable("entity.mmmo." + h.mob()), h.level()).getString();
            String price = h.price() + "V";
            int pw = font.width(price), mw = font.width(mark) + 3;
            g.drawString(font, mark, k.x() + 4, y + 2, UiTheme.TEXT_REPORT, false);
            g.drawString(font, UiText.fit(font, line, k.w() - 40 - pw - 6 - mw), k.x() + 4 + mw, y + 2, UiTheme.TEXT, false);
            g.drawString(font, price, k.right() - 34 - pw, y + 2, UiTheme.TEXT_DIM, false);
            if (mouseX >= k.x() && mouseX < k.right() - 32 && mouseY >= y && mouseY < y + KIT_ROW) {
                tipRole = h.role();
                tipMob = h.mob();
            }
        }
        if (st.hires().size() > kitRows()) {
            String more = (hireScroll + 1) + "-" + Math.min(st.hires().size(), hireScroll + kitRows()) + " / " + st.hires().size();
            g.drawString(font, more, k.right() - font.width(more) - 3, k.y() + 4, UiTheme.TEXT_DIM, false);
        }
        // 決まり(下の帯)
        List<FormattedCharSequence> rule = UiText.clamp(font, Component.translatable("mmmo.fort.rules", Sieges.LIMIT_TICKS / 1200, Sieges.HOLD_TICKS / 20), panel.w() - PAD * 2, RULE_LINES);
        int ry = l.bottom() + 5;
        for (FormattedCharSequence s : rule) {
            g.drawString(font, s, panel.x() + PAD, ry, UiTheme.TEXT_DIM, false);
            ry += 10;
        }
        if (tipRole != null) {   // 敵の名前(行では切れる事がある)と役割の説明(行に乗せた時。ボタンより手前に出すため、描き終わった後に出す)
            List<FormattedCharSequence> tip = new java.util.ArrayList<>();
            tip.add(Component.translatable("entity.mmmo." + tipMob).getVisualOrderText());
            tip.add(Component.translatable("mmmo.siege_role." + tipRole).withStyle(net.minecraft.ChatFormatting.GOLD).getVisualOrderText());
            tip.addAll(UiText.split(font, Component.translatable("mmmo.siege_role." + tipRole + ".desc"), 170));
            setTooltipForNextRenderPass(tip);
        }
    }

    private static long hours(long ms) {
        return ms / 3_600_000L;
    }

    private static long minutes(long ms) {
        return ms / 60_000L % 60;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Rect k = kit();
        if (mouseX >= k.x() && mouseX < k.right() && mouseY >= k.y() && mouseY < k.bottom()) {   // 傭兵の一覧を送る
            int hmax = Math.max(0, ClientForts.get().hires().size() - kitRows());
            int hnext = Math.max(0, Math.min(hmax, hireScroll - (int) Math.signum(scrollY)));
            if (hnext != hireScroll) {
                hireScroll = hnext;
                rebuildWidgets();
            }
            return true;
        }
        int max = Math.max(0, ClientForts.get().forts().size() - rows());
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }
}
