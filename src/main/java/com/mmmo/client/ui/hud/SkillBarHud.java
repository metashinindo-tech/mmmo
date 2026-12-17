package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientSkillState;
import com.mmmo.client.input.SkillKeys;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.SkillStatePayload;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * スキルの枠(1〜4 と必殺技)。木の台に羊皮紙の枠、スキル発動のキーで出す選択中の枠は金の縁と紫、必殺技の枠は金の縁(ホットバーと揃える。依頼者の指示 2026-11-24。絵は tools/gen_hud.py)。
 * クールタイムは上から影が引いていき、残りの秒を出す。必殺ゲージはホットバーの台の溝(HotbarFrameHud)、満ちると必殺技の枠が光る。
 */
public final class SkillBarHud implements HudElement {

    private static final int ICON = 16;
    private static final float KEY_SCALE = 0.6F, CHARGE_SCALE = 0.75F;
    private static final net.minecraft.resources.ResourceLocation PLATE = com.mmmo.Mmmo.id("hud_plate"), SLOT = com.mmmo.Mmmo.id("hud_slot"),
            SLOT_SELECTED = com.mmmo.Mmmo.id("hud_slot_selected"), SLOT_ULT = com.mmmo.Mmmo.id("hud_slot_ult");

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null) return;
        SkillStatePayload st = ClientSkillState.get();
        UiLayout.SkillBar bar = UiLayout.skillBar(g.guiWidth(), g.guiHeight());
        boolean full = st.gauge() >= SkillRunner.GAUGE_MAX;
        Rect plate = bar.bounds();
        g.blitSprite(PLATE, plate.x(), plate.y(), plate.w(), plate.h());
        for (int i = 0; i < bar.slots().size() && i < st.skills().size(); i++) {
            Rect s = bar.slots().get(i);
            String id = st.skills().get(i);
            boolean selected = i == com.mmmo.client.input.SkillSelect.selected() && !id.isEmpty();
            g.blitSprite(selected ? SLOT_SELECTED : i == SkillRunner.ULTIMATE_SLOT ? SLOT_ULT : SLOT, s.x(), s.y(), s.w(), s.h());
            int ix = s.x() + (s.w() - ICON) / 2, iy = s.y() + (s.h() - ICON) / 2;
            if (!id.isEmpty()) g.blit(UiSprites.skillIcon(id), ix, iy, 0, 0, ICON, ICON, ICON, ICON);
            int left = ClientSkillState.cooldownLeft(i), total = i < st.total().size() ? st.total().get(i) : 0;
            // Q の枠 = デザリアの決まり破り: 溜まった分だけ下から明るくなる
            // デザリアを止めている間(2026-12-08)は、B の枠 = 職の奥義。奥義のゲージで明るくなる
            boolean des = com.mmmo.desaria.Desarias.ON;
            float ug = des ? st.breakGauge() / com.mmmo.desaria.Breaks.GAUGE_MAX : st.gauge() / SkillRunner.GAUGE_MAX;
            boolean breakFull = ug >= 1F;
            if (i == SkillRunner.ULTIMATE_SLOT && !breakFull && !id.isEmpty())
                g.fill(ix, iy, ix + ICON, iy + Mth.ceil(ICON * (1F - ug)), UiTheme.SHADE);
            if (left > 0 && total > 0) {
                int h = Mth.ceil(ICON * Math.min(1F, (float) left / total));
                g.fill(ix, iy + ICON - h, ix + ICON, iy + ICON, UiTheme.SHADE);
                UiDraw.hudTextCentered(g, mc.font, Component.literal(String.valueOf((left + 19) / 20)), s.centerX(), s.centerY() - 4, UiTheme.HUD_TEXT);
            }
            if ((i == SkillRunner.ULTIMATE_SLOT ? breakFull : des && i == SkillRunner.JOB_ULTIMATE_SLOT && full) && !id.isEmpty()) {   // スキル 1 は必殺技に変わっている
                float t = (mc.player.tickCount + delta.getGameTimeDeltaPartialTick(false)) / 6F;
                int a = (int) (140 + 115 * Math.sin(t));
                g.renderOutline(s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, (a << 24) | UiTheme.ULT);
            }
            // 溜めのあるスキル(狩人の罠): 溜まった数を右上に(2026-11-25)
            int charges = i < st.charges().size() ? st.charges().get(i) : -1;
            if (charges >= 0 && !id.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(s.right() - 2, s.y() + 2, 0F);
                g.pose().scale(CHARGE_SCALE, CHARGE_SCALE, 1F);
                String n = String.valueOf(charges);
                g.drawString(mc.font, n, -mc.font.width(n), 0, charges > 0 ? UiTheme.HUD_TEXT : UiTheme.HUD_TEXT_DIM, true);
                g.pose().popPose();
            }
            g.pose().pushPose();
            g.pose().translate(s.right() - 1, s.bottom() - 5, 0F);
            g.pose().scale(KEY_SCALE, KEY_SCALE, 1F);
            Component key = SkillKeys.KEYS[i].getTranslatedKeyMessage();
            g.drawString(mc.font, key, -mc.font.width(key), 0, UiTheme.HUD_TEXT_DIM, true);
            g.pose().popPose();
        }
    }
}
