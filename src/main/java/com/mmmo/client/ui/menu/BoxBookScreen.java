package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.loot.BoxStack;
import com.mmmo.loot.BoxStackPayload;
import com.mmmo.loot.InventorySortPayload;
import com.mmmo.ui.BoxLayout;
import com.mmmo.ui.UiLayout.Rect;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 箱の画面(倉庫・銀行・ポーチ・宝箱など、バニラのチェストの型の全部。依頼者の選び 2026-12-24)。持ち物の画面(InventoryBookScreen)と同じ紙で、箱と持ち物を左右に並べる。
 * 中の枠はバニラの ChestMenu のまま、置き場所だけ変える(この画面だけの枠なので戻さない)。寸法は ui/BoxLayout。
 */
public final class BoxBookScreen extends AbstractContainerScreen<ChestMenu> {

    private final BoxLayout layout;

    private BoxBookScreen(ChestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.layout = new BoxLayout(BoxStack.boxSlots(menu) / 9);
        this.imageWidth = BoxLayout.W;
        this.imageHeight = layout.height();
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
    static final class Opener {
        @SubscribeEvent
        static void onOpen(ScreenEvent.Opening event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.getNewScreen() == null || event.getNewScreen().getClass() != ContainerScreen.class || !ClientConfig.CUSTOM_HUD.get() || mc.player == null
                    || mc.getWindow().getGuiScaledWidth() < BoxLayout.MIN_SCREEN_W) return;
            ContainerScreen old = (ContainerScreen) event.getNewScreen();
            if (BoxStack.isBox(old.getMenu())) event.setNewScreen(new BoxBookScreen(old.getMenu(), mc.player.getInventory(), old.getTitle()));
        }
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < menu.slots.size(); i++) InventoryBookScreen.place(menu.slots.get(i), layout.slot(i));
        Component stack = Component.translatable("mmmo.box.stack"), sort = Component.translatable("mmmo.inventory.sort");
        Font f = BookFont.gui(BookFont.TEXT);
        int w = f.width(stack) + 14;
        MmmoButton b = new MmmoButton(leftPos + layout.box().right() - w - 8, topPos + 1, w, 15, stack, () -> PacketDistributor.sendToServer(BoxStackPayload.INSTANCE));
        b.setTooltip(Tooltip.create(Component.translatable("mmmo.box.stack_hint")));
        addRenderableWidget(b);
        w = f.width(sort) + 14;
        addRenderableWidget(new MmmoButton(leftPos + layout.bag().right() - w - 8, topPos + 1, w, 15, sort, () -> PacketDistributor.sendToServer(InventorySortPayload.INSTANCE)));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        InventoryBookScreen.paper(g, UiSprites.PANEL, layout.box());
        InventoryBookScreen.paper(g, UiSprites.PANEL, layout.bag());
        InventoryBookScreen.paper(g, UiSprites.READ_GROUND, layout.note());
        head(g, layout.box(), title, UiSprites.TITLE_BAR, 92);
        head(g, layout.bag(), Component.translatable("mmmo.inventory.title"), UiSprites.TAB_SELECTED, 92);
        for (int i = 0; i < menu.slots.size(); i++) InventoryBookScreen.cell(g, layout.slot(i));
        Rect r = layout.note();
        if (hoveredSlot != null && hoveredSlot.hasItem()) InventoryBookScreen.itemNote(g, r, hoveredSlot.getItem(), Component.translatable("mmmo.inventory.hint_item"));
        else {
            Font small = BookFont.gui(6.4F);
            List<FormattedCharSequence> hint = UiText.split(small, Component.translatable("mmmo.box.hint"), r.w() - 20);
            for (int i = 0; i < Math.min(3, hint.size()); i++) g.drawString(small, hint.get(i), r.x() + 10, r.y() + 9 + i * 10, 0xFFB9A98C, false);
        }
        g.pose().popPose();
    }

    /** 紙の上の縁に貼る見出し。 */
    private static void head(GuiGraphics g, Rect r, Component text, net.minecraft.resources.ResourceLocation paper, int max) {
        Font f = BookFont.gui(BookFont.TEXT);
        String s = UiText.fit(f, text.getString(), max - 16);
        int w = f.width(s) + 22;
        g.blitSprite(paper, r.x() + 8, 0, w, 16);
        BookFont.light(g, f, s, r.x() + 19, 4, UiTheme.ON_DARK);
    }

    /** 押した後のボタンに枠の色(選ばれた時の朱)が残らないように、選びを外す。 */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean done = super.mouseReleased(mouseX, mouseY, button);
        setFocused(null);
        return done;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        for (Rect r : List.of(layout.box(), layout.bag(), layout.note()))
            if (mouseX >= left + r.x() && mouseX < left + r.right() && mouseY >= top + r.y() - 8 && mouseY < top + r.bottom()) return false;
        return true;
    }
}
