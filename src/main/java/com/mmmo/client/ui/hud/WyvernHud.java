package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiTheme;
import com.mmmo.mount.WyvernEntity;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 騎乗用のワイバーンに乗っている間の枠(馬と同じ所。UiLayout.mount): 名前と状態(飛行中・疲れている)、スタミナの帯。 */
public class WyvernHud implements HudElement {

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof WyvernEntity w)) return;
        Rect r = UiLayout.mount(g.guiWidth(), g.guiHeight());
        Component right = w.tired() ? Component.translatable("mmmo.hud.mount_tired") : w.flying() ? Component.translatable("mmmo.hud.wyvern_flying") : Component.empty();
        PaperTag.ride(g, r, Component.translatable("mmmo.hud.wyvern").getString(), right.getString(), w.tired() ? MountHud.TIRED : UiTheme.TEXT_DIM,
                new String[] {Component.translatable("mmmo.hud.mount_stamina").getString()}, new float[] {(float) (w.stamina() / w.staminaMax())},
                new int[] {w.tired() ? MountHud.TIRED : MountHud.STAMINA});
    }
}
