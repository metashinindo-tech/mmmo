package com.mmmo.client.mob;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.MaskOwl;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** 仮面の大梟の描画。嘘の仮面の分身には影が無い(本物だけ影がある。依頼者の案 2026-11-20)。 */
public class MaskOwlRenderer extends MmmoMobRenderer<MaskOwl> {

    public MaskOwlRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new MaskOwlModel(), 1.0F, 1.2F * (float) MmmoMob.BOSS_GROW);
    }

    @Override
    protected float getShadowRadius(MaskOwl e) {
        return e.isClone() ? 0F : super.getShadowRadius(e);
    }
}
