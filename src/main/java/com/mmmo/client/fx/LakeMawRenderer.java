package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.world.LakeMaw;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 灰都の湖の主「灰呑み」(GeckoLib。形・絵・動きは tools/gen_mobs.py の lake_maw)。生き物の実体ではないので、向きは実体の向きから取る。 */
public class LakeMawRenderer extends GeoEntityRenderer<LakeMaw> {

    public LakeMawRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(LakeMaw.KIND), false));
        withScale(LakeMaw.SCALE);
        this.shadowRadius = 0F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    protected void applyRotations(LakeMaw maw, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick, float nativeScale) {
        super.applyRotations(maw, poseStack, ageInTicks, Mth.rotLerp(partialTick, maw.yRotO, maw.getYRot()), partialTick, nativeScale);
    }
}
