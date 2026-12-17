package com.mmmo.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mmmo.client.MagicBladeLook;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * 魔装士の魔装の刃(依頼者の決定 2026-11-25「杖から魔法の刃を伸ばす」→ 2026-12-10 に「呼んだ魔装と杖は入れ替えて」)。Epic Fight が手の杖を描く代わりに、同じ手の位置へ刃(mmmo:magic_blade)を描く。
 * 刃を出すかと色は client/MagicBladeLook(能力値 mmmo:magic_blade)。
 */
@Mixin(value = RenderItemBase.class, remap = false)
public abstract class RenderItemBaseMixin {

    /**
     * 魔装の間は杖を描かず、魔装の刃だけを描く(依頼者の指示 2026-12-10「呼んだ魔装と杖は入れ替えて」)。裂け目から刃がせり出している間は杖のまま。
     * 魔装でない時は何も重ねない(「元々の魔法剣つけっぱなし」: 魔剣士の時の属性の刃は出さない)。
     */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void mmmo$magicBlade(ItemStack stack, LivingEntityPatch<?> patch, InteractionHand hand, OpenMatrix4f[] poses, MultiBufferSource buffer, PoseStack poseStack,
                                 int light, float partialTicks, CallbackInfo ci) {
        if (MagicBladeLook.bladeFor(patch.getOriginal(), stack, hand) == null) return;
        int stage = MagicBladeLook.armStage(patch.getOriginal());
        if (stage <= 0 || com.mmmo.client.fx.ArmsRiftRender.emerging(patch.getOriginal().getId())) return;   // 魔装でない・刃がせり出している間は杖のまま
        ci.cancel();
        // 魔装: 段ごとに育つ結晶の立体の刃(2026-12-09。models/item/magi_blade_<段>)
        ((RenderItemBase) (Object) this).renderItemInHand(MagicBladeLook.armedBlade(Math.min(3, stage)), patch, hand, poses, buffer, poseStack, MagicBladeLook.FULL_BRIGHT, partialTicks);
        // 刃の筋が脈打って紫に光る(2026-12-09)
        com.mmmo.client.fx.MagiGlow.render(patch.getOriginal(), stage, hand, ((RenderItemBase) (Object) this).getCorrectionMatrix(patch, hand, poses), buffer, poseStack, partialTicks);
        // 刃から立ち昇る魔力(2026-12-09): Epic Fight と同じ手の補正を掛けた行列で、刃の上の点を世界へ戻す
        if (com.mmmo.client.fx.MagiAura.due(patch.getOriginal())) {
            OpenMatrix4f corr = ((RenderItemBase) (Object) this).getCorrectionMatrix(patch, hand, poses);
            poseStack.pushPose();
            yesman.epicfight.api.utils.math.MathUtils.mulStack(poseStack, corr);
            org.joml.Matrix4f m = new org.joml.Matrix4f(poseStack.last().pose());
            poseStack.popPose();
            com.mmmo.client.fx.MagiAura.emit(patch.getOriginal(), stage, m);
        }
    }
}
