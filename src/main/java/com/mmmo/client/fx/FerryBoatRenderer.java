package com.mmmo.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mmmo.world.FerryBoat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BoatModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 渡し守の舟(world/FerryBoat): バニラの濃い樫の舟の形を 1.35 倍に、櫂を漕ぎ(追い込みでは速く)、舳先に灯の竿(灯を掲げると明るく大きく)。
 * 傾き(舵)と揺れは実体の同期の値から。呑まれた後は描かない。
 */
public class FerryBoatRenderer extends EntityRenderer<FerryBoat> {

    private static final ResourceLocation TEX = ResourceLocation.withDefaultNamespace("textures/entity/boat/dark_oak.png");
    private static final float SCALE = 1.35F;
    private static final BlockState POLE = Blocks.SPRUCE_FENCE.defaultBlockState(), LANTERN = Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true),
            CHAIN = Blocks.CHAIN.defaultBlockState();

    private final BoatModel model;
    private final ModelPart left, right;

    public FerryBoatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        ModelPart root = ctx.bakeLayer(ModelLayers.createBoatModelName(Boat.Type.DARK_OAK));
        this.model = new BoatModel(root);
        this.left = root.getChild("left_paddle");
        this.right = root.getChild("right_paddle");
        this.shadowRadius = 0.9F;
    }

    @Override
    public void render(FerryBoat boat, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (boat.phase() == FerryBoat.FAIL && boat.phaseTick > 14) return;
        pose.pushPose();
        float t = boat.tickCount + partial;
        pose.translate(0, 0.375, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180F - Mth.rotLerp(partial, boat.yRotO, boat.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 0.17F) * 1.6F));                 // 波に揺れる
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(boat.roll(), -14F, 14F)));         // 舵で傾く
        // 舳先の灯の竿(舟の前 = −z。模型を返す前に置く。細く低く、乗る人の視界を塞がない)
        pose.pushPose();
        boolean lit = boat.lantern();
        pose.translate(0, 0.05, -1.55 * SCALE);
        pose.scale(0.6F, 0.75F, 0.6F);
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(POLE, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.translate(0, 1, -0.35);
        float swing = Mth.sin(t * 0.13F) * 6F;
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(swing));
        float s = lit ? 1.25F : 1F;
        pose.scale(s, s, s);
        pose.translate(-0.5, -1.3, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(LANTERN, pose, buffers, lit ? 0xF000F0 : Math.max(light, 0xA000A0), OverlayTexture.NO_OVERLAY);
        pose.translate(0, 0.75, 0);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(CHAIN, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        // 舟
        pose.scale(-SCALE, -SCALE, SCALE);
        pose.mulPose(Axis.YP.rotationDegrees(90F));
        float row = t * (boat.alert() == FerryBoat.FINAL ? 0.9F : 0.5F);
        paddle(left, row, 0);
        paddle(right, row, 1);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(TEX)), light, OverlayTexture.NO_OVERLAY);
        model.waterPatch().render(pose, buffers.getBuffer(RenderType.waterMask()), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(boat, yaw, partial, pose, buffers, light);
    }

    /** 櫂を漕ぐ(バニラの舟の漕ぎ方と同じ式)。 */
    private static void paddle(ModelPart p, float time, int side) {
        p.xRot = Mth.clampedLerp((-(float) Math.PI / 3F), -0.2617994F, (Mth.sin(-time) + 1.0F) / 2.0F);
        p.yRot = Mth.clampedLerp((-(float) Math.PI / 4F), (float) Math.PI / 4F, (Mth.sin(-time + 1.0F) + 1.0F) / 2.0F);
        if (side == 1) p.yRot = (float) Math.PI - p.yRot;
    }

    @Override
    public ResourceLocation getTextureLocation(FerryBoat boat) {
        return TEX;
    }
}
