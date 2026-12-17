package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.AshPhoenix;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** 灰の不死鳥の模型。蘇る前は橙の炎(fire_*)、蘇った後は青い炎(fire2_*)。灰の山の間は鳥の体を隠して灰の山(ash)だけを見せる。 */
public class AshPhoenixModel extends DefaultedEntityGeoModel<AshPhoenix> {

    public AshPhoenixModel() {
        super(Mmmo.id(AshPhoenix.ID), true);
    }

    @Override
    public void setCustomAnimations(AshPhoenix e, long instanceId, AnimationState<AshPhoenix> state) {
        super.setCustomAnimations(e, instanceId, state);
        boolean ashen = e.ashen(), blue = e.phase() == 2;
        for (GeoBone b : getAnimationProcessor().getRegisteredBones()) {
            String n = b.getName();
            if (n.equals("ash")) b.setHidden(!ashen);
            else if (n.equals("body")) b.setHidden(ashen);
            else if (n.startsWith("fire2_")) b.setHidden(!blue);
            else if (n.startsWith("fire_")) b.setHidden(blue);
        }
    }
}
