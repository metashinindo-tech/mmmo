package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.KnightSteed;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 首なしの槍騎士の馬(mob/kinds/KnightSteed)。形と動きは geo・animations の knight_steed(tools/gen_knight_steed.py)、絵は textures/entity/knight_steed/<見た目>.png
 * (光る所は _glowmask)。大きさは馬ごと(steedScale)× 鞍の高さ合わせ(FIT)。竿立ち(rear)は体の骨 body を起こす。
 */
public class KnightSteedRenderer extends GeoEntityRenderer<KnightSteed> {

    private static final ResourceLocation GEO = Mmmo.id("geo/entity/knight_steed.geo.json"), ANIM = Mmmo.id("animations/entity/knight_steed.animation.json");
    /** 鞍の高さを乗り手の腰(tools/gen_mobs.py の RIDER_SEAT。前の馬の鞍 33px)に合わせる倍率。この馬の鞍の上は 26px。 */
    public static final float FIT = 33F / 26F;
    /** 竿立ちで体を起こす角度(ラジアン)。 */
    public static final float REAR = (float) Math.toRadians(38);

    public KnightSteedRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(KnightSteed s) {
                return GEO;
            }

            @Override
            public ResourceLocation getTextureResource(KnightSteed s) {
                return Mmmo.id("textures/entity/knight_steed/" + KnightSteed.LOOKS[s.look()] + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(KnightSteed s) {
                return ANIM;
            }

            @Override
            public RenderType getRenderType(KnightSteed s, ResourceLocation tex) {
                return s.look() == KnightSteed.SPIRIT ? RenderType.entityTranslucent(tex) : RenderType.entityCutoutNoCull(tex);
            }

            @Override
            public void setCustomAnimations(KnightSteed s, long instanceId, AnimationState<KnightSteed> state) {
                super.setCustomAnimations(s, instanceId, state);
                float r = s.rear(state.getPartialTick());
                if (r <= 0.001F) return;
                GeoBone body = getAnimationProcessor().getBone("body");
                if (body != null) body.setRotX(body.getRotX() + r * REAR);
            }
        });
        this.shadowRadius = 0.9F;
        // 砂の馬は光る所が無い(_glowmask が全部透明)。GeckoLib は空の光の絵で落ちるので、砂の馬では光の層を描かない(2026-12-14 の総点検で見つけた: 見るとクライアントが落ちた)
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack pose, KnightSteed s, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, float partialTick, int light, int overlay) {
                if (s.look() == KnightSteed.SAND) return;
                super.render(pose, s, model, type, buffers, buffer, partialTick, light, overlay);
            }
        });
    }

    /** 馬具・鎧・翼の骨の箱を隠す(子の骨は隠さない)。 */
    @Override
    public void preRender(PoseStack pose, KnightSteed s, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer, boolean reRender, float partialTick,
                          int light, int overlay, int color) {
        if (!reRender) for (GeoBone b : model.topLevelBones()) hideGear(b);
        super.preRender(pose, s, model, buffers, buffer, reRender, partialTick, light, overlay, color);
    }

    private static void hideGear(GeoBone b) {
        boolean gear = false;
        for (String p : com.mmmo.client.mount.MountRenderer.GEAR_BONES) if (b.getName().startsWith(p)) gear = true;
        b.setHidden(gear);
        b.setChildrenHidden(false);
        for (GeoBone c : b.getChildBones()) hideGear(c);
    }

    /** 生き物でない実体は GeckoLib が体の向きを回さないので、ここで向きと大きさを掛ける。 */
    @Override
    public void render(KnightSteed s, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        float k = s.steedScale() * FIT;
        pose.scale(k, k, k);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, s.yRotO, s.getYRot())));
        super.render(s, yaw, partialTick, pose, buffers, s.look() == KnightSteed.SPIRIT ? 0xF000F0 : light);
        pose.popPose();
    }
}
