package com.mmmo.client.ui.hud;

import com.mmmo.casino.SlotShow;
import com.mmmo.client.fx.SlotReels;
import com.mmmo.ui.UiLayout;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 自分が回したスロットの演出を画面にも出す(依頼者の指示 2026-11-27「演出豪華に射幸心を煽る」。脚本は casino/SlotShow、時刻は client/fx/SlotReels)。
 * - フリーズ: 画面が暗く落ちて止まる → 明ける瞬間に白い閃光。
 * - 変動の始まりの予告(赤から): 画面の縁が予告の色で光る。
 * - 発展(スーパー・王): 大きな字が帯に乗って跳ねる。
 * - カットイン: 色の帯が右から走り込み、字を叩きつけて左へ抜ける。
 * 字の高さは大当たりの字(CasinoWinHud)と同じ所(時刻が重ならない。上の配当の表にかからない)。
 */
public final class SlotFxHud implements HudElement {

    private static final int EDGE = 16, EDGE_STEPS = 5, BAND_H = 26, DEVELOP_TICKS = 26, FLASH_TICKS = 7;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        float age = SlotReels.mineAge(delta.getGameTimeDeltaPartialTick(false));
        if (age < 0) return;
        int show = SlotReels.mineShow(), w = g.guiWidth(), h = g.guiHeight();
        int pre = SlotShow.pre(show);
        // フリーズ: 暗転(明ける前は瞬く)→ 閃光
        if (pre > 0 && age < pre) {
            float dark = Mth.clamp(age / 6F, 0F, 1F) * 0.8F;
            if (pre - age < 6 && (int) age % 2 == 0) dark *= 0.4F;
            g.fill(0, 0, w, h, (int) (255 * dark) << 24);
            return;
        }
        if (pre > 0 && age < pre + FLASH_TICKS) g.fill(0, 0, w, h, (int) (230 * (1F - (age - pre) / FLASH_TICKS)) << 24 | 0xFFFFFF);
        // 変動の始まりの予告(赤から): 縁が光る
        int notice = SlotShow.notice(show);
        float na = age - pre;
        if (notice >= SlotShow.RED && na >= 0 && na < SlotReels.NOTICE_TICKS) edge(g, w, h, SlotReels.tierColor(notice, age) & 0xFFFFFF, 1F - na / SlotReels.NOTICE_TICKS);
        if (!SlotReels.mineReach()) return;
        Font font = mc.font;
        int second = SlotReels.mineSecond(), third = SlotReels.mineThird(), dev = SlotShow.develop(show);
        int y = UiLayout.casinoBannerTitleY(h);
        // 発展: 帯と大きな字
        float da = age - (second + SlotReels.DEVELOP_AT);
        if (dev >= SlotShow.SUPER && da >= 0 && da < DEVELOP_TICKS) {
            float fade = Mth.clamp((DEVELOP_TICKS - da) / 6F, 0F, 1F);
            int band = dev >= SlotShow.KING ? hue(age * 0.05F) : 0xC02020;
            g.fill(0, y - BAND_H / 2, w, y + BAND_H / 2, (int) (170 * fade) << 24 | band);
            if (dev >= SlotShow.KING) edge(g, w, h, hue(age * 0.04F), fade);
            float scale = da < 5 ? 4.2F - 0.36F * da : 2.4F + 0.08F * Mth.sin(da * 0.8F);
            text(g, font, Component.translatable(dev >= SlotShow.KING ? "mmmo.casino.fx.reach_king" : "mmmo.casino.fx.reach_strong"), w / 2F, y, scale,
                    (int) (255 * fade) << 24 | (dev >= SlotShow.KING ? hue(age * 0.08F) : 0xFFE060), age);
            return;
        }
        // カットイン: 帯が右から走り込み、字を叩きつけて、左へ抜ける
        int cut = SlotShow.cutin(show);
        float ca = age - (third - SlotReels.CUT_LEAD);
        if (cut > SlotShow.NONE && ca >= 0 && ca < SlotReels.CUT_TICKS) {
            float in = Mth.clamp(ca / 4F, 0F, 1F), out = Mth.clamp((ca - (SlotReels.CUT_TICKS - 4)) / 4F, 0F, 1F);
            int x0 = (int) (w * (1F - in) - w * out), x1 = x0 + w;
            int color = SlotReels.tierColor(cut, age) & 0xFFFFFF;
            g.fill(Math.max(0, x0), y - BAND_H / 2, Math.min(w, x1), y + BAND_H / 2, 0xC8000000 | color);
            g.fill(Math.max(0, x0), y - BAND_H / 2 - 2, Math.min(w, x1), y - BAND_H / 2, 0xFFFFFFFF);
            g.fill(Math.max(0, x0), y + BAND_H / 2, Math.min(w, x1), y + BAND_H / 2 + 2, 0xFFFFFFFF);
            if (cut >= SlotShow.GOLD) edge(g, w, h, color, 1F - out);
            float scale = ca < 4 ? 4.6F - 0.5F * ca : 2.6F;
            text(g, font, Component.translatable("mmmo.casino.fx.cutin." + cut), x0 + w / 2F, y, scale, 0xFFFFFFFF, age);
        }
    }

    /** 画面の縁の光(色 rgb、強さ 0〜1)。 */
    private static void edge(GuiGraphics g, int w, int h, int rgb, float strength) {
        for (int i = 0; i < EDGE_STEPS; i++) {
            int a = (int) (130 * strength * (EDGE_STEPS - i) / EDGE_STEPS);
            int c = a << 24 | rgb, t = EDGE * i / EDGE_STEPS, t2 = EDGE * (i + 1) / EDGE_STEPS;
            g.fill(0, t, w, t2, c);
            g.fill(0, h - t2, w, h - t, c);
            g.fill(t, t2, t2, h - t2, c);
            g.fill(w - t2, t2, w - t, h - t2, c);
        }
    }

    /** 真ん中 (x, y) に縁取りの大きな字。 */
    private static void text(GuiGraphics g, Font font, Component text, float x, float y, float scale, int argb, float age) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-4F + 1.5F * Mth.sin(age * 0.4F)));
        g.pose().scale(scale, scale, 1F);
        String s = text.getString();
        int sx = -font.width(s) / 2, a = argb & 0xFF000000;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g.drawString(font, s, sx + dx, -4 + dy, a | 0x2A0000, false);
        g.drawString(font, s, sx, -4, argb, false);
        g.pose().popPose();
    }

    private static int hue(float t) {
        return Mth.hsvToRgb(t - (float) Math.floor(t), 0.8F, 1F) & 0xFFFFFF;
    }
}
