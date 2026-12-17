package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.menu.MenuScreen;
import com.mmmo.world.FacilityFrontsPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 施設の入口の上の名前の浮き文字(依頼者の指示 2026-11-25「施設が施設として分かりづらい」→ 入口の上に名前の浮き文字)。
 * 近づくと(NEAR ブロックから)戸口の吊り看板の上に、役目の名前(役目の色)と人の名前(白)が浮かぶ。遠いほど薄れ、FAR で消える。壁の向こうでは隠れる。
 * 場所はサーバーから(world/FacilityFrontsPayload)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class FacilityLabels {

    public static final double NEAR = 10, FAR = 22, LIFT = 5.6;
    private static final float SCALE = 0.03F;
    private static volatile List<FacilityFrontsPayload.Label> labels = List.of();

    private FacilityLabels() {}

    public static void accept(FacilityFrontsPayload p) {
        labels = List.copyOf(p.labels());
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || labels.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        Font font = mc.font;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (FacilityFrontsPayload.Label l : labels) {
            Direction out = Direction.from2DDataValue(l.out());
            double x = l.x() + 0.5 + out.getStepX() * 0.9, y = l.y() + LIFT, z = l.z() + 0.5 + out.getStepZ() * 0.9;
            double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > FAR) continue;
            float alpha = d <= NEAR ? 1F : (float) Mth.clamp(1 - (d - NEAR) / (FAR - NEAR), 0, 1);
            if (alpha < 0.05F) continue;
            any = true;
            int a = Math.max(8, Math.round(alpha * 255)) << 24;
            pose.pushPose();
            pose.translate(dx, dy, dz);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.scale(SCALE, -SCALE, SCALE);
            Component role = Component.translatable("mmmo.map.role." + l.role());
            Component name = Component.translatable("npc.mmmo." + l.npc());
            int color = MenuScreen.roleColor(l.role()) & 0xFFFFFF;
            font.drawInBatch8xOutline(role.getVisualOrderText(), -font.width(role) / 2F, 0, color | a, 0x201810 | a, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.scale(0.75F, 0.75F, 0.75F);
            font.drawInBatch8xOutline(name.getVisualOrderText(), -font.width(name) / 2F, 14, 0xF2E6CC | a, 0x201810 | a, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        if (any) buffers.endBatch();
    }
}
