package com.mmmo.client.ui;

import org.jetbrains.annotations.Nullable;

import com.mmmo.Mmmo;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;

/**
 * 専用の画面(MmmoScreen)を開いている間に届いた「画面の下の知らせ」を、画面の上に出す。
 *
 * サーバーの `displayClientMessage(…, true)` は HUD に描かれるので、専用の画面の板の後ろに隠れて見えなかった
 * (2026-12-09 の総点検: 銀行の時間切れ・店の「持ち物がいっぱい」など)。届いた文をここで覚え、MmmoScreen が最後に描く。
 * HUD の方はそのまま(画面を閉じれば今までどおり見える)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ScreenNotice {
    /** 出しておく長さ(ミリ秒。HUD の画面の下の文と同じ 3 秒)と、終わりの薄れる長さ。 */
    public static final long SHOW_MS = 3000L, FADE_MS = 500L;
    /** 札の地と縁の色。 */
    public static final int PLATE = 0x1A1410, BORDER = 0x8A6A2E;

    @Nullable
    private static Component text;
    private static long shownAt;

    private ScreenNotice() {
    }

    @SubscribeEvent
    public static void onSystemMessage(ClientChatReceivedEvent.System event) {
        if (!event.isOverlay() || event.isCanceled()) return;
        if (!(Minecraft.getInstance().screen instanceof MmmoScreen)) return;
        show(event.getMessage());
    }

    /** 知らせを出す(専用の画面の上に SHOW_MS の間)。 */
    public static void show(Component message) {
        text = message;
        shownAt = Util.getMillis();
    }

    /** 今出している知らせ(無ければ null)。 */
    @Nullable
    public static Component current() {
        if (text != null && Util.getMillis() - shownAt >= SHOW_MS) text = null;
        return text;
    }

    /** MmmoScreen が全部を描いた後に呼ぶ。 */
    public static void render(GuiGraphics g, Font font, Rect panel, int screenW, int screenH) {
        Component now = current();
        if (now == null) return;
        long left = SHOW_MS - (Util.getMillis() - shownAt);
        int alpha = (int) (255 * Mth.clamp(left / (float) FADE_MS, 0F, 1F));
        if (alpha < 8) return;
        Rect r = UiLayout.notice(panel, screenW, screenH, font.width(now));
        String line = UiText.fit(font, now.getString(), r.w() - UiLayout.NOTICE_PAD * 2);
        g.pose().pushPose();
        g.pose().translate(0F, 0F, 450F);   // 吹き出しより手前
        g.fill(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), (alpha << 24) | BORDER);
        g.fill(r.x() + 1, r.y() + 1, r.x() + r.w() - 1, r.y() + r.h() - 1, (alpha << 24) | PLATE);
        g.drawString(font, line, r.x() + (r.w() - font.width(line)) / 2, r.y() + 3, (alpha << 24) | (UiTheme.HUD_TITLE & 0xFFFFFF), false);
        g.pose().popPose();
    }
}
