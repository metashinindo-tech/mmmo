package com.mmmo.client.mob;

import com.mmmo.mob.MmmoMob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

/**
 * 敵の骨 bone に、見た目だけのアイテムを持たせる(実際の手の物ではないので、能力値と判定は変わらない)。
 * 骨の原点 = 握る所、刃 = 骨の -Y(下)へ。平らな面は体の左右を向く(横から見て刃の面が見える)。
 * 平らなアイテムの絵(左下が柄・右上が切っ先)を前提にする。
 */
public class HeldItemLayer<T extends MmmoMob> extends BlockAndItemGeoLayer<T> {

    /** 絵の中の握る所(アイテムの中心からの位置。ブロック)。 */
    private static final float GRIP = 0.31F;

    private final String bone;
    private final ResourceLocation item;
    private final float scale;
    private ItemStack stack;

    public HeldItemLayer(GeoRenderer<T> renderer, String bone, ResourceLocation item, float scale) {
        super(renderer);
        this.bone = bone;
        this.item = item;
        this.scale = scale;
    }

    private ItemStack stack() {
        if (stack == null) stack = new ItemStack(BuiltInRegistries.ITEM.get(item));
        return stack;
    }

    @Override
    protected ItemStack getStackForBone(GeoBone b, T animatable) {
        return bone.equals(b.getName()) ? stack() : null;
    }

    @Override
    protected ItemDisplayContext getTransformTypeForStack(GeoBone b, ItemStack s, T animatable) {
        return ItemDisplayContext.NONE;
    }

    @Override
    protected void renderStackForBone(PoseStack pose, GeoBone b, ItemStack s, T animatable, MultiBufferSource buffers, float partialTick, int light, int overlay) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(90F));
        pose.mulPose(Axis.ZP.rotationDegrees(-135F));
        pose.scale(scale, scale, scale);
        pose.translate(GRIP, GRIP, 0F);
        super.renderStackForBone(pose, b, s, animatable, buffers, partialTick, light, overlay);
        pose.popPose();
    }
}
