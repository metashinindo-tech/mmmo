package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientParty;
import com.mmmo.client.input.MenuKeys;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 戦闘不能の間の案内(画面の中央の上寄り): 「戦闘不能」、蘇生を待てる残りの秒、町へ帰還する方法。 */
public class DownedHud implements HudElement {

    private static final int BACK = 0x90000000, RED = 0xFFE04838;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        int ticks = ClientParty.selfDownedTicks();
        if (ticks < 0) return;
        Rect r = UiLayout.downed(g.guiWidth(), g.guiHeight());
        g.fill(r.x(), r.y(), r.right(), r.bottom(), BACK);
        g.drawCenteredString(mc.font, Component.translatable("mmmo.hud.downed"), r.centerX(), r.y() + 4, RED);
        g.drawCenteredString(mc.font, Component.translatable("mmmo.hud.downed_wait", (ticks + 19) / 20), r.centerX(), r.y() + 16, UiTheme.HUD_TEXT);
        g.drawCenteredString(mc.font, Component.translatable("mmmo.hud.downed_hint", MenuKeys.PARTY.getTranslatedKeyMessage()), r.centerX(), r.y() + 28, UiTheme.HUD_TEXT_DIM);
    }
}
