package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.mount.MountEntity;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 馬に乗っている間の枠(左下。UiLayout.mount): 名前とレベル(疲れていればレベルの所に「疲れている」)、スタミナの帯、跳ぶ力の帯。
 * バニラの跳ぶ力の帯と乗り物の体力は、この馬に乗っている間は出さない(Hud.REPLACED_ON_MOUNT)。
 */
public class MountHud implements HudElement {

    private static final int STAMINA = 0xFF6CCB5F, STAMINA_TIRED = 0xFFE0A030, JUMP = 0xFF7AB8F0, TRACK = 0xFF2A2A30;
    private static final int TEXT_Y = 3, STAMINA_Y = 13, STAMINA_H = 3, JUMP_Y = 18, JUMP_H = 2, PAD = 4;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof MountEntity m)) return;
        Rect r = UiLayout.mount(g.guiWidth(), g.guiHeight());
        g.fill(r.x(), r.y(), r.right(), r.bottom(), UiTheme.SHADE);
        int inner = r.w() - 2 * PAD;
        Component tired = Component.translatable("mmmo.hud.mount_tired");
        Component who = m.mountName().isEmpty() ? Component.translatable("mmmo.mount.coat." + m.coat()) : Component.literal(m.mountName());
        // 右に「疲れている」か「Lv」(いつも全部見せる)、左に名前(入らなければ「…」。★は狭いので馬の画面とツールチップで見せる)
        Component right = m.tired() ? tired : Component.translatable("mmmo.hud.mount_level", m.mountLevel());
        int rightW = mc.font.width(right);
        String name = who.getString();
        g.drawString(mc.font, UiText.fit(mc.font, name, Math.max(1, inner - rightW - PAD)), r.x() + PAD, r.y() + TEXT_Y, UiTheme.HUD_TEXT);
        g.drawString(mc.font, right, r.right() - PAD - rightW, r.y() + TEXT_Y, m.tired() ? STAMINA_TIRED : UiTheme.HUD_TEXT);
        bar(g, r.x() + PAD, r.y() + STAMINA_Y, inner, STAMINA_H, (float) (m.stamina() / Math.max(1, m.staminaMax())), m.tired() ? STAMINA_TIRED : STAMINA);
        bar(g, r.x() + PAD, r.y() + JUMP_Y, inner, JUMP_H, mc.player.getJumpRidingScale(), JUMP);
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, float ratio, int color) {
        g.fill(x, y, x + w, y + h, TRACK);
        int f = Math.round(w * Math.max(0F, Math.min(1F, ratio)));
        if (f > 0) g.fill(x, y, x + f, y + h, color);
    }
}
