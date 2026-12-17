package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.StarCrystal;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 星の水晶の柱の描画(自作の模型 star_crystal)。出てから FALL_TICKS の間、空から落ちてくる。光る所は _glowmask。 */
public class StarCrystalRenderer extends GeoEntityRenderer<StarCrystal> {

    /** 落ちてくる長さ(tick)と高さ(ブロック)。 */
    public static final float FALL_TICKS = 6F, FALL_HEIGHT = 14F;

    public StarCrystalRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(StarCrystal.ID), false));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(StarCrystal e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        float k = Math.max(0F, 1F - (e.tickCount + pt) / FALL_TICKS);
        pose.pushPose();
        pose.translate(0, FALL_HEIGHT * k * k, 0);
        super.render(e, yaw, pt, pose, buffers, light);
        pose.popPose();
    }
}
