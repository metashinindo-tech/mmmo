package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.SunkenAshKing;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** 灰に沈む王の模型。第三形態(青い炎)では、光る所の色を青へ回した絵(tools/gen_mobs.py の _blue_flames が書く)に替える。 */
public class SunkenAshKingModel extends DefaultedEntityGeoModel<SunkenAshKing> {

    private static final ResourceLocation BLUE = Mmmo.id("textures/entity/" + SunkenAshKing.ID + "_blue.png");

    public SunkenAshKingModel() {
        super(Mmmo.id(SunkenAshKing.ID), true);
    }

    @Override
    public ResourceLocation getTextureResource(SunkenAshKing e) {
        return e.blue() ? BLUE : super.getTextureResource(e);
    }
}
