package com.mmmo.client.ui;

import com.mmmo.party.RecruitActionPayload;
import com.mmmo.party.RecruitStatePayload;
import com.mmmo.party.Recruits;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * パーティ募集の掲示板(依頼者の決定 2026-11-24。party/Recruits)。上: 自分の募集(目的・場所を押して切り替え →「掲げる」/「取り下げる」)、下: 今の募集の一覧と「入る」。
 * 開いている間は 5 秒ごとに一覧を取り直す。判定はサーバー。
 */
public class RecruitScreen extends MmmoScreen {

    private static final int W = 320, H = 230, PAD = 14, ROW = 18, TOP = 30, REFRESH_TICKS = 100;
    private RecruitStatePayload state;
    private int kind, place, top, age;

    public RecruitScreen(RecruitStatePayload state) {
        super(Component.translatable("mmmo.recruit.title"), W, H);
        this.state = state;
    }

    /** サーバーからの中身(開いていれば差し替え、開いていなければ open の時だけ開く)。 */
    public static void receive(RecruitStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RecruitScreen s) {
            s.state = p;
            s.rebuildWidgets();
        } else if (p.open()) {
            mc.setScreen(new RecruitScreen(p));
        }
    }

    private static void send(int action, String a, String b) {
        PacketDistributor.sendToServer(new RecruitActionPayload(action, a, b));
    }

    private String kindId() {
        return Recruits.KINDS.get(Math.floorMod(kind, Recruits.KINDS.size()));
    }

    private List<RecruitStatePayload.Place> placesOf(String k) {
        List<RecruitStatePayload.Place> out = new ArrayList<>();
        for (RecruitStatePayload.Place p : state.places()) if (p.kind().equals(k)) out.add(p);
        return out;
    }

    private boolean mine() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        for (RecruitStatePayload.Post p : state.posts()) if (p.owner().equals(mc.player.getUUID())) return true;
        return false;
    }

    private int rows() {
        return Math.max(1, (panel.bottom() - PAD - listTop()) / ROW);
    }

    private int listTop() {
        return panel.y() + TOP + 20 + 14;
    }

    @Override
    protected void init() {
        super.init();
        int x = panel.x() + PAD, y = panel.y() + TOP, w = panel.w() - PAD * 2;
        String k = kindId();
        List<RecruitStatePayload.Place> ps = placesOf(k);
        int kw = 90, pw = w - kw - 4 - 74;
        addRenderableWidget(new MmmoButton(x, y, kw, 16, Component.translatable("mmmo.recruit.kind", Component.translatable("mmmo.recruit.kind." + k)), () -> {
            kind++;
            place = 0;
            rebuildWidgets();
        }));
        Component pl = ps.isEmpty() ? Component.translatable("mmmo.recruit.no_place")
                : Component.translatable(ps.get(Math.floorMod(place, ps.size())).key());
        MmmoButton pb = addRenderableWidget(new MmmoButton(x + kw + 4, y, pw, 16, Component.literal(UiText.fit(font, pl.getString(), pw - 8)), () -> {
            place++;
            rebuildWidgets();
        }));
        pb.active = ps.size() > 1;
        boolean mine = mine();
        addRenderableWidget(new MmmoButton(x + w - 70, y, 70, 16, Component.translatable(mine ? "mmmo.recruit.repost" : "mmmo.recruit.post"),
                () -> send(RecruitActionPayload.POST, k, ps.isEmpty() ? "" : ps.get(Math.floorMod(place, ps.size())).id())));
        if (mine) addRenderableWidget(new MmmoButton(x + w - 70, y + 18, 70, 14, Component.translatable("mmmo.recruit.cancel"), () -> send(RecruitActionPayload.CANCEL, "", "")));
        // 一覧の「入る」
        Minecraft mc = Minecraft.getInstance();
        int ly = listTop(), n = rows();
        for (int i = 0; i < n && top + i < state.posts().size(); i++) {
            RecruitStatePayload.Post p = state.posts().get(top + i);
            MmmoButton jb = addRenderableWidget(new MmmoButton(x + w - 40, ly + i * ROW, 40, ROW - 3, Component.translatable("mmmo.recruit.join"),
                    () -> send(RecruitActionPayload.JOIN, p.owner().toString(), "")));
            jb.active = mc.player != null && !p.owner().equals(mc.player.getUUID()) && p.size() < com.mmmo.party.PartyBook.MAX && !com.mmmo.client.ClientParty.get().inParty();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (++age % REFRESH_TICKS == 0) send(RecruitActionPayload.REFRESH, "", "");
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int max = Math.max(0, state.posts().size() - rows());
        int next = Math.max(0, Math.min(max, top - (int) Math.signum(dy)));
        if (next != top) {
            top = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = panel.x() + PAD, w = panel.w() - PAD * 2;
        int hy = listTop() - 12;
        UiDraw.text(g, font, Component.translatable("mmmo.recruit.list", state.posts().size()), x, hy, UiTheme.TITLE);
        g.fill(x, hy + 10, x + w, hy + 11, UiTheme.MENU_RULE);
        if (state.posts().isEmpty()) {
            UiDraw.text(g, font, Component.translatable("mmmo.recruit.empty"), x, listTop() + 4, UiTheme.MENU_DIM);
            return;
        }
        int ly = listTop(), n = rows();
        for (int i = 0; i < n && top + i < state.posts().size(); i++) {
            RecruitStatePayload.Post p = state.posts().get(top + i);
            int y = ly + i * ROW;
            Component what = Component.translatable("mmmo.recruit.kind." + p.kind());
            if (!p.placeKey().isEmpty()) what = what.copy().append(" ").append(Component.translatable(p.placeKey()));
            String who = Component.translatable("mmmo.recruit.owner", p.name(), p.level(), p.size(), com.mmmo.party.PartyBook.MAX).getString();
            int ww = font.width(who);
            g.drawString(font, UiText.fit(font, what.getString(), w - 46 - ww - 8), x, y + 4, UiTheme.TEXT, false);
            g.drawString(font, who, x + w - 46 - ww, y + 4, UiTheme.MENU_DIM, false);
        }
    }
}
