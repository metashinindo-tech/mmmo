package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.desaria.morph.MorphBeast;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/** 変身型デザリアの獣(GeckoLib。tools/gen_mobs.py の morph_&lt;獣&gt;)。絵は色の無い明るさなので、願いの色を掛けて描く(召喚型の獣と同じ)。 */
public class MorphBeastRenderer extends GeoEntityRenderer<MorphBeast> {
    /** 願いの色を掛ける強さ(0 = 白のまま、1 = 願いの色そのもの)。 */
    private static final float TINT = 0.55F;

    public MorphBeastRenderer(EntityRendererProvider.Context ctx, String model) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(model), true));
        this.shadowRadius = 0.6F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    public MorphBeastRenderer(EntityRendererProvider.Context ctx) {
        this(ctx, "morph_wolf");
    }

    /** 獣の名札は出さない(名札は持ち主の物)。 */
    @Override
    public boolean shouldShowName(MorphBeast beast) {
        return false;
    }

    @Override
    public Color getRenderColor(MorphBeast beast, float partialTick, int packedLight) {
        int c = beast.color();
        int r = mix((c >> 16) & 255), g = mix((c >> 8) & 255), b = mix(c & 255);
        return Color.ofOpaque((r << 16) | (g << 8) | b);
    }

    private static int mix(int v) {
        return Math.round(255 + (v - 255) * TINT);
    }
}
