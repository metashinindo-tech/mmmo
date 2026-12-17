package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.mount.WyvernEntity;
import com.mmmo.mount.WyvernRules;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 騎乗用のワイバーンに乗っている間の枠(馬と同じ所。UiLayout.mount): 名前と状態(飛行中・疲れている)、スタミナの帯。 */
public class WyvernHud implements HudElement {

    private static final int STAMINA = 0xFF6CCB5F, STAMINA_TIRED = 0xFFE0A030, TRACK = 0xFF2A2A30;
    private static final int TEXT_Y = 3, STAMINA_Y = 14, STAMINA_H = 4, PAD = 4;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof WyvernEntity w)) return;
        Rect r = UiLayout.mount(g.guiWidth(), g.guiHeight());
        g.fill(r.x(), r.y(), r.right(), r.bottom(), UiTheme.SHADE);
        int inner = r.w() - 2 * PAD;
        Component right = w.tired() ? Component.translatable("mmmo.hud.mount_tired") : w.flying() ? Component.translatable("mmmo.hud.wyvern_flying") : Component.empty();
        int rightW = mc.font.width(right);
        g.drawString(mc.font, UiText.fit(mc.font, Component.translatable("mmmo.hud.wyvern").getString(), Math.max(1, inner - rightW - PAD)), r.x() + PAD, r.y() + TEXT_Y, UiTheme.HUD_TEXT);
        g.drawString(mc.font, right, r.right() - PAD - rightW, r.y() + TEXT_Y, w.tired() ? STAMINA_TIRED : UiTheme.HUD_TEXT);
        int x = r.x() + PAD, y = r.y() + STAMINA_Y, color = w.tired() ? STAMINA_TIRED : STAMINA;
        g.fill(x, y, x + inner, y + STAMINA_H, TRACK);
        int f = (int) Math.round(inner * Math.max(0, Math.min(1, w.stamina() / w.staminaMax())));
        if (f > 0) g.fill(x, y, x + f, y + STAMINA_H, color);
    }
}
