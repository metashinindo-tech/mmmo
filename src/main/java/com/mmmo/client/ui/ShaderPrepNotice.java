package com.mmmo.client.ui;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * シェーダーの準備の案内(依頼者の指示 2026-12-14「1」)。Iris は起動の最初のタイトル画面を作る時にシェーダーを組み立て、
 * 重いパック(Ray など)は初回に数分、画面が止まる。止まる直前に案内を 1 枚だけ描いて画面へ出し、固まったと思って閉じないようにする。
 * 組み立て中は描けないので、案内はその間ずっと残る。Iris のクラスは名前で引き、Iris が無い・シェーダーが切ってある時は何もしない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ShaderPrepNotice {
    /** 案内の背景(読み込み画面に近い暗い色)と文字の色。 */
    private static final int BG = 0xFF14110E, TITLE = 0xFFF2E3C2, TEXT = 0xFFC8B89A;
    /** 行の間(拡大前の GUI の画素)。文字は一番長い行が画面の幅の WIDTH_SHARE になるまで拡大する(MAX_SCALE 倍まで。GUI の倍率が小さい時に文字が小さすぎないように)。 */
    private static final int LINE = 14;
    private static final float WIDTH_SHARE = 0.6F, MAX_SCALE = 2F;

    private static boolean shown;

    private ShaderPrepNotice() {}

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Pre event) {
        if (shown || !(event.getScreen() instanceof TitleScreen)) return;
        shown = true;   // Iris が組み立てるのは最初のタイトル画面の時だけ
        if (!shadersOn()) return;
        draw(Minecraft.getInstance());
    }

    /** Iris があり、シェーダーが入っているか。 */
    static boolean shadersOn() {
        if (!ModList.get().isLoaded("iris")) return false;
        try {
            Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
            Object cfg = api.getClass().getMethod("getConfig").invoke(api);
            return (boolean) Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig").getMethod("areShadersEnabled").invoke(cfg);
        } catch (ReflectiveOperationException | LinkageError e) {
            Mmmo.LOGGER.warn("シェーダーの入り切りを読めない", e);
            return false;
        }
    }

    /** 案内を 1 枚描いて画面へ出す。 */
    private static void draw(Minecraft mc) {
        Window w = mc.getWindow();
        RenderTarget t = mc.getMainRenderTarget();
        t.bindWrite(true);
        RenderSystem.clearColor(((BG >> 16) & 0xFF) / 255F, ((BG >> 8) & 0xFF) / 255F, (BG & 0xFF) / 255F, 1F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        int gw = w.getGuiScaledWidth(), gh = w.getGuiScaledHeight();
        Matrix4f proj = new Matrix4f().setOrtho(0F, gw, gh, 0F, 1000F, 21000F);
        RenderSystem.setProjectionMatrix(proj, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0F, 0F, -11000F);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        Component title = Component.translatable("mmmo.shader_prep.title");
        Component l1 = Component.translatable("mmmo.shader_prep.line1"), l2 = Component.translatable("mmmo.shader_prep.line2");
        int widest = Math.max(mc.font.width(title), Math.max(mc.font.width(l1), mc.font.width(l2)));
        float s = Math.max(1F, Math.min(MAX_SCALE, gw * WIDTH_SHARE / Math.max(1, widest)));
        g.pose().scale(s, s, 1F);
        int cx = Math.round(gw / s / 2), y = Math.round(gh / s / 2) - LINE * 2;
        g.drawCenteredString(mc.font, title, cx, y, TITLE);
        g.drawCenteredString(mc.font, l1, cx, y + LINE * 2, TEXT);
        g.drawCenteredString(mc.font, l2, cx, y + LINE * 3, TEXT);
        g.flush();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        t.unbindWrite();
        t.blitToScreen(w.getWidth(), w.getHeight());
        w.updateDisplay();
        Mmmo.LOGGER.info("シェーダーの準備の案内を出した");
    }
}
