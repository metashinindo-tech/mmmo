package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.skill.summon.SummonWolf;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/** 召喚型デザリアの願いの獣(GeckoLib。形・絵・動きは tools/gen_mobs.py の summon_beast)。絵は色の無い明るさなので、願いの色を掛けて描く。 */
public class SummonBeastRenderer extends GeoEntityRenderer<SummonWolf> {

    /** 願いの色を掛ける強さ(0 = 白のまま、1 = 願いの色そのもの)。 */
    private static final float TINT = 0.55F;

    public SummonBeastRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(SummonWolf.KIND), true));
        this.shadowRadius = 0.4F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public Color getRenderColor(SummonWolf beast, float partialTick, int packedLight) {
        int c = beast.color();
        int r = mix((c >> 16) & 255), g = mix((c >> 8) & 255), b = mix(c & 255);
        return Color.ofOpaque((r << 16) | (g << 8) | b);
    }

    private static int mix(int v) {
        return Math.round(255 + (v - 255) * TINT);
    }
}
