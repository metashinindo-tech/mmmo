package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.config.ClientConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 画面全体の演出(2026-11-25。レイドのボスの大技): 閃光・溜めの間の暗がり・画面の縁の霜。HUD の下に描く。
 * 閃光は白一色にしない(桜井政博「ゲーム作るには」: 均等に足すとコントラストが下がる。明暗を交互に): 初めの 1 tick は暗い色、次に明るい色が素早く引く。
 * 強さは設定の cameraShake に合わせて弱まり(0 で出ない)、上限がある。入る経路は flash / dim / frost、解く経路は tick(長さが尽きたら必ず消える)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ScreenFx {

    public static final ResourceLocation LAYER = Mmmo.id("screen_fx");
    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    private static final ResourceLocation FROST = ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");
    /** 閃光の濃さの上限、暗がりの上限、暗がりが現れる・引く長さ(tick)。 */
    public static final float FLASH_MAX = 0.42F, DIM_MAX = 0.85F;
    public static final int DIM_IN = 12, DIM_OUT = 6;

    private static int flashColor, flashAge, flashTicks;
    private static float flashStrength;
    private static int dimAge, dimTicks;
    private static float dimStrength;
    private static boolean dimHot;
    private static int frostAge, frostTicks;
    private static float frostStrength;

    private ScreenFx() {}

    private static float scale() {
        return ClientConfig.CAMERA_SHAKE.get().floatValue();
    }

    /** 閃光。今の閃光より弱ければ無視する。 */
    public static void flash(int rgb, float strength, int ticks) {
        float s = Math.min(FLASH_MAX, strength) * scale();
        if (s <= 0.01F || ticks <= 0) return;
        if (flashAge < flashTicks && flashStrength * (1F - flashAge / (float) flashTicks) >= s) return;
        flashColor = rgb;
        flashStrength = s;
        flashAge = 0;
        flashTicks = ticks;
    }

    /** 溜めの間の暗がり(縁から暗く、青く沈む)。ticks の後に素早く引く。 */
    public static void dim(float strength, int ticks) {
        dim(strength, ticks, false);
    }

    /** hot = 炎の溜め(縁が赤黒く沈む)。 */
    public static void dim(float strength, int ticks, boolean hot) {
        dimHot = hot;
        float s = Math.min(DIM_MAX, strength);
        if (s <= 0.01F || ticks <= 0) return;
        if (dimAge < dimTicks && dimStrength > s && dimTicks - dimAge > ticks) return;
        dimStrength = s;
        dimAge = dimAge < dimTicks ? Math.min(dimAge, DIM_IN) : 0;
        dimTicks = ticks + DIM_OUT;
    }

    /** 暗がりをすぐ引く(技が出た時)。 */
    public static void release() {
        if (dimAge < dimTicks - DIM_OUT) dimAge = dimTicks - DIM_OUT;
    }

    /** 画面の縁の霜(冷気を浴びた時)。すぐ現れて、ゆっくり溶ける。 */
    public static void frost(float strength, int ticks) {
        float s = Mth.clamp(strength, 0F, 1F);
        if (s <= 0.01F || ticks <= 0) return;
        if (frostAge < frostTicks && frostStrength * (1F - frostAge / (float) frostTicks) >= s) return;
        frostStrength = s;
        frostAge = 0;
        frostTicks = ticks;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (flashAge < flashTicks) flashAge++;
        if (dimAge < dimTicks) dimAge++;
        if (frostAge < frostTicks) frostAge++;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        float pt = delta.getGameTimeDeltaPartialTick(true);
        int w = g.guiWidth(), h = g.guiHeight();
        if (dimAge < dimTicks) {
            float t = dimAge + pt;
            float k = Math.min(1F, t / DIM_IN) * Mth.clamp((dimTicks - t) / DIM_OUT, 0F, 1F) * dimStrength;
            // 縁ほど暗く、赤と緑を多く引いて青く沈める
            if (dimHot) overlay(g, VIGNETTE, w, h, 0.45F * k, 0.85F * k, 0.95F * k, true);      // 青と緑を多く引いて赤黒く
            else overlay(g, VIGNETTE, w, h, 0.95F * k, 0.8F * k, 0.45F * k, true);
        }
        if (frostAge < frostTicks) {
            float t = (frostAge + pt) / frostTicks;
            float a = frostStrength * Math.min(1F, (frostAge + pt) / 3F) * (1F - t * t);
            overlay(g, FROST, w, h, 1F, 1F, 1F, false, a);
        }
        if (flashAge < flashTicks) {
            float t = flashAge + pt;
            if (t < 1F) {
                // 初めの 1 tick: 暗い色(次の明るさを立たせる)
                g.fill(0, 0, w, h, argb(MobFxClient.mix(flashColor, 0x05081C, 0.8F), flashStrength * 0.9F));
            } else {
                float k = 1F - (t - 1F) / Math.max(1F, flashTicks - 1F);
                g.fill(0, 0, w, h, argb(MobFxClient.mix(flashColor, 0xFFFFFF, 0.65F), flashStrength * k * k));
            }
        }
    }

    private static int argb(int rgb, float a) {
        return (Mth.clamp(Math.round(a * 255F), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void overlay(GuiGraphics g, ResourceLocation tex, int w, int h, float r, float gr, float b, boolean darken) {
        overlay(g, tex, w, h, r, gr, b, darken, 1F);
    }

    private static void overlay(GuiGraphics g, ResourceLocation tex, int w, int h, float r, float gr, float b, boolean darken, float alpha) {
        if (alpha <= 0.003F) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        if (darken) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        g.setColor(r, gr, b, alpha);
        g.blit(tex, 0, 0, -90, 0F, 0F, w, h, w, h);
        g.flush();
        g.setColor(1F, 1F, 1F, 1F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
