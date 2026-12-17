package com.mmmo.client.fx;

import com.mmmo.combat.shot.MagicBolt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 弾の描画(依頼者の指示 2026-11-14: 弓の矢は見かけだけ矢の形で飛ばす)。弓の矢(色 ARROW_COLOR)だけ、バニラの矢の絵を
 * 進む向きに描く。当たりと傷は今まで通り弾(MagicBolt)のまま。ほかの弾は今まで通り尾の粒子だけ。
 */
public class MagicBoltRenderer extends EntityRenderer<MagicBolt> {
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");

    /** 爆裂の火の玉は Iron's Spells のファイアーボールと同じ見た目(依頼者の指示 2026-11-24)。大きさは ISB の火の玉と同じ 0.75。 */
    public static final float ISB_FIREBALL_SCALE = 0.75F;
    private final io.redspace.ironsspellbooks.entity.spells.fireball.FireballRenderer isbFireball;

    public MagicBoltRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
        this.isbFireball = new io.redspace.ironsspellbooks.entity.spells.fireball.FireballRenderer(ctx, ISB_FIREBALL_SCALE);
    }

    /** 火の玉の半径(爆裂 = 大きな火の玉、爆裂矢 = 矢の先の小さな火)。 */
    public static final float FIREBALL_SIZE = 0.7F, FIRE_ARROW_SIZE = 0.2F;
    /** 目の前の火の玉を薄くする距離(ブロック)。 */
    public static final double NEAR_FADE = 1.2;
    /** 投げ槍の模型の大きさ。 */
    public static final float SPEAR_SIZE = 2.0F;
    private net.minecraft.world.item.ItemStack spear;
    private final net.minecraft.client.renderer.entity.ItemRenderer items;

    public static float orbSize(MagicBolt bolt) {
        return bolt.style() == MagicBolt.STYLE_FIREBALL ? FIREBALL_SIZE : FIRE_ARROW_SIZE;
    }

    @Override
    public void render(MagicBolt bolt, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        // 爆裂: Iron's Spells のファイアーボールの描画をそのまま使う(向きは進む向きから。2026-11-24)
        if (bolt.style() == MagicBolt.STYLE_FIREBALL) {
            Vec3 v = bolt.getDeltaMovement();
            if (v.lengthSqr() > 1.0E-6) {
                float yRot = (float) Math.toDegrees(Mth.atan2(v.x, v.z)), xRot = (float) Math.toDegrees(Mth.atan2(v.y, v.horizontalDistance()));
                bolt.setYRot(yRot);
                bolt.setXRot(xRot);
                bolt.yRotO = yRot;
                bolt.xRotO = xRot;
            }
            isbFireball.render(bolt, yaw, partialTick, pose, buffers, light);
            return;
        }
        if (bolt.style() == MagicBolt.STYLE_NOTE) return;
        if (bolt.style() == MagicBolt.STYLE_SPEAR) {   // 竜槍士の投げ槍: 槍の模型を進む向きへ向けて描く(2026-11-28)
            Vec3 v = bolt.getDeltaMovement();
            if (v.lengthSqr() < 1.0E-6) return;
            if (spear == null) spear = new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.SPEAR.get());
            // 向きの取り方は落ちた刃(BladeMarkerRenderer・ThrownBlades.aim)と同じ(槍の模型も FIXED で刃先が (-1, 1, 0))
            Vec3 d = v.normalize();
            float yRot = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), xRot = (float) Math.toDegrees(Math.asin(Mth.clamp(-d.y, -1, 1)));
            pose.pushPose();
            pose.translate(0, bolt.getBbHeight() / 2, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-yRot));
            pose.mulPose(Axis.XP.rotationDegrees(xRot));
            pose.mulPose(Axis.YP.rotationDegrees(90F));
            pose.mulPose(Axis.ZP.rotationDegrees(45F));
            pose.scale(SPEAR_SIZE, SPEAR_SIZE, SPEAR_SIZE);
            items.renderStatic(spear, net.minecraft.world.item.ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, bolt.level(), bolt.getId());
            pose.popPose();
            return;
        }
        if (bolt.style() == MagicBolt.STYLE_WAVE) {   // 魔剣士の衝撃波: 進む向きに立つ三日月の刃(client/fx/WaveRender。2026-11-25)
            WaveRender.render(bolt, partialTick, pose, buffers);
            return;
        }   // 吟遊詩人の音符: 粒だけ(ClientHooks.boltTrail。2026-11-25)
        // 切り札の一閃: 回りながら飛ぶ光る札(2026-11-24)
        if (bolt.style() == MagicBolt.STYLE_CARD) {
            double d = Math.sqrt(entityRenderDispatcher.distanceToSqr(bolt));
            pose.pushPose();
            pose.translate(0, bolt.getBbHeight() / 2, 0);
            Blaze.card(pose, buffers, entityRenderDispatcher.cameraOrientation(), bolt.getDeltaMovement(), bolt.tickCount + partialTick, (float) Mth.clamp((d - 0.6) / 0.8, 0, 1));
            pose.popPose();
            return;
        }
        // 火の矢(2026-11-23: client/fx/Blaze)
        if (bolt.style() != MagicBolt.STYLE_NONE) {
            Vec3 vel = bolt.getDeltaMovement();
            pose.pushPose();
            pose.translate(0, bolt.getBbHeight() / 2, 0);
            if (bolt.style() == MagicBolt.STYLE_FIRE_ARROW && vel.lengthSqr() > 1.0E-6) {
                Vec3 tip = vel.normalize().scale(0.35);
                pose.translate(tip.x, tip.y, tip.z);
            }
            // 目の前(撃った直後)は薄くして画面を塞がない
            double d = Math.sqrt(entityRenderDispatcher.distanceToSqr(bolt));
            float fade = (float) Mth.clamp((d - NEAR_FADE) / NEAR_FADE, 0, 1);
            Blaze.orb(pose, buffers, entityRenderDispatcher.cameraOrientation(), vel, bolt.tickCount + partialTick, orbSize(bolt), Blaze.Palette.FIRE, fade);
            pose.popPose();
            if (bolt.style() == MagicBolt.STYLE_FIREBALL) return;
        }
        if (!bolt.arrow()) return;
        Vec3 v = bolt.getDeltaMovement();
        if (v.lengthSqr() < 1.0E-6) return;
        float yRot = (float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG);
        float xRot = (float) (Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
        pose.pushPose();
        // バニラの矢の描き方と同じ向きの取り方(ArrowRenderer)
        pose.mulPose(Axis.YP.rotationDegrees(yRot - 90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(xRot));
        pose.mulPose(Axis.XP.rotationDegrees(45.0F));
        pose.scale(0.05625F, 0.05625F, 0.05625F);
        pose.translate(-4.0F, 0.0F, 0.0F);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(ARROW));
        PoseStack.Pose p = pose.last();
        vertex(p, vc, -7, -2, -2, 0.0F, 0.15625F, -1, 0, 0, light);
        vertex(p, vc, -7, -2, 2, 0.15625F, 0.15625F, -1, 0, 0, light);
        vertex(p, vc, -7, 2, 2, 0.15625F, 0.3125F, -1, 0, 0, light);
        vertex(p, vc, -7, 2, -2, 0.0F, 0.3125F, -1, 0, 0, light);
        vertex(p, vc, -7, 2, -2, 0.0F, 0.15625F, 1, 0, 0, light);
        vertex(p, vc, -7, 2, 2, 0.15625F, 0.15625F, 1, 0, 0, light);
        vertex(p, vc, -7, -2, 2, 0.15625F, 0.3125F, 1, 0, 0, light);
        vertex(p, vc, -7, -2, -2, 0.0F, 0.3125F, 1, 0, 0, light);
        for (int i = 0; i < 4; i++) {
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
            p = pose.last();
            vertex(p, vc, -8, -2, 0, 0.0F, 0.0F, 0, 1, 0, light);
            vertex(p, vc, 8, -2, 0, 0.5F, 0.0F, 0, 1, 0, light);
            vertex(p, vc, 8, 2, 0, 0.5F, 0.15625F, 0, 1, 0, light);
            vertex(p, vc, -8, 2, 0, 0.0F, 0.15625F, 0, 1, 0, light);
        }
        pose.popPose();
        super.render(bolt, yaw, partialTick, pose, buffers, light);
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer vc, int x, int y, int z, float u, float v, int nx, int nz, int ny, int light) {
        vc.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(MagicBolt bolt) {
        return ARROW;
    }
}
