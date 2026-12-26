package com.mmmo.client.fx.book;

import com.mmmo.Mmmo;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

import static com.mmmo.client.fx.book.Pen.Y;
import static com.mmmo.client.fx.book.Pen.add;
import static com.mmmo.client.fx.book.Pen.bounce;
import static com.mmmo.client.fx.book.Pen.cl;
import static com.mmmo.client.fx.book.Pen.cos;
import static com.mmmo.client.fx.book.Pen.cross;
import static com.mmmo.client.fx.book.Pen.exp;
import static com.mmmo.client.fx.book.Pen.mix;
import static com.mmmo.client.fx.book.Pen.sin;
import static com.mmmo.client.fx.book.Pen.v;

/**
 * 焼けて散るドットの部品(依頼者の指示 2026-12-26「スキルエフェクトが安っぽいな、動画のように」。絵は tools/gen_ember_fx.py)。
 * 決まり: 先端が白く、通った所から冷めて色が沈み、最後はドットの塊に崩れる。1 つの技に、帯・火花・土けむり・当たりの星を重ねる。
 */
public final class Ember {

    /** 絵のコマの時刻(tools/gen_ember_fx.py の TIMES と同じ)。 */
    private static final float[] TIMES = {0, 0.5F, 1, 1.5F, 2, 2.5F, 3, 3.5F, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 16};
    public static final int HIT_N = 14, CIRCLE_N = 12, GLYPHS = 16;
    /** 帯の絵の 1 コマの高さ。 */
    public static final float ROW = 1F / 20;
    /** 冷めていく 6 段(tools/gen_ember_fx.py の RAMP と同じ。client/fx/PixelParticle の順)。 */
    static final int[][] RAMP = {{0xFFFFFF, 0xE6F3FF, 0xAECFF2, 0x6E94CE, 0x46589C, 0x272B58}, {0xFFFFFF, 0xFFF2A8, 0xFFC63A, 0xFF8426, 0xE0402A, 0x7A1C22},
            {0xFFFFFF, 0xDAFBFF, 0x8CE8FF, 0x46AFF6, 0x3A66D6, 0x282E80}, {0xFFFFFF, 0xFFFBB4, 0xFFE648, 0xFFB02A, 0xC8661E, 0x5C2C1C},
            {0xFFFFFF, 0xF1FFC4, 0xBFF55C, 0x62D24C, 0x2C9050, 0x18483C}, {0xFFFFFF, 0xF2DCFF, 0xC795FF, 0x8F50F4, 0x5628B4, 0x2A1160},
            {0xFFFFFF, 0xFFFCDC, 0xFFEC92, 0xF8C84C, 0xCC8A2C, 0x74451E}};
    private static final String[] NAMES = {"phys", "fire", "ice", "thunder", "wind", "dark", "holy"};
    private static final ResourceLocation PUFF = Mmmo.id("textures/fx/ember/puff.png");
    private static final java.util.Map<String, ResourceLocation> TEX = new java.util.HashMap<>();
    /** 当たりのにじみの強さ。 */
    static final float SOFT = 0.55F;
    /** 土けむりが目の近くで取れる大きさ(目からの距離に対して)。 */
    static final float NEAR_PUFF = 0.2F;
    /** 本人視点での、帯の太さ・星の大きさ・にじみの倍率。 */
    static final float EYES_CUT = 0.62F, EYES_HIT = 0.55F, EYES_SOFT = 0.3F;

    /** 斬り筋の絵: 横のドット・縦のドット・振り切るまでの tick。 */
    enum Cut {
        CUT0("cut0", 160, 40), CUT1("cut1", 160, 40), HEAVY("heavy", 176, 56), LAP("lap", 320, 48), LINE("line", 160, 28);

        final String id;
        final int w, h;

        Cut(String id, int w, int h) {
            this.id = id;
            this.w = w;
            this.h = h;
        }
    }

    private Ember() {}

    public static ResourceLocation tex(String kind, String end) {
        return TEX.computeIfAbsent(kind + "_" + end, k -> Mmmo.id("textures/fx/ember/" + k + ".png"));
    }

    static int[] ramp(int pal) {
        return RAMP[Math.floorMod(pal, RAMP.length)];
    }

    /** 0(熱い)〜1(冷めた)の色。 */
    public static int heat(int pal, float t) {
        return ramp(pal)[Math.min(5, Math.max(0, (int) (t * 6)))];
    }

    private static int frame(float t) {
        int i = 0;
        while (i + 1 < TIMES.length && TIMES[i + 1] <= t) i++;
        return i;
    }

    /** 帯・当たりの星の、時刻 t のコマの上の端(MixRender 用)。 */
    public static float row(float t) {
        return Math.min(TIMES.length - 1, frame(t)) * ROW;
    }

    public static float hitRow(float t) {
        return Math.min(HIT_N - 1, frame(t)) / (float) HIT_N;
    }

    /** にじみの強さ。 */
    public static float softOf(float t) {
        return SOFT * cl(1.25F - t / 9);
    }

    // ---- 斬り筋

    /** 弧の斬り筋。c = 中心、ex・ey = 面の軸、r = 半径、a0(尾)→ a1(頭)。size = 太さの倍率、t = 振りの始まりからの tick。 */
    static void arc(Pen p, Cut k, float t, Vector3f c, Vector3f ex, Vector3f ey, float r, float a0, float a1, float size, int pal) {
        int n = Math.max(8, Math.round(Math.abs(a1 - a0) * 9));
        Vector3f[] at = new Vector3f[n + 1], out = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            float a = mix(a0, a1, i / (float) n);
            out[i] = add(new Vector3f(ex).mul(cos(a)), ey, sin(a));
            at[i] = add(c, out[i], r);
        }
        strip(p, k, t, at, out, size, pal);
    }

    /** まっすぐな筋(a = 尾、b = 頭)。side = 太さの向き(null = 目の方を向く)。 */
    static void line(Pen p, Cut k, float t, Vector3f a, Vector3f b, Vector3f side, float size, int pal) {
        int n = 4;
        Vector3f d = new Vector3f(b).sub(a), s = side != null ? side : cross(d, new Vector3f(p.cam).sub(a));
        Vector3f[] at = new Vector3f[n + 1], out = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            at[i] = add(a, d, i / (float) n);
            out[i] = s;
        }
        strip(p, k, t, at, out, size, pal);
    }

    /** 好きな道に沿った筋(out = 太さの向き)。 */
    static void path(Pen p, Cut k, float t, Vector3f[] at, Vector3f[] out, float size, int pal) {
        strip(p, k, t, at, out, size, pal);
    }

    /** 帯: 絵を at に沿って貼る。面が目から見て線になる時は、太さの向きを目の方へ倒す。 */
    private static void strip(Pen p, Cut k, float t, Vector3f[] at, Vector3f[] out, float size, int pal) {
        if (t < 0 || t >= TIMES[TIMES.length - 1] - 0.5F) return;
        int n = at.length - 1, f = frame(t);
        float half = k.h / 32F * size * (p.eyes ? EYES_CUT : 1), v0 = f / (float) TIMES.length, v1 = (f + 1) / (float) TIMES.length;
        ResourceLocation body = tex(k.id, NAMES[Math.floorMod(pal, NAMES.length)]), soft = tex(k.id, "soft");
        Vector3f[] o = new Vector3f[n + 1], in = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            Vector3f along = new Vector3f(at[Math.min(n, i + 1)]).sub(at[Math.max(0, i - 1)]), face = cross(along, new Vector3f(p.cam).sub(at[i]));
            if (face.dot(out[i]) < 0) face.negate();
            Vector3f s = new Vector3f(out[i]).mul(0.6F).add(face.mul(0.55F)).normalize();
            o[i] = add(at[i], s, half);
            in[i] = add(at[i], s, -half);
        }
        int tint = ramp(pal)[3];
        float glow = SOFT * (p.eyes ? EYES_SOFT : 1) * cl(1.25F - t / 9);
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1) / (float) n;
            p.tex(body, o[i], o[i + 1], in[i + 1], in[i], u0, v0, u1, v1, WHITE, 1, false);
            if (glow > 0.02F) p.tex(soft, o[i], o[i + 1], in[i + 1], in[i], u0, v0, u1, v1, Pen.mix(0, tint, glow), 1, true);
        }
    }

    static final int WHITE = 0xFFFFFF;

    // ---- 当たりの星・地面の輪・魔法の輪

    /** 当たりの星(目の方を向く)。size = 差し渡し。 */
    static void hit(Pen p, float t, Vector3f c, float size, int pal, float roll) {
        if (t < 0 || t >= TIMES[HIT_N - 1]) return;
        int f = Math.min(HIT_N - 1, frame(t));
        if (p.eyes) size *= EYES_HIT;
        float keep = p.bias;
        p.bias += 0.35F;
        flat(p, "hit", f, HIT_N, c, add(new Vector3f(p.right).mul(cos(roll)), p.up, sin(roll)), add(new Vector3f(p.up).mul(cos(roll)), p.right, -sin(roll)), size, pal, cl(1.3F - t / 5));
        p.bias = keep;
    }

    /** 地面を走る輪。 */
    static void ring(Pen p, float t, Vector3f c, float size, int pal) {
        if (t < 0 || t >= TIMES[TIMES.length - 1]) return;
        flat(p, "ring", frame(t), TIMES.length, add(c, Y, 0.04F), Pen.X, Pen.Z, size, pal, cl(1.1F - t / 9));
    }

    /** 面(x・y)に立つ走る輪。 */
    static void face(Pen p, float t, Vector3f c, Vector3f x, Vector3f y, float size, int pal) {
        if (t < 0 || t >= 12) return;
        flat(p, "ring", frame(t * 1.35F), TIMES.length, c, x, y, size, pal, cl(1 - t / 6));
    }

    /** 魔法の輪。t < 0 = 描かれている途中(-5〜0)、0 = 描き終わって光る、hold の後に崩れる。記号が周りを回る。 */
    static void circle(Pen p, float t, float hold, Vector3f c, Vector3f ex, Vector3f ey, float size, int pal, float spin, boolean signs) {
        if (t < -5 || t > hold + 7) return;
        int f = t < 0 ? Math.min(4, (int) (t + 5)) : t < 1 ? 5 : t < hold ? 6 : Math.min(CIRCLE_N - 1, 7 + (int) ((t - hold) / 1.4F));
        float a = spin + t * 0.02F;
        Vector3f x = add(new Vector3f(ex).mul(cos(a)), ey, sin(a)), y = add(new Vector3f(ey).mul(cos(a)), ex, -sin(a));
        flat(p, "circle", f, CIRCLE_N, c, x, y, size, pal, t < hold ? 0.55F : 0.55F * cl(1 - (t - hold) / 5));
        if (!signs) return;
        int n = 12;
        ResourceLocation g = tex("glyph", NAMES[Math.floorMod(pal, NAMES.length)]);
        for (int i = 0; i < n; i++) {
            float born = -4 + i * 0.35F, end = hold + 2 + 5 * p.h(i, 71), q = cl((t - born) / 1.2F) * cl((end - t) / 2);
            if (q <= 0) continue;
            float b = i * 6.2832F / n - spin * 0.6F - t * 0.035F, rr = size * (0.60F + 0.03F * sin(t * 0.3F + i));
            Vector3f o = add(new Vector3f(ex).mul(cos(b)), ey, sin(b)), s = add(new Vector3f(ey).mul(cos(b)), ex, -sin(b)), m = add(c, o, rr);
            float w = size * 0.075F * q;
            int id = (int) (p.h(i, 73) * GLYPHS);
            p.tex(g, add(m, s, -w, o, w), add(m, s, w, o, w), add(m, s, w, o, -w), add(m, s, -w, o, -w), id / (float) GLYPHS, 0, (id + 1) / (float) GLYPHS, 1, WHITE, 1, false);
        }
    }

    private static void flat(Pen p, String kind, int f, int rows, Vector3f c, Vector3f x, Vector3f y, float size, int pal, float glow) {
        float h = size / 2, v0 = f / (float) rows, v1 = (f + 1) / (float) rows;
        Vector3f a = add(c, x, -h, y, h), b = add(c, x, h, y, h), d = add(c, x, h, y, -h), e = add(c, x, -h, y, -h);
        p.tex(tex(kind, NAMES[Math.floorMod(pal, NAMES.length)]), a, b, d, e, 0, v0, 1, v1, WHITE, 1, false);
        if (glow > 0.02F) p.tex(tex(kind, "soft"), a, b, d, e, 0, v0, 1, v1, Pen.mix(0, ramp(pal)[3], Math.min(1, glow * SOFT * (p.eyes ? EYES_SOFT : 1))), 1, true);
    }

    // ---- 粒

    /** 火花 1 つ: 初めは筋、冷めながら四角い粒になって落ちる。 */
    static void spark(Pen p, float u, int id, Vector3f from, Vector3f vel, float life, float size, int pal) {
        if (u < 0 || u > life) return;
        float z = u / life;
        Vector3f at = bounce(from, vel.x, vel.y, vel.z, slow(u), 0.02F);
        int col = heat(pal, 0.1F + z * 0.85F);
        if (u < 2.5F) p.seg(bounce(from, vel.x, vel.y, vel.z, slow(Math.max(0, u - 1.2F)), 0.02F), at, size * 0.7F, col);
        else p.cube(at, size * (z < 0.6F ? 1 : 1 - (z - 0.6F) / 0.5F), col, id + u * 0.25F);
    }

    /** 出てすぐ速く、すぐ鈍る時間。 */
    private static float slow(float u) {
        return u < 3 ? u : 3 + (u - 3) * 0.62F;
    }

    /** 弧に沿って振り飛ばされる火花。 */
    static void arcSparks(Pen p, float s, int full, Vector3f c, Vector3f ex, Vector3f ey, float r, float a0, float a1, float sweep, float speed, int pal, int sd) {
        int n = p.n(full);
        for (int i = 0; i < n; i++) {
            float q = 0.1F + 0.9F * p.h(i, sd + 1), a = mix(a0, a1, q), sg = a1 > a0 ? 1 : -1, sp = speed * (0.4F + p.h(i, sd + 2));
            Vector3f o = add(new Vector3f(ex).mul(cos(a)), ey, sin(a)), tan = add(new Vector3f(ey).mul(cos(a)), ex, -sin(a));
            Vector3f vel = add(v(0, 0.03F + 0.09F * p.h(i, sd + 3), 0), tan, sg * sp, o, sp * (0.2F + 0.8F * p.h(i, sd + 4)));
            spark(p, s - q * sweep, i, add(c, o, r + (p.h(i, sd + 5) - 0.5F) * 0.4F), vel, 7 + 11 * p.h(i, sd + 6), 0.05F + 0.075F * p.h(i, sd + 7) * p.h(i, sd + 8), pal);
        }
    }

    /** 1 点から弾ける火花。dir = 主に飛ぶ向き(null = 四方)。 */
    static void sparks(Pen p, float s, int full, Vector3f c, Vector3f dir, float speed, float spread, int pal, int sd) {
        int n = p.n(full);
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F + sd, y = 1 - 2 * (i + 0.5F) / n, q = (float) Math.sqrt(Math.max(0, 1 - y * y)), sp = speed * (0.35F + 0.9F * p.h(i, sd + 2));
            Vector3f d = v(cos(a) * q, y, sin(a) * q);
            if (dir != null) d = add(new Vector3f(dir), d, spread);
            spark(p, s - p.h(i, sd + 1) * 0.5F, i, c, add(v(0, 0.04F, 0), d, sp), 6 + 11 * p.h(i, sd + 6), 0.05F + 0.08F * p.h(i, sd + 7) * p.h(i, sd + 8), pal);
        }
    }

    /** 土けむり 1 つ(地面の色を薄くした色。普通の明るさ)。 */
    static void puff(Pen p, float u, int id, Vector3f at, float size, float life, int rgb) {
        if (u < 0 || u >= life) return;
        int f = Math.min(7, (int) (u / life * 8)), row = Math.floorMod(id, 4);
        float near = at.distance(p.cam);
        if (near < 1.1F) return;
        size = Math.min(size, near * NEAR_PUFF);
        float h = size / 2 * (0.75F + 0.25F * cl(u / 2)), sg = p.h(id, 55) < 0.5F ? -1 : 1;
        Vector3f x = new Vector3f(p.right).mul(sg);
        p.litQuad(PUFF, add(at, x, -h, p.up, h), add(at, x, h, p.up, h), add(at, x, h, p.up, -h), add(at, x, -h, p.up, -h), Y, rgb, f / 8F, row / 4F, (f + 1) / 8F, (row + 1) / 4F);
    }

    /** 輪になって外へ押し出される土けむり。r0 → r1。 */
    static void dustRing(Pen p, float s, int full, Vector3f c, float r0, float r1, float size, int sd) {
        int n = p.n(full), col = Pen.mix(p.dirt[0], 0xF4EAD4, 0.72F);
        for (int i = 0; i < n; i++) {
            float a = (i + 0.6F * p.h(i, sd)) / n * 6.2832F, u = s - p.h(i, sd + 1) * 0.8F, q = 1 - exp(-Math.max(0, u) * 0.35F), r = mix(r0, r1 * (0.75F + 0.4F * p.h(i, sd + 2)), q);
            puff(p, u, i + sd, v(c.x + cos(a) * r, c.y + size * 0.4F + 0.35F * q * p.h(i, sd + 3), c.z + sin(a) * r), size * (0.7F + 0.6F * p.h(i, sd + 4)), 7 + 6 * p.h(i, sd + 5), col);
        }
    }

    /** 弧の下を追う土けむり。 */
    static void dustArc(Pen p, float s, int full, Vector3f c, Vector3f ex, Vector3f ey, float r, float a0, float a1, float sweep, float size, int sd) {
        int n = p.n(full), col = Pen.mix(p.dirt[0], 0xF4EAD4, 0.72F);
        for (int i = 0; i < n; i++) {
            float q = (i + 0.5F) / n, a = mix(a0, a1, q), u = s - q * sweep - 0.4F;
            Vector3f o = add(new Vector3f(ex).mul(cos(a)), ey, sin(a)), at = add(c, o, r * (0.95F + 0.2F * p.h(i, sd)) + 0.25F * (1 - exp(-Math.max(0, u) * 0.3F)));
            puff(p, u, i + sd, v(at.x, Math.max(0.15F, 0.15F + size * 0.35F + 0.25F * p.h(i, sd + 1)), at.z), size * (0.6F + 0.8F * p.h(i, sd + 2)), 7 + 6 * p.h(i, sd + 3), col);
        }
    }

    // ---- 光の柱と殻

    /** 角ばった光の筒: 濃い外側・明るい中・白い芯。a → b。open = 太さ(0〜1)。 */
    static void tube(Pen p, float s, Vector3f a, Vector3f b, float r, float open, int pal) {
        if (open <= 0.01F) return;
        Vector3f d = new Vector3f(b).sub(a);
        float len = d.length();
        if (len < 0.05F) return;
        d.div(len);
        Vector3f e = cross(d, Math.abs(d.y) > 0.9F ? Pen.X : Y), f = cross(d, e);
        int[] c = ramp(pal);
        int rings = Math.max(2, Math.min(9, Math.round(len / 1.4F))), key = (int) (s * 1.2F);
        float[][] shell = {{1, 0.55F}, {0.66F, 0.85F}, {0.34F, 1}};
        for (int k = 0; k < 3; k++) {
            int sides = k == 2 ? 6 : 8;
            Vector3f[] prev = null;
            for (int i = 0; i <= rings; i++) {
                float t = i / (float) rings, taper = Math.min(1, 0.55F + t * 3) * (i == rings ? 0.82F : 1);
                Vector3f m = add(a, d, len * t);
                Vector3f[] q = new Vector3f[sides];
                for (int j = 0; j < sides; j++) {
                    float an = j * 6.2832F / sides + k * 0.4F + s * 0.06F, rr = r * shell[k][0] * open * taper * (k == 2 ? 1 : 0.82F + 0.36F * p.h(i * 9 + j, key + k * 7));
                    q[j] = add(m, e, cos(an) * rr, f, sin(an) * rr);
                }
                if (prev != null) for (int j = 0; j < sides; j++) {
                    int n = (j + 1) % sides;
                    float h = p.h(i * 13 + j, key + k * 5 + 3);
                    int col = k == 2 ? WHITE : k == 1 ? (h < 0.35F ? c[0] : h < 0.7F ? c[1] : c[2]) : h < 0.3F ? c[2] : h < 0.7F ? c[3] : c[4];
                    float keep = p.bias;
                    p.bias = keep + k * r * 0.35F;
                    p.quad(prev[j], q[j], q[n], prev[n], col, shell[k][1]);
                    p.bias = keep;
                }
                prev = q;
            }
        }
    }

    /** 半球の線の殻: 地面から立つ輪が広がって崩れる(当たりから t)。 */
    static void dome(Pen p, float t, Vector3f c, float r, float life, int pal, int arcs, float spin) {
        if (t < 0 || t > life) return;
        float R = r * (1 - exp(-(t + 0.5F) * 0.55F)), size = Math.min(DOME_LINE, 0.16F * c.distance(p.cam));
        int n = 11;
        for (int k = 0; k < arcs * 2; k++) {   // 地面から天辺へ 1 本ずつ
            float a = spin + k * 3.1416F / arcs;
            Vector3f side = v(cos(a), 0, sin(a));
            Vector3f[] at = new Vector3f[n + 1], out = new Vector3f[n + 1];
            for (int i = 0; i <= n; i++) {
                float b = 1.5708F * i / n;
                out[i] = add(new Vector3f(side).mul(cos(b)), Y, sin(b));
                at[i] = add(c, out[i], R);
            }
            strip(p, Cut.LINE, t * 13F / life, at, out, size, pal);
        }
    }

    /** 殻の線の絵の大きさ。 */
    private static final float DOME_LINE = 0.95F;
}
