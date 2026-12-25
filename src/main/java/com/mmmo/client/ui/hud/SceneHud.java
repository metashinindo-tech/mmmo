package com.mmmo.client.ui.hud;

import com.mmmo.client.fx.SceneFx;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.quest.SceneViewPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** 依頼の場面の棒(残りの時間・連れている人の体力・調べている割合)。画面の上の真ん中に、墨の紙 1 枚で出す。ボスの帯がある時はその下。 */
public final class SceneHud implements HudElement {

    private static final int W = 132, H = 22, TOP = 5, LOW = 20 * 10;
    private static final int TEAL = 0xFF4FA898, RED = 0xFFD8432F, GOLD = 0xFFE0A93A;

    /** 出している棒の高さ(進捗の知らせが下へよける)。 */
    static int height() {
        return SceneFx.views().stream().anyMatch(v -> v.bar() != SceneViewPayload.NONE) ? H + 2 : 0;
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        SceneViewPayload v = SceneFx.views().stream().filter(x -> x.bar() != SceneViewPayload.NONE).findFirst().orElse(null);
        if (v == null || mc.level == null) return;
        float ratio = v.ratio();
        int color = TEAL;
        Component text;
        switch (v.bar()) {
            case SceneViewPayload.TIME -> {
                float left = Math.max(0F, v.until() - mc.level.getGameTime() - delta.getGameTimeDeltaPartialTick(false));
                ratio = v.total() <= 0 ? 0F : left / v.total();
                boolean low = left < LOW;
                color = low ? RED : GOLD;
                text = Component.translatable("mmmo.scene.bar.time", Mth.ceil(left / 20F));
            }
            case SceneViewPayload.HEALTH -> {
                if (ratio < 0.35F) color = RED;
                text = Component.translatable("mmmo.scene.bar.health", Component.translatable("quest.mmmo." + v.quest() + ".who"));
            }
            default -> {
                color = GOLD;
                text = Component.translatable("mmmo.scene.bar.work");
            }
        }
        // 場面ごとの言い方があれば、それを使う(洞窟の仕掛け。%s = 残りの秒)
        String own = "quest.mmmo." + v.quest() + ".bar." + (v.bar() == SceneViewPayload.TIME ? "time" : v.bar() == SceneViewPayload.HEALTH ? "health" : "work");
        if (net.minecraft.client.resources.language.I18n.exists("quest.mmmo." + v.quest() + ".goods")) text = Component.translatable("mmmo.scene.bar.goods", Component.translatable("quest.mmmo." + v.quest() + ".goods"), Math.round(ratio * 5));
        else if (net.minecraft.client.resources.language.I18n.exists(own)) text = Component.translatable(own, Mth.ceil(Math.max(0F, v.until() - mc.level.getGameTime()) / 20F));
        int x = (g.guiWidth() - W) / 2, y = TOP + ToastHud.bosses(mc) * BossBarHud.STEP;
        g.blitSprite(UiSprites.READ_GROUND, x, y, W, H);
        Font f = PaperTag.text();
        String s = com.mmmo.client.ui.UiText.fit(f, text.getString(), W - 12);
        g.drawString(f, s, x + (W - f.width(s)) / 2, y + 4, color == RED ? 0xFFFFB3A0 : UiTheme.ON_DARK, false);
        float x0 = x + 7, x1 = x + W - 7, y0 = y + 14, step = 1.2F;
        UiDraw.block(g, x0, y0, x1, y0 + 4, 0x66000000);
        ratio = Mth.clamp(ratio, 0F, 1F);
        if (ratio > 0F) UiDraw.ripped(g, x0, x0 + Math.max(2F, (x1 - x0) * ratio), y0, 4F, step, 3F, 11, ratio >= 1F, false, color, FastColor.ARGB32.lerp(0.5F, color, 0xFFFFFFFF));
    }
}
