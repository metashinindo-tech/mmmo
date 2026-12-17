package com.mmmo.client.mob;

import com.mmmo.client.fx.GiantFistRenderer;
import com.mmmo.mob.kinds.FistTwin;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/**
 * 双つの巨き拳(ダンジョンの中ボス)の描画。拳の形は召喚士の巨き拳と同じ(GiantFistRenderer.draw)。
 * GeckoLib の模型は骨 1 本だけの空の物で、頭の上の札(名前・体力)と構えの印だけを MmmoMobRenderer に描かせる。
 * 当たった時は赤く、倒れる時は透けて消える。
 */
public class FistTwinRenderer extends MmmoMobRenderer<FistTwin> {

    /** 当たった時の色の倍率(緑と青)と、倒れて消えるまで(tick)。 */
    public static final float HURT_TINT = 0.55F;
    public static final float DEATH_FADE = 20F;

    public FistTwinRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, FistTwin.ID, 1.0F, 0.9F);
    }

    @Override
    public boolean shouldRender(FistTwin e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(FistTwin e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float tint = e.hurtTime > 0 ? HURT_TINT : 1F;
        float fade = e.isDeadOrDying() ? Math.max(0F, 1F - (e.deathTime + partial) / DEATH_FADE) : 1F;
        if (fade > 0) GiantFistRenderer.draw(e.pose(partial), e.drawAnchor(partial), e.drawYaw(partial), e.getPosition(partial), e.tickCount + partial, e.slot(),
                (float) e.sizeScale(), tint, fade, pose, buffers, light);
        super.render(e, yaw, partial, pose, buffers, light);
    }
}
