package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 砦の破壊モードの間、画面の上の真ん中に札を出す(world/FortBuild。キーで戻ることも書く)。 */
public final class BuildModeHud implements HudElement {

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || !com.mmmo.world.FortBuild.active(mc.player)) return;
        Component t = Component.translatable("mmmo.hud.fort_build", com.mmmo.client.input.FortBuildKey.TOGGLE.getTranslatedKeyMessage());
        int w = mc.font.width(t) + 12, x = (g.guiWidth() - w) / 2, y = 24;
        g.fill(x, y, x + w, y + 13, 0xC0281808);
        g.fill(x, y, x + w, y + 1, 0xFFE0A040);
        g.fill(x, y + 12, x + w, y + 13, 0xFFE0A040);
        UiDraw.hudTextCentered(g, mc.font, t, g.guiWidth() / 2, y + 3, UiTheme.HUD_TITLE);
    }
}
