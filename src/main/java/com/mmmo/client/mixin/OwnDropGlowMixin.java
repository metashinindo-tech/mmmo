package com.mmmo.client.mixin;

import com.mmmo.client.fx.OwnDropGlow;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 自分だけが拾える落とし物に縁取りの光(client/fx/OwnDropGlow。依頼者の指示 2026-11-23)。 */
@Mixin(Minecraft.class)
public abstract class OwnDropGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void mmmo$ownDrop(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (OwnDropGlow.glows(entity)) cir.setReturnValue(true);
    }
}
