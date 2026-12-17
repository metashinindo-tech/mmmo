package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.prop.Meteor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 大隕石(mob/prop/Meteor)の描画。依頼者の MOD「Modular Staves」の client/renderer/MeteorRenderer をそのまま移した物(依頼者の指示 2026-11-26)。
 * 変えたのは名前と、絵の置き場所、共通処理(元の RenderUtil)をこの中へ入れた事、描く先(VertexConsumer)を使う直前に取り直す事だけ。
 * 隕石の描画(すべて手続き生成の立体メッシュ、全面発光):
 * ひび割れた溶岩の岩塊(凹凸+クレーター)・揺らめく溶岩の殻・三層の炎の尾・放射状の炎舌・降着円盤のような二重の炎の輪・
 * 炎を引いて公転する岩の破片群。
 */
public class MeteorRenderer extends EntityRenderer<Meteor> {

    private static final ResourceLocation ROCK = Mmmo.id("textures/entity/meteor.png");
    private static final ResourceLocation FLAME = Mmmo.id("textures/entity/meteor_flame.png");

    private static final Mesh CORE = lumpySphere(24, 36, 7, 0.16F, true);
    private static final Mesh SHELL = lumpySphere(14, 24, 3, 0.05F, false);
    private static final Mesh[] DEBRIS = {lumpySphere(8, 12, 21, 0.28F, false), lumpySphere(8, 12, 22, 0.30F, false), lumpySphere(8, 12, 23, 0.26F, false)};

    public MeteorRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(Meteor entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(Meteor entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float r = Meteor.VISUAL_SIZE * 0.5F;
        // 元は rock と glow を先に 2 つとも取っていたが、この環境では 2 つ目を取った時に 1 つ目が閉じて「Not building!」で落ちる。使う直前に取り直す(絵は同じ)
        RenderType rockType = RenderType.entityCutoutNoCull(ROCK), glowType = RenderType.eyes(FLAME);

        pose.pushPose();
        pose.translate(0, r, 0);

        // --- 岩塊(自転) ---
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(age * 3F));
        pose.mulPose(Axis.XP.rotationDegrees(age * 1.7F + 20F));
        pose.scale(r * 0.92F, r * 0.92F, r * 0.92F);
        draw(buffer.getBuffer(rockType), pose, CORE, 255, 255, 255, 255, false);
        pose.popPose();

        // --- 溶岩の殻(逆回転、加算) ---
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-age * 5F));
        pose.scale(r * 1.12F, r * 1.12F, r * 1.12F);
        draw(buffer.getBuffer(glowType), pose, SHELL, 255, 140, 40, 70, true);
        pose.popPose();

        // --- 炎の尾(三層、ゆらぎ付き。常に真上へ伸びる) ---
        float[][] layers = {{1.08F, 6.0F, 255, 80, 20, 90}, {0.82F, 4.4F, 255, 150, 40, 130}, {0.52F, 2.8F, 255, 225, 140, 170}};
        for (int i = 0; i < layers.length; i++) {
            float[] l = layers[i];
            float flick = 1F + 0.09F * (float) Math.sin(age * 0.9F + i * 2.1F);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(age * (6F + i * 4F)));
            cone(buffer.getBuffer(glowType), pose, r * l[0], r * l[1] * flick, 14, (int) l[2], (int) l[3], (int) l[4], (int) l[5]);
            pose.popPose();
        }

        // --- 放射状の炎舌(2枚の交差板) ---
        int tongues = 16;
        for (int i = 0; i < tongues; i++) {
            float a = (float) (Math.PI * 2 * i / tongues) + age * 0.025F;
            float h = r * (1.4F + 0.55F * (float) Math.sin(age * 0.75F + i * 1.7F));
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float bx = ca * r * 0.88F, bz = sa * r * 0.88F, by = r * (0.15F + 0.35F * ((i * 7) % 5) / 4F);
            float tx = bx + ca * h * 0.35F, tz = bz + sa * h * 0.35F, ty = by + h;
            float w = r * 0.30F;
            quad(buffer.getBuffer(glowType), pose, bx - -sa * w, by, bz - ca * w, bx + -sa * w, by, bz + ca * w, tx, ty, tz, 255, 190, 80, 200);
            quad(buffer.getBuffer(glowType), pose, bx - ca * w, by, bz - sa * w, bx + ca * w, by, bz + sa * w, tx, ty, tz, 255, 150, 50, 150);
        }

        // --- 降着円盤のような二重の炎の輪 ---
        disc(buffer.getBuffer(glowType), pose, age * 4F, 0F, r * 1.3F, r * 2.0F, 48, 255, 160, 50, 120);
        disc(buffer.getBuffer(glowType), pose, -age * 6F, 28F, r * 1.15F, r * 1.75F, 48, 255, 90, 25, 110);

        // --- 炎を引いて公転する破片 ---
        for (int i = 0; i < 10; i++) {
            float orbit = age * (0.035F + 0.006F * (i % 4)) * (i % 2 == 0 ? 1 : -1) + i * 0.63F;
            float rad = r * (1.45F + 0.28F * (i % 3));
            float x = (float) Math.cos(orbit) * rad, z = (float) Math.sin(orbit) * rad;
            float y = r * (0.35F * (float) Math.sin(age * 0.04F + i) + ((i % 4) - 1.5F) * 0.32F);
            float s = r * (0.15F + 0.025F * (i % 5));
            pose.pushPose();
            pose.translate(x, y, z);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(age * (7F + i) + i * 40F));
            pose.mulPose(Axis.ZP.rotationDegrees(age * 5F + i * 25F));
            pose.scale(s, s, s);
            draw(buffer.getBuffer(rockType), pose, DEBRIS[i % DEBRIS.length], 255, 255, 255, 255, false);
            pose.popPose();
            cone(buffer.getBuffer(glowType), pose, s * 0.7F, s * 6F, 8, 255, 150, 40, 170);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(Meteor entity) {
        return ROCK;
    }

    // ---------------------------------------------------------------- 描画ヘルパー

    private static void draw(VertexConsumer vc, PoseStack pose, Mesh mesh, int r, int g, int b, int a, boolean both) {
        PoseStack.Pose p = pose.last();
        float[] d = mesh.data;
        for (int t = 0; t < d.length; t += 18) {
            float[] v0 = v(d[t], d[t + 1], d[t + 2], d[t + 3], d[t + 4], 1), v1 = v(d[t + 5], d[t + 6], d[t + 7], d[t + 8], d[t + 9], 1),
                    v2 = v(d[t + 10], d[t + 11], d[t + 12], d[t + 13], d[t + 14], 1);
            float nx = d[t + 15], ny = d[t + 16], nz = d[t + 17];
            tri(vc, p, v0, v1, v2, r, g, b, a, nx, ny, nz);
            if (both) tri(vc, p, v2, v1, v0, r, g, b, a, -nx, -ny, -nz);
        }
    }

    /** 底面(y=0)から真上に伸びる円錐(両面)。vは根元=1・先端=0。 */
    private static void cone(VertexConsumer vc, PoseStack pose, float radius, float height, int segs, int r, int g, int b, int a) {
        PoseStack.Pose p = pose.last();
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (Math.PI * 2 * i / segs), a1 = (float) (Math.PI * 2 * (i + 1) / segs);
            float u0 = (float) i / segs, u1 = (float) (i + 1) / segs;
            float[] b0 = v((float) Math.cos(a0) * radius, 0, (float) Math.sin(a0) * radius, u0, 1, 1);
            float[] b1 = v((float) Math.cos(a1) * radius, 0, (float) Math.sin(a1) * radius, u1, 1, 1);
            float[] tip = v(0, height, 0, (u0 + u1) / 2, 0, 0);
            tri(vc, p, b0, b1, tip, r, g, b, a, 0, 1, 0);
            tri(vc, p, b1, b0, tip, r, g, b, a, 0, -1, 0);
        }
    }

    /** 根元の2点と先端1点の炎舌(両面の三角形)。 */
    private static void quad(VertexConsumer vc, PoseStack pose, float ax, float ay, float az, float bx, float by, float bz,
                             float tx, float ty, float tz, int r, int g, int b, int a) {
        PoseStack.Pose p = pose.last();
        float[] v0 = v(ax, ay, az, 0, 1, 1), v1 = v(bx, by, bz, 1, 1, 1), tip = v(tx, ty, tz, 0.5F, 0, 0);
        tri(vc, p, v0, v1, tip, r, g, b, a, 0, 1, 0);
        tri(vc, p, v1, v0, tip, r, g, b, a, 0, -1, 0);
    }

    /** 水平なリング(両面)。tiltで傾け、yawで回す。 */
    private static void disc(VertexConsumer vc, PoseStack pose, float yaw, float tilt, float inner, float outer, int segs, int r, int g, int b, int a) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        PoseStack.Pose p = pose.last();
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (Math.PI * 2 * i / segs), a1 = (float) (Math.PI * 2 * (i + 1) / segs);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = (float) i / segs * 3F, u1 = (float) (i + 1) / segs * 3F;
            float[] i0 = v(c0 * inner, 0, s0 * inner, u0, 1, 1), i1 = v(c1 * inner, 0, s1 * inner, u1, 1, 1);
            float[] o1 = v(c1 * outer, 0, s1 * outer, u1, 0.1F, 0), o0 = v(c0 * outer, 0, s0 * outer, u0, 0.1F, 0);
            quad(vc, p, i0, i1, o1, o0, r, g, b, a, 0, 1, 0);
            quad(vc, p, o0, o1, i1, i0, r, g, b, a, 0, -1, 0);
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- メッシュ生成

    /** 三角形ごとに (x,y,z,u,v)×3 + 面法線(3) = 18 float。 */
    private record Mesh(float[] data) {}

    private static float hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 362437;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535F;
    }

    private static float noise(float x, float y, float z, int seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        float fx = x - x0, fy = y - y0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        float[] c = new float[8];
        for (int i = 0; i < 8; i++) c[i] = hash(x0 + (i & 1), y0 + (i >> 1 & 1), z0 + (i >> 2 & 1), seed);
        float a = c[0] + (c[1] - c[0]) * fx, b = c[2] + (c[3] - c[2]) * fx, d = c[4] + (c[5] - c[4]) * fx, e = c[6] + (c[7] - c[6]) * fx;
        float m = a + (b - a) * fy, n = d + (e - d) * fy;
        return m + (n - m) * fz;
    }

    /** ノイズで歪めた球(面ごとの法線で角張った岩肌にする)。craters=trueならクレーターを穿つ。 */
    private static Mesh lumpySphere(int lat, int lon, int seed, float amp, boolean craters) {
        java.util.Random rnd = new java.util.Random(seed * 7919L);
        List<float[]> cr = new ArrayList<>();
        if (craters) {
            for (int i = 0; i < 9; i++) {
                double th = Math.acos(rnd.nextDouble() * 2 - 1), ph = rnd.nextDouble() * Math.PI * 2;
                cr.add(new float[]{(float) (Math.sin(th) * Math.cos(ph)), (float) Math.cos(th), (float) (Math.sin(th) * Math.sin(ph)), 0.35F + rnd.nextFloat() * 0.35F});
            }
        }
        float[][][] pts = new float[lat + 1][lon + 1][5];
        for (int i = 0; i <= lat; i++) {
            for (int j = 0; j <= lon; j++) {
                double th = Math.PI * i / lat, ph = Math.PI * 2 * (j % lon) / lon;
                float dx = (float) (Math.sin(th) * Math.cos(ph)), dy = (float) Math.cos(th), dz = (float) (Math.sin(th) * Math.sin(ph));
                float n = noise(dx * 2.2F + 10, dy * 2.2F + 10, dz * 2.2F + 10, seed) * 0.65F + noise(dx * 5F + 40, dy * 5F + 40, dz * 5F + 40, seed + 5) * 0.35F;
                float rad = 1F + amp * (n * 2F - 1F);
                for (float[] c : cr) {
                    float dot = Math.max(-1F, Math.min(1F, dx * c[0] + dy * c[1] + dz * c[2]));
                    float ang = (float) Math.acos(dot);
                    if (ang < c[3]) {
                        float t = 1F - ang / c[3];
                        rad -= 0.13F * t * t * (3 - 2 * t) + (ang > c[3] * 0.8F ? 0.03F : 0F); // 縁が少し盛り上がる火口
                    }
                }
                pts[i][j] = new float[]{dx * rad, dy * rad, dz * rad, (float) j / lon, (float) i / lat};
            }
        }
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                tri(out, pts[i][j], pts[i + 1][j], pts[i + 1][j + 1]);
                tri(out, pts[i][j], pts[i + 1][j + 1], pts[i][j + 1]);
            }
        }
        float[] data = new float[out.size()];
        for (int i = 0; i < data.length; i++) data[i] = out.get(i);
        return new Mesh(data);
    }

    private static void tri(List<Float> out, float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float nx = -(uy * vz - uz * vy), ny = -(uz * vx - ux * vz), nz = -(ux * vy - uy * vx); // 外向き
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-6F) {
            nx = 0; ny = 1; nz = 0;
        } else {
            nx /= len; ny /= len; nz /= len;
        }
        for (float[] p : new float[][]{a, b, c}) for (int k = 0; k < 5; k++) out.add(p[k]);
        out.add(nx); out.add(ny); out.add(nz);
    }

    // ---------------------------------------------------------------- 頂点の出力(元の RenderUtil。頂点は {x, y, z, u, v, アルファ倍率})

    static final int LIGHT = 15728880;

    static void vertex(VertexConsumer vc, PoseStack.Pose p, float[] v, int r, int g, int b, int a, float nx, float ny, float nz) {
        vc.addVertex(p, v[0], v[1], v[2]).setColor(r, g, b, Math.max(0, Math.min(255, (int) (a * v[5])))).setUv(v[3], v[4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(p, nx, ny, nz);
    }

    static void quad(VertexConsumer vc, PoseStack.Pose p, float[] v0, float[] v1, float[] v2, float[] v3, int r, int g, int b, int a,
                     float nx, float ny, float nz) {
        vertex(vc, p, v0, r, g, b, a, nx, ny, nz);
        vertex(vc, p, v1, r, g, b, a, nx, ny, nz);
        vertex(vc, p, v2, r, g, b, a, nx, ny, nz);
        vertex(vc, p, v3, r, g, b, a, nx, ny, nz);
    }

    /** 三角形は最後の頂点を重ねた縮退四角形として出力する。 */
    static void tri(VertexConsumer vc, PoseStack.Pose p, float[] v0, float[] v1, float[] v2, int r, int g, int b, int a,
                    float nx, float ny, float nz) {
        quad(vc, p, v0, v1, v2, v2, r, g, b, a, nx, ny, nz);
    }

    static float[] v(float x, float y, float z, float u, float v, float a) {
        return new float[]{x, y, z, u, v, a};
    }
}
