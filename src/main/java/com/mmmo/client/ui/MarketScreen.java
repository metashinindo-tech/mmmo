package com.mmmo.client.ui;

import com.mmmo.economy.market.MarketActionPayload;
import com.mmmo.economy.market.MarketStatePayload;
import com.mmmo.economy.trade.Trade;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 交易場の画面(economy/market/Market。依頼者の指示 2026-11-15)。頁: 買う(全員の出品。名前で探す・値段と新しさで並べる)・出品(持ち物の 1 山に値段を付ける)・自分の出品(取り下げ)。
 * 買う・取り下げは 2 回押しで決める。判定はサーバー。名前の探しはクライアントの言語の名前で行う(サーバーは日本語の名前を知らない)。
 */
public class MarketScreen extends MmmoScreen {

    public enum Tab { BUY, SELL, MINE }

    public enum Sort { NEW, CHEAP, EXPENSIVE }

    private static final int W = 360, H = 240, PAD = 10, TOP = 24, TAB_W = 96, TAB_H = 16, ROW_H = 20, TOOLS = 20, FOOT = 14;

    private MarketStatePayload state;
    private Tab tab = Tab.BUY;
    private Sort sort = Sort.NEW;
    private String query = "";
    private int scroll, selectedSlot = -1;
    private long armed = -1;
    private Component status = Component.empty();
    private int statusTicks;
    private EditBox search, price;

    public MarketScreen(MarketStatePayload state) {
        super(Component.translatable("mmmo.market.title"), W, H);
        this.state = state;
    }

    public static void show(MarketStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MarketScreen s) {
            s.state = p;
            s.armed = -1;
            if (!p.result().isEmpty()) {
                s.status = Component.translatable(p.result());
                s.statusTicks = 80;
            }
            if (p.result().equals("mmmo.market.listed.ok")) s.selectedSlot = -1;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new MarketScreen(p));
        }
    }

    private static void send(int kind, long id, int slot, long price) {
        PacketDistributor.sendToServer(new MarketActionPayload(kind, id, slot, price));
    }

    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 6;
        return new Rect(panel.x() + PAD, y, panel.w() - 2 * PAD, panel.bottom() - PAD - FOOT - y);
    }

    @Override
    protected void init() {
        super.init();
        int x = panel.centerX() - (TAB_W * 3 + 8) / 2;
        for (Tab t : Tab.values()) {
            MmmoButton b = addRenderableWidget(new MmmoButton(x, panel.y() + TOP, TAB_W, TAB_H, Component.translatable("mmmo.market.tab." + t.name().toLowerCase(Locale.ROOT)), () -> {
                tab = t;
                scroll = 0;
                armed = -1;
                rebuildWidgets();
            }));
            b.style(MmmoButton.Style.TAB).selected(t == tab).active = t != tab;
            x += TAB_W + 4;
        }
        Rect b = body();
        search = null;
        price = null;
        if (tab == Tab.BUY) {
            search = addRenderableWidget(new EditBox(font, b.x(), b.y() + 1, 150, 16, Component.translatable("mmmo.market.search")));
            search.setHint(Component.translatable("mmmo.market.search").withColor(UiTheme.TEXT_DIM));
            search.setValue(query);
            search.setResponder(v -> {
                query = v;
                scroll = 0;
            });
            addRenderableWidget(new MmmoButton(b.x() + 156, b.y(), 90, 18, Component.translatable("mmmo.market.sort." + sort.name().toLowerCase(Locale.ROOT)), () -> {
                sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
                rebuildWidgets();
            }));
            addRenderableWidget(new MmmoButton(b.right() - 60, b.y(), 60, 18, Component.translatable("mmmo.market.refresh"), () -> send(MarketActionPayload.OPEN, 0, 0, 0)));
        } else if (tab == Tab.SELL) {
            int rx = b.x() + b.w() / 2 + 8;
            price = addRenderableWidget(new EditBox(font, rx, b.y() + 40, 100, 16, Component.translatable("mmmo.market.price")));
            price.setMaxLength(10);
            price.setFilter(v -> v.isEmpty() || v.chars().allMatch(Character::isDigit));
            price.setHint(Component.translatable("mmmo.market.price").withColor(UiTheme.TEXT_DIM));
            MmmoButton list = addRenderableWidget(new MmmoButton(rx, b.y() + 62, 100, 18, Component.translatable("mmmo.market.list"), this::listSelected));
            list.active = selectedSlot >= 0 && mine() < state.max();
        }
    }

    private void listSelected() {
        if (selectedSlot < 0 || price == null || price.getValue().isEmpty()) return;
        long v;
        try {
            v = Long.parseLong(price.getValue());
        } catch (NumberFormatException e) {
            return;
        }
        send(MarketActionPayload.LIST, 0, selectedSlot, v);
    }

    private int mine() {
        int n = 0;
        for (MarketStatePayload.Entry e : state.entries()) if (e.mine()) n++;
        return n;
    }

    /** 買う頁の行(探す・並べる)。 */
    private List<MarketStatePayload.Entry> buyRows() {
        List<MarketStatePayload.Entry> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (MarketStatePayload.Entry e : state.entries()) {
            if (e.mine()) continue;
            if (!q.isEmpty() && !e.stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(e);
        }
        Comparator<MarketStatePayload.Entry> c = switch (sort) {
            case NEW -> Comparator.comparingLong(MarketStatePayload.Entry::created).reversed();
            case CHEAP -> Comparator.comparingLong(MarketStatePayload.Entry::price);
            case EXPENSIVE -> Comparator.comparingLong(MarketStatePayload.Entry::price).reversed();
        };
        out.sort(c);
        return out;
    }

    private List<MarketStatePayload.Entry> mineRows() {
        List<MarketStatePayload.Entry> out = new ArrayList<>();
        for (MarketStatePayload.Entry e : state.entries()) if (e.mine()) out.add(e);
        return out;
    }

    /** 出品できる持ち物の枠(番号は Inventory.items の番号)。 */
    private List<Integer> sellSlots() {
        List<Integer> out = new ArrayList<>();
        var p = Minecraft.getInstance().player;
        if (p == null) return out;
        for (int k = 0; k < p.getInventory().items.size(); k++) if (Trade.tradable(p.getInventory().items.get(k))) out.add(k);
        return out;
    }

    private Rect listArea() {
        Rect b = body();
        return tab == Tab.BUY ? new Rect(b.x(), b.y() + TOOLS + 2, b.w(), b.h() - TOOLS - 2) : tab == Tab.SELL ? new Rect(b.x(), b.y(), b.w() / 2, b.h()) : b;
    }

    @Override
    public void tick() {
        super.tick();
        if (statusTicks > 0) statusTicks--;
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect area = listArea();
        int rows = Math.max(1, area.h() / ROW_H);
        ItemStack tipStack = ItemStack.EMPTY;
        if (tab == Tab.SELL) {
            List<Integer> slots = sellSlots();
            scroll = Math.max(0, Math.min(scroll, slots.size() - rows));
            var inv = Minecraft.getInstance().player.getInventory();
            for (int k = 0; k < rows && scroll + k < slots.size(); k++) {
                int slot = slots.get(scroll + k);
                ItemStack s = inv.items.get(slot);
                Rect row = new Rect(area.x(), area.y() + k * ROW_H, area.w(), ROW_H - 2);
                UiDraw.inset(g, row);
                if (slot == selectedSlot) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.PICK);
                else if (in(row, mouseX, mouseY)) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.HOVER);
                g.renderItem(s, row.x() + 1, row.y() + 1);
                g.renderItemDecorations(font, s, row.x() + 1, row.y() + 1);
                g.drawString(font, UiText.fit(font, s.getHoverName().getString(), row.w() - 24), row.x() + 20, row.y() + 5, UiTheme.TEXT, false);
                if (in(row, mouseX, mouseY)) tipStack = s;
            }
            if (slots.isEmpty()) UiDraw.textCentered(g, font, Component.translatable("mmmo.market.nothing"), area.centerX(), area.y() + 6, UiTheme.TEXT_DIM);
            Rect b = body();
            int rx = b.x() + b.w() / 2 + 8, rw = b.w() / 2 - 8;
            g.drawString(font, UiText.fit(font, Component.translatable("mmmo.market.count", mine(), state.max()).getString(), rw), rx, b.y() + 4, UiTheme.TEXT, false);
            ItemStack sel = selectedSlot >= 0 && selectedSlot < inv.items.size() ? inv.items.get(selectedSlot) : ItemStack.EMPTY;
            g.drawString(font, UiText.fit(font, sel.isEmpty() ? Component.translatable("mmmo.market.pick").getString() : sel.getHoverName().getString(), rw), rx, b.y() + 22,
                    sel.isEmpty() ? UiTheme.TEXT_DIM : UiTheme.TITLE, false);
            for (int i = 0; i < 2; i++)
                g.drawString(font, UiText.fit(font, Component.translatable("mmmo.market.tax_note" + i, Math.round(Trade.TAX * 100)).getString(), rw), rx, b.y() + 86 + i * 11, UiTheme.TEXT_DIM, false);
        } else {
            List<MarketStatePayload.Entry> list = tab == Tab.BUY ? buyRows() : mineRows();
            scroll = Math.max(0, Math.min(scroll, list.size() - rows));
            for (int k = 0; k < rows && scroll + k < list.size(); k++) {
                MarketStatePayload.Entry e = list.get(scroll + k);
                Rect row = new Rect(area.x(), area.y() + k * ROW_H, area.w(), ROW_H - 2);
                UiDraw.inset(g, row);
                if (e.id() == armed) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, 0x60E05050);
                else if (in(row, mouseX, mouseY)) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.HOVER);
                g.renderItem(e.stack(), row.x() + 1, row.y() + 1);
                g.renderItemDecorations(font, e.stack(), row.x() + 1, row.y() + 1);
                String priceText = Component.translatable("mmmo.market.price_v", e.price()).getString();
                int pw = font.width(priceText);
                String who = e.mine() ? "" : e.seller();
                int ww = Math.min(80, font.width(who));
                Component label = e.id() == armed ? Component.translatable(tab == Tab.BUY ? "mmmo.market.buy_confirm" : "mmmo.market.cancel_confirm") : e.stack().getHoverName();
                g.drawString(font, UiText.fit(font, label.getString(), row.w() - 30 - pw - ww - 12), row.x() + 20, row.y() + 5, e.id() == armed ? UiTheme.TITLE : UiTheme.TEXT, false);
                if (!who.isEmpty()) g.drawString(font, UiText.fit(font, who, 80), row.right() - 8 - pw - 8 - ww, row.y() + 5, UiTheme.TEXT_DIM, false);
                g.drawString(font, priceText, row.right() - 6 - pw, row.y() + 5, UiTheme.TEXT_REPORT, false);
                if (in(row, mouseX, mouseY)) tipStack = e.stack();
            }
            if (list.isEmpty()) UiDraw.textCentered(g, font, Component.translatable(tab == Tab.BUY ? "mmmo.market.empty" : "mmmo.market.none_mine"), area.centerX(), area.y() + 6, UiTheme.TEXT_DIM);
        }
        // 下: 結果の知らせと所持金
        if (statusTicks > 0) g.drawString(font, UiText.fit(font, status.getString(), panel.w() / 2), panel.x() + PAD, panel.bottom() - PAD - 8, UiTheme.TEXT_DONE, false);
        Component money = Component.translatable("mmmo.market.wallet", com.mmmo.client.ClientWallet.get());
        g.drawString(font, money, panel.right() - PAD - font.width(money), panel.bottom() - PAD - 8, UiTheme.TEXT_REPORT, false);
        if (!tipStack.isEmpty()) g.renderTooltip(font, tipStack, mouseX, mouseY);
    }

    private static boolean in(Rect r, double x, double y) {
        return x >= r.x() && x < r.right() && y >= r.y() && y < r.bottom();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        Rect area = listArea();
        if (!in(area, mouseX, mouseY)) return false;
        int idx = scroll + (int) ((mouseY - area.y()) / ROW_H);
        if (tab == Tab.SELL) {
            List<Integer> slots = sellSlots();
            if (idx >= 0 && idx < slots.size()) {
                selectedSlot = slots.get(idx);
                rebuildWidgets();
                play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
            }
            return true;
        }
        List<MarketStatePayload.Entry> list = tab == Tab.BUY ? buyRows() : mineRows();
        if (idx < 0 || idx >= list.size()) return true;
        MarketStatePayload.Entry e = list.get(idx);
        if (armed != e.id()) {
            armed = e.id();
        } else {
            send(tab == Tab.BUY ? MarketActionPayload.BUY : MarketActionPayload.CANCEL, e.id(), 0, 0);
            armed = -1;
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
    public boolean keyPressed(int key, int scan, int mods) {
        EditBox box = search != null && search.isFocused() ? search : price != null && price.isFocused() ? price : null;
        if (box != null && key != GLFW.GLFW_KEY_ESCAPE) {
            if (box == price && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                listSelected();
                return true;
            }
            return box.keyPressed(key, scan, mods) || box.canConsumeInput();
        }
        return super.keyPressed(key, scan, mods);
    }
}
