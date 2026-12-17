package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/** 知らせ(画面の上の方の中央に、見出しと一言。依頼を受けた・満たした・終えた、レベルが上がった)。順に 1 つずつ出す。 */
public final class BannerHud implements HudElement {

    /** 1 つを出す長さと、出入りのなめらかさ(tick)。 */
    public static final int SHOW_TICKS = 70, FADE_TICKS = 8, MAX_QUEUE = 6;
    private static final float TITLE_SCALE = 1.5F;

    private record Banner(Component title, Component sub, int color) {}

    private static final Deque<Banner> QUEUE = new ArrayDeque<>();
    @Nullable
    private static Banner current;
    private static long startedAt = -1;

    /** 知らせを足す(音は出す時に鳴らす)。 */
    public static void push(Component title, Component sub, int color, @Nullable SoundEvent sound) {
        if (QUEUE.size() >= MAX_QUEUE) QUEUE.pollFirst();
        QUEUE.addLast(new Banner(title, sub, color));
        if (sound != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F));
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (current == null || now - startedAt >= SHOW_TICKS || now < startedAt) {
            current = QUEUE.pollFirst();
            startedAt = now;
            if (current == null) return;
        }
        float t = now - startedAt + delta.getGameTimeDeltaPartialTick(false);
        float a = Mth.clamp(Math.min(t, SHOW_TICKS - t) / FADE_TICKS, 0F, 1F);
        if (a <= 0.02F) return;
        int alpha = Math.max(8, (int) (a * 255)) << 24;
        int cx = g.guiWidth() / 2, y = g.guiHeight() / 4;
        int w = Math.max(mc.font.width(current.title()) * (int) Math.ceil(TITLE_SCALE), mc.font.width(current.sub())) + 24;
        g.fill(cx - w / 2, y - 6, cx + w / 2, y + 30, (int) (a * 0x90) << 24);
        g.fill(cx - w / 2, y - 6, cx + w / 2, y - 5, alpha | (current.color() & 0xFFFFFF));
        g.fill(cx - w / 2, y + 29, cx + w / 2, y + 30, alpha | (current.color() & 0xFFFFFF));
        g.pose().pushPose();
        g.pose().translate(cx, y, 0F);
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1F);
        UiDraw.hudTextCentered(g, mc.font, current.title(), 0, 0, alpha | (current.color() & 0xFFFFFF));
        g.pose().popPose();
        UiDraw.hudTextCentered(g, mc.font, current.sub(), cx, y + 17, alpha | (UiTheme.HUD_TEXT & 0xFFFFFF));
    }
}
