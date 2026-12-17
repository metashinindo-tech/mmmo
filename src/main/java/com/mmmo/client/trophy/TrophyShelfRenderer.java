package com.mmmo.client.trophy;

import com.mmmo.trophy.TrophyShelfBlock;
import com.mmmo.trophy.TrophyShelfEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 記念品の飾り台の上に、飾った物を立てて描く(左から 3 つ、正面を向く)。 */
public class TrophyShelfRenderer implements BlockEntityRenderer<TrophyShelfEntity> {

    /** 飾る物の大きさと間隔。 */
    private static final float SCALE = 0.36F, STEP = 0.32F;

    public TrophyShelfRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(TrophyShelfEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float yaw = -be.getBlockState().getValue(TrophyShelfBlock.FACING).toYRot();
        for (int i = 0; i < TrophyShelfEntity.SLOTS; i++) {
            ItemStack s = be.items().get(i);
            if (s.isEmpty()) continue;
            pose.pushPose();
            pose.translate(0.5, TrophyShelfBlock.TOP, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(yaw + 180F));
            pose.translate((1 - i) * STEP, SCALE / 2F, 0);   // 0 番が見る人の左
            pose.scale(SCALE, SCALE, SCALE);
            Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), i);
            pose.popPose();
        }
    }
}
