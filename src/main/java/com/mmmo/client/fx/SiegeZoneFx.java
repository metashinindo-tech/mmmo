package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientForts;
import com.mmmo.world.FortStatePayload;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.Sieges;
import com.mmmo.world.WorldLayout;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 攻城戦の範囲の線(依頼者の指示 2026-11-24「攻める側は砦の 30 ブロック離れた場所からでしか攻城戦用の設備を置けず、その範囲は可視化して」)。
 * 傭兵の札を持っている時と、見つけた砦が攻城戦の最中の時に、砦の周りの地面に光の帯を立てる。
 * 赤 = 攻める側の傭兵を置けない線(城壁から 30。Sieges.DEPLOY_R)、金 = 攻城戦の範囲(城壁から 50。Sieges.AREA)。
 * 攻城兵器(Siegeworks)は 2026-12-09 に外した。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class SiegeZoneFx {

    /** 線の色(赤・金)、帯の高さ、見える距離(カメラから)、砦の近さ(この中の砦だけ描く)。 */
    private static final int DEPLOY_COLOR = 0xFF4A3A, ZONE_COLOR = 0xFFC83C;
    private static final float BAND_H = 2.4F, ALPHA = 0.55F, SHOW_FAR = 96F;
    private static final int NEAR = Sieges.AREA + 64;

    private static final RenderType BAND = RenderType.create("mmmo_siege_zone", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));

    private SiegeZoneFx() {}

    /** 線を出すか: 傭兵の札を持っている時か、その砦が攻城戦の最中。 */
    private static boolean show(LocalPlayer p, WorldLayout.Fort f) {
        if (p.getMainHandItem().getItem() instanceof com.mmmo.world.UnitSealItem || p.getOffhandItem().getItem() instanceof com.mmmo.world.UnitSealItem) return true;   // 傭兵の札も置ける線を見せる
        FortStatePayload.Entry e = ClientForts.of(f.id());
        return e != null && e.state() == FortStatePayload.SIEGE;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.level.dimension() != ModDimensions.WORLD) return;
        Vec3 cam = event.getCamera().getPosition();
        VertexConsumer vc = null;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f mat = event.getPoseStack().last().pose();
        float time = (mc.level.getGameTime() % 40 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 40F;
        float pulse = 0.85F + 0.15F * Mth.sin(time * Mth.TWO_PI);
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            if (Math.abs(p.getX() - f.x()) > NEAR || Math.abs(p.getZ() - f.z()) > NEAR || !show(p, f)) continue;
            if (vc == null) vc = buffers.getBuffer(BAND);
            square(vc, mat, mc, cam, f, Sieges.DEPLOY_R, DEPLOY_COLOR, pulse);
            square(vc, mat, mc, cam, f, Sieges.AREA, ZONE_COLOR, pulse);
        }
        if (vc != null) buffers.endBatch(BAND);
    }

    /** 砦の真ん中から横に r の四角(r の列までが内側)の縁に、1 ブロックずつ地面の高さで帯を立てる。 */
    private static void square(VertexConsumer vc, Matrix4f mat, Minecraft mc, Vec3 cam, WorldLayout.Fort f, int r, int rgb, float pulse) {
        int x0 = f.x() - r, x1 = f.x() + r + 1, z0 = f.z() - r, z1 = f.z() + r + 1;
        float cr = (rgb >> 16 & 255) / 255F, cg = (rgb >> 8 & 255) / 255F, cb = (rgb & 255) / 255F;
        for (int i = 0; i < x1 - x0; i++) {
            band(vc, mat, mc, cam, x0 + i, z0, x0 + i + 1, z0, x0 + i, z0 - 1, cr, cg, cb, pulse);
            band(vc, mat, mc, cam, x0 + i, z1, x0 + i + 1, z1, x0 + i, z1, cr, cg, cb, pulse);
        }
        for (int i = 0; i < z1 - z0; i++) {
            band(vc, mat, mc, cam, x0, z0 + i, x0, z0 + i + 1, x0 - 1, z0 + i, cr, cg, cb, pulse);
            band(vc, mat, mc, cam, x1, z0 + i, x1, z0 + i + 1, x1, z0 + i, cr, cg, cb, pulse);
        }
    }

    /** 地面の高さ(葉と草花の下。クライアントには MOTION_BLOCKING の高さの表しか無い)。 */
    private static int ground(Minecraft mc, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
        for (int i = 0; i < 24 && p.getY() > mc.level.getMinBuildHeight(); i++) {
            var st = mc.level.getBlockState(p);
            if (st.blocksMotion() && !st.is(net.minecraft.tags.BlockTags.LEAVES) && !st.is(net.minecraft.tags.BlockTags.LOGS)) break;
            p.move(0, -1, 0);
        }
        return p.getY() + 1;
    }

    /** (ax, az) → (bx, bz) の縦の帯。高さは外側の列 (gx, gz) の地面。下が濃く上で消える。 */
    private static void band(VertexConsumer vc, Matrix4f mat, Minecraft mc, Vec3 cam, int ax, int az, int bx, int bz, int gx, int gz,
                             float r, float g, float b, float pulse) {
        double mx = (ax + bx) * 0.5 - cam.x, mz = (az + bz) * 0.5 - cam.z, far = Math.min(SHOW_FAR, mc.options.getEffectiveRenderDistance() * 16 - 8);
        double d = Math.sqrt(mx * mx + mz * mz);
        if (d > far || !mc.level.hasChunkAt(new BlockPos(gx, 0, gz))) return;
        float y0 = (float) (ground(mc, gx, gz) - cam.y) + 0.02F, y1 = y0 + BAND_H;
        float x0 = (float) (ax - cam.x), z0 = (float) (az - cam.z), x1 = (float) (bx - cam.x), z1 = (float) (bz - cam.z);
        float a = ALPHA * pulse * (float) Math.min(1.0, (far - d) / 16.0);   // 見える距離の手前 16 ブロックで薄れて消える
        vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y0, z1).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, 0F);
        vc.addVertex(mat, x0, y1, z0).setColor(r, g, b, 0F);
    }
}
