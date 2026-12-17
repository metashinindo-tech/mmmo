package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.skill.puppet.Puppet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** 傀儡子の傀儡(GeckoLib。形・絵・動きは tools/gen_mobs.py の puppet_guard / puppet_mage)。糸と核は発光の絵。 */
public class PuppetRenderer extends GeoEntityRenderer<Puppet> {

    public PuppetRenderer(EntityRendererProvider.Context ctx, String kind) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(kind), true));
        this.shadowRadius = 0.35F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
