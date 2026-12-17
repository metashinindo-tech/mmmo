package com.mmmo.client.ui.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** HUD の部品1つ。位置は UiLayout の純関数から引く(GUI 倍率で崩れないことをテストできるようにする)。 */
public interface HudElement {

    void render(GuiGraphics g, Minecraft mc, DeltaTracker delta);
}
