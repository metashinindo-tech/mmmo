package com.mmmo.client.mixin;

import com.mmmo.client.DesariaArmorMeshes;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import yesman.epicfight.api.client.model.SkinnedMesh;
import yesman.epicfight.client.renderer.patched.layer.WearableItemLayer;

/**
 * Epic Fight は防具の形(変換した網)をアイテムの種類ごとに 1 つだけ覚える。本作の防具は同じアイテムでも
 * 鎧装型を纏う人ごとに違う形(Fantasy Armor の組)になるので、本作の防具だけ「組と部位」ごとに覚え直す(`DesariaArmorMeshes`)。
 */
@Mixin(value = WearableItemLayer.class, remap = false)
public abstract class WearableItemLayerMixin {

    @Shadow @Final private static Map<ResourceLocation, SkinnedMesh> ARMOR_MODELS;

    @Inject(method = "getArmorModel", at = @At("HEAD"), cancellable = true)
    private void mmmo$cachedPerLook(HumanoidArmorLayer<?, ?, ?> layer, HumanoidModel<?> original, Model custom, LivingEntity entity,
                                    ArmorItem item, ItemStack stack, EquipmentSlot slot, CallbackInfoReturnable<SkinnedMesh> cir) {
        String key = DesariaArmorMeshes.key(entity, stack, slot);
        if (key == null) return;
        SkinnedMesh mesh = DesariaArmorMeshes.get(key);
        if (mesh != null) {
            cir.setReturnValue(mesh);
            return;
        }
        // 覚えた形を使わずに作り直させる(作った形は戻りで本作の側へ移す)
        ARMOR_MODELS.remove(BuiltInRegistries.ITEM.getKey(item));
    }

    @Inject(method = "getArmorModel", at = @At("RETURN"))
    private void mmmo$rememberPerLook(HumanoidArmorLayer<?, ?, ?> layer, HumanoidModel<?> original, Model custom, LivingEntity entity,
                                      ArmorItem item, ItemStack stack, EquipmentSlot slot, CallbackInfoReturnable<SkinnedMesh> cir) {
        String key = DesariaArmorMeshes.key(entity, stack, slot);
        if (key == null || cir.getReturnValue() == null) return;
        DesariaArmorMeshes.put(key, cir.getReturnValue());
        ARMOR_MODELS.remove(BuiltInRegistries.ITEM.getKey(item));
    }

    @Shadow
    private SkinnedMesh getArmorModel(HumanoidArmorLayer<?, ?, ?> layer, HumanoidModel<?> original, Model custom, LivingEntity entity, ArmorItem item, ItemStack stack, EquipmentSlot slot) {
        throw new AssertionError();
    }

    /**
     * 外套(見た目の書で鎧に着せた 1 部位だけの見た目。依頼者の決定 2026-11-26「防具の上から」)を、鎧を描いた後に別の網で重ねる。
     * 網は外套の見た目の鎧(印 = 外套。着せた見た目なし)として作り、本作の側で覚える(DesariaArmorMeshes。上の 2 つ)。一人称では描かない。
     */
    @Inject(method = "renderLayer(Lyesman/epicfight/world/capabilities/entitypatch/LivingEntityPatch;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I[Lyesman/epicfight/api/utils/math/OpenMatrix4f;FFFF)V",
            at = @At("TAIL"))
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void mmmo$cloak(yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch entitypatch, LivingEntity entity, HumanoidArmorLayer vanillaLayer,
                            com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers, int packedLight,
                            yesman.epicfight.api.utils.math.OpenMatrix4f[] poses, float bob, float yRot, float xRot, float partialTicks, CallbackInfo ci) {
        if (entitypatch.isFirstPerson()) return;
        ItemStack worn = entity.getItemBySlot(EquipmentSlot.CHEST);
        if (!(worn.getItem() instanceof ArmorItem armorItem) || com.mmmo.client.DesariaArmorRenderer.setOf(entity) != null) return;
        String cloak = com.mmmo.loot.GearLooks.overlay(worn);
        if (cloak == null) return;
        ItemStack shape = new ItemStack(worn.getItem());
        shape.set(com.mmmo.core.registry.ModDataComponents.LOOK.get(), cloak);
        HumanoidModel<?> vanillaModel = ((HumanoidArmorLayerAccessor) vanillaLayer).mmmo$armorModel(EquipmentSlot.CHEST);
        Model custom = net.neoforged.neoforge.client.ClientHooks.getArmorModel(entity, shape, EquipmentSlot.CHEST, vanillaModel);
        SkinnedMesh mesh = getArmorModel(vanillaLayer, vanillaModel, custom, entity, armorItem, shape, EquipmentSlot.CHEST);
        if (mesh == null) return;
        mesh.initialize();
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(com.mmmo.Mmmo.MOD_ID, "textures/item/gear/" + cloak + ".png");
        mesh.draw(poseStack, buffers, net.minecraft.client.renderer.RenderType.armorCutoutNoCull(tex), packedLight, 1F, 1F, 1F, 1F,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, entitypatch.getArmature(), poses);
    }

    /** 資源の読み直し(Epic Fight が覚えた形を捨てる時)に、本作の側の形も捨てる。 */
    @Inject(method = "clearModels", at = @At("HEAD"))
    private static void mmmo$clear(CallbackInfo ci) {
        DesariaArmorMeshes.clear();
    }
}
