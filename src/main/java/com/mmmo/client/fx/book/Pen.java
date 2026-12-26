package com.mmmo.client.fx.book;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 見本帳のエフェクトを描く筆(1 つのエフェクトの 1 コマごとに置き直して使う)。
 * 座標は見本と同じ: x = 攻撃した側から相手への向き(相手の足元の前の面が 0、使った人は負)、y = 上、z = 横。大きさ k を掛けて世界に置く。
 * 光る物(板・線・立方体)は自ら光る半透明の描き方で、奥から順に並べて描く。石や土は普通の明るさで描く。
 */
public final class Pen {

    static final ResourceLocation WHITE = Mmmo.id("textures/fx/mix/white.png");
    static final ResourceLocation ROCK = ResourceLocation.withDefaultNamespace("textures/block/stone.png");
    static final int FULL = 0xF000F0;
    static final Vector3f X = new Vector3f(1, 0, 0), Y = new Vector3f(0, 1, 0), Z = new Vector3f(0, 0, 1);

    private static final class Quad {
        final float[] p = new float[12];
        float u0, v0, u1, v1, depth;
        int rgb;
        float alpha;
        ResourceLocation tex;
        boolean add;
    }

    private final List<Quad> pool = new ArrayList<>();
    private final List<Quad> glow = new ArrayList<>();
    private int used;

    // 今のエフェクト
    private float ox, oy, oz, fx, fz, k;
    int light, seed;
    float amount;
    /** 目の位置(エフェクトの座標)と、画面の右・上(エフェクトの向き)。 */
    final Vector3f cam = new Vector3f(), right = new Vector3f(), up = new Vector3f();
    /** 重ねる板を目の方へ寄せる長さ(ブロック)。この描き方は奥行きも書くので、並べる順だけでなく場所もずらす。 */
    float bias;
    /** 本人視点で自分の技を見ている(目の前が光で埋まらないように、帯・星・にじみを控えめにする)。 */
    boolean eyes;
    BlockState ground;
    /** 地面の粒の色(上・中)。 */
    int[] dirt = {0x7FAE4E, 0x86603F};
    private MultiBufferSource buffers;
    private PoseStack pose;

    void begin(PoseStack pose, MultiBufferSource buffers, double ox, double oy, double oz, float yaw, float k, int seed, int light, float amount, Quaternionf camRot) {
        this.pose = pose;
        this.buffers = buffers;
        this.ox = (float) ox;
        this.oy = (float) oy;
        this.oz = (float) oz;
        double a = Math.toRadians(yaw);
        fx = (float) -Math.sin(a);
        fz = (float) Math.cos(a);
        this.k = k;
        this.seed = seed;
        this.light = light;
        this.amount = amount;
        bias = 0;
        used = 0;
        glow.clear();
        local(cam.set(-this.ox, -this.oy, -this.oz)).div(k);
        local(right.set(1, 0, 0).rotate(camRot));
        local(up.set(0, 1, 0).rotate(camRot));
    }

    /** 世界の向き → エフェクトの向き(横 = 前 × 上 = (-fz, 0, fx))。 */
    private Vector3f local(Vector3f v) {
        return v.set(v.x * fx + v.z * fz, v.y, -v.x * fz + v.z * fx);
    }

    private float wx(float x, float z) {
        return ox + (x * fx - z * fz) * k;
    }

    private float wz(float x, float z) {
        return oz + (x * fz + z * fx) * k;
    }

    /** 光のにじみ(加算。奥行きは書かない)。 */
    private static final java.util.Map<ResourceLocation, RenderType> SOFT = new java.util.HashMap<>();

    public static RenderType soft(ResourceLocation tex) {
        return SOFT.computeIfAbsent(tex, k -> RenderType.create("mmmo_ember_soft_" + k.getPath().replaceAll("[^a-z0-9]", "_"), com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 4096, false, false,
                RenderType.CompositeState.builder().setShaderState(net.minecraft.client.renderer.RenderStateShard.RENDERTYPE_EYES_SHADER).setTextureState(new net.minecraft.client.renderer.RenderStateShard.TextureStateShard(k, true, false))
                        .setTransparencyState(net.minecraft.client.renderer.RenderStateShard.LIGHTNING_TRANSPARENCY).setCullState(net.minecraft.client.renderer.RenderStateShard.NO_CULL).setWriteMaskState(net.minecraft.client.renderer.RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)));
    }

    void end() {
        glow.sort((a, b) -> a.add != b.add ? (a.add ? 1 : -1) : Float.compare(b.depth, a.depth));   // にじみは最後に
        ResourceLocation last = null;
        VertexConsumer vc = null;
        PoseStack.Pose p = pose.last();
        for (Quad q : glow) {
            if (vc == null || !q.tex.equals(last)) vc = buffers.getBuffer(q.add ? soft(last = q.tex) : RenderType.entityTranslucentEmissive(last = q.tex));
            float r = (q.rgb >> 16 & 255) / 255F, g = (q.rgb >> 8 & 255) / 255F, b = (q.rgb & 255) / 255F;
            for (int i = 0; i < 4; i++) {
                float x = q.p[i * 3], y = q.p[i * 3 + 1], z = q.p[i * 3 + 2];
                vc.addVertex(p, wx(x, z), oy + y * k, wz(x, z)).setColor(r, g, b, q.alpha).setUv(i == 0 || i == 3 ? q.u0 : q.u1, i < 2 ? q.v0 : q.v1)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(p, 0, 1, 0);
            }
        }
    }

    // ---- 乱数と式

    /** 番号ごとに決まる 0〜1(見本の h と同じ式に、1 回ごとの種を足した物)。 */
    float h(float a, float b) {
        double n = Math.sin((a + seed * 17) * 127.1 + b * 311.7) * 43758.5453;
        return (float) (n - Math.floor(n));
    }

    int n(int full) {
        return Math.max(1, Math.round(full * amount));
    }

    static float cl(float x) {
        return x < 0 ? 0 : Math.min(x, 1);
    }

    static float ez(float x) {
        float q = 1 - cl(x);
        return 1 - q * q * q;
    }

    static float sm(float x) {
        x = cl(x);
        return x * x * (3 - 2 * x);
    }

    static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static float sin(double a) {
        return (float) Math.sin(a);
    }

    static float cos(double a) {
        return (float) Math.cos(a);
    }

    static float pow(float a, double b) {
        return (float) Math.pow(Math.max(0, a), b);
    }

    static float exp(float a) {
        return (float) Math.exp(a);
    }

    static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    static Vector3f add(Vector3f p, Vector3f a, float ka) {
        return new Vector3f(p.x + a.x * ka, p.y + a.y * ka, p.z + a.z * ka);
    }

    static Vector3f add(Vector3f p, Vector3f a, float ka, Vector3f b, float kb) {
        return new Vector3f(p.x + a.x * ka + b.x * kb, p.y + a.y * ka + b.y * kb, p.z + a.z * ka + b.z * kb);
    }

    static Vector3f add(Vector3f p, Vector3f a, float ka, Vector3f b, float kb, Vector3f c, float kc) {
        return add(add(p, a, ka, b, kb), c, kc);
    }

    static Vector3f cross(Vector3f a, Vector3f b) {
        Vector3f c = new Vector3f(a).cross(b);
        return c.lengthSquared() < 1.0E-8F ? new Vector3f(0, 0, 1) : c.normalize();
    }

    static Vector3f mid(Vector3f a, Vector3f b, float t) {
        return new Vector3f(a).lerp(b, t);
    }

    static Quaternionf rot(float x, float y, float z) {
        return new Quaternionf().rotationXYZ(x, y, z);
    }

    static int mix(int a, int b, float t) {
        int r = 0;
        for (int s = 16; s >= 0; s -= 8) r |= Math.round(mix((float) (a >> s & 255), (float) (b >> s & 255), t)) << s;
        return r;
    }

    /** 投げた粒: 落ちて 1 回だけ小さく跳ねる。g = 重さ(1 tick ごと)。 */
    static Vector3f bounce(Vector3f p, float vx, float vy, float vz, float u, float g) {
        float r = 0.03F, t = (vy + (float) Math.sqrt(vy * vy + 2 * g * Math.max(0, p.y - r))) / g, w = Math.min(u, t) + Math.max(0, u - t) * 0.35F, y;
        if (u < t) y = p.y + vy * u - g * u * u / 2;
        else {
            float b = u - t;
            y = Math.max(r, r + vy * 0.35F * b - g * b * b / 2);
        }
        return new Vector3f(p.x + vx * w, y, p.z + vz * w);
    }

    // ---- 光る板

    private Quad quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, float alpha, ResourceLocation tex) {
        if (used >= pool.size()) pool.add(new Quad());
        Quad q = pool.get(used++);
        float[] p = q.p;
        p[0] = a.x; p[1] = a.y; p[2] = a.z; p[3] = b.x; p[4] = b.y; p[5] = b.z;
        p[6] = c.x; p[7] = c.y; p[8] = c.z; p[9] = d.x; p[10] = d.y; p[11] = d.z;
        if (bias > 0) for (int i = 0; i < 12; i += 3) {
            float dx = cam.x - p[i], dy = cam.y - p[i + 1], dz = cam.z - p[i + 2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < bias * 2) continue;
            float t = bias / l;
            p[i] += dx * t;
            p[i + 1] += dy * t;
            p[i + 2] += dz * t;
        }
        float mx = (a.x + b.x + c.x + d.x) / 4 - cam.x, my = (a.y + b.y + c.y + d.y) / 4 - cam.y, mz = (a.z + b.z + c.z + d.z) / 4 - cam.z;
        q.depth = (float) Math.sqrt(mx * mx + my * my + mz * mz) - bias;
        q.rgb = rgb;
        q.alpha = alpha;
        q.tex = tex;
        q.u0 = q.v0 = 0;
        q.u1 = q.v1 = 1;
        q.add = false;
        glow.add(q);
        return q;
    }

    void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, float alpha) {
        quad(a, b, c, d, rgb, alpha, WHITE);
    }

    void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb) {
        quad(a, b, c, d, rgb, 1, WHITE);
    }

    void tri(Vector3f a, Vector3f b, Vector3f c, int rgb, float alpha) {
        quad(a, b, c, c, rgb, alpha, WHITE);
    }

    /** 絵の一部を 4 つの角へ(a = 左上、b = 右上、c = 右下、d = 左下)。add = にじみとして足す。 */
    void tex(ResourceLocation tex, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1, int rgb, float alpha, boolean add) {
        Quad q = quad(a, b, c, d, rgb, alpha, tex);
        q.u0 = u0;
        q.v0 = v0;
        q.u1 = u1;
        q.v1 = v1;
        q.add = add;
    }

    /** 絵の 1 コマ(列 col / cols、行 row / rows)を、中心 c・右 r・上 u・幅 w・高さ hh の板で。u0〜u1 = コマの中で使う幅。 */
    void sprite(ResourceLocation tex, int col, int cols, int row, int rows, float u0, float u1, Vector3f c, Vector3f r, Vector3f u, float w, float hh) {
        Vector3f a = add(c, r, -w / 2, u, hh / 2), b = add(c, r, w / 2, u, hh / 2), d = add(c, r, w / 2, u, -hh / 2), e = add(c, r, -w / 2, u, -hh / 2);
        Quad q = quad(a, b, d, e, 0xFFFFFF, 1, tex);
        q.u0 = (col + u0) / cols;
        q.u1 = (col + u1) / cols;
        q.v0 = row / (float) rows;
        q.v1 = (row + 1) / (float) rows;
    }

    /** 画面を向く絵。roll = 傾き。 */
    void face(ResourceLocation tex, int col, int cols, int row, int rows, Vector3f c, float w, float hh, float roll) {
        float co = cos(roll), si = sin(roll);
        sprite(tex, col, cols, row, rows, 0, 1, c, add(new Vector3f(right).mul(co), up, si), add(new Vector3f(up).mul(co), right, -si), w, hh);
    }

    // ---- 箱(立方体・線)

    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
    private static final float[][] NORM = {{0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}};

    void box(Vector3f c, float sx, float sy, float sz, Quaternionf q, int rgb, boolean lit) {
        if (sx <= 0 || sy <= 0 || sz <= 0) return;
        Vector3f[] p = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            p[i] = new Vector3f((i & 1) == 0 ? -sx / 2 : sx / 2, (i & 2) == 0 ? -sy / 2 : sy / 2, (i & 4) == 0 ? -sz / 2 : sz / 2);
            if (q != null) p[i].rotate(q);
            p[i].add(c);
        }
        for (int f = 0; f < 6; f++) {
            Vector3f n = new Vector3f(NORM[f]);
            if (q != null) n.rotate(q);
            int[] i = FACES[f];
            Vector3f a = p[i[0]];
            if (n.x * (cam.x - a.x) + n.y * (cam.y - a.y) + n.z * (cam.z - a.z) <= 0) continue;   // 裏を向いた面は描かない
            if (lit) litQuad(WHITE, a, p[i[1]], p[i[2]], p[i[3]], n, rgb, 0, 0, 1, 1);
            else quad(a, p[i[1]], p[i[2]], p[i[3]], rgb, 1, WHITE);
        }
    }

    void cube(Vector3f c, float s, int rgb, float r) {
        box(c, s, s, s, rot(r, r * 1.3F, r * 0.7F), rgb, false);
    }

    void cubeLit(Vector3f c, float s, int rgb, float r) {
        box(c, s, s, s, rot(r, r * 1.3F, r * 0.7F), rgb, true);
    }

    void seg(Vector3f a, Vector3f b, float w, int rgb, boolean lit) {
        Vector3f d = new Vector3f(b).sub(a);
        float l = d.length();
        if (l < 1.0E-3F || w <= 0) return;
        box(mid(a, b, 0.5F), l, w, w, new Quaternionf().rotationTo(X, d.div(l)), rgb, lit);
    }

    void seg(Vector3f a, Vector3f b, float w, int rgb) {
        seg(a, b, w, rgb, false);
    }

    /** 光る線: 外の色の上に、目の側へ寄せた白い芯。 */
    void wire(Vector3f a, Vector3f b, float w, int rgb) {
        seg(a, b, w, rgb, false);
        float keep = bias;
        bias += w * 0.6F;
        seg(a, b, w * 0.5F, 0xFFFFFF, false);
        bias = keep;
    }

    // ---- 普通の明るさの面

    void litQuad(ResourceLocation tex, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f n, int rgb, float u0, float v0, float u1, float v1) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, bl = (rgb & 255) / 255F;
        float nx = n.x * fx - n.z * fz, nz = n.x * fz + n.z * fx;
        Vector3f[] q = {a, b, c, d};
        for (int i = 0; i < 4; i++)
            vc.addVertex(p, wx(q[i].x, q[i].z), oy + q[i].y * k, wz(q[i].x, q[i].z)).setColor(r, g, bl, 1F).setUv(i == 0 || i == 3 ? u0 : u1, i < 2 ? v0 : v1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, n.y, nz);
    }

    /** 足元のブロックの塊(1 辺 s)を向き q で。 */
    void block(Vector3f c, float s, Quaternionf q) {
        pose.pushPose();
        pose.translate(wx(c.x, c.z), oy + c.y * k, wz(c.x, c.z));
        Matrix3f m = new Matrix3f(fx, 0, fz, 0, 1, 0, -fz, 0, fx);   // 列 = 前・上・横
        pose.last().pose().mul(new Matrix4f(m));
        pose.last().normal().mul(m);
        pose.mulPose(q);
        pose.scale(s * k, s * k, s * k);
        pose.translate(-0.5F, -0.5F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(ground, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    // ---- 形

    /** くさび(光の板 2 枚を交差させる)。p から d の向きへ r0〜r1、at の所が一番太い。 */
    void kite(Vector3f p, Vector3f d, float r0, float r1, float w, int rgb, Vector3f side, float at) {
        Vector3f m = add(p, d, mix(r0, r1, at)), a = add(p, d, r0), b = add(p, d, r1), e = side != null ? side : cross(d, X), f = cross(d, e);
        quad(a, add(m, e, w), b, add(m, e, -w), rgb);
        quad(a, add(m, f, w), b, add(m, f, -w), rgb);
    }

    /** 3 段に塗った弧の帯。中心 c、面の軸 ex・ey、半径 r、角度 a0(尾)→ a1(頭)。width(k) = 幅。 */
    void band(Vector3f c, Vector3f ex, Vector3f ey, float r, float a0, float a1, Width width, int[] cols, float alpha, float hole, int n) {
        Vector3f[] p = null;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, a = mix(a0, a1, t), w = width.at(t);
            Vector3f u = add(new Vector3f(ex).mul(cos(a)), ey, sin(a));
            Vector3f[] q = {add(c, u, r), add(c, u, r - w * 0.3F), add(c, u, r - w * 0.65F), add(c, u, r - w)};
            if (p != null && w > 0.004F) for (int j = 0; j < 3; j++) if (h(i, j + 7) >= hole) quad(p[j], q[j], q[j + 1], p[j + 1], cols[j], alpha);
            p = q;
        }
    }

    interface Width {
        float at(float t);
    }

    /** 光るとがった棘(四角錐。面を 3 色に塗り分ける)。 */
    void pyr(Vector3f p, Vector3f d, float l, float w, int[] cols, float twist) {
        Vector3f e = cross(d, Math.abs(d.y) > 0.9F ? X : Y).rotateAxis(twist, d.x, d.y, d.z), f = cross(d, e), t = add(p, d, l);
        Vector3f[] q = {add(p, e, w), add(p, f, w), add(p, e, -w), add(p, f, -w)};
        for (int i = 0; i < 4; i++) {
            Vector3f m = mid(q[i], q[(i + 1) % 4], 0.5F);
            tri(q[i], m, t, cols[i % 2], 1);
            tri(m, q[(i + 1) % 4], t, cols[1 + i % 2], 1);
        }
    }

    /** 岩の棘(普通の明るさ。岩の絵)。 */
    void rock(Vector3f p, Vector3f d, float l, float w, float twist) {
        Vector3f e = cross(d, Math.abs(d.y) > 0.9F ? X : Y).rotateAxis(twist, d.x, d.y, d.z), f = cross(d, e), t = add(p, d, l);
        Vector3f[] q = {add(p, e, w), add(p, f, w), add(p, e, -w), add(p, f, -w)};
        for (int i = 0; i < 4; i++) {
            Vector3f a = q[i], b = q[(i + 1) % 4], n = new Vector3f(b).sub(a).cross(new Vector3f(t).sub(a));
            if (n.lengthSquared() < 1.0E-8F) continue;
            n.normalize();
            if (n.dot(new Vector3f(a).sub(p)) < 0) n.negate();
            litQuad(ROCK, a, b, t, t, n, 0xFFFFFF, 0, 1, Math.min(1, w * 1.4F), 1 - Math.min(1, l));
        }
    }

    /** ドットの斬り筋: 長さ l、太さ w(1/24 ブロック単位)。芯と縁の 2 色。gap = 真ん中から切れた分(0〜1)。面の向き u。 */
    void slit(Vector3f c, Vector3f d, Vector3f u, float l, float w, int core, int rim, float gap, int cols) {
        float px = 1 / 24F, step = l / cols;
        for (int i = 0; i < cols; i++) {
            float t = (i + 0.5F) / cols;
            if (Math.abs(t - 0.5F) * 2 < gap) continue;
            float a = w * pow(sin(Math.PI * t), 0.8);
            if (a < 0.3F) continue;
            float in = Math.round(a) * px / 2, out = in + px;
            Vector3f x0 = add(c, d, (t - 0.5F) * l - step / 2), x1 = add(x0, d, step);
            quad(add(x0, u, out), add(x1, u, out), add(x1, u, -out), add(x0, u, -out), rim);
            if (in <= 0) continue;
            bias += 0.03F;
            quad(add(x0, u, in), add(x1, u, in), add(x1, u, -in), add(x0, u, -in), core);
            bias -= 0.03F;
        }
    }
}
