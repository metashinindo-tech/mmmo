package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.CasinoActionPayload;
import com.mmmo.casino.CasinoStatePayload;
import com.mmmo.client.ClientWallet;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * カジノの両替所と景品交換所(依頼者の決定 2026-11-21)。中身はサーバーから届いた状態(CasinoStatePayload)を映し、押すと合図(CasinoActionPayload)を送る。判定はサーバー。
 * 両替: コインをヴェルで買う(ヴェルには戻せない)。景品: 押すとコインと交換。
 */
public class CasinoScreen extends MmmoScreen {

    public enum Tab { EXCHANGE, PRIZE, MOUNT, LOOK }

    public static final ResourceLocation COIN = Mmmo.id("textures/gui/casino/coin.png");
    private static final int W = 320, H = 232, PAD = 10, PREVIEW_W = 108, TAB_W = 70, TAB_H = 16, TOP = 24, HEAD = 16, ROW_H = 26, FOOT = 14, BUY_W = 220, BUY_H = 22;

    private CasinoStatePayload state;
    private Tab tab;
    private int scroll;
    /** 騎獣の頁の見本(毛色と、見せる馬)。 */
    private String shownCoat;
    /** 見た目の頁の見本(見た目の名前)。 */
    private String shownLook;
    private com.mmmo.mount.MountEntity horse;

    public CasinoScreen(CasinoStatePayload state) {
        super(Component.translatable("mmmo.casino.title"), W, H);
        this.state = state;
        this.tab = state.view() == Casino.VIEW_PRIZE ? Tab.PRIZE : Tab.EXCHANGE;
    }

    public static void show(CasinoStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CasinoScreen s) {
            s.state = p;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new CasinoScreen(p));
        }
    }

    @Override
    protected void init() {
        super.init();
        Tab[] tabs = Tab.values();
        int x = panel.centerX() - (tabs.length * TAB_W + (tabs.length - 1) * 4) / 2;
        for (Tab t : tabs) {
            MmmoButton b = addRenderableWidget(new MmmoButton(x, panel.y() + TOP, TAB_W, TAB_H, Component.translatable("mmmo.casino.tab." + t.name().toLowerCase()), () -> {
                tab = t;
                scroll = 0;
                rebuildWidgets();
            }));
            b.style(MmmoButton.Style.TAB).selected(t == tab).active = t != tab;
            x += TAB_W + 4;
        }
        if (tab == Tab.EXCHANGE) {
            Rect b = body();
            int y = b.y() + 22;
            for (int amount : Casino.BUY_AMOUNTS) {
                long cost = (long) amount * state.coinPrice();
                Component label = Component.translatable("mmmo.casino.buy", amount).append("  ").append(Component.translatable("mmmo.casino.buy_cost", cost));
                MmmoButton buy = addRenderableWidget(new MmmoButton(b.centerX() - BUY_W / 2, y, BUY_W, BUY_H, label,
                        () -> PacketDistributor.sendToServer(new CasinoActionPayload(Casino.BUY, amount))));
                buy.active = ClientWallet.get() >= cost && state.coins() + amount <= Casino.COIN_CAP;
                y += BUY_H + 6;
            }
        }
    }

    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 6 + HEAD;
        return new Rect(panel.x() + PAD, y, panel.w() - PAD * 2, panel.bottom() - PAD - FOOT - y);
    }

    /** 今の頁に並ぶ景品(state.prizes() の番号)。騎獣の頁 = 珍しい毛色の笛、景品の頁 = そのほか。 */
    private java.util.List<Integer> rows() {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        // 見た目の頁 = 見た目の書(2026-11-26)
        for (int i = 0; i < state.prizes().size(); i++) {
            String item = state.prizes().get(i).item();
            Tab t = item.equals("mmmo:mount_whistle") ? Tab.MOUNT : item.equals("mmmo:look_book") ? Tab.LOOK : Tab.PRIZE;
            if (t == tab) out.add(i);
        }
        return out;
    }

    /** 見本の馬(最後に乗せた行の毛色。まだ無ければ一番上の行)。 */
    private void preview(GuiGraphics g, Rect r, int mouseX, int mouseY) {
        UiDraw.inset(g, r);
        java.util.List<Integer> rows = rows();
        if (shownCoat == null && !rows.isEmpty()) shownCoat = state.prizes().get(rows.get(0)).target();
        Minecraft mc = Minecraft.getInstance();
        if (shownCoat == null || mc.level == null) return;
        if (horse == null || horse.level() != mc.level) horse = com.mmmo.core.registry.ModEntityTypes.MOUNT_HORSE.get().create(mc.level);
        if (horse == null) return;
        horse.showCoat(shownCoat);
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(g, r.x() + 2, r.y() + 14, r.right() - 2, r.bottom() - 2, 26, 0.1F, mouseX, mouseY, horse);
        UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.mount.coat." + shownCoat).getString(), r.w() - 6)), r.centerX(), r.y() + 4, UiTheme.TITLE);
    }

    /** 見た目の頁の見本: 乗せた行の見た目を着せた品(兜・鎧・脚甲・靴・剣・杖。1 部位だけの見た目はその品だけ)を大きく並べる。 */
    private void lookPreview(GuiGraphics g, Rect r) {
        UiDraw.inset(g, r);
        java.util.List<Integer> rows = rows();
        if (shownLook == null && !rows.isEmpty()) shownLook = state.prizes().get(rows.get(0)).target();
        if (shownLook == null) return;
        java.util.Set<String> only = com.mmmo.loot.GearLooks.slotsOf(shownLook);
        java.util.List<net.minecraft.world.item.Item> items = new java.util.ArrayList<>();
        for (net.minecraft.world.item.Item it : new net.minecraft.world.item.Item[] {com.mmmo.core.registry.ModItems.HELM.get(), com.mmmo.core.registry.ModItems.ARMOR.get(),
                com.mmmo.core.registry.ModItems.GREAVES.get(), com.mmmo.core.registry.ModItems.BOOTS.get(), com.mmmo.core.registry.ModItems.SWORD.get(), com.mmmo.core.registry.ModItems.STAFF.get()}) {
            String kind = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it).getPath();
            if (only.isEmpty() || only.contains(kind)) items.add(it);
        }
        int cols = items.size() == 1 ? 1 : 2, scale = items.size() == 1 ? 4 : 2, cell = 16 * scale + 4;
        int x0 = r.centerX() - cols * cell / 2, y0 = r.y() + 16;
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = new ItemStack(items.get(i));
            s.set(com.mmmo.core.registry.ModDataComponents.SKIN.get(), shownLook);
            g.pose().pushPose();
            g.pose().translate(x0 + (i % cols) * cell + 2, y0 + (i / cols) * cell, 0);
            g.pose().scale(scale, scale, 1);
            g.renderItem(s, 0, 0);
            g.pose().popPose();
        }
        UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, Component.translatable("look.mmmo." + shownLook + ".armor").getString(), r.w() - 6)), r.centerX(), r.y() + 4, UiTheme.TITLE);
    }

    private int visibleRows() {
        return Math.max(1, body().h() / ROW_H);
    }

    /** コインの印と枚数(左上が x, y)。幅を返す。SlotScreen からも使う。 */
    public static int drawCoins(GuiGraphics g, net.minecraft.client.gui.Font font, long coins, int x, int y, int color) {
        g.blit(COIN, x, y - 4, 0, 0, 16, 16, 16, 16);
        Component c = Component.translatable("mmmo.casino.coins", coins);
        g.drawString(font, c, x + 18, y, color, false);
        return 18 + font.width(c);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int hy = panel.y() + TOP + TAB_H + 7;
        drawCoins(g, font, state.coins(), panel.x() + PAD, hy, UiTheme.TITLE);
        Component vel = Component.translatable("mmmo.vel", ClientWallet.get());
        g.drawString(font, vel, panel.right() - PAD - font.width(vel), hy, UiTheme.TEXT, false);
        Rect b = body();
        ItemStack hovered = ItemStack.EMPTY;
        if (tab == Tab.EXCHANGE) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.casino.rate", state.coinPrice()), b.centerX(), b.y() + 4, UiTheme.TEXT);
        } else {
            // 景品 = 騎獣の笛のほか全部、騎獣 = 珍しい毛色の笛(右に見本の馬)
            java.util.List<Integer> rows = rows();
            int n = rows.size(), listW = tab == Tab.MOUNT || tab == Tab.LOOK ? b.w() - PREVIEW_W - 4 : b.w();
            scroll = Math.max(0, Math.min(scroll, n - visibleRows()));
            for (int k = 0; k < visibleRows() && scroll + k < n; k++) {
                CasinoStatePayload.Prize z = state.prizes().get(rows.get(scroll + k));
                Rect r = new Rect(b.x(), b.y() + k * ROW_H, listW, ROW_H - 2);
                boolean over = mouseX >= r.x() && mouseX < r.right() && mouseY >= r.y() && mouseY < r.bottom();
                UiDraw.inset(g, r);
                if (over) g.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, UiTheme.HOVER);
                ResourceLocation id = ResourceLocation.tryParse(z.item());
                ItemStack stack = id == null ? ItemStack.EMPTY : Casino.goods(id, z.level(), z.skill(), z.target());
                g.renderItem(stack, r.x() + 3, r.y() + 4);
                Component right = Component.translatable("mmmo.casino.prize_cost", z.coins());
                int rw = font.width(right);
                int textW = r.w() - 26 - rw - 8;
                // 買える薬にレベルは無い(2026-11-27)
                Component lv = Component.empty();
                boolean one = lv.getString().isEmpty();
                String name = tab == Tab.MOUNT ? Component.translatable("mmmo.mount.coat." + z.target()).getString() : stack.getHoverName().getString();
                g.drawString(font, UiText.fit(font, name, textW), r.x() + 24, r.y() + (one ? 8 : 3), UiTheme.TEXT, false);
                if (!one) g.drawString(font, lv, r.x() + 24, r.y() + 13, UiTheme.TEXT_DIM, false);
                g.drawString(font, right, r.right() - 4 - rw, r.y() + 8, state.coins() >= z.coins() ? UiTheme.TITLE : UiTheme.TEXT_DISABLED, false);
                if (over && tab == Tab.MOUNT) shownCoat = z.target();
                else if (over && tab == Tab.LOOK) {
                    shownLook = z.target();
                    hovered = stack;
                }
                else if (over && !stack.isEmpty()) hovered = stack;
            }
            if (n > visibleRows()) {
                Component page = Component.literal((scroll + 1) + "-" + Math.min(n, scroll + visibleRows()) + " / " + n);
                g.drawString(font, page, b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
            }
            if (tab == Tab.MOUNT) preview(g, new Rect(b.right() - PREVIEW_W, b.y(), PREVIEW_W, visibleRows() * ROW_H - 2), mouseX, mouseY);
            if (tab == Tab.LOOK) lookPreview(g, new Rect(b.right() - PREVIEW_W, b.y(), PREVIEW_W, visibleRows() * ROW_H - 2));
        }
        Component hint = Component.translatable("mmmo.casino.hint." + tab.name().toLowerCase());
        g.drawString(font, hint, b.right() - font.width(hint), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || tab == Tab.EXCHANGE) return false;
        Rect b = body();
        java.util.List<Integer> rows = rows();
        if (mouseX < b.x() || mouseX >= (tab == Tab.MOUNT || tab == Tab.LOOK ? b.right() - PREVIEW_W - 4 : b.right()) || mouseY < b.y()) return false;
        int k = (int) ((mouseY - b.y()) / ROW_H);
        if (k < 0 || k >= visibleRows() || scroll + k >= rows.size()) return false;
        int index = rows.get(scroll + k);
        if (state.coins() < state.prizes().get(index).coins()) return true;
        PacketDistributor.sendToServer(new CasinoActionPayload(Casino.PRIZE, index));
        play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 騎獣の頁は 102 色あるので、1 回で 1 頁ぶん弱を送る
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY) * (tab == Tab.MOUNT ? Math.max(1, visibleRows() - 1) : 1));
        return true;
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(new CasinoActionPayload(Casino.CLOSE, 0));
        super.removed();
    }
}
