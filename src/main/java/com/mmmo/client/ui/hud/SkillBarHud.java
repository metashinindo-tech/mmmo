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
 * スキルの枠(1〜4 と必殺技)。破いた紙の札に印を貼る(依頼者の選び 2026-12-24「は 切り貼りの色紙」)。スキル発動のキーで出す選択中の枠は朱の縁、必殺技の枠は山吹。キーは右下の朱の小さな紙。
 * クールタイムは上から影が引いていき、残りの秒を出す。必殺ゲージはホットバーの台の溝(HotbarFrameHud)、満ちると必殺技の枠が光る。
 */
public final class SkillBarHud implements HudElement {

    private static final int ICON = 16;
    private static final float CHARGE_SCALE = 0.75F;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null) return;
        SkillStatePayload st = ClientSkillState.get();
        UiLayout.SkillBar bar = UiLayout.skillBar(g.guiWidth(), g.guiHeight(),
                mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT && !mc.player.getOffhandItem().isEmpty() ? UiLayout.OFFHAND_W : 0);
        boolean full = st.gauge() >= SkillRunner.GAUGE_MAX;
        net.minecraft.client.gui.Font small = com.mmmo.client.ui.BookFont.gui(com.mmmo.client.ui.BookFont.SMALL);
        for (int i = 0; i < bar.slots().size() && i < st.skills().size(); i++) {
            Rect s = bar.slots().get(i);
            String id = st.skills().get(i);
            boolean selected = i == com.mmmo.client.input.SkillSelect.selected() && !id.isEmpty();
            if (selected) g.blitSprite(UiSprites.CARD_RING, s.x() - 3, s.y() - 3, s.w() + 7, s.h() + 7);
            g.blitSprite(i == SkillRunner.ULTIMATE_SLOT ? UiSprites.CARD_MUSTARD : UiSprites.CARD, s.x() - 1, s.y() - 1, s.w() + 3, s.h() + 3);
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
            String key = com.mmmo.client.ui.UiText.fit(small, SkillKeys.KEYS[i].getTranslatedKeyMessage().getString(), s.w() - 2);
            int kw = Math.max(7, small.width(key) + 3);
            g.fill(s.right() + 1 - kw, s.bottom() - 7, s.right() + 1, s.bottom() + 1, UiTheme.TITLE);
            com.mmmo.client.ui.BookFont.light(g, small, key, s.right() + 1 - kw + (kw - small.width(key)) / 2F, s.bottom() - 6, UiTheme.ON_DARK);
        }
    }
}
