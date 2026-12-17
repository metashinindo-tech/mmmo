package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.CraterDragon;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** 火口の竜の模型。レイドで尾を切られた後は、尾の先(tail6 から先)を隠す。 */
public class CraterDragonModel extends DefaultedEntityGeoModel<CraterDragon> {

    public CraterDragonModel() {
        super(Mmmo.id(CraterDragon.ID), true);
    }

    @Override
    public void setCustomAnimations(CraterDragon e, long instanceId, AnimationState<CraterDragon> state) {
        super.setCustomAnimations(e, instanceId, state);
        boolean cut = e.broken(CraterDragon.BROKEN_TAIL);
        for (GeoBone b : getAnimationProcessor().getRegisteredBones())
            if (b.getName().equals("tail6")) b.setHidden(cut);
    }
}
