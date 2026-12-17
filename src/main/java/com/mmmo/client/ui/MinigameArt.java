package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 生産のミニゲームの絵(tools/gen_minigame.py が書く textures/gui/minigame/*.png)と、描き方の小物。
 * 熱で色が変わる物は灰色の陰影の絵に色を掛ける(tinted)。光は加算で重ねる(glow)。
 */
public final class MinigameArt {

    private MinigameArt() {}

    public static final ResourceLocation FORGE_SCENE = tex("forge_scene"), WOOD_SCENE = tex("wood_scene"), KITCHEN_SCENE = tex("kitchen_scene");
    public static final ResourceLocation FURNACE = tex("furnace"), BELLOWS_BOARD = tex("bellows_board"), BELLOWS_NOZZLE = tex("bellows_nozzle");
    public static final ResourceLocation ANVIL = tex("anvil"), HAMMER = tex("hammer"), METAL_BAR = tex("metal_bar"), BLADE = tex("blade"), TUB = tex("tub");
    public static final ResourceLocation WOOD_GRAIN = tex("wood_grain"), KNOT = tex("knot"), KNIFE = tex("knife");
    public static final ResourceLocation PAN = tex("pan"), PIECE = tex("piece"), BOARD = tex("board"), POT = tex("pot"), BURNER = tex("burner");
    public static final ResourceLocation FLAME = tex("flame"), PLATE = tex("plate"), SCUM = tex("scum"), GLOW = tex("glow"), PUFF = tex("puff");
    public static final ResourceLocation ALCH_SCENE = tex("alch_scene"), ALCH_MAP = tex("alch_map"), FLASK = tex("flask"), DROP_BOTTLE = tex("drop_bottle");
    public static final ResourceLocation WATER_JUG = tex("water_jug"), LADLE_ROD = tex("ladle_rod");
    public static final ResourceLocation JEWEL_SCENE = tex("jewel_scene"), GRIND_WHEEL = tex("grind_wheel"), CLOTH = tex("cloth");

    /** 絵の大きさ(gen_minigame.py と揃える)。 */
    public static final int SCENE_W = 300, SCENE_H = 104;
    public static final int FURNACE_W = 56, FURNACE_H = 72, MOUTH_X = 12, MOUTH_Y = 28, MOUTH_W = 32, MOUTH_H = 24;
    public static final int ANVIL_W = 210, ANVIL_H = 22, ANVIL_FACE_CX = 116;
    public static final int HAMMER_W = 14, HAMMER_H = 30;
    public static final int BLADE_W = 184, BLADE_H = 16, TUB_W = 110, TUB_H = 34;
    public static final int PAN_W = 210, PAN_H = 78, PAN_CX = 88, PAN_CY = 39;
    public static final int PIECE_W = 28, PIECE_H = 18, BOARD_W = 120, BOARD_H = 20;
    public static final int POT_W = 160, POT_H = 84, POT_MOUTH_Y = 16, BURNER_W = 170, BURNER_H = 10;
    public static final int FLAME_W = 10, FLAME_H = 16, PLATE_SIZE = 84, SCUM_W = 18, SCUM_H = 12;

    private static ResourceLocation tex(String name) {
        return Mmmo.id("textures/gui/minigame/" + name + ".png");
    }

    /** 絵をそのまま。 */
    public static void blit(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h) {
        g.blit(t, x, y, 0, 0, w, h, w, h);
    }

    /** 絵の一部を伸ばして(u,v,uw,vh は絵の中の画素)。 */
    public static void blit(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh, int texW, int texH) {
        g.blit(t, x, y, w, h, u, v, uw, vh, texW, texH);
    }

    /** 色を掛けて(rgb)、透けて(a 0〜1)。 */
    public static void tinted(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh, int texW, int texH, int rgb, float a) {
        g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, a);
        RenderSystem.enableBlend();
        g.blit(t, x, y, w, h, u, v, uw, vh, texW, texH);
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** 加算の光(中心 cx,cy・横 rx・縦 ry・色・強さ 0〜1)。 */
    public static void glow(GuiGraphics g, float cx, float cy, float rx, float ry, int rgb, float strength) {
        if (strength <= 0.01F) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, Math.min(1F, strength));
        g.pose().pushPose();
        g.pose().translate(cx - rx, cy - ry, 0);
        g.pose().scale(rx * 2 / 32F, ry * 2 / 32F, 1F);
        g.blit(GLOW, 0, 0, 0, 0, 32, 32, 32, 32);
        g.pose().popPose();
        g.flush();
        g.setColor(1F, 1F, 1F, 1F);
        RenderSystem.defaultBlendFunc();
    }

    /** 煙・湯気(中心・半径・色・濃さ)。 */
    public static void puff(GuiGraphics g, float cx, float cy, float r, int rgb, float a) {
        if (a <= 0.01F) return;
        g.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, Math.min(1F, a));
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(cx - r, cy - r, 0);
        g.pose().scale(r * 2 / 12F, r * 2 / 12F, 1F);
        g.blit(PUFF, 0, 0, 0, 0, 12, 12, 12, 12);
        g.pose().popPose();
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** 加算の短い線(火花の尾)。 */
    public static void streak(GuiGraphics g, float x0, float y0, float x1, float y1, int rgb, float a) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
        int alpha = Math.max(0, Math.min(255, (int) (a * 255)));
        for (int k = 0; k <= n; k++) {
            float t = (float) k / n;
            int x = Math.round(x0 + (x1 - x0) * t), y = Math.round(y0 + (y1 - y0) * t);
            int al = (int) (alpha * (0.35F + 0.65F * t));
            g.fill(x, y, x + 1, y + 1, al << 24 | rgb);
        }
        g.flush();
        RenderSystem.defaultBlendFunc();
    }

    /** 回して描く(px,py を軸に deg 度。絵の (ax,ay) を軸に合わせる)。 */
    public static void rotated(GuiGraphics g, ResourceLocation t, int w, int h, float px, float py, int ax, int ay, float deg) {
        g.pose().pushPose();
        g.pose().translate(px, py, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(deg));
        g.blit(t, -ax, -ay, 0, 0, w, h, w, h);
        g.pose().popPose();
    }

    /** 縦に繰り返して(木目など。絵の高さ texH ごと)。 */
    public static void tiledV(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int texW, int texH, int rgb, float a) {
        int yy = 0;
        while (yy < h) {
            int part = Math.min(texH, h - yy);
            tinted(g, t, x, y + h - yy - part, w, part, 0, texH - part, texW, part, texW, texH, rgb, a);
            yy += part;
        }
    }
}
