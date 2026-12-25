package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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
        // 生成りの紙(一言)の上の縁に、朱の紙(見出し)を貼る
        Font head = BookFont.gui(BookFont.HEAD), text = BookFont.gui(BookFont.TEXT + 1F);
        int hw = head.width(current.title()) + 28, w = Math.max(hw + 12, text.width(current.sub()) + 28);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1F, 1F, 1F, a);
        g.blitSprite(UiSprites.PANEL, cx - w / 2, y + 4, w, 32);
        g.blitSprite(UiSprites.TITLE_BAR, cx - hw / 2, y - 8, hw, 21);
        g.setColor(1F, 1F, 1F, 1F);
        BookFont.light(g, head, current.title().getString(), cx - head.width(current.title()) / 2F, y - 4, alpha | (UiTheme.ON_DARK & 0xFFFFFF));
        g.drawString(text, current.sub(), cx - text.width(current.sub()) / 2, y + 18, alpha | (UiTheme.TEXT & 0xFFFFFF), false);
    }
}
