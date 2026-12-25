package com.mmmo.client.ui;

import com.mmmo.client.ClientWallet;
import com.mmmo.economy.BankActionPayload;
import com.mmmo.economy.BankStatePayload;
import com.mmmo.ui.MaterialList;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 銀行の画面(依頼者の指示 2026-11-15)。倉庫の頁を開く・頁を買う、素材倉庫(買う・全部預ける・取り出す・並べ替え・効き目で絞る・名前で探す)。
 * 中身はサーバーから届いた状態(BankStatePayload)を映すだけで、押すと合図(BankActionPayload)を送る。判定はサーバー(economy/Bank)。
 */
public class BankScreen extends MmmoScreen {

    public enum Tab { STORAGE, MATS }

    private static final int W = 300, H = 224, PAD = 10, TAB_W = 90, TAB_H = 16, TOP = 24, ROW_H = 20, FOOT = 14, TOOLS_H = 18;

    private BankStatePayload state;
    private Tab tab = Tab.STORAGE;
    private int scroll;
    private String query = "";
    private MaterialList.Sort sort = MaterialList.Sort.NAME;
    private String filter = "";
    private EditBox search;

    public BankScreen(BankStatePayload state) {
        super(Component.translatable("mmmo.bank.title"), W, H);
        this.state = state;
    }

    /** 状態が届いた時。開いていれば中身を更新し、無ければ開く。 */
    public static void show(BankStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BankScreen s) {
            s.state = p;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new BankScreen(p));
        }
    }

    private static void send(int kind, int index, String item, int tier) {
        PacketDistributor.sendToServer(new BankActionPayload(kind, index, item, tier));
    }

    @Override
    protected void init() {
        super.init();
        int x = panel.centerX() - (TAB_W * Tab.values().length + 4 * (Tab.values().length - 1)) / 2;
        for (Tab t : Tab.values()) {
            MmmoButton b = addRenderableWidget(new MmmoButton(x, panel.y() + TOP, TAB_W, TAB_H, Component.translatable("mmmo.bank.tab." + t.name().toLowerCase()), () -> {
                tab = t;
                scroll = 0;
                rebuildWidgets();
            }));
            b.style(MmmoButton.Style.TAB).selected(t == tab).active = t != tab;
            x += TAB_W + 4;
        }
        // 交易場は交易場の係から開く(依頼者の決定 2026-11-20: 銀行員からは開けない)
        Rect b = body();
        if (tab == Tab.STORAGE) {
            int bw = 84, bh = 18, gap = 6;
            for (int k = 0; k < state.pages(); k++) {
                int col = k % 3, row = k / 3;
                int page = k;
                addRenderableWidget(new MmmoButton(b.x() + col * (bw + gap), b.y() + 4 + row * (bh + gap), bw, bh, Component.translatable("mmmo.bank.page", k + 1),
                        () -> send(BankActionPayload.OPEN_PAGE, page, "", 0)));
            }
            if (state.pagePrice() >= 0) {
                MmmoButton buy = addRenderableWidget(new MmmoButton(b.centerX() - 80, b.bottom() - 22, 160, 18, Component.translatable("mmmo.bank.buy_page", state.pages() + 1, state.pagePrice()),
                        () -> send(BankActionPayload.BUY_PAGE, 0, "", 0)));
                buy.active = ClientWallet.get() >= state.pagePrice();
            }
            return;
        }
        if (!state.matOwned()) {
            MmmoButton buy = addRenderableWidget(new MmmoButton(b.centerX() - 80, b.y() + 52, 160, 18, Component.translatable("mmmo.bank.buy_mats", state.matPrice()),
                    () -> send(BankActionPayload.BUY_MATS, 0, "", 0)));
            buy.active = ClientWallet.get() >= state.matPrice();
            return;
        }
        // 道具の行: 名前で探す・並べ替え・効き目で絞る・全部預ける
        int y = b.y();
        search = addRenderableWidget(new EditBox(font, b.x(), y + 1, 92, 16, Component.translatable("mmmo.bank.search")));
        search.setMaxLength(24);
        search.setValue(query);
        search.setHint(Component.translatable("mmmo.bank.search"));
        search.setResponder(s -> {
            query = s;
            scroll = 0;
        });
        addRenderableWidget(new MmmoButton(b.x() + 96, y, 56, 18, Component.translatable("mmmo.bank.sort." + sort.name().toLowerCase()), () -> {
            sort = MaterialList.Sort.values()[(sort.ordinal() + 1) % MaterialList.Sort.values().length];
            rebuildWidgets();
        }));
        addRenderableWidget(new MmmoButton(b.x() + 156, y, 64, 18, Component.literal(UiText.fit(font, filterName(filter).getString(), 58)), () -> {
            List<String> fs = MaterialList.filters(rows());
            int i = fs.indexOf(filter);
            filter = fs.get((i + 1) % fs.size());
            scroll = 0;
            rebuildWidgets();
        }));
        addRenderableWidget(new MmmoButton(b.right() - 56, y, 56, 18, Component.translatable("mmmo.bank.deposit_all"), () -> send(BankActionPayload.DEPOSIT_ALL, 0, "", 0)));
    }

    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 6;
        return new Rect(panel.x() + PAD, y, panel.w() - PAD * 2, panel.bottom() - PAD - FOOT - y);
    }

    private Rect list() {
        Rect b = body();
        return new Rect(b.x(), b.y() + TOOLS_H + 4, b.w(), b.h() - TOOLS_H - 4);
    }

    private static Item itemOf(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? Items.BARRIER : BuiltInRegistries.ITEM.get(rl);
    }

    private List<MaterialList.Row> rows() {
        List<MaterialList.Row> out = new ArrayList<>();
        for (BankStatePayload.Mat m : state.mats())
            out.add(new MaterialList.Row(m.item(), m.tier(), m.count(), m.role(), m.effect(), new ItemStack(itemOf(m.item())).getHoverName().getString()));
        return out;
    }

    /** 絞り込みの鍵の名前。 */
    private static Component filterName(String f) {
        if (f.isEmpty()) return Component.translatable("mmmo.bank.filter_all");
        if (f.startsWith("role:")) return Component.translatable("craft.mmmo.role." + f.substring(5));
        return effectName(f.substring(7));
    }

    private static Component effectName(String effect) {
        if (effect.startsWith("affix:")) return Component.translatable("affixname.mmmo." + effect.substring(6));
        if (effect.startsWith("buff:")) return Component.translatable("craft.mmmo.buff." + effect.substring(5));
        return Component.empty();
    }

    private int visibleRows() {
        return Math.max(1, list().h() / ROW_H);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect b = body();
        Component money = Component.translatable("mmmo.vel", ClientWallet.get());
        g.drawString(font, money, b.right() - font.width(money), panel.bottom() - PAD - 8, UiTheme.TITLE, false);
        if (tab == Tab.STORAGE) {
            Component note = Component.translatable("mmmo.bank.pages", state.pages(), 1 + com.mmmo.economy.StoragePages.MAX);
            g.drawString(font, note, b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
            return;
        }
        if (!state.matOwned()) {
            for (int k = 0; k < 2; k++)
                UiDraw.textCentered(g, font, Component.translatable("mmmo.bank.mats_about" + k), b.centerX(), b.y() + 12 + k * 12, UiTheme.TEXT);
            return;
        }
        List<MaterialList.Row> rows = MaterialList.view(rows(), query, filter, sort);
        Rect l = list();
        scroll = Math.max(0, Math.min(scroll, rows.size() - visibleRows()));
        if (rows.isEmpty()) UiDraw.textCentered(g, font, Component.translatable(state.mats().isEmpty() ? "mmmo.bank.mats_empty" : "mmmo.bank.mats_none"), l.centerX(), l.y() + 16, UiTheme.TEXT_DIM);
        ItemStack hovered = ItemStack.EMPTY;
        for (int k = 0; k < visibleRows() && scroll + k < rows.size(); k++) {
            MaterialList.Row row = rows.get(scroll + k);
            Rect r = new Rect(l.x(), l.y() + k * ROW_H, l.w(), ROW_H - 2);
            boolean over = mouseX >= r.x() && mouseX < r.right() && mouseY >= r.y() && mouseY < r.bottom();
            UiDraw.inset(g, r);
            if (over) g.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, UiTheme.HOVER);
            ItemStack icon = com.mmmo.craft.Crafting.withTier(new ItemStack(itemOf(row.item())), row.tier());
            g.renderItem(icon, r.x() + 2, r.y() + 1);
            Component count = Component.translatable("mmmo.bank.count", row.count());
            Component eff = row.effect().isEmpty() ? Component.translatable("craft.mmmo.role." + row.role()) : effectName(row.effect());
            int right = r.right() - 4 - font.width(count);
            String stars = "★".repeat(Math.max(1, row.tier()));
            int effW = Math.min(80, font.width(eff));
            int nameW = right - 8 - effW - (r.x() + 22) - font.width(stars) - 4;
            g.drawString(font, UiText.fit(font, row.name(), Math.max(20, nameW)), r.x() + 22, r.y() + 5, UiTheme.TEXT, false);
            g.drawString(font, stars, r.x() + 22 + Math.max(20, nameW) + 4, r.y() + 5, UiTheme.TITLE, false);
            g.drawString(font, UiText.fit(font, eff.getString(), effW), right - 8 - effW, r.y() + 5, UiTheme.TEXT_DIM, false);
            g.drawString(font, count, right, r.y() + 5, UiTheme.TITLE, false);
            if (over) hovered = icon;
        }
        if (rows.size() > visibleRows()) {
            Component page = Component.literal((scroll + 1) + "-" + Math.min(rows.size(), scroll + visibleRows()) + " / " + rows.size());
            g.drawString(font, page, b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        } else {
            g.drawString(font, Component.translatable("mmmo.bank.take_hint"), b.x(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM, false);
        }
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || tab != Tab.MATS || !state.matOwned()) return false;
        Rect l = list();
        if (mouseX < l.x() || mouseX >= l.right() || mouseY < l.y()) return false;
        int k = (int) ((mouseY - l.y()) / ROW_H);
        List<MaterialList.Row> rows = MaterialList.view(rows(), query, filter, sort);
        if (k < 0 || k >= visibleRows() || scroll + k >= rows.size()) return false;
        MaterialList.Row row = rows.get(scroll + k);
        send(BankActionPayload.WITHDRAW, hasShiftDown() ? 1 : 64, row.item(), row.tier());
        play(com.mmmo.core.registry.ModSounds.UI_CLICK.get());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 探す欄に打っている間は、E などで閉じない
        if (search != null && search.isFocused() && keyCode != 256) return search.keyPressed(keyCode, scanCode, modifiers) || true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
