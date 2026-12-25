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
    private static final float PLATE_GAP = 0.35F, PLATE_SCALE = 0.025F, BAR_W = 48, BAR_H = 4;
    /** 札の字の大きさと、字の絵の細かさ(札の単位あたりの画素。近くで見てもぼやけないように)。 */
    private static final float PLATE_TEXT = 8.2F;
    private static final double PLATE_PIXELS = 3;
    private static final int INK = 0xF02A2030, INK_EDGE = 0xFFA79FA6, TRACK = 0xFF4A3A44, PAPER = 0xFFD8432F, FIBER = 0xFFFBE3D2, GOLD = 0xFFFFD98A;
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

    /** 墨の紙の札(名前とレベル。レベルは本人との差で色)と、その下の体力の紙(減ると右から破れる。依頼者の選び 2026-12-24)。 */
    private void plate(T e, PoseStack pose, MultiBufferSource buffers) {
        net.minecraft.client.gui.Font font = com.mmmo.client.ui.BookFont.of(PLATE_TEXT, PLATE_PIXELS), small = com.mmmo.client.ui.BookFont.of(6F, PLATE_PIXELS);
        var normal = net.minecraft.client.gui.Font.DisplayMode.POLYGON_OFFSET;
        pose.pushPose();
        pose.translate(0, e.getBbHeight() + PLATE_GAP, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(PLATE_SCALE, -PLATE_SCALE, PLATE_SCALE);
        Matrix4f m = pose.last().pose();
        int lv = e.mobLevel(), lc = levelColor(lv);
        String name = e.getDisplayName().getString(), level = "Lv " + lv;
        float nameW = font.width(name), w = Math.max(BAR_W, nameW + font.width(level) + 13), x0 = -w / 2, x1 = w / 2;
        VertexConsumer vc = buffers.getBuffer(RenderType.textBackground());
        // 札(薄い縁 → 墨)
        quad(vc, m, x0 - 0.7F, -14.7F, x1 + 0.7F, -2.3F, INK_EDGE, 0F);
        quad(vc, m, x0, -14F, x1, -3F, INK, 0.01F);
        // 体力の紙
        float r = Math.min(1, Math.max(0, e.getHealth()) / Math.max(1, e.getMaxHealth())), step = BAR_H / 4F, tip = x0 + 1 + Math.max(1.5F, (w - 2) * r);
        quad(vc, m, x0, -1F, x1, BAR_H + 1, INK, 0F);
        quad(vc, m, x0 + 1, 0, x1 - 1, BAR_H, TRACK, 0.01F);
        for (int k = 0; k < 4; k++) {
            float end = r >= 0.999F ? x1 - 1 : Math.max(x0 + 1.5F, tip - 3.2F * com.mmmo.client.ui.UiDraw.rip(k + e.getId()));
            quad(vc, m, x0 + 1, k * step, end, (k + 1) * step, PAPER, 0.02F);
            if (r < 0.999F) quad(vc, m, Math.max(x0 + 1, end - 0.9F), k * step, end, (k + 1) * step, FIBER, 0.03F);
        }
        pose.translate(0, 0, 0.12F);   // 字は札より手前
        m = pose.last().pose();
        font.drawInBatch(name, x0 + 4, -12, 0xFFFBF0D2, false, m, buffers, normal, 0, FULL_BRIGHT);
        font.drawInBatch(level, x1 - 4 - font.width(level), -12, lc == 0xFFFFFF ? GOLD : 0xFF000000 | lc, false, m, buffers, normal, 0, FULL_BRIGHT);
        // 弱点の属性(体力の紙の右。依頼者の指示 2026-11-17)
        String weak = com.mmmo.combat.element.Elements.weaknessText(e).getString();
        if (!weak.isEmpty()) {
            float ww = small.width(weak);
            quad(buffers.getBuffer(RenderType.textBackground()), m, x1 + 2.5F, -1F, x1 + 6.5F + ww, 7.4F, 0xFFD9A441, 0F);
            pose.translate(0, 0, 0.12F);
            small.drawInBatch(weak, x1 + 4.5F, 0F, 0xFF2A2030, false, pose.last().pose(), buffers, normal, 0, FULL_BRIGHT);
        }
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
