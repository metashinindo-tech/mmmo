package com.mmmo.client.mob;

import com.mmmo.client.fx.HitFlash;
import net.minecraft.world.phys.Vec3;
import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 本作の敵の描画(GeckoLib)。モデル・絵・動きは tools/gen_mobs.py が書いた geo/entity・textures/entity・animations/entity。
 * 光る所は _glowmask。構えの間は頭の上に構えの印(textures/gui/stance/&lt;構え&gt;.png)を出す。
 * 頭の上に名前・レベル・体力(PLATE_RANGE ブロック以内で見えている敵だけ。体力の帯のあるボスは出さない)。
 */
public class MmmoMobRenderer<T extends MmmoMob> extends GeoEntityRenderer<T> {

    /** 構えの印の大きさ(ブロック)と、頭の上の高さ。 */
    private static final float ICON_SIZE = 0.5F, ICON_GAP = 0.45F;
    /** 頭の上の札: 出す距離・頭からの高さ・文字の大きさ・帯の幅と高さ(文字の単位)。 */
    public static final double PLATE_RANGE = 16;
    private static final float PLATE_GAP = 0.35F, PLATE_SCALE = 0.025F, BAR_W = 40, BAR_H = 4;
    private static final int FULL_BRIGHT = 0xF000F0;

    public MmmoMobRenderer(EntityRendererProvider.Context ctx, String kind, float scale, float shadow) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(kind), true));
        withScale(scale);
        this.shadowRadius = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** 形を自分で動かす敵(灯蛾の群れなど)の描画。model = その敵の模型(GeoModel)。 */
    public MmmoMobRenderer(EntityRendererProvider.Context ctx, software.bernie.geckolib.model.GeoModel<T> model, float scale, float shadow) {
        super(ctx, model);
        withScale(scale);
        this.shadowRadius = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** 模型の描画の倍率(withScale の高さ。レイドのボスの登場演出のカメラが模型の大きさを測る: client/ui/hud/RaidIntroHud)。 */
    public float modelScale() {
        return scaleHeight;
    }

    /** 死ぬ時にバニラ式の横倒しをしない(崩れ方は動きの death に任せる)。 */
    @Override
    protected float getDeathMaxRotation(T animatable) {
        return 0F;
    }

    /** 当たった瞬間は体を白く光らせる(client/fx/HitFlash)。 */
    @Override
    public int getPackedOverlay(T animatable, float u, float partialTick) {
        return HitFlash.overlay(animatable, super.getPackedOverlay(animatable, u, partialTick));
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        // ヒットストップの間は細かく震わせる
        Vec3 j = HitFlash.jitter(entity);
        pose.pushPose();
        pose.translate(j.x, j.y, j.z);
        float rs = entity.renderScale();
        if (rs != 1F) pose.scale(rs, rs, rs);
        super.render(entity, yaw, partialTick, pose, buffers, light);
        pose.popPose();
        com.mmmo.client.fx.StuckBlades.renderOn(entity, partialTick, pose, buffers, light);   // 投刃士の刺さった刃(2026-11-25)
        boolean plate = showPlate(entity);
        if (plate) plate(entity, pose, buffers);
        Stance s = entity.stance();
        if (s == Stance.NONE || entity.isDeadOrDying()) return;
        ResourceLocation tex = Mmmo.id("textures/gui/stance/" + s.name().toLowerCase(Locale.ROOT) + ".png");
        pose.pushPose();
        pose.translate(0, entity.getBbHeight() + ICON_GAP + (plate ? 0.45F : 0F), 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float h = ICON_SIZE / 2;
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        vertex(vc, m, -h, -h, 0, 1);
        vertex(vc, m, h, -h, 1, 1);
        vertex(vc, m, h, h, 1, 0);
        vertex(vc, m, -h, h, 0, 0);
        pose.popPose();
    }

    /** 札を出さない(PV の撮影の道具 client/film が撮っている間だけ立てる。その道具は配布 jar に入らないので、こちらからは呼ばない)。 */
    public static volatile boolean hidePlates;

    /** 札を出すか: 生きていて、近く、見えていて、ボスでない。 */
    private boolean showPlate(T e) {
        net.minecraft.client.player.LocalPlayer p = net.minecraft.client.Minecraft.getInstance().player;
        if (p == null || e.isDeadOrDying() || e.isInvisible() || e.miniature()) return false;
        if (hidePlates) return false;
        com.mmmo.mob.PoiseTier t = e.def().tier();
        if (t == com.mmmo.mob.PoiseTier.BOSS || t == com.mmmo.mob.PoiseTier.KING) return false;
        return e.distanceToSqr(p) <= PLATE_RANGE * PLATE_RANGE && p.hasLineOfSight(e);
    }

    /** 名前とレベル(本人との差で色)、体力の帯と数。 */
    private void plate(T e, PoseStack pose, MultiBufferSource buffers) {
        net.minecraft.client.gui.Font font = getFont();
        pose.pushPose();
        pose.translate(0, e.getBbHeight() + PLATE_GAP, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(PLATE_SCALE, -PLATE_SCALE, PLATE_SCALE);
        Matrix4f m = pose.last().pose();
        int lv = e.mobLevel();
        net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.literal("Lv" + lv + " ").withColor(levelColor(lv))
                .append(e.getDisplayName().copy().withColor(0xFFFFFF));
        float w = font.width(name);
        font.drawInBatch(name, -w / 2, -12, 0xFFFFFFFF, false, m, buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x40000000, FULL_BRIGHT);
        // 体力の帯(枠・減った所・残り)と数
        float hp = Math.max(0, e.getHealth()), max = Math.max(1, e.getMaxHealth()), r = Math.min(1, hp / max);
        float x0 = -BAR_W / 2, x1 = BAR_W / 2, fill = x0 + BAR_W * r;
        VertexConsumer vc = buffers.getBuffer(RenderType.textBackground());
        quad(vc, m, x0 - 1, -1, x1 + 1, BAR_H + 1, 0xC0101014, 0F);
        quad(vc, m, x0, 0, x1, BAR_H, 0xFF3A1414, 0.01F);
        quad(vc, m, x0, 0, fill, BAR_H, r > 0.5F ? 0xFF4CC04C : r > 0.25F ? 0xFFE0B030 : 0xFFE04040, 0.02F);
        // 弱点の属性(体力の帯の右。依頼者の指示 2026-11-17)
        net.minecraft.network.chat.Component weak = com.mmmo.combat.element.Elements.weaknessText(e);
        if (!weak.getString().isEmpty()) {
            pose.pushPose();
            pose.scale(0.6F, 0.6F, 0.6F);
            font.drawInBatch(weak, (x1 + 3) / 0.6F, (BAR_H / 2F) / 0.6F - 4, 0xFFFFFFFF, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x40000000, FULL_BRIGHT);
            pose.popPose();
        }
        String num = (int) Math.ceil(hp) + " / " + (int) Math.ceil(max);
        pose.pushPose();
        pose.scale(0.6F, 0.6F, 0.6F);
        float nw = font.width(num);
        font.drawInBatch(num, -nw / 2, (BAR_H + 2) / 0.6F, 0xFFE8E8E8, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        pose.popPose();
        pose.popPose();
    }

    /** レベルの色: 自分より 5 以上低い = 灰、近い = 白、3 以上高い = 橙、6 以上高い = 赤。 */
    static int levelColor(int lv) {
        com.mmmo.playerclass.PlayerRpgPayload me = com.mmmo.client.ClientPlayerRpg.get();
        int d = lv - (me == null ? lv : me.level());
        return d <= -5 ? 0x9A9A9A : d >= 6 ? 0xFF5050 : d >= 3 ? 0xFFA040 : 0xFFFFFF;
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int argb, float z) {
        vc.addVertex(m, x0, y0, z).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x0, y1, z).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y1, z).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y0, z).setColor(argb).setLight(FULL_BRIGHT);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float u, float v) {
        vc.addVertex(m, x, y, 0).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
