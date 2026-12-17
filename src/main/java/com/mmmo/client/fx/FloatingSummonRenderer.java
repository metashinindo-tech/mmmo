package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.skill.summon.FloatingSummon;
import com.mmmo.skill.summon.SummonKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 召喚型デザリアの浮かぶ物の描画。刃 = 武器のアイテムの絵(狙いの方へ切っ先を向ける)。
 * 盾 = 聖遺物の盾の立体(OBJ。金と七宝は周りの明るさで、水晶の窓・色石・後光は光る。依頼者の指示 2026-11-14)。
 * 結晶 = 両錐の水晶の立体(OBJ。願いの色で半ば透け、芯が光る。回る)。模型と絵は tools/gen_summon_models.py。
 * 大きさは実体の SCALE(ガーディアンは大きい)。
 */
public class FloatingSummonRenderer extends EntityRenderer<FloatingSummon> {

    private static final int FULL_BRIGHT = 0xF000F0;

    public static final net.minecraft.client.resources.model.ModelResourceLocation CRYSTAL = standalone("summon/crystal"),
            CRYSTAL_CORE = standalone("summon/crystal_core"), SHIELD = standalone("summon/shield"), SHIELD_GLOW = standalone("summon/shield_glow");
    /** 精霊使いの精霊(火・水・風・地)の体・光る所・周りを回る物(tools/gen_spirit_models.py。依頼者の指示 2026-11-24)。 */
    private static final String[] SPIRITS = {"fire", "water", "air", "earth"};
    private static final net.minecraft.client.resources.model.ModelResourceLocation[] SPIRIT_BODY = spirit("body"), SPIRIT_GLOW = spirit("glow"), SPIRIT_ORBIT = spirit("orbit");
    public static final java.util.List<net.minecraft.client.resources.model.ModelResourceLocation> MODELS;

    static {
        java.util.List<net.minecraft.client.resources.model.ModelResourceLocation> all = new java.util.ArrayList<>(java.util.List.of(CRYSTAL, CRYSTAL_CORE, SHIELD, SHIELD_GLOW));
        for (int i = 0; i < SPIRITS.length; i++) all.addAll(java.util.List.of(SPIRIT_BODY[i], SPIRIT_GLOW[i], SPIRIT_ORBIT[i]));
        MODELS = java.util.List.copyOf(all);
    }

    private static net.minecraft.client.resources.model.ModelResourceLocation[] spirit(String part) {
        net.minecraft.client.resources.model.ModelResourceLocation[] out = new net.minecraft.client.resources.model.ModelResourceLocation[SPIRITS.length];
        for (int i = 0; i < SPIRITS.length; i++) out[i] = standalone("summon/spirit_" + SPIRITS[i] + "_" + part);
        return out;
    }

    /** 精霊の芯のアイテム(Summons.spiritItem)→ 模型の番号。 */
    private static int spiritIndex(ItemStack item) {
        if (item.is(net.minecraft.world.item.Items.FIRE_CHARGE)) return 0;
        if (item.is(net.minecraft.world.item.Items.HEART_OF_THE_SEA)) return 1;
        if (item.is(net.minecraft.world.item.Items.WIND_CHARGE)) return 2;
        return 3;
    }
    /** 結晶の透け具合(不透明度)。 */
    public static final float CRYSTAL_ALPHA = 0.78F;

    private static net.minecraft.client.resources.model.ModelResourceLocation standalone(String path) {
        return net.minecraft.client.resources.model.ModelResourceLocation.standalone(com.mmmo.Mmmo.id(path));
    }

    /** 模型の面を全部描く(色を掛ける)。 */
    static void quads(net.minecraft.client.resources.model.ModelResourceLocation id, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer vc,
                              float r, float g, float b, float a, int light) {
        net.minecraft.client.resources.model.BakedModel model = net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(id);
        net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(42);
        PoseStack.Pose last = pose.last();
        for (net.minecraft.core.Direction dir : DIRS) {
            for (net.minecraft.client.renderer.block.model.BakedQuad q : model.getQuads(null, dir, rand, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null)) {
                vc.putBulkData(last, q, r, g, b, a, light, OverlayTexture.NO_OVERLAY, false);
            }
        }
    }

    private static final net.minecraft.core.Direction[] DIRS = {null, net.minecraft.core.Direction.DOWN, net.minecraft.core.Direction.UP,
            net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST};

    private final ItemRenderer items;

    public FloatingSummonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items = ctx.getItemRenderer();
        shadowRadius = 0.2F;
    }

    @Override
    public void render(FloatingSummon e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = e.tickCount + partial;
        float scale = e.getScale();
        float bodyYaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        pose.pushPose();
        pose.translate(0, 0.4 * scale + Math.sin(age * 0.1) * 0.08, 0);
        pose.scale(scale, scale, scale);
        SummonKind kind = e.kind();
        ItemStack stack = e.item();
        switch (kind) {
            case BLADE -> {
                // 切っ先を向いている方へ(アイテムの絵は斜めなので 45 度起こす)
                pose.mulPose(Axis.YP.rotationDegrees(90F - bodyYaw));
                pose.mulPose(Axis.ZP.rotationDegrees(45F));
                pose.scale(0.8F, 0.8F, 0.8F);
            }
            case SHIELD -> {
                // 表(+z)を狙いの方へ。立体の盾と、光る水晶の窓・色石・後光
                pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
                pose.mulPose(Axis.XP.rotationDegrees(-6F + Mth.sin(age * 0.08F) * 2F));
                net.minecraft.resources.ResourceLocation atlas = net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
                quads(SHIELD, pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(atlas)), 1F, 1F, 1F, 1F, light);
                float glow = 0.75F + 0.25F * Mth.sin(age * 0.12F);
                quads(SHIELD_GLOW, pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(atlas)), glow, glow, glow, 1F, FULL_BRIGHT);
                pose.popPose();
                super.render(e, yaw, partial, pose, buffers, light);
                return;
            }
            case CRYSTAL -> {
                // 回る両錐の水晶(願いの色で半ば透ける)と、光る芯
                pose.mulPose(Axis.YP.rotationDegrees(age * 3F));
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.05F) * 6F));
                int c = e.color();
                float cr = ((c >> 16) & 255) / 255F, cg = ((c >> 8) & 255) / 255F, cb = (c & 255) / 255F;
                net.minecraft.resources.ResourceLocation atlas = net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
                float pulse = 0.7F + 0.3F * Mth.sin(age * 0.2F);
                quads(CRYSTAL_CORE, pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.eyes(atlas)), cr * pulse + 0.2F, cg * pulse + 0.2F, cb * pulse + 0.2F, 1F, FULL_BRIGHT);
                quads(CRYSTAL, pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(atlas)), cr, cg, cb, CRYSTAL_ALPHA, FULL_BRIGHT);
                pose.popPose();
                super.render(e, yaw, partial, pose, buffers, light);
                return;
            }
            case SPIRIT -> {
                // 精霊(精霊使い): ブロックの質感の立体(体・光る目と芯・周りを回る物)。前(+z)を向いている方へ
                int i = spiritIndex(stack);
                net.minecraft.resources.ResourceLocation atlas = net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
                pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.07F) * 4F));
                pose.translate(-0.5, -0.35, -0.5);
                quads(SPIRIT_BODY[i], pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(atlas)), 1F, 1F, 1F, 1F, light);
                float pulse = 0.8F + 0.2F * Mth.sin(age * 0.25F);
                quads(SPIRIT_GLOW[i], pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(atlas)), pulse, pulse, pulse, 1F, FULL_BRIGHT);
                pose.translate(0.5, 0, 0.5);
                pose.mulPose(Axis.YP.rotationDegrees(age * 6F));
                pose.translate(-0.5, 0, -0.5);
                quads(SPIRIT_ORBIT[i], pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(atlas)), 1F, 1F, 1F, 1F, i == 0 ? FULL_BRIGHT : light);
                pose.popPose();
                super.render(e, yaw, partial, pose, buffers, light);
                return;
            }
            default -> {
                pose.mulPose(Axis.YP.rotationDegrees(age * 4F));
                pose.scale(0.6F, 0.6F, 0.6F);
            }
        }
        items.renderStatic(stack, ItemDisplayContext.FIXED, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), e.getId());
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FloatingSummon e) {
        return net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
    }
}
