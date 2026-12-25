package com.mmmo.client.ui;

import com.mmmo.economy.trade.Trade;
import com.mmmo.economy.trade.TradeActionPayload;
import com.mmmo.economy.trade.TradeMenu;
import com.mmmo.economy.trade.TradeStatePayload;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 取引の画面(依頼者の指示 2026-11-15)。左 = 自分の出す物 9 枠と出すヴェル、右 = 相手の出す物とヴェル(見るだけ)、真ん中の下 = 確定、下 = 持ち物。
 * 両方が確定すると交換(判定はサーバー)。渡したヴェルの 1 割は税で引かれる。枠を持つので MmmoScreen でなく AbstractContainerScreen(見た目は UiDraw で揃える)。
 */
public class TradeScreen extends AbstractContainerScreen<TradeMenu> {

    private static final int PAD = 8, LABEL_Y = 6, MONEY_Y = 78, OFFER_Y = 94, STATUS_Y = 105, BTN_Y = 116, TAX_Y = 132, GRID_W = 54;

    private EditBox money;
    private MmmoButton ready;
    private TradeStatePayload state = new TradeStatePayload(0, 0, false, false, "");

    public TradeScreen(TradeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = TradeMenu.W;
        imageHeight = TradeMenu.H;
    }

    /** 状態が届いた。 */
    public static void state(TradeStatePayload p) {
        if (Minecraft.getInstance().screen instanceof TradeScreen s) {
            s.state = p;
            s.updateButton();
        }
    }

    @Override
    protected void init() {
        super.init();
        font = BookFont.gui(BookFont.TEXT);
        money = new EditBox(font, leftPos + PAD, topPos + MONEY_Y, GRID_W, 12, Component.translatable("mmmo.trade.money_hint"));
        money.setMaxLength(12);
        money.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        money.setHint(Component.literal("0").withColor(UiTheme.TEXT_DIM));
        MmmoScreen.ink(money);
        addRenderableWidget(money);
        addRenderableWidget(new MmmoButton(leftPos + PAD + GRID_W + 3, topPos + MONEY_Y - 1, 30, 14, Component.translatable("mmmo.trade.set_money"), this::sendMoney));
        ready = addRenderableWidget(new MmmoButton(leftPos + imageWidth / 2 - 40, topPos + BTN_Y, 80, 14, Component.translatable("mmmo.trade.ready"),
                () -> PacketDistributor.sendToServer(new TradeActionPayload(TradeActionPayload.READY, 0))));
        updateButton();
    }

    private void sendMoney() {
        long v = 0;
        try {
            v = money.getValue().isEmpty() ? 0 : Long.parseLong(money.getValue());
        } catch (NumberFormatException ignored) {
        }
        PacketDistributor.sendToServer(new TradeActionPayload(TradeActionPayload.MONEY, v));
        money.setFocused(false);
    }

    private void updateButton() {
        if (ready != null) ready.setMessage(Component.translatable(state.mineReady() ? "mmmo.trade.unready" : "mmmo.trade.ready"));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // ヴェルを打っている間は、インベントリのキー(E)で閉じない
        if (money.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                sendMoney();
                return true;
            }
            if (key != GLFW.GLFW_KEY_ESCAPE) return money.keyPressed(key, scan, mods) || money.canConsumeInput();
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        UiDraw.panel(g, new Rect(leftPos, topPos, imageWidth, imageHeight));
        UiDraw.inset(g, new Rect(leftPos + PAD, topPos + MONEY_Y - 1, GRID_W, 14));
        for (Slot s : menu.slots) UiDraw.inset(g, new Rect(leftPos + s.x - 1, topPos + s.y - 1, 18, 18));
        // 確定した側の枠を緑で囲む
        if (state.mineReady()) frame(g, TradeMenu.MINE_X, UiTheme.TEXT_DONE);
        if (state.theirsReady()) frame(g, TradeMenu.THEIRS_X, UiTheme.TEXT_DONE);
    }

    private void frame(GuiGraphics g, int x, int color) {
        int x0 = leftPos + x - 2, y0 = topPos + TradeMenu.GRID_Y - 2, x1 = x0 + GRID_W + 2, y1 = y0 + GRID_W + 2;
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0, x0 + 1, y1, color);
        g.fill(x1 - 1, y0, x1, y1, color);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, UiText.fit(font, Component.translatable("mmmo.trade.mine").getString(), GRID_W + 6), TradeMenu.MINE_X, LABEL_Y, UiTheme.TITLE, false);
        // 相手の名前は右へ寄せる(真ん中の空きまで使う)
        String partner = UiText.fit(font, menu.partner(), 86);
        g.drawString(font, partner, imageWidth - PAD - font.width(partner), LABEL_Y, UiTheme.TITLE, false);
        UiDraw.textCentered(g, font, Component.literal("⇄"), imageWidth / 2, TradeMenu.GRID_Y + 22, UiTheme.TEXT_DIM);
        // ヴェル
        g.drawString(font, UiText.fit(font, Component.translatable("mmmo.trade.offer_money", state.mine()).getString(), GRID_W + 30), TradeMenu.MINE_X, OFFER_Y, UiTheme.TEXT, false);
        g.drawString(font, UiText.fit(font, Component.translatable("mmmo.trade.offer_money", state.theirs()).getString(), imageWidth - TradeMenu.THEIRS_X - 6), TradeMenu.THEIRS_X, OFFER_Y, UiTheme.TEXT, false);
        // 確定
        g.drawString(font, Component.translatable(state.mineReady() ? "mmmo.trade.is_ready" : "mmmo.trade.not_ready"), TradeMenu.MINE_X, STATUS_Y, state.mineReady() ? UiTheme.TEXT_DONE : UiTheme.TEXT_DIM, false);
        g.drawString(font, Component.translatable(state.theirsReady() ? "mmmo.trade.is_ready" : "mmmo.trade.not_ready"), TradeMenu.THEIRS_X, STATUS_Y, state.theirsReady() ? UiTheme.TEXT_DONE : UiTheme.TEXT_DIM, false);
        // 税。前の確定が外れた訳があれば、そちらを赤で(2026-11-26)
        Component foot = state.problem().isEmpty() ? Component.translatable("mmmo.trade.tax", Math.round(Trade.TAX * 100)) : Component.translatable(state.problem());
        UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, foot.getString(), imageWidth - 2 * PAD)),
                imageWidth / 2, TAX_Y, state.problem().isEmpty() ? UiTheme.TEXT_DIM : UiTheme.TITLE);
    }
}
