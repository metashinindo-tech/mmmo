package com.mmmo.client.ui;

import com.mmmo.client.ClientWallet;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopStatePayload;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 店の画面(買う・売る・修理)。中身はサーバーから届いた状態(ShopStatePayload)を映すだけで、押すと合図(ShopActionPayload)を送る。判定はサーバー。
 * 買う: 行を押すと 1つ買う。売る: 行を 1回押すと選び、もう 1回押すと売る(押し間違いの備え)。修理: 持っている装備を全部直す。
 */
public class ShopScreen extends MmmoScreen {

    public enum Tab { BUY, SELL, IDENTIFY, REPAIR }   // カードの頁と強化の頁(2026-11-20・21)・ジェムの頁(2026-11-28)は無くした(依頼者の指示)

    private static final int W = 300, H = 220, PAD = 10, TAB_W = 64, TAB_H = 16, TOP = 24, ROW_H = 20, FOOT = 14;

    private ShopStatePayload state;
    private Tab tab = Tab.BUY;
    private int scroll;
    /** 売る頁・強化の頁で、1回押して選んだ持ち物の枠(-1 = なし)。 */
    private int armed = -1;

    /** 直前の強化の結果(ShopStatePayload.RESULT_*。頁を変えるまで出す)。 */
    private int result;

    /** rate・stones は強化の頁だけ(rate -1 = 上限)。 */
    private record Row(ItemStack stack, long price, int index, float rate, int stones) {
        Row(ItemStack stack, long price, int index) {
            this(stack, price, index, 0F, 0);
        }
    }

    public ShopScreen(ShopStatePayload state) {
        super(Component.translatable("shop.mmmo." + state.shop()), W, H);
        this.state = state;
    }

    /** 状態が届いた時。開いていれば中身を更新し、無ければ開く。 */
    public static void show(ShopStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ShopScreen s && s.state.shop().equals(p.shop())) {
            s.state = p;
            s.armed = -1;
            s.result = p.result();
            s.rebuildWidgets();
        } else {
            mc.setScreen(new ShopScreen(p));
        }
    }

    private List<Tab> tabs() {
        List<Tab> out = new ArrayList<>();
        if (!state.buys().isEmpty()) out.add(Tab.BUY);
        if (state.canSell()) out.add(Tab.SELL);
        if (state.canIdentify()) out.add(Tab.IDENTIFY);
        if (state.repair() >= 0) out.add(Tab.REPAIR);
        return out;
    }

    @Override
    protected void init() {
        super.init();
        List<Tab> tabs = tabs();
        if (!tabs.contains(tab) && !tabs.isEmpty()) tab = tabs.get(0);
        // タブが多い店(鍛冶屋: 買う・売る・鑑定・修理・強化・カード・ジェム)は幅を詰めて枠に収める
        int tw = Math.min(TAB_W, (panel.w() - PAD * 2 - (tabs.size() - 1) * 4) / Math.max(1, tabs.size()));
        int x = panel.centerX() - (tabs.size() * tw + (tabs.size() - 1) * 4) / 2;
        for (Tab t : tabs) {
            MmmoButton b = addRenderableWidget(new MmmoButton(x, panel.y() + TOP, tw, TAB_H, Component.translatable("mmmo.shop." + t.name().toLowerCase()), () -> {
                tab = t;
                scroll = 0;
                armed = -1;
                result = ShopStatePayload.RESULT_NONE;
                rebuildWidgets();
            }));
            b.active = t != tab;
            x += tw + 4;
        }
        if (tab == Tab.REPAIR) {
            Rect b = body();
            MmmoButton fix = addRenderableWidget(new MmmoButton(b.centerX() - 60, b.y() + 40, 120, 18, Component.translatable("mmmo.shop.repair_all"),
                    () -> PacketDistributor.sendToServer(new ShopActionPayload(ShopActionPayload.REPAIR, 0))));
            fix.active = state.repair() > 0 && ClientWallet.get() >= state.repair();
        }
    }

    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 6;
        return new Rect(panel.x() + PAD, y, panel.w() - PAD * 2, panel.bottom() - PAD - FOOT - y);
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        if (tab == Tab.BUY) {
            for (int k = 0; k < state.buys().size(); k++) {
                ShopStatePayload.Buy b = state.buys().get(k);
                ResourceLocation id = ResourceLocation.tryParse(b.item());
                if (id == null || b.price() < 0) continue;
                out.add(new Row(com.mmmo.economy.ShopDef.goods(id, b.level(), b.skill(), b.target()), b.price(), k));
            }
        } else if (tab == Tab.IDENTIFY && minecraft != null && minecraft.player != null) {
            for (ShopStatePayload.Sell s : state.identifies()) {
                if (s.slot() < 0 || s.slot() >= minecraft.player.getInventory().items.size()) continue;
                ItemStack stack = minecraft.player.getInventory().items.get(s.slot());
                if (!stack.isEmpty()) out.add(new Row(stack, s.price(), s.slot()));
            }
        } else if (tab == Tab.SELL && minecraft != null && minecraft.player != null) {
            for (ShopStatePayload.Sell s : state.sells()) {
                if (s.slot() < 0 || s.slot() >= minecraft.player.getInventory().items.size()) continue;
                ItemStack stack = minecraft.player.getInventory().items.get(s.slot());
                if (!stack.isEmpty()) out.add(new Row(stack, s.price(), s.slot()));
            }
        }
        return out;
    }

    private static boolean plainGoods(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return com.mmmo.economy.ShopDef.Entry.plain(id) || com.mmmo.economy.ShopDef.Entry.material(id) || stack.getItem() instanceof com.mmmo.world.TravelScrollItem
                || stack.getItem() instanceof com.mmmo.craft.RecipeBookItem   // 製作のレシピ書(レベルを出さない)
                || stack.is(com.mmmo.economy.ShopDef.Entry.DECOR)               // 家具と建材
                || stack.getItem() instanceof com.mmmo.pouch.PouchItem;          // ポーチ(2026-12-07)
    }

    /** 行の左の文(arm = 1回押して選んだ行)。 */
    private Component label(Row row, boolean arm) {
        ItemStack s = row.stack();
        if (arm) return Component.translatable(tab == Tab.IDENTIFY ? "mmmo.shop.identify_confirm" : "mmmo.shop.sell_confirm");
        if (tab == Tab.BUY && s.is(com.mmmo.economy.ShopDef.Entry.DECOR) && s.getCount() > 1) return s.getHoverName().copy().append(" ×" + s.getCount());
        if (tab == Tab.BUY && s.is(net.minecraft.world.item.Items.ARROW)) return s.getHoverName().copy().append(" ×" + s.getCount());   // 矢の束(2026-11-22)
        if (plainGoods(s)) return s.getHoverName();
        if (com.mmmo.fishing.Tackle.is(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()))) return s.getHoverName();   // 釣具はレベルを出さない(2026-12-13)
        if (s.getItem() instanceof com.mmmo.craft.BrewItem) {
            // 買える薬はレベル無し、作った薬・料理はレベルを出す(2026-11-27)
            int lv = com.mmmo.craft.BrewItem.data(s).level();
            return lv <= com.mmmo.craft.BrewData.NO_LEVEL ? s.getHoverName() : s.getHoverName().copy().append("  ").append(Component.translatable("mmmo.hud.level", lv));
        }
        return s.getHoverName().copy().append("  ").append(Component.translatable("mmmo.hud.level", Gear.data(s).level()));
    }

    /** 行の右の文。 */
    private Component right(Row row) {
        return Component.translatable("mmmo.vel", row.price());
    }

    /** 行の右の文を明るく出すか(払えるか)。 */
    private boolean affordable(Row row) {
        if (tab == Tab.SELL) return true;
        if (tab == Tab.IDENTIFY) return ClientWallet.get() >= row.price();
        return ClientWallet.get() >= row.price();
    }

    private int visibleRows() {
        return Math.max(1, body().h() / ROW_H);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect b = body();
        Component money = Component.translatable("mmmo.vel", ClientWallet.get());
        g.drawString(font, money, b.right() - font.width(money), panel.bottom() - PAD - 8, UiTheme.TITLE, false);
        if (tab == Tab.REPAIR) {
            Component cost = state.repair() > 0 ? Component.translatable("mmmo.shop.repair_cost", state.repair()) : Component.translatable("mmmo.shop.repair_none");
            UiDraw.textCentered(g, font, cost, b.centerX(), b.y() + 16, UiTheme.TEXT);
            return;
        }
        List<Row> rows = rows();
        scroll = Math.max(0, Math.min(scroll, rows.size() - visibleRows()));
        if (rows.isEmpty()) UiDraw.textCentered(g, font, Component.translatable(tab == Tab.SELL ? "mmmo.shop.nothing_to_sell" : tab == Tab.IDENTIFY ? "mmmo.shop.nothing_to_identify" : "mmmo.shop.empty"), b.centerX(), b.y() + 16, UiTheme.TEXT_DIM);
        ItemStack hovered = ItemStack.EMPTY;
        for (int k = 0; k < visibleRows() && scroll + k < rows.size(); k++) {
            Row row = rows.get(scroll + k);
            Rect r = new Rect(b.x(), b.y() + k * ROW_H, b.w(), ROW_H - 2);
            boolean over = mouseX >= r.x() && mouseX < r.right() && mouseY >= r.y() && mouseY < r.bottom();
            UiDraw.inset(g, r);
            if (over) g.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, UiTheme.SHADE_LIGHT);
            g.renderItem(row.stack(), r.x() + 2, r.y() + 1);
            boolean arm = tab != Tab.BUY && armed == row.index();
            Component name = label(row, arm);
            g.drawString(font, name, r.x() + 22, r.y() + 5, arm ? UiTheme.TEXT_REPORT : UiTheme.TEXT, false);
            Component price = right(row);
            boolean afford = affordable(row);
            g.drawString(font, price, r.right() - 4 - font.width(price), r.y() + 5, afford ? UiTheme.TITLE : UiTheme.TEXT_DISABLED, false);
            if (over) hovered = row.stack();
        }
        if (rows.size() > visibleRows()) {
            Component page = Component.literal((scroll + 1) + "-" + Math.min(rows.size(), scroll + visibleRows()) + " / " + rows.size());
            g.drawString(font, page, b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        }
        if (!hovered.isEmpty() && !com.mmmo.client.fx.IdentifyReveal.active()) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || tab == Tab.REPAIR) return false;
        Rect b = body();
        if (mouseX < b.x() || mouseX >= b.right() || mouseY < b.y()) return false;
        int k = (int) ((mouseY - b.y()) / ROW_H);
        List<Row> rows = rows();
        if (k < 0 || k >= visibleRows() || scroll + k >= rows.size()) return false;
        Row row = rows.get(scroll + k);
        if (tab == Tab.BUY) {
            PacketDistributor.sendToServer(new ShopActionPayload(ShopActionPayload.BUY, row.index()));
        } else if (armed == row.index()) {
            PacketDistributor.sendToServer(new ShopActionPayload(tab == Tab.IDENTIFY ? ShopActionPayload.IDENTIFY : ShopActionPayload.SELL, row.index()));
            armed = -1;
        } else {
            armed = row.index();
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
        PacketDistributor.sendToServer(new ShopActionPayload(ShopActionPayload.CLOSE, 0));
        super.removed();
    }
}
