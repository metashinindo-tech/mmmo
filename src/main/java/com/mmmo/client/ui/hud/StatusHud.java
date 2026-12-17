package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

/** 状態異常と効果の印(経験値の下。バニラの右上の効果の表示を置き換える)。害のある物を先に、残りの秒を下に出す。 */
public final class StatusHud implements HudElement {

    /** 残りがこの tick を切ったら点滅させる。 */
    private static final int BLINK_TICKS = 60;
    private static final float LABEL_SCALE = 0.75F;
    private static final net.minecraft.resources.ResourceLocation FRAME = com.mmmo.Mmmo.id("hud_status");

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null) return;
        List<MobEffectInstance> list = new ArrayList<>();
        for (MobEffectInstance e : mc.player.getActiveEffects()) if (e.showIcon()) list.add(e);
        list.sort((a, b) -> Boolean.compare(a.getEffect().value().isBeneficial(), b.getEffect().value().isBeneficial()));
        int i = 0;
        for (MobEffectInstance e : list) {
            Rect r = UiLayout.statusIcon(g.guiWidth(), g.guiHeight(), i++);
            boolean blink = !e.isInfiniteDuration() && e.getDuration() < BLINK_TICKS && (e.getDuration() / 5) % 2 == 0;
            g.blitSprite(FRAME, r.x(), r.y(), r.w(), r.h());   // 木の縁の暗い枠(2026-11-24「写真のように」。tools/gen_hud.py)
            TextureAtlasSprite sprite = mc.getMobEffectTextures().get(e.getEffect());
            if (blink) g.setColor(1F, 1F, 1F, 0.45F);
            g.blit(r.x() + 2, r.y() + 2, 0, r.w() - 4, r.h() - 4, sprite);
            g.setColor(1F, 1F, 1F, 1F);
            if (e.getAmplifier() > 0) UiDraw.hudText(g, mc.font, Component.literal(String.valueOf(e.getAmplifier() + 1)), r.right() - 6, r.y() + 1, UiTheme.HUD_TEXT);
            if (!e.isInfiniteDuration()) {
                int s = (e.getDuration() + 19) / 20;
                Component label = Component.literal(s >= 60 ? (s / 60) + "m" : String.valueOf(s));
                g.pose().pushPose();
                g.pose().translate(r.centerX(), r.bottom() + 1, 0F);
                g.pose().scale(LABEL_SCALE, LABEL_SCALE, 1F);
                UiDraw.hudTextCentered(g, mc.font, label, 0, 0, e.getEffect().value().isBeneficial() ? UiTheme.HUD_TEXT : 0xFFFF9080);
                g.pose().popPose();
            }
        }
    }
}
