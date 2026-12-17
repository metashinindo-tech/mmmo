package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.MaskOwl;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** 仮面の大梟の模型。今の仮面の骨だけを見せ、素顔(割れた後・第二形態)の時は空洞の顔(hollow)を見せる。 */
public class MaskOwlModel extends DefaultedEntityGeoModel<MaskOwl> {

    public MaskOwlModel() {
        super(Mmmo.id(MaskOwl.ID), true);
    }

    @Override
    public void setCustomAnimations(MaskOwl e, long instanceId, AnimationState<MaskOwl> state) {
        super.setCustomAnimations(e, instanceId, state);
        int now = e.maskIndex();
        for (MaskOwl.Mask m : MaskOwl.Mask.values()) {
            GeoBone b = getAnimationProcessor().getBone("mask_" + m.key());
            if (b != null) b.setHidden(m.ordinal() != now);
        }
        GeoBone hollow = getAnimationProcessor().getBone("hollow");
        if (hollow != null) hollow.setHidden(now >= 0);
    }
}
