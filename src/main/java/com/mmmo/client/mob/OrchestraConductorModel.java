package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.OrchestraConductor;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * 呪いの楽団の指揮者の模型。胸の中のメトロノームの振り子(metronome)を拍に合わせて振る(1 往復 = 2 拍。独奏の間は速く)。
 */
public class OrchestraConductorModel extends DefaultedEntityGeoModel<OrchestraConductor> {

    /** 振り子の一番振れた角度(ラジアン)と、独奏の間の速さの倍率。 */
    public static final float SWING = (float) Math.toRadians(28);
    public static final float SOLO_RATE = 1.5F;

    public OrchestraConductorModel() {
        super(Mmmo.id(OrchestraConductor.ID), false);
    }

    @Override
    public void setCustomAnimations(OrchestraConductor e, long instanceId, AnimationState<OrchestraConductor> state) {
        super.setCustomAnimations(e, instanceId, state);
        GeoBone bob = getAnimationProcessor().getBone("metronome");
        if (bob == null) return;
        float t = (e.tickCount + state.getPartialTick()) * (e.phase() == 2 ? SOLO_RATE : 1F);
        bob.setRotZ(bob.getRotZ() + SWING * (float) Math.sin(Math.PI * t / OrchestraConductor.BEAT));
    }
}
