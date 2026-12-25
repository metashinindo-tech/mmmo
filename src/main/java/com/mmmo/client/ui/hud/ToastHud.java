package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.Util;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ToastAddEvent;

/** 進捗を達成した時の知らせ(依頼者の選び 2026-12-24): 画面の上の真ん中へ、紙の札が降りて来る。バニラの右上の札の代わり。ボスの帯が出ている間は出さずに待ち、終わってから出す(帯の下に置くと、戦いの真ん中に掛かる)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ToastHud implements HudElement {

    private static final long SHOW = 4200, SLIDE = 260;
    private static final int W = 112, H = 26, TOP = 6, MAX = 5;
    private static final Deque<Component> QUEUE = new ArrayDeque<>();
    private static long startedAt;

    @SubscribeEvent
    public static void onToast(ToastAddEvent event) {
        if (!ClientConfig.CUSTOM_HUD.get() || !(event.getToast() instanceof AdvancementToast toast)) return;
        try {
            AdvancementHolder a = ObfuscationReflectionHelper.getPrivateValue(AdvancementToast.class, toast, "advancement");
            if (a == null || a.value().display().isEmpty()) return;
            if (QUEUE.size() >= MAX) return;
            if (QUEUE.isEmpty()) startedAt = Util.getMillis();
            QUEUE.addLast(a.value().display().get().getTitle());
            event.setCanceled(true);
        } catch (RuntimeException ex) {
            Mmmo.LOGGER.warn("進捗の知らせを読めない", ex);
        }
    }

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (QUEUE.isEmpty()) return;
        if (busy(mc)) {
            startedAt = Util.getMillis();
            return;
        }
        long t = Util.getMillis() - startedAt;
        if (t >= SHOW) {
            QUEUE.pollFirst();
            startedAt = Util.getMillis();
            return;
        }
        float in = Mth.clamp(Math.min(t, SHOW - t) / (float) SLIDE, 0F, 1F);
        in = 1F - (1F - in) * (1F - in);
        Font text = BookFont.gui(9F), small = BookFont.gui(6.4F);
        String label = Component.translatable("mmmo.toast.done").getString(), title = QUEUE.peekFirst().getString();
        int w = Math.min(g.guiWidth() / 2, Math.max(W, text.width(title) + 24)), x = (g.guiWidth() - w) / 2, lw = small.width(label) + 16;
        g.pose().pushPose();
        g.pose().translate(0F, (TOP + SceneHud.height()) * in - (H + TOP) * (1F - in), 20F);
        g.blitSprite(UiSprites.CARD, x, 5, w, H - 4);
        g.blitSprite(UiSprites.TITLE_BAR, x - 4, 0, lw, 11);
        BookFont.light(g, small, label, x - 4 + (lw - small.width(label)) / 2F, 2, UiTheme.ON_DARK);
        g.drawString(text, UiText.fit(text, title, w - 14), x + 8, 14, UiTheme.TEXT, false);
        g.pose().popPose();
    }

    /** ボスの帯(と時間の帯)が出ているか。 */
    private static boolean busy(Minecraft mc) {
        return bosses(mc) > 0;
    }

    /** 出ている帯の数。 */
    static int bosses(Minecraft mc) {
        try {
            java.util.Map<?, ?> events = ObfuscationReflectionHelper.getPrivateValue(net.minecraft.client.gui.components.BossHealthOverlay.class, mc.gui.getBossOverlay(), "events");
            return events == null ? 0 : events.size();
        } catch (RuntimeException ex) {
            return 0;
        }
    }
}
