package com.mmmo.client.fx;

import com.mmmo.skill.summon.FistPose;
import com.mmmo.skill.summon.GiantFist;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 巨き拳の拳の描画(召喚士の専用スキル。2026-11-26)。手の甲と手首(紫黒の鱗)・指と親指(淡い桃藤色)・手首の棘の房(両脇と上で揺らす)の 3 つの模型
 * (tools/gen_fist_model.py。作り直し 3 回目 2026-11-27: 握った拳の形、常に不透明。依頼者の決定)。模型の親指は -x(後ろから見て右)で、左の拳の形。右の拳は左右を返して描く。
 * 位置と向きは、持ち主に少し遅れて付いてくる足元と向きから FistPose で出す(GiantFist.drawPose)。ねじれ・伸び(太さは体積を保つ)も FistPose。
 */
public class GiantFistRenderer extends EntityRenderer<GiantFist> {

    /** 大きさ(模型の 1 ブロック = SCALE ブロック)。カメラに近くても透けない(依頼者の決定 2026-11-27「常に不透明」。代わりに FistPose の構えと軌道をカメラから離した)。 */
    public static final float SCALE = 1.0F;
    public static final ModelResourceLocation ARM = standalone("summon/fist_arm"), HAND = standalone("summon/fist_hand"), GILL = standalone("summon/fist_gill");
    public static final java.util.List<ModelResourceLocation> MODELS = java.util.List.of(ARM, HAND, GILL);
    /** 拳の真ん中(模型の単位。描く時の芯)・手首の棘の房の付け根(右側。左は x を 16 から引く。上は y = GILL_TOP)。 */
    public static final float PIVOT_Z = 21F, GILL_X = 12.5F, GILL_Y = 8F, GILL_Z = 9F, GILL_TOP = 12.5F;

    private static ModelResourceLocation standalone(String path) {
        return ModelResourceLocation.standalone(com.mmmo.Mmmo.id(path));
    }

    public GiantFistRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5F;
    }

    @Override
    public boolean shouldRender(GiantFist e, Frustum frustum, double x, double y, double z) {
        return e.owner() != null;
    }

    @Override
    public void render(GiantFist e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Player o = e.owner();
        if (o == null) return;
        // 持ち主に少し遅れて付いてくる足元と向き(GiantFist.drawBase / drawYaw)
        float baseYaw = e.drawYaw(o, partial);
        Vec3 base = e.drawBase(o, partial);
        draw(e.drawPose(o, partial), base, baseYaw, e.getPosition(partial), e.tickCount + partial, e.slot(), 1F, 1F, 1F, pose, buffers, light);
        super.render(e, yaw, partial, pose, buffers, light);
    }

    /**
     * 拳 1 つを描く(召喚士の拳と、敵の双つの巨き拳 mob/kinds/FistTwin で共通)。
     * p = 姿(手元の向き)、base = 足元(世界)、baseYaw = 手元の向きの基準(度)、entityPos = 描いている実体の補間した位置、
     * size = 大きさの倍率(位置 p.pos も同じ倍率で広げる)、tint = 色の倍率(当たった時に赤く)、fadeOut = 倒れて消える時の透け(1 = 見える)。
     * slot 1(右)は模型の左右を返す(親指が持ち主の側に来る)。
     */
    public static void draw(FistPose.Pose p, Vec3 base, float baseYaw, Vec3 entityPos, float age, int slot, float size, float tint, float fadeOut, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 world = base.add(FistPose.toWorld(p.pos().scale(size), baseYaw));
        Vec3 at = world.subtract(entityPos);
        Vec3 dir = FistPose.toWorld(p.dir(), baseYaw);
        float dirYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float dirPitch = (float) Math.toDegrees(-Math.asin(Mth.clamp(dir.y, -1, 1)));
        float alpha = fadeOut;
        float k = (float) p.stretch(), thin = (float) (1 / Math.sqrt(k));
        float g = tint;
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-dirYaw));
        pose.mulPose(Axis.XP.rotationDegrees(dirPitch));
        pose.mulPose(Axis.ZP.rotationDegrees((float) p.roll()));
        pose.scale(SCALE * size * thin * (slot == 1 ? -1 : 1), SCALE * size * thin, SCALE * size * k);
        pose.translate(-0.5, -0.5, -PIVOT_Z / 16.0);
        ResourceLocation atlas = TextureAtlas.LOCATION_BLOCKS;
        VertexConsumer solid = buffers.getBuffer(alpha < 1F ? RenderType.entityTranslucent(atlas) : RenderType.entityCutoutNoCull(atlas));
        FloatingSummonRenderer.quads(ARM, pose, solid, 1F, g, g, alpha, light);
        // 手首の棘の房: 両脇と上。羽ばたくように開閉し、速く動くほど大きく後ろへ流れる
        float sweep = (float) Mth.clamp((k - 1) * 90, -20, 35);
        for (int side = 0; side < 3; side++) {
            pose.pushPose();
            if (side == 2) {
                // 上: 右の房を 90 度起こす(外 = +y)
                pose.translate(8 / 16.0, GILL_TOP / 16.0, GILL_Z / 16.0);
                pose.mulPose(Axis.ZP.rotationDegrees(90F));
            } else {
                pose.translate((side == 0 ? GILL_X : 16 - GILL_X) / 16.0, GILL_Y / 16.0, GILL_Z / 16.0);
                pose.scale(side == 0 ? 1 : -1, 1, 1);
            }
            pose.mulPose(Axis.YP.rotationDegrees(10F * Mth.sin(age * 0.23F + slot * 1.3F + side * 2.1F) - sweep * 0.5F));
            pose.mulPose(Axis.ZP.rotationDegrees(8F * Mth.sin(age * 0.17F + side * 2F) + sweep * 0.4F));
            FloatingSummonRenderer.quads(GILL, pose, solid, 1F, g, g, alpha, light);
            pose.popPose();
        }
        FloatingSummonRenderer.quads(HAND, pose, solid, 1F, g, g, alpha, light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(GiantFist e) {
        return net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
    }
}
