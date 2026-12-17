package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 目印の光の柱(依頼者の指示 2026-11-16「どこに何屋があるか分かりづらいから、ピンを刺したら光るように」)。
 * 全体地図で右クリックした目印(MenuScreen.waypoint)の場所に、ビーコンの光の柱を立てる。地面は読み込んだ所なら地表、まだなら自分の足元より下から。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class WaypointBeam {

    /** 柱の色(金)・高さ・太さ(遠いほど太くして見えるように。1 ブロック離れるごとに GROW、上限 MAX)。 */
    private static final int COLOR = 0xFFF0C850, HEIGHT = 320;
    private static final float RADIUS = 0.35F, GROW = 0.01F, MAX = 2.5F, GLOW = 1.6F;

    private WaypointBeam() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        double[] wp = com.mmmo.client.ui.menu.MenuScreen.waypoint();
        Minecraft mc = Minecraft.getInstance();
        if (wp == null || mc.level == null || mc.player == null) return;
        double wx = wp[0], wz = wp[1];
        // 見える距離より遠い目印は、その向きの見える距離の所に立てる(遠くの目印も向きが分かるように)
        double dx = wx - mc.player.getX(), dz = wz - mc.player.getZ(), d = Math.hypot(dx, dz);
        double far = Math.max(32, mc.options.getEffectiveRenderDistance() * 16 - 24);
        if (d > far) {
            wx = mc.player.getX() + dx / d * far;
            wz = mc.player.getZ() + dz / d * far;
        }
        int x = (int) Math.floor(wx), z = (int) Math.floor(wz);
        int ground = mc.level.hasChunkAt(new net.minecraft.core.BlockPos(x, 0, z)) ? mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) : (int) mc.player.getY() - 32;
        float r = (float) Math.min(MAX, RADIUS + GROW * Math.min(d, far));
        Camera cam = event.getCamera();
        Vec3 c = cam.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(x - c.x, ground - c.y, z - c.z);
        BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, event.getPartialTick().getGameTimeDeltaPartialTick(false), 1F,
                mc.level.getGameTime(), 0, HEIGHT, COLOR, r, r * GLOW);
        pose.popPose();
        buffers.endBatch();
    }
}
