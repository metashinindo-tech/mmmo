package com.mmmo.client.ui.hud;

import com.mmmo.casino.WinTier;
import com.mmmo.client.casino.CasinoFx;
import com.mmmo.ui.UiLayout;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * カジノの自分の大当たり以上(依頼者の指示 2026-11-26「射幸心を煽るように」): 画面の縁が光り、照準の上に大きな字(超大当たりは虹色で揺れる)、
 * 照準の下に払い戻しの数え上げ。出す・数える長さは client/casino/CasinoFx。
 */
public final class CasinoWinHud implements HudElement {

    /** 縁の光の太さ(画素)と段の数。 */
    private static final int EDGE = 18, EDGE_STEPS = 6;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        int tier = CasinoFx.bannerTier();
        if (tier < WinTier.BIG) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float age = CasinoFx.bannerAge(partial);
        int len = CasinoFx.bannerTicks();
        boolean jackpot = tier >= WinTier.JACKPOT;
        int w = g.guiWidth(), h = g.guiHeight();
        // 消える前の 15 tick で薄くなる
        float fade = Mth.clamp((len - age) / 15F, 0F, 1F);
        // 縁の光(金色。超大当たりは色が巡る)が脈打つ
        float pulse = 0.55F + 0.45F * Mth.sin(age * 0.5F);
        int rgb = jackpot ? hue(age * 0.02F) : 0xFFC838;
        for (int i = 0; i < EDGE_STEPS; i++) {
            int a = (int) (110 * fade * pulse * (EDGE_STEPS - i) / EDGE_STEPS);
            int c = a << 24 | rgb, t = EDGE * i / EDGE_STEPS, t2 = EDGE * (i + 1) / EDGE_STEPS;
            g.fill(0, t, w, t2, c);
            g.fill(0, h - t2, w, h - t, c);
            g.fill(t, t2, t2, h - t2, c);
            g.fill(w - t2, t2, w - t, h - t2, c);
        }
        Font font = mc.font;
        // 題の字: 大きく跳ねて出る
        Component title = Component.translatable(jackpot ? "mmmo.casino.fx.jackpot" : "mmmo.casino.fx.big");
        float settle = jackpot ? 3.4F : 2.6F;
        float scale = age < 6 ? settle * (1.8F - 0.8F * age / 6F) : settle * (1F + 0.04F * Mth.sin(age * 0.35F));
        int alpha = Math.max(8, (int) (255 * fade)) << 24;
        g.pose().pushPose();
        g.pose().translate(w / 2F, UiLayout.casinoBannerTitleY(h), 0);
        if (jackpot) g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(3F * Mth.sin(age * 0.25F)));
        g.pose().scale(scale, scale, 1F);
        String s = title.getString();
        int x = -font.width(s) / 2;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            int color = jackpot ? hue(age * 0.04F + i * 0.09F) : (((int) age / 3 + i) % 2 == 0 ? 0xFFE060 : 0xFFF4C0);
            float hop = jackpot ? 1.5F * Mth.sin(age * 0.5F + i * 0.8F) : 0F;
            outlined(g, font, ch, x, (int) (-4 + hop), alpha | color, alpha | 0x4A1E00);
            x += font.width(ch);
            i += Character.charCount(cp);
        }
        g.pose().popPose();
        // 払い戻しの数え上げ
        Component count = Component.translatable(CasinoFx.bannerBalls() ? "mmmo.casino.fx.balls" : "mmmo.casino.fx.coins", String.format("%,d", CasinoFx.bannerCount(partial)));
        g.pose().pushPose();
        g.pose().translate(w / 2F, UiLayout.casinoBannerCountY(h), 0);
        g.pose().scale(1.6F, 1.6F, 1F);
        outlined(g, font, count.getString(), -font.width(count) / 2, -4, alpha | 0xFFFFFF, alpha | 0x4A1E00);
        g.pose().popPose();
    }

    private static void outlined(GuiGraphics g, Font font, String s, int x, int y, int color, int outline) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) g.drawString(font, s, x + dx, y + dy, outline, false);
        g.drawString(font, s, x, y, color, false);
    }

    /** 色相 t(0〜1 で一周)の鮮やかな色(RGB)。 */
    private static int hue(float t) {
        return Mth.hsvToRgb(t - (float) Math.floor(t), 0.75F, 1F) & 0xFFFFFF;
    }
}
