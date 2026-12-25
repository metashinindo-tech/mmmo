package com.mmmo.client.ui;

import com.mmmo.client.ClientWallet;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopStatePayload;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 店の画面(依頼者の選び 2026-12-24「は 切り貼りの色紙」)。左に店の名前、右に頁の切替・所持金・品の札(3〜5 列)、下に選んだ品の説明と決めるボタン。
 * 店の人は景色の中に見えているので、後ろは暗くしない(HUD は隠す: Hud.quiet)。
 * 中身はサーバーから届いた状態(ShopStatePayload)を映すだけで、押すと合図(ShopActionPayload)を送る。判定はサーバー。
 * 札を押すと選び、下のボタンか、同じ札をもう一度押すと決める(買う・売る・鑑定。押し間違いの備え)。修理: 持っている装備を全部直す。
 */
public class ShopScreen extends MmmoScreen {

    public enum Tab { BUY, SELL, IDENTIFY, REPAIR }   // カードの頁と強化の頁(2026-11-20・21)・ジェムの頁(2026-11-28)は無くした(依頼者の指示)

    private static final int EDGE = UiLayout.SHOP_EDGE;

    private ShopStatePayload state;
    private Tab tab = Tab.BUY;
    private int scroll;
    /** 選んだ札(買う = 品の番号、売る・鑑定 = 持ち物の枠)。-1 = まだ選んでいない(先頭を見せる)。 */
    private int picked = -1;

    private record Row(ItemStack stack, long price, int index) {}

    public ShopScreen(ShopStatePayload state) {
        super(Component.translatable("shop.mmmo." + state.shop()), 300, 220);
        this.state = state;
    }

    /** 状態が届いた時。開いていれば中身を更新し、無ければ開く。 */
    public static void show(ShopStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ShopScreen s && s.state.shop().equals(p.shop())) {
            s.state = p;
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

    /** 札の並び(寸法は純関数 UiLayout.shop)。 */
    private UiLayout.ShopGrid grid() {
        return UiLayout.shop(this.width, this.height);
    }

    private Rect body() {
        return grid().body();
    }

    private Rect info() {
        return grid().info();
    }

    private int cols() {
        return grid().cols();
    }

    private int visibleRows() {
        return grid().rows();
    }

    @Override
    protected void init() {
        super.init();
        panel = new Rect(EDGE, EDGE, this.width - EDGE * 2, this.height - EDGE * 2);
        List<Tab> tabs = tabs();
        if (!tabs.contains(tab) && !tabs.isEmpty()) tab = tabs.get(0);
        Rect b = body();
        int x = b.x();
        for (Tab t : tabs) {
            Component name = Component.translatable("mmmo.shop." + t.name().toLowerCase());
            int w = Math.max(36, font.width(name) + 14);
            addRenderableWidget(new MmmoButton(x, EDGE, w, UiLayout.SHOP_TOP, name, () -> {
                if (tab == t) return;
                tab = t;
                scroll = 0;
                picked = -1;
                rebuildWidgets();
            }).style(MmmoButton.Style.TAB).selected(t == tab));
            x += w + 4;
        }
        if (tab == Tab.REPAIR) {
            MmmoButton fix = addRenderableWidget(new MmmoButton(b.centerX() - 60, b.y() + 44, 120, 20, Component.translatable("mmmo.shop.repair_all"),
                    () -> PacketDistributor.sendToServer(new ShopActionPayload(ShopActionPayload.REPAIR, 0))).style(MmmoButton.Style.FIRST));
            fix.active = state.repair() > 0 && ClientWallet.get() >= state.repair();
            return;
        }
        Row row = pick(rows());
        if (row == null) return;
        Rect n = info();
        Component text = Component.translatable("mmmo.shop." + tab.name().toLowerCase());
        addRenderableWidget(new MmmoButton(n.right() - BUY_W - 8, n.bottom() - 27, BUY_W, 19, text, () -> decide(pick(rows()))).style(MmmoButton.Style.FIRST)).active = affordable(row);
    }

    private static final int BUY_W = 50;

    /** 選んでいる品(まだなら先頭。品が無ければ null)。 */
    @org.jetbrains.annotations.Nullable
    private Row pick(List<Row> rows) {
        for (Row r : rows) if (r.index() == picked) return r;
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 買う・売る・鑑定する。 */
    private void decide(@org.jetbrains.annotations.Nullable Row row) {
        if (row == null || !affordable(row)) return;
        PacketDistributor.sendToServer(new ShopActionPayload(tab == Tab.BUY ? ShopActionPayload.BUY : tab == Tab.IDENTIFY ? ShopActionPayload.IDENTIFY : ShopActionPayload.SELL, row.index()));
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

    /** 札に出すレベル(出さない物は 0)。 */
    private static int level(ItemStack s) {
        if (s.is(com.mmmo.economy.ShopDef.Entry.DECOR) || s.is(net.minecraft.world.item.Items.ARROW) || plainGoods(s)) return 0;
        if (com.mmmo.fishing.Tackle.is(BuiltInRegistries.ITEM.getKey(s.getItem()))) return 0;   // 釣具はレベルを出さない(2026-12-13)
        // 買える薬はレベル無し、作った薬・料理はレベルを出す(2026-11-27)
        if (s.getItem() instanceof com.mmmo.craft.BrewItem) return Math.max(0, com.mmmo.craft.BrewItem.data(s).level() <= com.mmmo.craft.BrewData.NO_LEVEL ? 0 : com.mmmo.craft.BrewItem.data(s).level());
        return Gear.data(s).level();
    }

    /** 札の紙の色: 書(スキルとパッシブ)は青緑、巻物やカードなどの小物は山吹、装備・薬・食べ物・ほかは生成り。払えない物は色あせ。 */
    private ResourceLocation paper(Row row) {
        if (!affordable(row)) return UiSprites.CARD_FADED;
        String id = BuiltInRegistries.ITEM.getKey(row.stack().getItem()).getPath();
        return id.endsWith("_book") ? UiSprites.CARD_TEAL : id.endsWith("_scroll") || id.endsWith("_pack") ? UiSprites.CARD_MUSTARD : UiSprites.CARD;
    }

    /** 払えるか(売る物はいつも)。 */
    private boolean affordable(Row row) {
        if (tab == Tab.SELL) return true;
        return ClientWallet.get() >= row.price();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 店の人と店の中をそのまま見せる
    }

    @Override
    protected void drawFrame(GuiGraphics g) {
        // 左上: 店の名前
        Font f = BookFont.gui(NAME);
        String name = UiText.fit(f, title.getString(), UiLayout.SHOP_NAME_W - 28);
        int w = Math.max(90, f.width(name) + 28);
        g.blitSprite(UiSprites.TITLE_BAR, EDGE, EDGE - 2, w, 26);
        BookFont.light(g, f, name, EDGE + (w - f.width(name)) / 2F, EDGE + 5, UiTheme.ON_DARK);
        // その下: 所持金
        String money = Component.translatable("mmmo.vel", String.format("%,d", ClientWallet.get())).getString();
        int mw = font.width(money) + 18;
        g.blitSprite(UiSprites.STRIP, EDGE + 4, EDGE + 28, mw, 16);
        BookFont.light(g, font, money, EDGE + 13, EDGE + 32, UiTheme.ON_DARK);
    }

    /** 店の名前の字の大きさ。 */
    private static final float NAME = 13F;

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect b = body();
        List<Row> rows = tab == Tab.REPAIR ? List.of() : rows();
        if (rows.isEmpty()) {
            Component text = tab == Tab.REPAIR ? state.repair() > 0 ? Component.translatable("mmmo.shop.repair_cost", state.repair()) : Component.translatable("mmmo.shop.repair_none")
                    : Component.translatable(tab == Tab.SELL ? "mmmo.shop.nothing_to_sell" : tab == Tab.IDENTIFY ? "mmmo.shop.nothing_to_identify" : "mmmo.shop.empty");
            List<FormattedCharSequence> lines = UiText.split(font, text, b.w() - 24);
            g.blitSprite(UiSprites.PANEL, b.x(), b.y(), b.w(), tab == Tab.REPAIR ? 76 : 24 + lines.size() * 12);
            for (int k = 0; k < lines.size(); k++) g.drawString(font, lines.get(k), b.centerX() - font.width(lines.get(k)) / 2, b.y() + 12 + k * 12, UiTheme.TEXT, false);
            return;
        }
        int cols = cols(), all = (rows.size() + cols - 1) / cols;
        scroll = Math.max(0, Math.min(scroll, all - visibleRows()));
        Row sel = pick(rows);
        Font small = BookFont.gui(BookFont.SMALL);
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = scroll * cols; i < rows.size() && i < (scroll + visibleRows()) * cols; i++) {
            Row row = rows.get(i);
            Rect r = card(i);
            boolean over = r.has(mouseX, mouseY);
            if (row == sel || over) g.blitSprite(row == sel ? UiSprites.CARD_RING : UiSprites.CARD_MUSTARD, r.x() - 3, r.y() - 3, r.w() + 6, r.h() + 6);
            ResourceLocation paper = paper(row);
            g.blitSprite(paper, r.x(), r.y(), r.w(), r.h());
            boolean dark = paper == UiSprites.CARD_TEAL;
            icon(g, row.stack(), r.centerX() - 12, r.y() + 4, 1.5F);
            // 名前(2 行まで)、下に左 = レベルか個数、右 = 値段
            List<FormattedCharSequence> name = UiText.clamp(small, Component.literal(row.stack().getHoverName().getString()), r.w() - 6, 2);
            for (int k = 0; k < name.size(); k++) text(g, small, name.get(k), r.centerX() - small.width(name.get(k)) / 2, r.y() + (name.size() == 1 ? 34 : 30 + k * 8), dark);
            int lv = level(row.stack());
            String left = lv > 0 ? "Lv " + lv : row.stack().getCount() > 1 ? "×" + row.stack().getCount() : "", price = String.format("%,d", row.price());
            text(g, small, FormattedCharSequence.forward(left, net.minecraft.network.chat.Style.EMPTY), r.x() + 4, r.y() + 49, dark);
            if (dark) BookFont.light(g, font, price, r.right() - 4 - font.width(price), r.y() + 48, 0xFFFFD98A);
            else g.drawString(font, price, r.right() - 4 - font.width(price), r.y() + 48, affordable(row) ? UiTheme.TITLE : UiTheme.BUTTON_TEXT_DISABLED, false);
            if (over) hovered = row.stack();
        }
        // 一覧の位置(右の細い棒)
        if (all > visibleRows()) {
            int h = b.h(), len = Math.max(12, h * visibleRows() / all), y = b.y() + (h - len) * scroll / Math.max(1, all - visibleRows());
            g.fill(b.right() + 5, b.y(), b.right() + 8, b.bottom(), 0x902A2030);
            g.fill(b.right() + 5, y, b.right() + 8, y + len, 0xFFECDCB4);
        }
        if (sel != null) info(g, sel);
        if (!hovered.isEmpty() && !com.mmmo.client.fx.IdentifyReveal.active()) g.renderTooltip(minecraft.font, hovered, mouseX, mouseY);
    }

    /** i 番目の札の場所。 */
    private Rect card(int i) {
        return grid().card(i - scroll * cols());
    }

    private static void text(GuiGraphics g, Font f, FormattedCharSequence t, int x, int y, boolean dark) {
        if (dark) {
            StringBuilder s = new StringBuilder();
            t.accept((at, style, cp) -> {
                s.appendCodePoint(cp);
                return true;
            });
            BookFont.light(g, f, s.toString(), x, y, UiTheme.ON_DARK);
        } else {
            g.drawString(f, t, x, y, UiTheme.TEXT, false);
        }
    }

    private static void icon(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** 下: 選んだ品の名前と説明(吹き出しの 2 行目から)。 */
    private void info(GuiGraphics g, Row row) {
        Rect n = info();
        g.blitSprite(UiSprites.PANEL, n.x(), n.y(), n.w(), n.h());
        icon(g, row.stack(), n.x() + 9, n.y() + 9, 2F);
        int x = n.x() + 48, w = n.right() - BUY_W - 14 - x;
        Font head = BookFont.gui(10F), small = BookFont.gui(BookFont.SMALL + 0.5F);
        g.drawString(head, UiText.fit(head, row.stack().getHoverName().getString(), n.right() - 10 - x), x, n.y() + 8, UiTheme.TEXT, false);
        StringBuilder text = new StringBuilder();
        List<Component> lines = row.stack().getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(minecraft.level), minecraft.player, net.minecraft.world.item.TooltipFlag.NORMAL);
        for (int k = 1; k < lines.size(); k++) {
            String line = lines.get(k).getString().strip();
            if (!line.isEmpty()) text.append(text.isEmpty() ? "" : "  ").append(line);
        }
        int y = n.y() + 21;
        if (w < 40) return;   // とても狭い画面では、説明は吹き出しだけ
        for (FormattedCharSequence line : UiText.clamp(small, Component.literal(text.toString()), w, 3)) {
            g.drawString(small, line, x, y, UiTheme.TEXT_DIM, false);
            y += 9;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || tab == Tab.REPAIR) return false;
        List<Row> rows = rows();
        for (int i = scroll * cols(); i < rows.size() && i < (scroll + visibleRows()) * cols(); i++) {
            if (!card(i).has(mouseX, mouseY)) continue;
            play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
            if (rows.get(i).index() == picked) decide(rows.get(i));
            picked = rows.get(i).index();
            rebuildWidgets();
            return true;
        }
        return false;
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
