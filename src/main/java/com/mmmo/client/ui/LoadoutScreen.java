package com.mmmo.client.ui;

import com.mmmo.house.LoadoutActionPayload;
import com.mmmo.house.LoadoutStatePayload;
import com.mmmo.house.Loadouts;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 装備の組み替え台の画面(依頼者の決定 2026-11-16)。3 組を縦に並べ、各組の武器・防具 4・装飾品の絵と「着替える」。
 * 押すと今の装備とその組が入れ替わる(判定はサーバー house/Loadouts)。絵に乗せると物の説明。
 */
public class LoadoutScreen extends MmmoScreen {

    private static final int W = 300, H = 170, PAD = 10, ROW_H = 44, ICON = 18, BTN_W = 64;

    private LoadoutStatePayload state;

    public LoadoutScreen(LoadoutStatePayload state) {
        super(Component.translatable("block.mmmo.loadout_stand"), W, H);
        this.state = state;
    }

    /** 中身が届いた(開いていれば入れ替え、閉じていれば開く)。 */
    public static void show(LoadoutStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof LoadoutScreen s) s.state = p;
        else mc.setScreen(new LoadoutScreen(p));
    }

    private Rect row(int s) {
        return new Rect(panel.x() + PAD, panel.y() + PAD + 16 + s * ROW_H, panel.w() - PAD * 2, ROW_H - 4);
    }

    @Override
    protected void init() {
        super.init();
        for (int s = 0; s < Loadouts.SETS; s++) {
            Rect r = row(s);
            int set = s;
            addRenderableWidget(new MmmoButton(r.right() - BTN_W - 4, r.y() + (r.h() - 16) / 2, BTN_W, 16, Component.translatable("mmmo.loadout.swap"),
                    () -> PacketDistributor.sendToServer(new LoadoutActionPayload(state.pos(), set))));
        }
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiDraw.textCentered(g, font, title, panel.centerX(), panel.y() + PAD, UiTheme.TITLE);
        ItemStack hover = ItemStack.EMPTY;
        for (int s = 0; s < Loadouts.SETS; s++) {
            Rect r = row(s);
            UiDraw.inset(g, r);
            g.drawString(font, Component.translatable("mmmo.loadout.set", s + 1), r.x() + 4, r.y() + 3, UiTheme.TITLE, false);
            int x = r.x() + 4, y = r.y() + 14;
            int shown = 0;
            for (int k = 0; k < Loadouts.SET_SIZE; k++) {
                ItemStack it = state.items().get(s * Loadouts.SET_SIZE + k);
                boolean slot = k < 1 + Loadouts.ARMOR;   // 武器と防具は空でも枠を出す
                if (!slot && it.isEmpty()) continue;
                if (x + ICON > r.right() - BTN_W - 8) break;
                g.fill(x, y, x + ICON - 2, y + ICON - 2, 0x30000000);
                if (!it.isEmpty()) {
                    g.renderItem(it, x, y);
                    if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) hover = it;
                }
                x += ICON;
                shown++;
                if (k == 0 || k == Loadouts.ARMOR) x += 4;   // 武器・防具・装飾品の間を少し空ける
            }
            if (shown == 1 + Loadouts.ARMOR && state.items().subList(s * Loadouts.SET_SIZE, (s + 1) * Loadouts.SET_SIZE).stream().allMatch(ItemStack::isEmpty))
                g.drawString(font, UiText.fit(font, Component.translatable("mmmo.loadout.empty").getString(), Math.max(0, r.right() - BTN_W - 12 - x)), x + 4, y + 4, UiTheme.TEXT_DIM, false);
        }
        UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.loadout.hint").getString(), panel.w() - PAD * 2)),
                panel.centerX(), panel.bottom() - PAD - 8, UiTheme.TEXT_DIM);
        if (!hover.isEmpty()) g.renderTooltip(font, hover, mouseX, mouseY);
    }
}
