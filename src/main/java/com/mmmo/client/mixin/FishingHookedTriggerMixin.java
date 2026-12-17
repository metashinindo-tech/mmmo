package com.mmmo.client.mixin;

import com.mmmo.fishing.HandsOn;
import java.util.Collection;
import net.minecraft.advancements.critereon.FishingRodHookedTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * バニラの「釣り竿で釣った」の進捗の合図で、Hands-On Fishing の竿の釣果を拾う(2026-12-13)。
 * Hands-On は釣った出来事(ItemFishedEvent)を送らず、この合図だけを代わりの浮きで出す(釣果は手に入る前の物)。
 * 本作の竿の判じは HandsOn.landed の中(Hands-On の竿の時だけ。バニラの竿は今まで通り ItemFishedEvent で拾う)。
 */
@Mixin(FishingRodHookedTrigger.class)
public abstract class FishingHookedTriggerMixin {

    @Inject(method = "trigger", at = @At("HEAD"))
    private void mmmo$handsOnLanded(ServerPlayer player, ItemStack rod, FishingHook hook, Collection<ItemStack> stacks, CallbackInfo ci) {
        HandsOn.landed(player, rod, stacks);
    }
}
