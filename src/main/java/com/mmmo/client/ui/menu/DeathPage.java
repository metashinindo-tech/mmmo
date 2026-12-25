package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.playerclass.DeathInfoPayload;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * やられた時の画面(依頼者の選び 2026-12-24「赤い版画」)。倒れた時の景色を 1 枚写し、赤い 6 色の版画にして敷く。左に、相手・失った物・復活のボタン。
 * 画面とボタンの働きはバニラのまま(隠したボタンを呼ぶ。押せるようになるまでの 1 秒も同じ)。失った物と復活の場所はサーバーから届く(DeathInfoPayload)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class DeathPage {

    /** 版画の色(暗い順)と、明るさの区切り(分位)。 */
    private static final int[] INKS = {0x14080C, 0x3A1016, 0x7A1C22, 0xB8372A, 0xE0785A, 0xF4D9B8};
    private static final double[] CUTS = {0.24, 0.48, 0.68, 0.85, 0.95};
    private static final int[] DOTS = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    /** 版画の縦の画素の目安・網点の強さ・浮かび上がる長さ(ミリ秒)・届いた知らせを使う長さ。 */
    private static final int PRINT_H = 270, DITHER = 13, GAP = 15;
    private static final long FADE = 500, FRESH = 15000;
    private static final int LEFT = 30, SOFT = 0xFFE6D8BC, LABEL = 0xFFC9A98C;
    private static final ResourceLocation PRINT = Mmmo.id("death_print");

    @Nullable
    private static DeathInfoPayload info;
    private static long infoAt, openedAt;
    @Nullable
    private static DeathScreen current;
    /** 版画を作った画面(1 回の死で 1 枚)と、版画の大きさ・1 画素の大きさ(実の画素)。 */
    private static boolean printed;
    private static int printW, printH, dot = 1;
    @Nullable
    private static DynamicTexture texture;
    private static final List<Pair> PAIRS = new ArrayList<>();

    /** 紙のボタンと、隠したバニラのボタン。 */
    private record Pair(net.minecraft.client.gui.components.AbstractWidget shown, Button real) {}

    private DeathPage() {}

    public static void info(DeathInfoPayload payload) {
        info = payload;
        infoAt = Util.getMillis();
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen().getClass() != DeathScreen.class || !ClientConfig.CUSTOM_HUD.get()) return;
        DeathScreen screen = (DeathScreen) event.getScreen();
        Button wake = null, leave = null;
        for (GuiEventListener w : event.getListenersList()) if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t) {
            if (t.getKey().equals("deathScreen.respawn") || t.getKey().equals("deathScreen.spectate")) wake = b;
            else if (t.getKey().equals("deathScreen.titleScreen")) leave = b;
        }
        if (wake == null || leave == null) return;
        if (current != screen) {
            openedAt = Util.getMillis();
            printed = false;
            if (Util.getMillis() - infoAt > FRESH) info = null;
        }
        current = screen;
        PAIRS.clear();
        wake.visible = leave.visible = false;
        int y = Math.min(screen.height - 62, 168);
        boolean spectate = wake.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals("deathScreen.spectate");
        MmmoButton b = new MmmoButton(LEFT - 2, y, 134, 20, spectate ? wake.getMessage() : wakeText(), wake::onPress).style(MmmoButton.Style.FIRST);
        Button real = leave;
        InkLink link = new InkLink(LEFT, y + 28, Component.translatable("mmmo.death.leave"), real);
        PAIRS.add(new Pair(b, wake));
        PAIRS.add(new Pair(link, real));
        for (Pair p : PAIRS) {
            p.shown().active = p.real().active;
            event.addListener(p.shown());
        }
    }

    private static Component wakeText() {
        if (info == null) return Component.translatable("mmmo.death.wake");
        Component place = info.place().isEmpty() ? Component.empty() : Component.translatable(info.place());
        return switch (info.where()) {
            case DeathInfoPayload.INN -> Component.translatable("mmmo.death.wake_inn", place);
            case DeathInfoPayload.FORT -> Component.translatable("mmmo.death.wake_fort");
            case DeathInfoPayload.TOWN -> Component.translatable("mmmo.death.wake_town", place);
            default -> Component.translatable("mmmo.death.wake");
        };
    }

    /** 景色を写す(HUD を描く前)。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGui(RenderGuiEvent.Pre event) {
        if (current != null && Minecraft.getInstance().screen == current && !printed) print();
    }

    private static void print() {
        printed = true;
        Minecraft mc = Minecraft.getInstance();
        try (NativeImage shot = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int sw = shot.getWidth(), sh = shot.getHeight();
            dot = Math.max(1, Math.round(sh / (float) PRINT_H));
            printW = Math.max(1, Mth.positiveCeilDiv(sw, dot));
            printH = Math.max(1, Mth.positiveCeilDiv(sh, dot));
            float[] light = new float[printW * printH];
            int[] count = new int[256];
            for (int y = 0; y < printH; y++) for (int x = 0; x < printW; x++) {
                int sum = 0;
                for (int k = 0; k < 4; k++) {   // 1 画素につき 4 点の平均
                    int c = shot.getPixelRGBA(Math.min(sw - 1, x * dot + (k & 1) * dot / 2), Math.min(sh - 1, y * dot + (k >> 1) * dot / 2));
                    sum += (c & 255) * 3 + (c >> 8 & 255) * 6 + (c >> 16 & 255);
                }
                float v = sum / 40F;
                light[y * printW + x] = v;
                count[Mth.clamp((int) v, 0, 255)]++;
            }
            float[] cuts = new float[CUTS.length];
            for (int i = 0, at = 0, seen = 0; i < cuts.length; i++) {
                while (at < 255 && seen + count[at] < CUTS[i] * light.length) seen += count[at++];
                cuts[i] = at;
            }
            spread(cuts);
            NativeImage out = new NativeImage(printW, printH, false);
            for (int y = 0; y < printH; y++) for (int x = 0; x < printW; x++) {
                float v = light[y * printW + x] + (DOTS[(y & 3) * 4 + (x & 3)] / 16F - 0.5F) * DITHER;
                int i = 0;
                while (i < cuts.length && v > cuts[i]) i++;
                int c = INKS[i];
                out.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
            texture = new DynamicTexture(out);
            mc.getTextureManager().register(PRINT, texture);   // 前の版画は、同じ名前で置き換える時に捨てられる
        } catch (RuntimeException ex) {
            Mmmo.LOGGER.warn("倒れた時の版画を作れない", ex);
            texture = null;
        }
    }

    /** 霧や洞穴で景色がほぼ一色の時は、区切りが同じ明るさに重なって全体が網点になる。区切りの間を網点の強さより広げ、一色の所は 1 つの色で塗る。 */
    private static void spread(float[] cuts) {
        float mid = (cuts[1] + cuts[2]) / 2F;
        cuts[1] = Math.min(cuts[1], mid - GAP / 2F);
        cuts[2] = Math.max(cuts[2], mid + GAP / 2F);
        cuts[0] = Math.min(cuts[0], cuts[1] - GAP);
        for (int i = 3; i < cuts.length; i++) cuts[i] = Math.max(cuts[i], cuts[i - 1] + GAP);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() != current || current == null) return;
        if (!printed) print();   // HUD を隠している時は、ここで写す
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        int w = current.width, h = current.height;
        float a = Mth.clamp((Util.getMillis() - openedAt) / (float) FADE, 0F, 1F);
        g.fill(0, 0, w, h, Math.round(a * 255) << 24 | INKS[0]);
        if (texture != null) {
            double s = dot / Minecraft.getInstance().getWindow().getGuiScale();
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(1F, 1F, 1F, a);
            g.pose().pushPose();
            g.pose().scale((float) s, (float) s, 1F);
            g.blit(PRINT, 0, 0, 0F, 0F, printW, printH, printW, printH);
            g.pose().popPose();
            g.setColor(1F, 1F, 1F, 1F);
        }
        // 左を暗く沈めて、字を読めるように
        int shade = Math.round(a * 238), edge = w * 3 / 4, steps = 48;
        for (int k = 0; k < steps; k++) {
            float t = k / (float) steps;
            g.fill(edge * k / steps, 0, edge * (k + 1) / steps, h, Math.round(shade * (1F - t * t)) << 24 | INKS[0]);
        }
        if (a < 0.35F) return;
        text(g, h);
        for (Pair p : PAIRS) p.shown().active = p.real().active;
        for (Renderable r : current.renderables) r.render(g, event.getMouseX(), event.getMouseY(), event.getPartialTick());
    }

    private static void text(GuiGraphics g, int h) {
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        Font big = BookFont.of(36F, Math.min(6, gs)), text = BookFont.gui(BookFont.TEXT), small = BookFont.gui(7.4F);
        BookFont.light(g, big, Component.translatable("mmmo.death.title").getString(), LEFT - 2, 30, UiTheme.ON_DARK);
        g.fill(LEFT, 80, LEFT + 22, 82, 0xFF000000 | INKS[3]);
        Component cause = cause();
        int y = 90;
        if (cause != null) for (FormattedCharSequence l : UiText.clamp(text, Component.literal(plain(cause.getString())), 150, 2)) {
            g.drawString(text, l, LEFT, y, SOFT, false);
            y += 12;
        }
        if (info == null) return;
        y += 6;
        if (info.vel() > 0) y = row(g, small, text, y, "mmmo.death.vel", Component.translatable("mmmo.vel", "-" + String.format("%,d", info.vel())));
        if (info.dropped() > 0) y = row(g, small, text, y, "mmmo.death.dropped", Component.translatable("mmmo.death.dropped_count", info.dropped()));
        if (info.vel() <= 0 && info.dropped() <= 0) BookFont.light(g, small, Component.translatable("mmmo.death.nothing").getString(), LEFT, y, LABEL);
        else if (info.dropped() > 0) BookFont.light(g, BookFont.gui(6.4F), Component.translatable("mmmo.death.dropped_hint").getString(), LEFT, y, LABEL);
    }

    private static int row(GuiGraphics g, Font small, Font text, int y, String key, Component value) {
        BookFont.light(g, small, Component.translatable(key).getString(), LEFT, y + 1, LABEL);
        String v = value.getString();
        BookFont.light(g, text, v, LEFT + 130 - text.width(v), y, UiTheme.ON_DARK);
        return y + 13;
    }

    /** 名前の前の印(称号などの絵の字。専用の書体に無い)を外す。 */
    private static String plain(String s) {
        return s.replaceAll("[\\uE000-\\uF8FF]\\s*", "");
    }

    @Nullable
    private static Component cause() {
        try {
            return ObfuscationReflectionHelper.getPrivateValue(DeathScreen.class, current, "causeOfDeath");
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 暗い版画の上の、字だけのボタン。 */
    private static final class InkLink extends net.minecraft.client.gui.components.AbstractWidget {
        private final Button real;

        InkLink(int x, int y, Component text, Button real) {
            super(x, y, BookFont.gui(7.4F).width(text), 11, text);
            this.real = real;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            BookFont.light(g, BookFont.gui(7.4F), getMessage().getString(), getX(), getY() + 2, !active ? 0xFF8F7A66 : isHoveredOrFocused() ? 0xFFFFD98A : SOFT);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            real.onPress();
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
