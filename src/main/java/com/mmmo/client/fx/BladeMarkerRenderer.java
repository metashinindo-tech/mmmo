package com.mmmo.client.fx;

import com.mmmo.core.registry.ModItems;
import com.mmmo.skill.BladeMarker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 地面や壁に落ちている投刃士の刃(skill/BladeMarker)。敵に刺さった刃(StuckBlades)と同じ短剣を、刃先を飛んできた向きへ向けて少し埋めて描く。
 * 短剣の模型は FIXED の向きで刃先が (-1, 1, 0)。後に書いた回転から先に掛かる: Z 45(刃先 -X)→ Y 90(刃先 +Z)→ X 下向きの傾き → Y 飛んできた向き。
 */
public class BladeMarkerRenderer extends EntityRenderer<BladeMarker> {

    /** 大きさ・刃を地面から引き出す長さ(私の判断。0 だと刃が全部埋まって柄だけ見える)。 */
    public static final float SIZE = 1.3F, SINK = 0.25F;

    private final ItemRenderer items;
    private ItemStack blade;

    public BladeMarkerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
    }

    @Override
    public void render(BladeMarker e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (blade == null) blade = new ItemStack(ModItems.DAGGER.get());
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(pt, e.yRotO, e.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, e.xRotO, e.getXRot())));
        pose.translate(0, 0, -SINK * SIZE);
        pose.mulPose(Axis.YP.rotationDegrees(90F));
        pose.mulPose(Axis.ZP.rotationDegrees(45F));
        pose.scale(SIZE, SIZE, SIZE);
        items.renderStatic(blade, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), e.getId());
        pose.popPose();
        super.render(e, yaw, pt, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(BladeMarker e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
