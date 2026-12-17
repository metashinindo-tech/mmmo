package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.TaxCollector;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * 天秤の徴税人の模型。背の天秤の竿を、皿の重さ(TaxCollector.tilt)だけ傾ける。皿は竿と逆に回して水平に吊るす。
 * 右の皿(pan_r)が重い時は右が下がる。
 */
public class TaxCollectorModel extends DefaultedEntityGeoModel<TaxCollector> {

    /** 一番傾いた時の竿の角度(ラジアン)。 */
    public static final float MAX_TILT = (float) Math.toRadians(24);

    public TaxCollectorModel() {
        super(Mmmo.id(TaxCollector.ID), false);
    }

    @Override
    public void setCustomAnimations(TaxCollector e, long instanceId, AnimationState<TaxCollector> state) {
        super.setCustomAnimations(e, instanceId, state);
        var proc = getAnimationProcessor();
        GeoBone beam = proc.getBone("beam"), l = proc.getBone("pan_l"), r = proc.getBone("pan_r");
        if (beam == null) return;
        float a = e.tilt(state.getPartialTick()) * MAX_TILT;
        beam.setRotZ(beam.getRotZ() + a);
        if (l != null) l.setRotZ(l.getRotZ() - a);
        if (r != null) r.setRotZ(r.getRotZ() - a);
    }
}
