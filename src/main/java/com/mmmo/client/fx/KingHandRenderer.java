package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.prop.KingHand;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 灰の王の手(GeckoLib。形・絵・動きは tools/gen_king_hand.py)。王と同じ 2.5 倍で描く。燃える鎖と灰は発光の絵。 */
public class KingHandRenderer extends GeoEntityRenderer<KingHand> {

    public static final float SCALE = 2.5F;

    public KingHandRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(KingHand.ID), false));
        withScale(SCALE);
        this.shadowRadius = 1.4F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
