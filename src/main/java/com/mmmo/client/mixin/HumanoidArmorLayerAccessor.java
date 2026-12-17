package com.mmmo.client.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 防具の層の部位ごとの形(外套を Epic Fight の網で描く時に使う。WearableItemLayerMixin)。 */
@Mixin(HumanoidArmorLayer.class)
public interface HumanoidArmorLayerAccessor {

    @Invoker("getArmorModel")
    HumanoidModel<?> mmmo$armorModel(EquipmentSlot slot);
}
