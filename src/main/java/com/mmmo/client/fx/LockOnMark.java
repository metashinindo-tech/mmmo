package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import yesman.epicfight.api.client.camera.EpicFightCameraAPI;

/**
 * ロックオンしている相手の頭の上の小さな印(依頼者の決定 2026-12-24)。Epic Fight の赤い矢印は消した(client/EpicFightHud)ので、
 * ロックオンの間だけ、紙の色の山形を出す。狙っているだけの時は何も出ない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class LockOnMark {

    /** 印の絵(o = 紙の色、# = 縁)。 */
    private static final String[] ART = {
            "###...###",
            "#oo#.#oo#",
            "#ooo#ooo#",
            ".#ooooo#.",
            "..#ooo#..",
            "...#o#...",
            "....#...."};
    private static final int PAPER = 0xFFF6E9C8, EDGE = 0xFF1C1720;
    /** 1 画素の大きさ(ブロック。NEAR ブロックより遠い所は、距離に比べて大きくする。上限 FAR_MAX 倍)・頭からの高さ・上下に揺れる幅。 */
    private static final float PX = 0.032F, NEAR = 5F, FAR_MAX = 4F, ABOVE = 0.35F, BOB = 0.05F;

    private LockOnMark() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        EpicFightCameraAPI api = EpicFightCameraAPI.getInstance();
        LivingEntity target = api.isLockingOnTarget() ? api.getFocusingEntity() : null;
        if (target == null || !target.isAlive()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 at = target.getPosition(partial).add(0, target.getBbHeight() + ABOVE + BOB * Mth.sin((target.tickCount + partial) * 0.15F), 0).subtract(event.getCamera().getPosition());
        float s = PX * Mth.clamp((float) at.length() / NEAR, 1F, FAR_MAX);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer v = buffers.getBuffer(RenderType.debugQuads());
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(s, s, s);
        PoseStack.Pose p = pose.last();
        int h = ART.length, w = ART[0].length();
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            char c = ART[j].charAt(i);
            if (c == '.') continue;
            int color = c == 'o' ? PAPER : EDGE;
            float x = i - w / 2F, y = h - 1 - j;
            v.addVertex(p, x, y, 0).setColor(color);
            v.addVertex(p, x + 1, y, 0).setColor(color);
            v.addVertex(p, x + 1, y + 1, 0).setColor(color);
            v.addVertex(p, x, y + 1, 0).setColor(color);
        }
        pose.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }
}
