package com.mmmo.client.ui.menu;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.ui.TitleLayout;
import com.mmmo.ui.TitleLayout.Flag;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * タイトル画面「世界の地図に旗」(依頼者の選び 2026-12-24)。画面とボタンの働きはバニラのまま、バニラのボタンを隠して、同じ働きの紙の旗を世界の地図に立てる。
 * 言語・アクセシビリティ・Realms・著作権の表示は下の帯に小さく。ほかの MOD が足したボタンはそのまま(元の場所)出す。寸法は ui/TitleLayout、地図の絵は tools/gen_paper_scenes.py --title。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class TitlePage {

    private static final ResourceLocation MAP = Mmmo.id("textures/gui/menu/title_map.png");
    /** 題の字の大きさと、字の絵の細かさの上限(大きすぎる字は 1 枚の絵に入らない)。 */
    private static final float LOGO = 33F;
    private static final double LOGO_PIXELS = 6;
    private static final int CREAM = 0xFFECDCB4, INK = 0xFF2A2030, ROAD = 0xFFFBF0D2;
    private static final Map<Flag, String> KEYS = Map.of(Flag.SOLO, "menu.singleplayer", Flag.MULTI, "menu.multiplayer", Flag.SETTINGS, "menu.options", Flag.MODS, "fml.menu.mods", Flag.QUIT, "menu.quit");
    private static final List<String> LINKS = List.of("options.language", "options.accessibility", "menu.online", "title.credits");

    private static Screen current;

    private TitlePage() {}

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen().getClass() != TitleScreen.class || !ClientConfig.CUSTOM_HUD.get()) return;
        Screen screen = event.getScreen();
        current = null;
        Map<String, Button> found = new LinkedHashMap<>();
        for (GuiEventListener w : event.getListenersList())
            if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t) found.putIfAbsent(t.getKey(), b);
        for (String key : KEYS.values()) if (!found.containsKey(key)) return;   // 見慣れない画面(体験版・ほかの MOD が作り替えた)なら何もしない
        current = screen;
        for (Flag f : Flag.values()) {
            Button real = found.get(KEYS.get(f));
            Rect r = TitleLayout.flag(f, screen.width, screen.height);
            real.visible = false;
            MmmoButton b = new MmmoButton(r.x(), r.y(), r.w(), r.h(), Component.translatable("mmmo.title.flag." + f.name().toLowerCase(java.util.Locale.ROOT)), real::onPress)
                    .style(f == Flag.SOLO ? MmmoButton.Style.FIRST : f == Flag.MULTI ? MmmoButton.Style.CHOICE : f == Flag.QUIT ? MmmoButton.Style.TAB : MmmoButton.Style.BUTTON).selected(f == Flag.QUIT);
            b.active = real.active;
            event.addListener(b);
        }
        int x = screen.width - TitleLayout.FRAME - 4;
        for (int i = LINKS.size() - 1; i >= 0; i--) {
            Button real = found.get(LINKS.get(i));
            if (real == null) continue;
            real.visible = false;
            PaperLink link = new PaperLink(0, screen.height - TitleLayout.FOOT + 3, i == LINKS.size() - 1 ? real.getMessage() : Component.translatable("mmmo.title.link." + i), real);
            x -= link.getWidth();
            link.setX(x);
            x -= 9;
            event.addListener(link);
        }
        footLeft = x;
    }

    /** 下の帯の、左の版の表示に使える右の端。 */
    private static int footLeft;

    /** 画面を丸ごと描き替える(バニラの景色・題・一言は出さない)。ほかの MOD のボタンも、画面が持つ順に描く。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() != current || current == null) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        int w = current.width, h = current.height;
        double[] m = TitleLayout.map(w, h);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        g.pose().pushPose();
        g.pose().translate(m[0], m[1], 0);
        g.pose().scale((float) (m[2] / TitleLayout.MAP_W), (float) (m[3] / TitleLayout.MAP_H), 1F);
        g.blit(MAP, 0, 0, 0F, 0F, TitleLayout.MAP_W, TitleLayout.MAP_H, TitleLayout.MAP_W, TitleLayout.MAP_H);
        g.pose().popPose();
        g.fillGradient(0, h - 60, w, h, 0x002A2030, 0x702A2030);
        roads(g, w, h);
        for (Flag f : Flag.values()) pole(g, f, w, h);
        frame(g, w, h);
        logo(g);
        for (Renderable r : current.renderables) r.render(g, event.getMouseX(), event.getMouseY(), event.getPartialTick());
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
    }

    /** 旗をつなぐ点の道。 */
    private static void roads(GuiGraphics g, int w, int h) {
        road(g, Flag.SETTINGS, Flag.SOLO, 0.25F, w, h);
        road(g, Flag.SOLO, Flag.MULTI, 0.2F, w, h);
        road(g, Flag.SOLO, Flag.MODS, -0.12F, w, h);
        road(g, Flag.MODS, Flag.QUIT, 0.2F, w, h);
    }

    /** bend = 道のふくらみ(長さに対する割合)。 */
    private static void road(GuiGraphics g, Flag from, Flag to, float bend, int w, int h) {
        int[] a = TitleLayout.point(from, w, h), b = TitleLayout.point(to, w, h);
        double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
        double cx = (a[0] + b[0]) / 2.0 + dy * bend, cy = (a[1] + b[1]) / 2.0 - dx * bend;
        int n = Math.max(2, (int) (len / 6));
        for (int k = 1; k < n; k++) {
            double t = k / (double) n, s = 1 - t;
            float x = (float) (s * s * a[0] + 2 * s * t * cx + t * t * b[0]), y = (float) (s * s * a[1] + 2 * s * t * cy + t * t * b[1]);
            UiDraw.block(g, x - 1.4F, y - 0.7F, x + 1.8F, y + 1.6F, 0x902A2030);
            UiDraw.block(g, x - 1.4F, y - 1F, x + 1.4F, y + 1F, ROAD);
        }
    }

    /** 竿と、先の菱形。 */
    private static void pole(GuiGraphics g, Flag f, int w, int h) {
        int[] p = TitleLayout.point(f, w, h);
        UiDraw.block(g, p[0] - 0.8F, p[1] - TitleLayout.POLE - 3, p[0] + 0.8F, p[1], INK);
        int color = switch (f) {
            case SOLO -> 0xFFB8372A;
            case MULTI -> 0xFF2F6F73;
            case QUIT -> 0xFF6B5A70;
            default -> 0xFFD9A441;
        };
        g.pose().pushPose();
        g.pose().translate(p[0], p[1], 0F);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45F));
        g.fill(-3, -3, 3, 3, INK);
        g.fill(-2, -2, 2, 2, color);
        g.pose().popPose();
    }

    /** 地図の生成りの縁と、下の帯(版)。 */
    private static void frame(GuiGraphics g, int w, int h) {
        int f = TitleLayout.FRAME, foot = h - TitleLayout.FOOT;
        g.fill(0, 0, w, f, CREAM);
        g.fill(0, foot, w, h, CREAM);
        g.fill(0, f, f, foot, CREAM);
        g.fill(w - f, f, w, foot, CREAM);
        g.renderOutline(f, f, w - 2 * f, foot - f, INK);
        Font font = PaperLink.font();
        String mod = ModList.get().getModContainerById(Mmmo.MOD_ID).map(c -> c.getModInfo().getVersion().toString()).orElse("");
        List<String> tries = new ArrayList<>(List.of("MMMO " + mod + "　Minecraft " + SharedConstants.getCurrentVersion().getName(), "MMMO " + mod, mod));
        for (String s : tries) if (f + 4 + font.width(s) <= footLeft) {
            g.drawString(font, s, f + 4, foot + 4, UiTheme.TEXT_DIM, false);
            return;
        }
    }

    private static void logo(GuiGraphics g) {
        Rect r = TitleLayout.LOGO;
        g.blitSprite(UiSprites.PANEL, r.x(), r.y(), r.w(), r.h());
        Font font = BookFont.of(LOGO, Math.min(LOGO_PIXELS, Minecraft.getInstance().getWindow().getGuiScale()));
        String s = "MMMO";
        g.drawString(font, s, r.x() + (r.w() - font.width(s)) / 2, r.y() + 4, UiTheme.TITLE, false);
    }
}
