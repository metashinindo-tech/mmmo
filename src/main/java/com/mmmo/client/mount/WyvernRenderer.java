package com.mmmo.client.mount;

import com.mmmo.Mmmo;
import com.mmmo.mount.WyvernEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 騎乗用のワイバーンの描画(GeckoLib)。形・絵・動きは tools/dragon/gen_mount_wyvern.py(描画の倍率はその SCALE)。目は _glowmask で光る。 */
public class WyvernRenderer extends GeoEntityRenderer<WyvernEntity> {

    private static final float SCALE = 1.0F, SHADOW = 1.2F;

    public WyvernRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(WyvernEntity.ID), true));
        withScale(SCALE);
        this.shadowRadius = SHADOW;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
