package com.mmmo.client.ui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 装備の実際の立体の模型を画面に描く(依頼者の指示 2026-12-24「アイコンは実際の 3d モデルで」)。
 * 武器は模型の点から一番長い向きを測り、柄を下にして縦に立て、枠の長さに合わせる。ゆっくり左右に向きを変える。ほかの装備は持ち物の枠の見た目を大きく。
 */
public final class GearModel {

    /** 模型の真ん中・立てる回し方・長さ・幅。 */
    private record Fit(Vector3f center, Quaternionf stand, float length, float width) {}

    private static final Map<BakedModel, Fit> FITS = new WeakHashMap<>();
    /** 左右に向く角度(度)・正面からのずれ・1 往復の長さ(ミリ秒)・見下ろす角度・手前に出す奥行き。 */
    private static final float SWING = 32F, FRONT = 14F, TILT = 8F, DEPTH = 60F;
    private static final long PERIOD = 7000L;

    private GearModel() {}

    /** 武器を縦に立てて描く。(cx, cy) = 真ん中、length = 一番長い所、width = 幅の上限。 */
    public static void standing(GuiGraphics g, ItemStack stack, float cx, float cy, float length, float width) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        Fit f = FITS.computeIfAbsent(model, m -> measure(m, stack));
        if (f.length() <= 0F) {   // 模型の点が無い物(描き方が自前の物)
            flat(g, stack, cx, cy, Math.min(length, width));
            return;
        }
        float k = Math.min(length / f.length(), width / Math.max(0.01F, f.width()));
        draw(g, stack, model, cx, cy, k, ItemDisplayContext.NONE, f);
    }

    /** 持ち物の枠の見た目を size の大きさで。 */
    public static void flat(GuiGraphics g, ItemStack stack, float cx, float cy, float size) {
        Minecraft mc = Minecraft.getInstance();
        draw(g, stack, mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0), cx, cy, size, ItemDisplayContext.GUI, null);
    }

    private static void draw(GuiGraphics g, ItemStack stack, BakedModel model, float cx, float cy, float k, ItemDisplayContext context, @javax.annotation.Nullable Fit fit) {
        PoseStack pose = g.pose();
        g.flush();
        pose.pushPose();
        pose.translate(cx, cy, DEPTH);
        pose.scale(k, -k, k);
        if (fit != null) {
            float turn = FRONT + SWING * Mth.sin((net.minecraft.Util.getMillis() % PERIOD) / (float) PERIOD * Mth.TWO_PI);
            pose.mulPose(Axis.XP.rotationDegrees(TILT));
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.mulPose(fit.stand());
            pose.translate(0.5F - fit.center().x, 0.5F - fit.center().y, 0.5F - fit.center().z);   // 描く側が 0.5 ずらす分を戻す
            Lighting.setupFor3DItems();
        } else if (!model.usesBlockLight()) Lighting.setupForFlatItems();
        Minecraft.getInstance().getItemRenderer().render(stack, context, false, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    /** 模型の点から、長い向き(縦)・その次に長い向き(横)を測る。 */
    private static Fit measure(BakedModel model, ItemStack stack) {
        List<Vector3f> pts = new ArrayList<>();
        BakedModel base = model.applyTransform(ItemDisplayContext.NONE, new PoseStack(), false);
        RandomSource rnd = RandomSource.create(42L);
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        if (!base.isCustomRenderer()) for (BakedModel pass : base.getRenderPasses(stack, true)) for (Direction side : sides) {
            for (BakedQuad q : pass.getQuads(null, side, rnd, ModelData.EMPTY, null)) {
                int[] v = q.getVertices();
                int stride = v.length / 4;
                for (int i = 0; i < 4; i++)
                    pts.add(new Vector3f(Float.intBitsToFloat(v[i * stride]), Float.intBitsToFloat(v[i * stride + 1]), Float.intBitsToFloat(v[i * stride + 2])));
            }
        }
        if (pts.isEmpty()) return new Fit(new Vector3f(), new Quaternionf(), 0F, 0F);
        Vector3f mean = new Vector3f();
        for (Vector3f p : pts) mean.add(p);
        mean.div(pts.size());
        Matrix3f cov = new Matrix3f().zero();
        for (Vector3f p : pts) {
            Vector3f d = new Vector3f(p).sub(mean);
            cov.m00 += d.x * d.x;
            cov.m01 += d.x * d.y;
            cov.m02 += d.x * d.z;
            cov.m11 += d.y * d.y;
            cov.m12 += d.y * d.z;
            cov.m22 += d.z * d.z;
        }
        cov.m10 = cov.m01;
        cov.m20 = cov.m02;
        cov.m21 = cov.m12;
        Vector3f up = axis(cov, new Vector3f(0.6F, 0.75F, 0.05F), null);
        if (up.x + up.y < 0) up.negate();
        Vector3f right = axis(cov, new Vector3f(0.75F, -0.6F, 0.1F), up);
        if (right.x - right.y < 0) right.negate();
        Vector3f out = new Vector3f(right).cross(up);
        // 模型の向き(right・up・out)を画面の右・上・手前へ
        Quaternionf stand = new Quaternionf().setFromNormalized(new Matrix3f(right, up, out).transpose());
        Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
        for (Vector3f p : pts) {
            Vector3f q = stand.transform(new Vector3f(p));
            lo.min(q);
            hi.max(q);
        }
        Vector3f center = new Quaternionf(stand).conjugate().transform(new Vector3f(lo).add(hi).mul(0.5F));
        return new Fit(center, stand, hi.y - lo.y, Math.max(hi.x - lo.x, hi.z - lo.z));
    }

    /** 点の散らばりの一番大きい向き(without に直交する中で)。 */
    private static Vector3f axis(Matrix3f cov, Vector3f start, @javax.annotation.Nullable Vector3f without) {
        Vector3f v = new Vector3f(start);
        for (int i = 0; i < 48; i++) {
            if (without != null) v.sub(new Vector3f(without).mul(v.dot(without)));
            if (v.lengthSquared() < 1e-12F) v.set(0.3F, 0.2F, 0.9F);
            v.normalize();
            Vector3f n = cov.transform(new Vector3f(v));
            if (n.lengthSquared() < 1e-14F) break;
            v = n;
        }
        if (without != null) v.sub(new Vector3f(without).mul(v.dot(without)));
        return v.normalize();
    }
}
