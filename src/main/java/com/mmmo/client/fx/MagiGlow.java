package com.mmmo.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

import java.util.List;

/**
 * 魔装の刃の筋が脈打って光る(依頼者の選択 2026-12-09「刃の筋が脈打って光る」・色は紫)。
 * 刃の刻印と樋の上に浮かせた光の面(models/item/magi_glow_<段>。tools/gen_magi_blade.py)を、刃と同じ手の補正・置き方で加算の光として描く。
 */
public final class MagiGlow {
    /** 魔力の色(紫)。 */
    public static final float R = 0xB0 / 255F, G = 0x5C / 255F, B = 0xFF / 255F;
    /** 脈の速さ(1 刻みあたりの角度、段ごと)と、暗い時の明るさ(最大に対する割合)。 */
    public static final float[] SPEED = {0, 0.16F, 0.22F, 0.3F};
    public static final float FLOOR = 0.25F;
    public static final ModelResourceLocation[] MODELS = {null, model(1), model(2), model(3)};

    private MagiGlow() {}

    private static ModelResourceLocation model(int stage) {
        return ModelResourceLocation.standalone(com.mmmo.Mmmo.id("item/magi_glow_" + stage));
    }

    public static List<ModelResourceLocation> models() {
        return List.of(MODELS[1], MODELS[2], MODELS[3]);
    }

    /** 脈の明るさ(FLOOR..1)。t = 刻み(部分刻みを含む)。 */
    public static float pulse(int stage, float t) {
        int s = Mth.clamp(stage, 1, 3);
        float w = 0.5F + 0.5F * Mth.sin(t * SPEED[s]);
        return FLOOR + (1 - FLOOR) * w * w;
    }

    public static void render(Entity owner, int stage, InteractionHand hand, OpenMatrix4f corr, MultiBufferSource buffer, PoseStack pose, float partialTicks) {
        int s = Mth.clamp(stage, 1, 3);
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(MODELS[s]);
        float k = pulse(s, owner.tickCount + partialTicks);
        pose.pushPose();
        MathUtils.mulStack(pose, corr);
        boolean left = hand == InteractionHand.OFF_HAND;
        model = net.neoforged.neoforge.client.ClientHooks.handleCameraTransforms(pose, model,
                left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left);
        pose.translate(-0.5F, -0.5F, -0.5F);
        com.mojang.blaze3d.vertex.VertexConsumer vc = buffer.getBuffer(RenderType.eyes(TextureAtlas.LOCATION_BLOCKS));
        net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(42);
        PoseStack.Pose last = pose.last();
        for (net.minecraft.core.Direction dir : DIRS) {
            for (net.minecraft.client.renderer.block.model.BakedQuad q : model.getQuads(null, dir, rand, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null)) {
                vc.putBulkData(last, q, R * k, G * k, B * k, 1F, com.mmmo.client.MagicBladeLook.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, false);
            }
        }
        pose.popPose();
    }

    private static final net.minecraft.core.Direction[] DIRS = {null, net.minecraft.core.Direction.DOWN, net.minecraft.core.Direction.UP,
            net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST};
}
