package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.client.fx.book.Ember;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 組み合わせのエフェクトのうち、粒ではない物を世界に描く(依頼者の決定 2026-11-25: 見本帳 第2版の 5 案の組み合わせ)。
 * - 刃の軌跡: 武器の通り道に張る帯(絵は textures/fx/mix/blade_<色>_<コマ>.png。先を行く縁が明るい)。
 * - 稲妻: 細い箱をつないだ折れ線(太さは 1 ブロックの 16 分の 1 が単位)。2 tick ごとに形を引き直した物を順に出し、最後に細い残像。
 * - 岩: 箱を積んだ先細りの岩(絵は rock_<色>_0.png = 1 ブロック 16 ドット。噴き出した瞬間と熱い間は、ひびだけの絵を明るさを落とさず重ねる)。
 * 絵は tools/gen_mix_fx.py。組み立ては MixFx。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MixRender {

    /** 同時に持つ数の上限(超えたら古い物から捨てる)と、描く距離。 */
    public static final int MAX = 700;
    public static final double VIEW = 72;
    /** 岩: 突き出す時の高さの段(tick ごと)、崩れる長さ(tick)、熱い絵を重ねる時の膨らみ。 */
    private static final float[] RISE = {0.3F, 0.8F, 1.14F, 1F};
    public static final int CRUMBLE = 4;
    private static final float INFLATE = 0.004F;
    private static final ResourceLocation WHITE = Mmmo.id("textures/fx/mix/white.png");
    private static final String[] NAMES = {"phys", "fire", "ice", "thunder", "wind", "dark", "holy"};
    private static final List<Item> ITEMS = new ArrayList<>();

    private MixRender() {}

    private abstract static class Item {
        int age, life;
        double x, y, z;
        abstract void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt);
    }

    private static ResourceLocation tex(String kind, int pal, int k) {
        return Mmmo.id("textures/fx/mix/" + kind + "_" + NAMES[Math.floorMod(pal, NAMES.length)] + "_" + k + ".png");
    }

    private static void add(Item it, Vec3 at, int life, int delay) {
        it.x = at.x; it.y = at.y; it.z = at.z;
        it.life = Math.max(1, life);
        it.age = -Math.max(0, delay);
        if (ITEMS.size() >= MAX) ITEMS.remove(0);
        ITEMS.add(it);
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float r, float g, float b, float a, float u, float v, int light, float nx, float ny, float nz) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    // ---- 刃の軌跡

    /** 帯(2026-12-26 から焼けて散る絵 client/fx/book/Ember): 先が白く、尾から冷めて、ドットの塊に崩れる。 */
    private static final class Ribbon extends Item {
        /** 絵ごと: 名前、縦のドットの半分 ÷ 帯の太さの半分。 */
        private static final String[] KIND = {"line", "cut0", "heavy"};
        private static final float[] ROOM = {5.8F, 3.3F, 2.7F};
        float[] pts;      // 点ごとに: 明るい縁の位置 xyz(起点からの差)、幅の向き xyz
        int pal, kind;
        /** 目の方を向く筋か(突き)。 */
        boolean face;

        @Override
        void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt) {
            float t = 0.5F + (age + pt) * EMBER_END / life;
            float glow = Ember.softOf(t) * (Minecraft.getInstance().options.getCameraType().isFirstPerson() ? 0.4F : 1);
            int n = pts.length / 6, rgb = Ember.heat(pal, 0.55F);
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(x, y, z);
            float[][] a = new float[n][], b = new float[n][];
            for (int i = 0; i < n; i++) {
                int q = i * 6, f = Math.max(0, i - 1) * 6, g = Math.min(n - 1, i + 1) * 6;
                Vector3f w = new Vector3f(pts[q + 3], pts[q + 4], pts[q + 5]), c = new Vector3f(pts[q], pts[q + 1], pts[q + 2]);
                float len = w.length();
                if (face) w.set(pts[g] - pts[f], pts[g + 1] - pts[f + 1], pts[g + 2] - pts[f + 2]).cross((float) eye.x - c.x, (float) eye.y - c.y, (float) eye.z - c.z);
                else c.add(w.x / 2, w.y / 2, w.z / 2);
                if (w.lengthSquared() < 1.0E-8F) w.set(0, 1, 0);
                w.normalize(Math.min(len / 2 * ROOM[kind], NEAR_RIBBON * (float) eye.distanceTo(new Vec3(c.x, c.y, c.z))));
                a[i] = new float[]{c.x - w.x, c.y - w.y, c.z - w.z};
                b[i] = new float[]{c.x + w.x, c.y + w.y, c.z + w.z};
            }
            strip(buffers.getBuffer(RenderType.entityTranslucentEmissive(Ember.tex(KIND[kind], NAMES[Math.floorMod(pal, NAMES.length)]))), p, a, b, t, 1, 1, 1);
            if (glow > 0.03F) strip(buffers.getBuffer(com.mmmo.client.fx.book.Pen.soft(Ember.tex(KIND[kind], "soft"))), p, a, b, t, (rgb >> 16 & 255) / 255F * glow, (rgb >> 8 & 255) / 255F * glow, (rgb & 255) / 255F * glow);
        }

        /** 点の並びは先 → 尾、絵の横は尾 → 先。 */
        private static void strip(VertexConsumer vc, PoseStack.Pose p, float[][] a, float[][] b, float t, float r, float g, float bl) {
            int n = a.length;
            float v0 = Ember.row(t), v1 = v0 + Ember.ROW;
            for (int i = 0; i < n - 1; i++) {
                float u0 = 1 - i / (float) (n - 1), u1 = 1 - (i + 1) / (float) (n - 1);
                vert(vc, p, a[i][0], a[i][1], a[i][2], r, g, bl, 1, u0, v0, 0xF000F0, 0, 1, 0);
                vert(vc, p, b[i][0], b[i][1], b[i][2], r, g, bl, 1, u0, v1, 0xF000F0, 0, 1, 0);
                vert(vc, p, b[i + 1][0], b[i + 1][1], b[i + 1][2], r, g, bl, 1, u1, v1, 0xF000F0, 0, 1, 0);
                vert(vc, p, a[i + 1][0], a[i + 1][1], a[i + 1][2], r, g, bl, 1, u1, v0, 0xF000F0, 0, 1, 0);
            }
        }
    }

    /** 当たりの星(前は MIX_FLASH の粒)。本人の目の前では小さく。 */
    private static final class Star extends Item {
        float size, roll;
        int pal;

        @Override
        void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt) {
            float t = age + pt, d = (float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(new Vec3(x, y, z)), h = Math.min(size, d * NEAR_STAR) * 0.8F;
            org.joml.Quaternionf q = Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
            Vector3f r = new Vector3f((float) Math.cos(roll), (float) Math.sin(roll), 0).rotate(q).mul(h), u = new Vector3f((float) -Math.sin(roll), (float) Math.cos(roll), 0).rotate(q).mul(h);
            int rgb = Ember.heat(pal, 0.55F);
            float glow = Ember.softOf(t * 1.6F);
            quad(buffers.getBuffer(RenderType.entityTranslucentEmissive(Ember.tex("hit", NAMES[Math.floorMod(pal, NAMES.length)]))), p, r, u, t, 1, 1, 1);
            if (glow > 0.03F) quad(buffers.getBuffer(com.mmmo.client.fx.book.Pen.soft(Ember.tex("hit", "soft"))), p, r, u, t, (rgb >> 16 & 255) / 255F * glow, (rgb >> 8 & 255) / 255F * glow, (rgb & 255) / 255F * glow);
        }

        private static void quad(VertexConsumer vc, PoseStack.Pose p, Vector3f r, Vector3f u, float t, float cr, float cg, float cb) {
            float v0 = Ember.hitRow(t), v1 = v0 + 1F / Ember.HIT_N;
            vert(vc, p, u.x - r.x, u.y - r.y, u.z - r.z, cr, cg, cb, 1, 0, v0, 0xF000F0, 0, 1, 0);
            vert(vc, p, u.x + r.x, u.y + r.y, u.z + r.z, cr, cg, cb, 1, 1, v0, 0xF000F0, 0, 1, 0);
            vert(vc, p, r.x - u.x, r.y - u.y, r.z - u.z, cr, cg, cb, 1, 1, v1, 0xF000F0, 0, 1, 0);
            vert(vc, p, -r.x - u.x, -r.y - u.y, -r.z - u.z, cr, cg, cb, 1, 0, v1, 0xF000F0, 0, 1, 0);
        }
    }

    /** 帯の絵を最後まで進める時刻、星が目の前で取れる大きさ(目からの距離に対して)。 */
    private static final float EMBER_END = 13.5F, NEAR_STAR = 0.16F;
    /** 帯の太さの半分が目の近くで取れる大きさ(目からの距離に対して)。 */
    private static final float NEAR_RIBBON = 0.11F;
    /** 帯が崩れきるまでの最短の長さ(tick)。 */
    private static final int EMBER_LEAST = 10;

    /** 当たりの星を出す。 */
    public static void star(Vec3 at, float size, int pal) {
        Star s = new Star();
        s.size = size;
        s.pal = pal;
        s.roll = (float) (Math.abs(at.x * 7.3 + at.z * 3.1) % 1.5);
        add(s, at, 9, 0);
    }

    /** 帯を 1 本張る。edge = 明るい縁の点(先 → 尾)、width = 点ごとの幅の向き(長さが幅)。 */
    public static void ribbon(List<Vec3> edge, List<Vec3> width, int pal, int life, int delay) {
        ribbon(edge, width, pal, life, delay, false);
    }

    private static void ribbon(List<Vec3> edge, List<Vec3> width, int pal, int life, int delay, boolean face) {
        if (edge.size() < 2) return;
        Ribbon r = new Ribbon();
        Vec3 o = edge.get(0);
        r.pts = new float[edge.size() * 6];
        for (int i = 0; i < edge.size(); i++) {
            Vec3 e = edge.get(i).subtract(o), w = width.get(Math.min(i, width.size() - 1));
            r.pts[i * 6] = (float) e.x; r.pts[i * 6 + 1] = (float) e.y; r.pts[i * 6 + 2] = (float) e.z;
            r.pts[i * 6 + 3] = (float) w.x; r.pts[i * 6 + 4] = (float) w.y; r.pts[i * 6 + 5] = (float) w.z;
        }
        r.pal = pal;
        double wide = 0;
        for (Vec3 w : width) wide = Math.max(wide, w.length());
        r.kind = wide < 0.22 ? 0 : wide < 0.6 ? 1 : 2;
        r.face = face;
        add(r, o, Math.max(EMBER_LEAST, life), delay);
    }

    /** 突きの筋: a(尾)から b(先)へ、目の方を向く 1 枚。 */
    public static void thrust(Vec3 a, Vec3 b, float w, int pal, int life) {
        ribbon(List.of(b, b.lerp(a, 0.33), b.lerp(a, 0.67), a), List.of(new Vec3(0, w * 1.6, 0)), pal, life, 0, true);
    }

    /** 三日月: 中心 c、面の 2 つの軸 u・v、半径 r、角度 a0 → a1(a1 の側が先)。外の縁が明るく、内へ暗い。 */
    public static void arc(Vec3 c, Vec3 u, Vec3 v, float r, float a0, float a1, float w, int pal, int life, int delay) {
        int n = Math.max(14, Math.min(56, Math.round(Math.abs(a1 - a0) * r * 2.2F)));   // 大きな輪が多角形に見えないように
        Vec3 un = u.normalize(), vn = v.normalize();
        List<Vec3> edge = new ArrayList<>(), width = new ArrayList<>();
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n, an = a1 + (a0 - a1) * k;
            Vec3 out = un.scale(Math.cos(an)).add(vn.scale(Math.sin(an)));
            edge.add(c.add(out.scale(r)));
            width.add(out.scale(-w * (0.35 + 0.65 * Math.sin(Math.PI * (0.08 + 0.84 * k)))));
        }
        ribbon(edge, width, pal, life, delay);
    }

    /** 螺旋: 根元 a から axis へ len。e1・e2 = 軸に直交する 2 つの向き。先は軸の先の側。 */
    public static void helix(Vec3 a, Vec3 axis, Vec3 e1, Vec3 e2, float r, float turns, float len, float w, int pal, int life, int delay) {
        int n = 28;
        List<Vec3> edge = new ArrayList<>();
        for (int i = 0; i <= n; i++) {
            double k = 1 - i / (double) n, an = k * turns * Math.PI * 2;
            edge.add(a.add(axis.scale(k * len)).add(e1.scale(Math.cos(an) * r)).add(e2.scale(Math.sin(an) * r)));
        }
        ribbon(edge, List.of(axis.scale(-w)), pal, life, delay);
    }

    // ---- 稲妻

    private static final class Bolt extends Item {
        float[] segs;     // 節ごとに: 始点 xyz、終点 xyz、太さ、種類(0 = 芯と外側、1 = 残像、2 = 枝)
        int core, glow, dim;

        @Override
        void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt) {
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
            for (int i = 0; i < segs.length; i += 8) {
                int kind = (int) segs[i + 7];
                float th = segs[i + 6];
                if (kind == 0) { box(vc, p, i, th * 2.4F, glow, 0.5F); box(vc, p, i, th, core, 1F); }
                else box(vc, p, i, th, kind == 1 ? dim : glow, 1F);
            }
        }

        private void box(VertexConsumer vc, PoseStack.Pose p, int i, float th, int rgb, float alpha) {
            Vector3f a = new Vector3f(segs[i], segs[i + 1], segs[i + 2]), b = new Vector3f(segs[i + 3], segs[i + 4], segs[i + 5]);
            Vector3f d = new Vector3f(b).sub(a);
            if (d.lengthSquared() < 1.0E-8F) return;
            d.normalize();
            Vector3f u = (Math.abs(d.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).cross(d).normalize().mul(th / 2), v = new Vector3f(d).cross(u).normalize().mul(th / 2);
            a.sub(new Vector3f(d).mul(th * 0.3F)); b.add(new Vector3f(d).mul(th * 0.3F));
            float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, bl = (rgb & 255) / 255F;
            float[][] c = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int k = 0; k < 4; k++) {
                float[] c0 = c[k], c1 = c[(k + 1) & 3];
                Vector3f o0 = new Vector3f(u).mul(c0[0]).add(new Vector3f(v).mul(c0[1])), o1 = new Vector3f(u).mul(c1[0]).add(new Vector3f(v).mul(c1[1]));
                vert(vc, p, a.x + o0.x, a.y + o0.y, a.z + o0.z, r, g, bl, alpha, 0, 0, 0xF000F0, 0, 1, 0);
                vert(vc, p, a.x + o1.x, a.y + o1.y, a.z + o1.z, r, g, bl, alpha, 1, 0, 0xF000F0, 0, 1, 0);
                vert(vc, p, b.x + o1.x, b.y + o1.y, b.z + o1.z, r, g, bl, alpha, 1, 1, 0xF000F0, 0, 1, 0);
                vert(vc, p, b.x + o0.x, b.y + o0.y, b.z + o0.z, r, g, bl, alpha, 0, 1, 0xF000F0, 0, 1, 0);
            }
        }
    }

    private static List<Vec3> zig(RandomSource rand, Vec3 a, Vec3 b, int n, double jit) {
        List<Vec3> pts = new ArrayList<>();
        pts.add(a);
        for (int i = 1; i < n; i++) pts.add(a.lerp(b, i / (double) n).add((rand.nextDouble() - 0.5) * jit, (rand.nextDouble() - 0.5) * jit, (rand.nextDouble() - 0.5) * jit));
        pts.add(b);
        return pts;
    }

    /**
     * 稲妻を a から b へ。n = 節の数、jit = 揺れ、th = 芯の太さ、forks = 枝の数、reps = 引き直す回数(2 tick ずつ。2 以上なら最後の 1 回は細い残像)。
     * 色は core(芯)・glow(外側と枝)・dim(残像)。
     */
    public static void bolt(RandomSource rand, Vec3 a, Vec3 b, int n, double jit, float th, int forks, int reps, int delay, int core, int glow, int dim) {
        for (int rp = 0; rp < reps; rp++) {
            boolean last = reps > 1 && rp == reps - 1;
            List<Vec3> pts = zig(rand, a, b, n, jit);
            List<float[]> segs = new ArrayList<>();
            for (int k = 0; k < pts.size() - 1; k++) segs.add(seg(a, pts.get(k), pts.get(k + 1), th, last ? 1 : 0));
            for (int f = 0; f < forks && !last; f++) {
                Vec3 st = pts.get(1 + rand.nextInt(Math.max(1, pts.size() - 2)));
                Vec3 en = st.add((rand.nextDouble() - 0.5) * 1.6, -0.3 - rand.nextDouble() * 0.9, (rand.nextDouble() - 0.5) * 1.6);
                List<Vec3> fp = zig(rand, st, en, 3, jit * 0.5);
                for (int k = 0; k < fp.size() - 1; k++) segs.add(seg(a, fp.get(k), fp.get(k + 1), th * 0.7F, 2));
            }
            Bolt bo = new Bolt();
            bo.segs = new float[segs.size() * 8];
            for (int i = 0; i < segs.size(); i++) System.arraycopy(segs.get(i), 0, bo.segs, i * 8, 8);
            bo.core = core; bo.glow = glow; bo.dim = dim;
            add(bo, a, 2, delay + rp * 2);
        }
    }

    private static float[] seg(Vec3 o, Vec3 a, Vec3 b, float th, int kind) {
        return new float[]{(float) (a.x - o.x), (float) (a.y - o.y), (float) (a.z - o.z), (float) (b.x - o.x), (float) (b.y - o.y), (float) (b.z - o.z), th, kind};
    }

    // ---- 岩

    private static final class Spike extends Item {
        float[] box;      // 段ごとに: 幅、高さ、奥行き、ずれ x、底の高さ、ずれ z、回り
        int pal;
        boolean hot;
        final Quaternionf rot = new Quaternionf();

        @Override
        void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt) {
            float sy = age < RISE.length ? RISE[age] : 1F, sink = 0F;
            if (age >= life - CRUMBLE) { int k = age - (life - CRUMBLE); sy = 1F - k * 0.24F; sink = k * 0.12F; }
            int state = hot ? (age < 3 ? 2 : age < life - 8 ? 1 : 0) : (age < 2 ? 1 : 0);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.5, z));
            cubes(buffers.getBuffer(RenderType.entityCutoutNoCull(tex("rock", pal, 0))), p, sy, sink, 0F, light);
            if (state > 0) cubes(buffers.getBuffer(RenderType.entityTranslucentEmissive(tex("rock", pal, state))), p, sy, sink, INFLATE, 0xF000F0);
        }

        private void cubes(VertexConsumer vc, PoseStack.Pose p, float sy, float sink, float grow, int light) {
            for (int i = 0; i < box.length; i += 7) {
                float w = box[i] / 2 + grow, h = box[i + 1], d = box[i + 2] / 2 + grow;
                Quaternionf q = new Quaternionf(rot).rotateY(box[i + 6]);
                Vector3f[] c = new Vector3f[8];
                for (int k = 0; k < 8; k++) {
                    Vector3f v = new Vector3f((k & 1) == 0 ? -w : w, (k & 2) == 0 ? -grow : h + grow, (k & 4) == 0 ? -d : d).rotateY(box[i + 6]).add(box[i + 3], box[i + 4], box[i + 5]);
                    v.y *= sy;
                    c[k] = v.rotate(rot).add(0, -0.05F - sink, 0);
                }
                // 面: 角の番号 4 つ、法線、絵の幅と高さ(ブロック。1 ブロック = 絵 1 枚)
                face(vc, p, c[2], c[6], c[7], c[3], new Vector3f(0, 1, 0).rotate(q), box[i], box[i + 2], light);
                face(vc, p, c[0], c[1], c[5], c[4], new Vector3f(0, -1, 0).rotate(q), box[i], box[i + 2], light);
                face(vc, p, c[0], c[2], c[3], c[1], new Vector3f(0, 0, -1).rotate(q), box[i], h, light);
                face(vc, p, c[5], c[7], c[6], c[4], new Vector3f(0, 0, 1).rotate(q), box[i], h, light);
                face(vc, p, c[4], c[6], c[2], c[0], new Vector3f(-1, 0, 0).rotate(q), box[i + 2], h, light);
                face(vc, p, c[1], c[3], c[7], c[5], new Vector3f(1, 0, 0).rotate(q), box[i + 2], h, light);
            }
        }

        private static void face(VertexConsumer vc, PoseStack.Pose p, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f n, float fu, float fv, int light) {
            vert(vc, p, a.x, a.y, a.z, 1, 1, 1, 1, 0, fv, light, n.x, n.y, n.z);
            vert(vc, p, b.x, b.y, b.z, 1, 1, 1, 1, 0, 0, light, n.x, n.y, n.z);
            vert(vc, p, c.x, c.y, c.z, 1, 1, 1, 1, fu, 0, light, n.x, n.y, n.z);
            vert(vc, p, d.x, d.y, d.z, 1, 1, 1, 1, fu, fv, light, n.x, n.y, n.z);
        }
    }

    /**
     * 先細りの岩を地面 at から突き出す。height = 高さ、wide = 根元の幅、lean = 先が向く向き(真上なら (0,1,0))、hot = 光るひびを長く残す。
     * 4 段の箱を少しずつずらして積む(同じ形の繰り返しにしない)。
     */
    public static void spike(RandomSource rand, Vec3 at, float height, float wide, Vec3 lean, int pal, int life, int delay, boolean hot) {
        Spike s = new Spike();
        float[] part = {0.3F, 0.27F, 0.24F, 0.19F};
        s.box = new float[part.length * 7];
        float y = 0;
        for (int i = 0; i < part.length; i++) {
            float w = wide * (1 - i / (float) part.length * 0.86F), h = height * part[i];
            s.box[i * 7] = w; s.box[i * 7 + 1] = h; s.box[i * 7 + 2] = w * (0.8F + rand.nextFloat() * 0.3F);
            s.box[i * 7 + 3] = (rand.nextFloat() - 0.5F) * w * 0.3F; s.box[i * 7 + 4] = y; s.box[i * 7 + 5] = (rand.nextFloat() - 0.5F) * w * 0.3F;
            s.box[i * 7 + 6] = rand.nextFloat() * 1.2F;
            y += h * 0.92F;
        }
        Vec3 up = lean.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : lean.normalize();
        s.rot.rotationTo(0F, 1F, 0F, (float) up.x, (float) up.y, (float) up.z);
        s.pal = pal; s.hot = hot;
        add(s, at, Math.max(life, CRUMBLE + 4), delay);
    }

    // ---- 氷の結晶

    private static final class Crystal extends Item {
        float[] rods;     // 柱ごとに: 幅、高さ、回り、先の向き xyz、根元のずれ x、z

        @Override
        void draw(PoseStack.Pose p, MultiBufferSource buffers, ClientLevel level, float pt) {
            float sy = age < RISE.length ? RISE[age] : 1F, sink = 0F;
            if (age >= life - CRUMBLE) { int k = age - (life - CRUMBLE); sy = 1F - k * 0.24F; sink = k * 0.12F; }
            int raw = LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.5, z));
            int light = net.minecraft.client.renderer.LightTexture.pack(Math.max(CRYSTAL_LIGHT, net.minecraft.client.renderer.LightTexture.block(raw)), net.minecraft.client.renderer.LightTexture.sky(raw));
            rods(buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL[0])), p, sy, sink, 0F, light);
            rods(buffers.getBuffer(RenderType.entityTranslucentEmissive(CRYSTAL[age < 3 ? 2 : 1])), p, sy, sink, INFLATE, 0xF000F0);
        }

        /** 4 面の柱(上へ少し細る)と、尖った先。 */
        private void rods(VertexConsumer vc, PoseStack.Pose p, float sy, float sink, float grow, int light) {
            for (int i = 0; i < rods.length; i += 8) {
                float w = rods[i] / 2 + grow, w1 = w * 0.84F, h = rods[i + 1] * sy, neck = h * 0.66F;
                Quaternionf q = new Quaternionf().rotationTo(0F, 1F, 0F, rods[i + 3], rods[i + 4], rods[i + 5]).rotateY(rods[i + 2]);
                Vector3f o = new Vector3f(rods[i + 6], -0.05F - sink, rods[i + 7]), tip = new Vector3f(0, h + grow, 0).rotate(q).add(o);
                for (int k = 0; k < 4; k++) {
                    double a = Math.PI / 4 + k * Math.PI / 2, b = a + Math.PI / 2, m = (a + b) / 2;
                    float ax = (float) Math.cos(a) * 1.414F, az = (float) Math.sin(a) * 1.414F, bx = (float) Math.cos(b) * 1.414F, bz = (float) Math.sin(b) * 1.414F;
                    Vector3f a0 = new Vector3f(ax * w, 0, az * w).rotate(q).add(o), b0 = new Vector3f(bx * w, 0, bz * w).rotate(q).add(o);
                    Vector3f a1 = new Vector3f(ax * w1, neck, az * w1).rotate(q).add(o), b1 = new Vector3f(bx * w1, neck, bz * w1).rotate(q).add(o);
                    Vector3f n = new Vector3f((float) Math.cos(m), 0, (float) Math.sin(m)).rotate(q), t = new Vector3f((float) Math.cos(m), 0.5F, (float) Math.sin(m)).normalize().rotate(q);
                    float u = k * 0.25F, v = rods[i + 1] * 0.66F;
                    quad(vc, p, a0, a1, b1, b0, n, u, 0.25F, 1F, 1F - Math.min(0.68F, v), light);
                    quad(vc, p, a1, tip, tip, b1, t, u, 0.25F, 0.3F, 0F, light);
                }
            }
        }

        private static void quad(VertexConsumer vc, PoseStack.Pose p, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f n, float u, float du, float low, float high, int light) {
            vert(vc, p, a.x, a.y, a.z, 1, 1, 1, 1, u, low, light, n.x, n.y, n.z);
            vert(vc, p, b.x, b.y, b.z, 1, 1, 1, 1, u, high, light, n.x, n.y, n.z);
            vert(vc, p, c.x, c.y, c.z, 1, 1, 1, 1, u + du, high, light, n.x, n.y, n.z);
            vert(vc, p, d.x, d.y, d.z, 1, 1, 1, 1, u + du, low, light, n.x, n.y, n.z);
        }
    }

    /** 氷の結晶の絵(0 = 地、1 = 縁の光、2 = 突き出した時の光)と、暗い所での明るさの下限。 */
    private static final ResourceLocation[] CRYSTAL = {Mmmo.id("textures/fx/mix/crystal_0.png"), Mmmo.id("textures/fx/mix/crystal_1.png"), Mmmo.id("textures/fx/mix/crystal_2.png")};
    private static final int CRYSTAL_LIGHT = 11;

    /** 氷の結晶の束を地面 at から突き出す(氷の魔法。前は spike の岩だった: 依頼者の指示 2026-12-23)。真ん中の太い柱と、脇の細い柱 2 本。値の意味は spike と同じ。 */
    public static void crystal(RandomSource rand, Vec3 at, float height, float wide, Vec3 lean, int life, int delay) {
        Crystal s = new Crystal();
        Vec3 up = lean.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : lean.normalize();
        s.rods = new float[3 * 8];
        double side = rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 3; i++) {
            double a = side + (i - 1) * Math.PI + (rand.nextDouble() - 0.5);
            Vec3 out = i == 0 ? Vec3.ZERO : new Vec3(Math.cos(a), 0, Math.sin(a)), dir = up.add(out.scale(0.5)).normalize();
            float m = i == 0 ? 1F : 0.42F + rand.nextFloat() * 0.18F;
            s.rods[i * 8] = wide * (i == 0 ? 0.62F : 0.38F); s.rods[i * 8 + 1] = height * m; s.rods[i * 8 + 2] = rand.nextFloat() * 1.5F;
            s.rods[i * 8 + 3] = (float) dir.x; s.rods[i * 8 + 4] = (float) dir.y; s.rods[i * 8 + 5] = (float) dir.z;
            s.rods[i * 8 + 6] = (float) out.x * wide * 0.4F; s.rods[i * 8 + 7] = (float) out.z * wide * 0.4F;
        }
        add(s, at, Math.max(life, CRUMBLE + 4), delay);
    }

    /** 今ある数(確認用)。 */
    public static int count() {
        return ITEMS.size();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { ITEMS.clear(); return; }
        if (mc.isPaused() || ITEMS.isEmpty()) return;
        ITEMS.removeIf(it -> ++it.age >= it.life);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ITEMS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Item it : ITEMS) {
            if (it.age < 0) continue;
            double dx = it.x - eye.x, dy = it.y - eye.y, dz = it.z - eye.z;
            if (dx * dx + dy * dy + dz * dz > VIEW * VIEW) continue;
            pose.pushPose();
            pose.translate(dx, dy, dz);
            it.draw(pose.last(), buffers, level, pt);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
