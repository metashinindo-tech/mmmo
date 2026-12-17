package com.mmmo.client.mob;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.ShadowPuppet;
import com.mmmo.Mmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * 影絵の描画。光の外では床に伏せた影(倒して紙の薄さに潰す)か、壁の幕に貼り付いた影(立ったまま潰す)。光が当たると人形の体が起き上がる。
 * 伏せる割合と厚みは ShadowPuppet.lie・depth(tick ごとに滑らかに移る)。
 */
public class ShadowPuppetRenderer extends MmmoMobRenderer<ShadowPuppet> {

    /** 影の時の厚み(元の何倍か)と、床から浮かせる高さ(ブロック。ちらつき防止)。 */
    public static final float FLAT = 0.06F, LIFT = 0.03F;

    /** 影の時に足して描く淡い紫の絵(tools/gen_mobs.py が書く)。 */
    public static final ResourceLocation SHADE = Mmmo.id("textures/entity/shadow_puppet_shade.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    public ShadowPuppetRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, ShadowPuppet.ID, 1.0F, 0.6F * (float) MmmoMob.BOSS_GROW);
        // 影の間(体の厚みが無い間)は、輪郭を淡く光らせる(暗い床でも影の在り処が分かる)
        addRenderLayer(new GeoRenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, ShadowPuppet e, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, float pt, int light, int overlay) {
                float k = 1F - e.depth(pt);
                if (k <= 0.02F) return;
                RenderType eyes = RenderType.eyes(SHADE);
                int a = (int) (255 * k);
                getRenderer().reRender(model, pose, buffers, e, eyes, buffers.getBuffer(eyes), pt, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.color(a, a, a, a));
            }
        });
    }

    @Override
    protected void applyRotations(ShadowPuppet e, PoseStack pose, float age, float yaw, float pt, float nativeScale) {
        super.applyRotations(e, pose, age, yaw, pt, nativeScale);
        float lie = e.lie(pt), d = FLAT + (1F - FLAT) * e.depth(pt);
        pose.translate(0, LIFT * lie, 0);
        pose.mulPose(Axis.XP.rotationDegrees(90F * lie));
        pose.scale(1F, 1F, d);
    }
}
