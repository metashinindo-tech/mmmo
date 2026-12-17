package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * ボスの戦いの案内(依頼者の指示 2026-12-08「戦闘は初見でもわかりやすいように案内して」。mob/BossGuidePayload)。
 * 画面の左の真ん中より上に、左に色の帯のある暗い札: 見出し(何が来るか)と、どうすればいいかの文(最大 BODY_LINES 行)。
 * 横から滑り込み、SHOW_TICKS 出して消える。重なった時は順に 1 つずつ。
 */
public final class BossGuideHud implements HudElement {

    public static final int SHOW_TICKS = 140, FADE_TICKS = 8, MAX_QUEUE = 4, WIDTH = 196, BODY_LINES = 4, PAD = 6;
    private static final int STRIPE = 0xFFFF8A3C, BG = 0xC0101014, EDGE = 0x60F0D88C;

    private static final Deque<String> QUEUE = new ArrayDeque<>();
    @Nullable
    private static String current;
    private static long startedAt = -1;

    /** 案内を足す(同じ物が待っていれば足さない)。 */
    public static void push(String id) {
        if (id.equals(current) || QUEUE.contains(id)) return;
        if (QUEUE.size() >= MAX_QUEUE) QUEUE.pollFirst();
        QUEUE.addLast(id);
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (current == null || now - startedAt >= SHOW_TICKS || now < startedAt) {
            current = QUEUE.pollFirst();
            if (current == null) return;
            startedAt = now;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 0.7F, 0.8F));
        }
        float t = now - startedAt + delta.getGameTimeDeltaPartialTick(false);
        float a = Mth.clamp(Math.min(t, SHOW_TICKS - t) / FADE_TICKS, 0F, 1F);
        if (a <= 0.02F) return;
        Component title = Component.translatable("mmmo.guide." + current);
        List<FormattedCharSequence> body = UiText.clamp(mc.font, Component.translatable("mmmo.guide." + current + ".body"), WIDTH - PAD * 2 - 4, BODY_LINES);
        int h = PAD + 11 + body.size() * 10 + PAD;
        int x = 6 - (int) ((1F - a) * 30), y = g.guiHeight() / 4;
        int alpha = (int) (a * 255);
        g.fill(x, y, x + WIDTH, y + h, scale(BG, a));
        g.fill(x, y, x + 3, y + h, scale(STRIPE, a));
        g.fill(x + 3, y, x + WIDTH, y + 1, scale(EDGE, a));
        g.fill(x + 3, y + h - 1, x + WIDTH, y + h, scale(EDGE, a));
        int ta = Math.max(8, alpha) << 24;
        UiDraw.hudText(g, mc.font, title, x + PAD + 2, y + PAD, ta | (UiTheme.HUD_TITLE & 0xFFFFFF));
        for (int i = 0; i < body.size(); i++) g.drawString(mc.font, body.get(i), x + PAD + 2, y + PAD + 12 + i * 10, ta | (UiTheme.HUD_TEXT & 0xFFFFFF), true);
    }

    private static int scale(int argb, float a) {
        int al = (int) (((argb >>> 24) & 0xFF) * a);
        return (al << 24) | (argb & 0xFFFFFF);
    }
}
