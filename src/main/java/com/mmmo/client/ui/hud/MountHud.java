package com.mmmo.client.ui.hud;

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

    /** スタミナ(疲れていると赤)と、跳ぶ力の棒の色。 */
    static final int STAMINA = 0xFF4D8A3A, TIRED = 0xFFB8372A, JUMP = 0xFF2F6F73;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof MountEntity m)) return;
        Rect r = UiLayout.mount(g.guiWidth(), g.guiHeight());
        Component who = m.mountName().isEmpty() ? Component.translatable("mmmo.mount.coat." + m.coat()) : Component.literal(m.mountName());
        // 右に「疲れている」か「Lv」。★は狭いので馬の画面とツールチップで見せる
        Component right = m.tired() ? Component.translatable("mmmo.hud.mount_tired") : Component.translatable("mmmo.hud.mount_level", m.mountLevel());
        PaperTag.ride(g, r, who.getString(), right.getString(), m.tired() ? TIRED : UiTheme.TEXT_DIM,
                new String[] {Component.translatable("mmmo.hud.mount_stamina").getString(), Component.translatable("mmmo.hud.mount_jump").getString()},
                new float[] {(float) (m.stamina() / Math.max(1, m.staminaMax())), mc.player.getJumpRidingScale()}, new int[] {m.tired() ? TIRED : STAMINA, JUMP});
    }
}
