package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.world.Continent;
import com.mmmo.world.ModDimensions;
import java.util.List;
import java.util.Random;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 読み込み中の画面(依頼者の選び 2026-12-24「行き先の版画と破れる帯」)。地域の版画・行き先の名前・一言の手引き・赤い紙の帯。
 * 進みの割合が分かるのは世界を開く時(LevelLoadingScreen)だけで、ほかは切れ端が帯の上を行き来する。続けて出る画面(準備 → 読み込み → 地形の受け取り)の間は、同じ版画と手引きを保つ。
 * 版画は tools/gen_menu_book.py の load_&lt;地域&gt;.png(640×360)。手引きは文の鍵 mmmo.tip.0〜(操作のキーは %s に今の割り当て)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class LoadingPage {

    private static final int PRINT_W = 640, PRINT_H = 360, EDGE = 30, BAR_H = 11, CANCEL_W = 74;
    /** 前の画面からこの間(ミリ秒)なら、続きとみなす。手引きを替える間。切れ端が 1 往復する長さ。 */
    private static final long JOIN = 2500, TIP_MS = 7000, SWING = 2600;
    private static final int PAPER = 0xFFB8372A, FIBER = 0xFFF0C8B8, SHADE = 0x1B1420;
    /** 始めに出す版画(終章の地域は、着くまで見せない)。 */
    private static final List<String> FIRST = List.of("riefe", "elda", "calm", "glacie", "noct");
    /** 手引きに書くキー(番号 → キーの名前)。無い番号の手引きは、キーを書かない。 */
    private static final java.util.Map<Integer, List<String>> KEYS = java.util.Map.of(1, List.of("key.mmmo.menu_quests"), 2, List.of("key.mmmo.menu_map"));

    private static final Random RND = new Random();
    private static long lastAt, tipAt;
    private static String print = "riefe";
    private static Component heading = Component.empty();
    private static int tip;

    private LoadingPage() {}

    /** 手引きの数。 */
    public static int tips() {
        int n = 0;
        while (Language.getInstance().has("mmmo.tip." + n)) n++;
        return n;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(ScreenEvent.Render.Pre event) {
        Screen s = event.getScreen();
        if (!ClientConfig.CUSTOM_HUD.get()) return;
        Class<?> c = s.getClass();
        if (c != LevelLoadingScreen.class && c != ReceivingLevelScreen.class && c != GenericMessageScreen.class && c != ConnectScreen.class) return;
        event.setCanceled(true);
        begin();
        int progress = -1;
        if (s instanceof LevelLoadingScreen l) try {
            StoringChunkProgressListener p = ObfuscationReflectionHelper.getPrivateValue(LevelLoadingScreen.class, l, "progressListener");
            if (p != null) progress = Mth.clamp(p.getProgress(), 0, 100);
        } catch (RuntimeException ex) {
            // 割合が読めなければ、行き来する切れ端
        }
        GuiGraphics g = event.getGuiGraphics();
        back(g, s.width, s.height);
        body(g, s.width, s.height, c == GenericMessageScreen.class ? s.getTitle() : c == ConnectScreen.class ? status(s) : heading, progress);
        if (c == ConnectScreen.class) for (var r : s.renderables) r.render(g, event.getMouseX(), event.getMouseY(), event.getPartialTick());
    }

    /** サーバーへ繋ぐ画面: 今の状態を見出しに出し、バニラの「キャンセル」は隠して同じ働きの紙のボタンにする。 */
    @SubscribeEvent
    public static void onConnectInit(ScreenEvent.Init.Post event) {
        if (event.getScreen().getClass() != ConnectScreen.class || !ClientConfig.CUSTOM_HUD.get()) return;
        for (var w : List.copyOf(event.getListenersList())) if (w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_CANCEL)) {
            b.visible = false;
            event.addListener(new MmmoButton(event.getScreen().width - EDGE - CANCEL_W, event.getScreen().height - 26, CANCEL_W, 18, b.getMessage(), b::onPress));
        }
    }

    private static Component status(Screen s) {
        try {
            Component c = ObfuscationReflectionHelper.getPrivateValue(ConnectScreen.class, (ConnectScreen) s, "status");
            return c == null ? s.getTitle() : c;
        } catch (RuntimeException ex) {
            return Component.translatable("connect.connecting");
        }
    }

    private static void begin() {
        long now = Util.getMillis();
        if (now - lastAt > JOIN) {
            Minecraft mc = Minecraft.getInstance();
            boolean there = mc.level != null && mc.player != null && mc.level.dimension().equals(ModDimensions.WORLD) && (mc.player.getX() != 0 || mc.player.getZ() != 0);
            Continent.Region r = there ? Continent.regionAt(mc.player.getX(), mc.player.getZ()) : null;
            print = r == null ? FIRST.get(RND.nextInt(FIRST.size())) : switch (r) {
                case RIEFE -> "riefe";
                case ELDA -> "elda";
                case CALM -> "calm";
                case GLACIE -> "glacie";
                case NOCTE -> "noct";
                case ASHVEL -> "ashvel";
            };
            heading = Component.translatable(r != null ? "region.mmmo." + r.id : mc.level != null ? "mmmo.loading.moving" : "mmmo.loading.world");
            tip = RND.nextInt(Math.max(1, tips()));
            tipAt = now;
        } else if (now - tipAt > TIP_MS) {
            tip = (tip + 1) % Math.max(1, tips());
            tipAt = now;
        }
        lastAt = now;
    }

    private static void back(GuiGraphics g, int w, int h) {
        double gs = Minecraft.getInstance().getWindow().getGuiScale(), k = Math.ceil(Math.max(w / (double) PRINT_W, h / (double) PRINT_H) * gs - 0.02) / gs;   // 版画の 1 画素 = 実の画素の整数倍。画面の幅は切り上げなので(1280 ÷ 3 → 427)、その端数で 1 段大きくしない
        g.fill(0, 0, w, h, 0xFF000000 | SHADE);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(Math.floor((w - PRINT_W * k) / 2 * gs) / gs, Math.floor((h - PRINT_H * k) / 2 * gs) / gs, 0);
        g.pose().scale((float) k, (float) k, 1F);
        g.blit(Mmmo.id("textures/gui/menu/load_" + print + ".png"), 0, 0, 0F, 0F, PRINT_W, PRINT_H, PRINT_W, PRINT_H);
        g.pose().popPose();
        g.fillGradient(0, h / 3, w, h, SHADE, 0xEE000000 | SHADE);
    }

    private static void body(GuiGraphics g, int w, int h, Component head, int progress) {
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        Font big = BookFont.of(21F, gs), text = BookFont.gui(BookFont.TEXT);
        int barY = h - 42, barW = w - EDGE * 2;
        List<FormattedCharSequence> lines = UiText.clamp(text, tipText(), Math.min(260, barW), 2);
        int y = barY - 10 - lines.size() * 12;
        for (int i = 0; i < lines.size(); i++) g.drawString(text, lines.get(i), EDGE, y + i * 12, 0xFFEFE0BF, true);
        BookFont.light(g, big, UiText.fit(big, head.getString(), barW), EDGE, y - 28, UiTheme.ON_DARK);
        g.blitSprite(UiSprites.STRIP, EDGE, barY, barW, BAR_H);
        float x0 = EDGE + 1.5F, x1 = EDGE + barW - 2.5F, by = barY + 1.5F, bh = BAR_H - 4F, step = bh / 7F;
        if (progress >= 0) {
            if (progress > 0) UiDraw.ripped(g, x0, x0 + Math.max(3F, (x1 - x0) * progress / 100F), by, bh, step, 5F, progress / 3, progress >= 100, false, PAPER, FIBER);
            String p = progress + "%";
            BookFont.light(g, text, p, x1 - text.width(p) - 4, barY + 0.7F, 0xFFFFD98A);
        } else {
            float t = Util.getMillis() % SWING / (float) SWING, at = 0.5F - 0.5F * Mth.cos(t * Mth.TWO_PI), len = (x1 - x0) * 0.22F, a = x0 + 6F + (x1 - x0 - len - 6F) * at;
            UiDraw.ripped(g, a, a + len, by, bh, step, 5F, 3, false, true, PAPER, FIBER);
        }
    }

    private static Component tipText() {
        List<String> keys = KEYS.getOrDefault(tip, List.of());
        Object[] args = new Object[keys.size()];
        for (int i = 0; i < args.length; i++) args[i] = KeyMapping.createNameSupplier(keys.get(i)).get();
        return Component.translatable("mmmo.tip." + tip, args);
    }
}
