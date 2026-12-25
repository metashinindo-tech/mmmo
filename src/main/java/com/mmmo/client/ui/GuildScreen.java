package com.mmmo.client.ui;

import com.mmmo.economy.ShopDef;
import com.mmmo.guild.Guild;
import com.mmmo.guild.GuildActionPayload;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.guild.GuildRank;
import com.mmmo.guild.GuildStatePayload;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * ギルドの掲示板(依頼・受けた依頼・交換)。中身はサーバーから届いた状態(GuildStatePayload)を映し、押すと合図(GuildActionPayload)を送る。判定はサーバー。
 * 依頼: 押すと受ける。受けた依頼: 終えた物は押すと報告、終えていない物は 2 回押すとやめる。交換: 押すと貢献点と交換。
 */
public class GuildScreen extends MmmoScreen {

    public enum Tab { BOARD, MINE, EXCHANGE, SUBS }   // SUBS = その地域のサブの依頼(見るだけ。依頼者の指示 2026-11-23)

    /** タブとボタンの文字の左右の余白の合計。 */
    private static final int TAB_PAD = 16;
    private static final int W = 320, H = 232, PAD = 10, TAB_H = 16, TOP = 24, HEAD = 14, ROW_H = 26, FOOT = 14;

    private GuildStatePayload state;
    private Tab tab = Tab.BOARD;
    private int scroll;
    private int armed = -1;

    public GuildScreen(GuildStatePayload state) {
        super(Component.translatable("board.mmmo." + state.board()), W, H);
        this.state = state;
    }

    public static void show(GuildStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GuildScreen s && s.state.board().equals(p.board())) {
            s.state = p;
            s.armed = -1;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new GuildScreen(p));
        }
    }

    @Override
    protected void init() {
        super.init();
        Tab[] tabs = Tab.values();
        // タブの幅は文字に合わせ、余りを等しく分ける(2026-11-26: 70 固定で「受けた依頼 2/3」が枠いっぱいだった)
        Component[] labels = new Component[tabs.length];
        int[] text = new int[tabs.length];
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            labels[i] = t == Tab.MINE ? Component.translatable("mmmo.guild.tab.mine", state.mine().size(), Guild.MAX_TAKEN) : Component.translatable("mmmo.guild.tab." + t.name().toLowerCase());
            text[i] = font.width(labels[i]);
        }
        int[] widths = com.mmmo.ui.UiLayout.tabWidths(text, panel.w() - PAD * 2, 4, TAB_PAD);
        int x = panel.x() + PAD;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            Component label = labels[i];
            int tw = widths[i];
            MmmoButton b = addRenderableWidget(new MmmoButton(x, panel.y() + TOP, tw, TAB_H, label, () -> {
                tab = t;
                scroll = 0;
                armed = -1;
                rebuildWidgets();
            }));
            b.style(MmmoButton.Style.TAB).selected(t == tab).active = t != tab;
            x += tw + 4;
        }
        // パーティ募集の掲示板(依頼者の決定 2026-11-24: 町のギルドからも開ける)。枠の内側(2026-11-26: 上の縁に掛かっていた)
        int rw = font.width(Component.translatable("mmmo.recruit.open")) + TAB_PAD;
        addRenderableWidget(new MmmoButton(panel.right() - PAD - rw, panel.y() + TOP - 15, rw, 13, Component.translatable("mmmo.recruit.open"),
                () -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mmmo.party.RecruitActionPayload(com.mmmo.party.RecruitActionPayload.OPEN, "", ""))));
    }

    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 6 + HEAD;
        return new Rect(panel.x() + PAD, y, panel.w() - PAD * 2, panel.bottom() - PAD - FOOT - y);
    }

    private int visibleRows() {
        return Math.max(1, body().h() / ROW_H);
    }

    private int size() {
        return switch (tab) {
            case BOARD -> state.reqs().size();
            case MINE -> state.mine().size();
            case EXCHANGE -> state.exchange().size();
            case SUBS -> state.subs().size();
        };
    }

    private static Component rankName(int rank) {
        return Component.empty().append(GuildRank.mark(rank)).append(Component.literal(" ").append(Component.translatable(GuildRank.key(rank))));
    }

    /** 緊急の依頼の文字の色。 */
    private static final int URGENT_COLOR = 0xFFC23C2E;

    private static ItemStack icon(GuildStatePayload.Req r) {
        ResourceLocation id = ResourceLocation.tryParse(r.target());
        if (GuildBoardDef.DELIVER.equals(r.type()) && id != null) return new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (GuildBoardDef.ESCORT.equals(r.type())) return new ItemStack(Items.SHIELD);
        if (GuildBoardDef.GATHER.equals(r.type())) return new ItemStack(Items.IRON_PICKAXE);
        if (GuildBoardDef.EXPLORE.equals(r.type())) return new ItemStack(Items.COMPASS);
        if (GuildBoardDef.URGENT.equals(r.type())) return new ItemStack(Items.BELL);   // 緊急の依頼(2026-12-08)
        return new ItemStack(Items.IRON_SWORD);
    }

    private static Component target(GuildStatePayload.Req r) {
        ResourceLocation id = ResourceLocation.tryParse(r.target());
        if (id == null) return Component.literal(r.target());
        if (GuildBoardDef.ESCORT.equals(r.type())) return Component.translatable("site.mmmo." + id.getPath());
        if (GuildBoardDef.GATHER.equals(r.type())) return BuiltInRegistries.BLOCK.get(id).getName();
        if (GuildBoardDef.EXPLORE.equals(r.type())) return Component.translatable("zone.mmmo." + id.getPath());
        return GuildBoardDef.DELIVER.equals(r.type()) ? new ItemStack(BuiltInRegistries.ITEM.get(id)).getHoverName() : BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
    }

    /** 依頼の 1 行(progress = 進みを付ける)。追跡(hud/QuestTrackerHud)からも使う。 */
    public static Component title(GuildStatePayload.Req r, boolean progress) {
        Component what = Component.translatable("mmmo.guild.type." + r.type(), target(r), r.count());
        if (progress && GuildBoardDef.ESCORT.equals(r.type())) return Component.translatable("mmmo.guild.row_escort", what, Component.translatable(r.value() >= r.count() ? "mmmo.guild.escort_arrived" : "mmmo.guild.escort_going"));
        return progress ? Component.translatable("mmmo.guild.row_progress", what, r.value(), r.count()) : what;
    }

    private static Component reward(GuildStatePayload.Req r) {
        if (GuildBoardDef.ESCORT.equals(r.type()))   // 護衛はお礼の品も(2026-11-21)
            return Component.translatable("mmmo.guild.row_reward_escort", r.exp(), r.vel(), r.points(), com.mmmo.guild.Escorts.HEAL_TONICS + com.mmmo.guild.Escorts.MANA_TONICS);   // 行に収まるよう薬は合わせた本数
        if (GuildBoardDef.URGENT.equals(r.type()))   // 緊急の依頼はお礼の品も(2026-12-08)
            return Component.translatable("mmmo.guild.row_reward_urgent", r.exp(), r.vel(), r.points());   // 品の中身(カードパック・強化石)は報告の時の知らせで
        return Component.translatable("mmmo.guild.row_reward", r.exp(), r.vel(), r.points());
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 上の行: ランク・累計・使える点
        int hy = panel.y() + TOP + TAB_H + 5;
        Component head = state.next() < 0
                ? Component.translatable("mmmo.guild.head_max", rankName(state.rank()), state.merit())
                : Component.translatable("mmmo.guild.head", rankName(state.rank()), state.merit(), state.next());
        g.drawString(font, head, panel.x() + PAD, hy, UiTheme.TEXT, false);
        Component pts = Component.translatable("mmmo.guild.points", state.points());
        g.drawString(font, pts, panel.right() - PAD - font.width(pts), hy, UiTheme.TITLE, false);

        Rect b = body();
        int n = size();
        scroll = Math.max(0, Math.min(scroll, n - visibleRows()));
        if (n == 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.guild.empty." + tab.name().toLowerCase()), b.centerX(), b.y() + 16, UiTheme.TEXT_DIM);
        ItemStack hovered = ItemStack.EMPTY;
        String subHover = null;
        for (int k = 0; k < visibleRows() && scroll + k < n; k++) {
            int i = scroll + k;
            Rect r = new Rect(b.x(), b.y() + k * ROW_H, b.w(), ROW_H - 2);
            boolean over = mouseX >= r.x() && mouseX < r.right() && mouseY >= r.y() && mouseY < r.bottom();
            UiDraw.inset(g, r);
            if (over) g.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, UiTheme.HOVER);
            ItemStack stack;
            Component line1, line2, right;
            int rightColor = UiTheme.TITLE, color1 = UiTheme.TEXT;
            if (tab == Tab.SUBS) {
                GuildStatePayload.Sub x = state.subs().get(i);
                stack = new ItemStack(x.state() == Guild.SUB_DONE ? Items.BOOK : Items.WRITABLE_BOOK);
                line1 = Component.translatable("mmmo.guild.sub.row", Component.translatable("quest.mmmo." + x.id()), x.level());
                line2 = Component.translatable("mmmo.guild.sub.giver", Component.translatable("npc.mmmo." + x.giver()));
                right = Component.translatable("mmmo.guild.sub.state." + x.state());
                rightColor = x.state() == Guild.SUB_OPEN ? UiTheme.TITLE : x.state() == Guild.SUB_ACTIVE ? UiTheme.TEXT_REPORT : x.state() == Guild.SUB_DONE ? UiTheme.TEXT_DONE : UiTheme.TEXT_DISABLED;
                if (x.state() == Guild.SUB_DONE || x.state() == Guild.SUB_LOCKED) color1 = UiTheme.TEXT_DIM;
                if (over) subHover = x.id();
            } else if (tab == Tab.EXCHANGE) {
                GuildStatePayload.Ex e = state.exchange().get(i);
                ResourceLocation id = ResourceLocation.tryParse(e.item());
                stack = id == null ? ItemStack.EMPTY : ShopDef.goods(id, e.level(), e.skill(), e.target());
                line1 = stack.getHoverName();
                boolean locked = e.rank() > state.rank();
                // 買える薬にレベルは無い(2026-11-27)
                line2 = locked ? Component.translatable("mmmo.guild.need_rank", rankName(e.rank())) : Component.empty();
                right = Component.translatable("mmmo.guild.cost", e.points());
                rightColor = !locked && state.points() >= e.points() ? UiTheme.TITLE : UiTheme.TEXT_DISABLED;
            } else {
                boolean mine = tab == Tab.MINE;
                GuildStatePayload.Req q = mine ? state.mine().get(i) : state.reqs().get(i);
                stack = icon(q);
                line1 = title(q, mine);
                line2 = reward(q);
                if (mine) {
                    boolean ready = q.value() >= q.count();
                    right = Component.translatable(ready ? "mmmo.guild.state.report" : armed == i ? "mmmo.guild.state.abandon_confirm" : "mmmo.guild.state.abandon");
                    rightColor = ready ? UiTheme.TEXT_REPORT : armed == i ? UiTheme.TEXT_REPORT : UiTheme.TEXT_DIM;
                } else {
                    right = q.value() == Guild.LOCKED ? Component.translatable("mmmo.guild.need_rank", rankName(q.rank())) : Component.translatable("mmmo.guild.state." + q.value());
                    rightColor = q.value() == Guild.OPEN ? UiTheme.TITLE : q.value() == Guild.READY ? UiTheme.TEXT_REPORT : q.value() == Guild.DONE ? UiTheme.TEXT_DONE : UiTheme.TEXT_DISABLED;
                    if (q.value() == Guild.DONE || q.value() == Guild.LOCKED) color1 = UiTheme.TEXT_DIM;
                }
                if (GuildBoardDef.URGENT.equals(q.type()) && color1 != UiTheme.TEXT_DIM) color1 = URGENT_COLOR;   // 緊急の依頼は赤い文字
            }
            g.renderItem(stack, r.x() + 3, r.y() + 4);
            int rw = font.width(right);
            int textW = r.w() - 26 - rw - 8;
            g.drawString(font, UiText.fit(font, line1.getString(), textW), r.x() + 24, r.y() + 3, color1, false);
            g.drawString(font, UiText.fit(font, line2.getString(), textW), r.x() + 24, r.y() + 13, UiTheme.TEXT_DIM, false);
            g.drawString(font, right, r.right() - 4 - rw, r.y() + 8, rightColor, false);
            if (over && !stack.isEmpty() && tab != Tab.SUBS && (tab == Tab.EXCHANGE || mouseX < r.x() + 22)) hovered = stack;
        }
        if (n > visibleRows()) {
            Component page = Component.literal((scroll + 1) + "-" + Math.min(n, scroll + visibleRows()) + " / " + n);
            g.drawString(font, page, b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        }
        Component hint = Component.translatable("mmmo.guild.hint." + tab.name().toLowerCase());
        g.drawString(font, UiText.fit(font, hint.getString(), b.w() - 60), b.right() - font.width(UiText.fit(font, hint.getString(), b.w() - 60)), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mouseX, mouseY);
        // 地域の依頼: 乗せると依頼の説明(折り返し)
        if (subHover != null) g.renderTooltip(font, UiText.split(font, Component.translatable("quest.mmmo." + subHover + ".desc"), 220), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        Rect b = body();
        if (mouseX < b.x() || mouseX >= b.right() || mouseY < b.y()) return false;
        int k = (int) ((mouseY - b.y()) / ROW_H);
        if (k < 0 || k >= visibleRows() || scroll + k >= size()) return false;
        int i = scroll + k;
        switch (tab) {
            case BOARD -> {
                if (state.reqs().get(i).value() != Guild.OPEN) return true;
                PacketDistributor.sendToServer(new GuildActionPayload(Guild.ACCEPT, i));
            }
            case MINE -> {
                GuildStatePayload.Req q = state.mine().get(i);
                if (q.value() >= q.count()) {
                    PacketDistributor.sendToServer(new GuildActionPayload(Guild.REPORT, i));
                } else if (armed == i) {
                    PacketDistributor.sendToServer(new GuildActionPayload(Guild.ABANDON, i));
                    armed = -1;
                } else {
                    armed = i;
                }
            }
            case EXCHANGE -> PacketDistributor.sendToServer(new GuildActionPayload(Guild.EXCHANGE, i));
            case SUBS -> {
                return false;   // 見るだけ(受けるのは依頼人から)
            }
        }
        play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(new GuildActionPayload(Guild.CLOSE, 0));
        super.removed();
    }
}
