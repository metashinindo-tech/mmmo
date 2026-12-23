package com.mmmo.client.fx.book;

import com.mmmo.Mmmo;
import com.mmmo.skill.fx.BookFx;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.mmmo.client.fx.book.Pen.X;
import static com.mmmo.client.fx.book.Pen.Y;
import static com.mmmo.client.fx.book.Pen.Z;
import static com.mmmo.client.fx.book.Pen.add;
import static com.mmmo.client.fx.book.Pen.bounce;
import static com.mmmo.client.fx.book.Pen.cl;
import static com.mmmo.client.fx.book.Pen.cos;
import static com.mmmo.client.fx.book.Pen.cross;
import static com.mmmo.client.fx.book.Pen.exp;
import static com.mmmo.client.fx.book.Pen.ez;
import static com.mmmo.client.fx.book.Pen.mid;
import static com.mmmo.client.fx.book.Pen.mix;
import static com.mmmo.client.fx.book.Pen.pow;
import static com.mmmo.client.fx.book.Pen.rot;
import static com.mmmo.client.fx.book.Pen.sin;
import static com.mmmo.client.fx.book.Pen.sm;
import static com.mmmo.client.fx.book.Pen.v;

/**
 * 見本帳の 28 案の描き方(依頼者の決定 2026-12-23)。どれも「当たった瞬間が一番強い」。s = 当たってからの tick(小数)。負の間は振りや走りの途中。
 * 座標は相手の前の足元が原点(Pen)。使った人は x = -dist。数は見本帳の JavaScript(攻撃エフェクト見本帳)から写した。
 */
final class BookArts {

    static final int WHITE = 0xFFFFFF;
    /** 相手の体に入る斬り筋の中心と、2 つの斜めの向き。 */
    private static final Vector3f CUT = new Vector3f(-0.42F, 1.12F, 0), D1 = new Vector3f(0, -0.62F, -0.9F).normalize(), D2 = new Vector3f(0, -0.62F, 0.9F).normalize();
    /** 連撃の小さな当たりの場所(高さ、横)。 */
    private static final float[][] SPOT = {{1.62F, 0.1F}, {1.25F, -0.14F}, {0.98F, 0.14F}, {0.66F, -0.1F}, {1.45F, -0.22F}, {0.82F, 0.24F}};
    /** 属性の色(client/fx/PixelParticle の順): 明・中・暗と、動きの形(0 火・1 氷・2 雷・3 風・4 闇)。tools/gen_book_fx.py の COL と同じ。 */
    static final int[][] EL = {{0xFFFFFF, 0xA0AABC, 0x4A5468, 4}, {0xFFF1C0, 0xF08A24, 0xB3301A, 0}, {0xF0FBFF, 0x8FD2F2, 0x3A78B8, 1}, {0xFFFFE6, 0xF2CF45, 0xA5761C, 2},
            {0xEEFFF2, 0x86D99A, 0x2F7F52, 3}, {0xE9DCFF, 0x8A58E0, 0x35186E, 4}, {0xFFFBE6, 0xF0CF6A, 0xB8862E, 2}};
    private static final String[] NAMES = {"phys", "fire", "ice", "thunder", "wind", "dark", "holy"};
    /** 絵のコマ数と種類の数(tools/gen_book_fx.py と同じ)。 */
    static final int BLOOM_N = 17, BLOOM_V = 3, PILLAR_N = 17, PILLAR_V = 3, TUBE_N = 12, BEAM_N = 14;
    private static final int[] DUST = {0xCDB894, 0xB09A74, 0x94805E}, STONE = {0xA59B8A, 0xCFC4AC, 0x6B6253}, SOOT = {0x1A1226, 0x2C1D42, 0x0F0A18}, POISON = {0xE8FFB8, 0x8FDC4A, 0x4C9A2A, 0x22501C};
    private static final ResourceLocation[] BUBBLES = {tex("bubble_0"), tex("bubble_1"), tex("bubble_2")};

    private BookArts() {}

    static ResourceLocation tex(String name) {
        return Mmmo.id("textures/fx/book/" + name + ".png");
    }

    static ResourceLocation tex(String kind, int pal) {
        return tex(kind + "_" + NAMES[Math.floorMod(pal, NAMES.length)]);
    }

    /** 当たりより前から描き始める長さ(tick)。 */
    static float lead(BookFx.Art art) {
        return switch (art) {
            case LAP_CUT -> 2.2F;
            case FLY_CUT -> 1.8F;
            case SHARD_ARC -> 1.6F;
            case RUNNER -> 4F;
            case ARROW_RAIN -> 5F;
            default -> 0F;
        };
    }

    /** 終わるまでの長さ(当たりから。tick)。 */
    static int life(BookFx.Art art) {
        return switch (art) {
            case ROCK_MARK -> 33;
            case GROUND_POP, WEDGE_BURST, SPLASH_CUT, SHADE -> 20;
            case GROUND_WAVE, DIVE -> 26;
            case ARROW_RAIN -> 27;
            case BLOOM, PILLAR, RUNNER, VOXEL_BALL -> 30;
            default -> 22;
        };
    }

    static void draw(Pen p, float s, BookShows.Show w) {
        if (w.mini >= 0) {
            mini(p, s, w);
            return;
        }
        switch (w.art) {
            case SHARD_ARC -> shardArc(p, s, w);
            case SPARK_CUT -> sparkCut(p, s, w);
            case LAYER_CUT -> layerCut(p, s, w);
            case WIND_CUT -> windCut(p, s, w);
            case CRESCENT -> crescent(p, s, w);
            case SPLASH_CUT -> splashCut(p, s, w);
            case LAP_CUT -> lapCut(p, s, w);
            case FLY_CUT -> flyCut(p, s, w);
            case ROCK_MARK -> rockMark(p, s, w);
            case GROUND_POP -> groundPop(p, s, w);
            case WEDGE_BURST -> wedgeBurst(p, s, w);
            case GROUND_WAVE -> groundWave(p, s, w);
            case PRESS_WALL -> pressWall(p, s, w);
            case STITCH -> stitch(p, s, w);
            case FANG -> fang(p, s, w);
            case SHADE -> shade(p, s, w);
            case VENOM -> venom(p, s, w);
            case THOUSAND -> thousand(p, s, w);
            case CORE_PIERCE -> corePierce(p, s, w);
            case DRILL -> drill(p, s, w);
            case NEEDLES -> needles(p, s, w);
            case DIVE -> dive(p, s, w);
            case ARROW_RAIN -> arrowRain(p, s, w);
            case BLOOM -> bloom(p, s, w);
            case VOXEL_BALL -> voxelBall(p, s, w);
            case PILLAR -> pillar(p, s, w);
            case BEAM -> beam(p, s, w);
            case RUNNER -> runner(p, s, w);
        }
    }

    // ================================================================== 共通の部品

    /** 当たった瞬間の斬り筋: 白く太く出て、4 tick で細くなって消える。 */
    private static void gash(Pen p, float s, Vector3f at, Vector3f d, float l, float w0, int core, int rim) {
        if (s < 0 || s > 4.5F) return;
        float w = w0 * pow(1 - s / 4.5F, 1.2);
        Vector3f u = cross(X, d);
        p.slit(at, d, u, l, w, core, rim, 0, 40);
        p.slit(at, d, new Vector3f(u).rotateAxis(1.3F, d.x, d.y, d.z), l * 0.95F, w, core, rim, 0, 24);
        for (int i = 0; i < p.n(10); i++) {
            float q = 1 - exp(-s * 0.6F), sg = i % 2 == 0 ? -1 : 1;
            Vector3f a = add(at, d, (p.h(i, 81) - 0.5F) * l * 0.6F, u, sg * (0.15F + 0.9F * p.h(i, 82)) * q);
            p.seg(a, add(a, u, sg * 0.28F * (1 - s / 4.5F)), 0.035F, s < 1.5F ? WHITE : rim);
        }
    }

    private static void cuts(Pen p, float s, BookShows.Show w, float w0) {
        gash(p, s, CUT, D1, 3.8F, w0, WHITE, w.pale);
        if (w.crit) gash(p, s, CUT, D2, 3.8F, w0, WHITE, w.pale);
    }

    /** 放射状に突き出す光のくさび。 */
    private static void wedges(Pen p, float s, int n, float m, int in, int out, Vector3f at) {
        if (s < 0 || s > 4.4F) return;
        for (int i = 0; i < n; i++) {
            float a = (i + 0.35F * (p.h(i, 91) - 0.5F)) / n * 6.283F + 0.3F, l = (0.75F + 0.75F * p.h(i, 93)) * m, r1 = l * ez(s + 0.5F), r0 = l * pow(cl((s - 0.8F) / 3.4F), 0.8) + 0.08F;
            if (r1 <= r0) continue;
            Vector3f d = v(0.12F - 0.5F * p.h(i, 92), sin(a), cos(a)).normalize();
            float w = 0.15F * m * (1 - s / 5) * (0.7F + 0.6F * p.h(i, 94));
            p.kite(at, d, r0 * 0.96F, r1 * 1.06F, w * 1.45F, out, null, 0.4F);
            p.bias += 0.05F;
            p.kite(at, d, r0, r1 * 0.94F, w * 0.85F, in, null, 0.4F);
            p.bias -= 0.05F;
        }
    }

    /** 当たった所から散る粒(初めは筋、あとは小さな立方体)。 */
    private static void pops(Pen p, Vector3f c, float u, int full, float m, int c0, int c1, int sd) {
        int n = p.n(full);
        for (int j = 0; j < n; j++) {
            float life = 6 + 8 * p.h(sd, j + 3);
            if (u < 0 || u > life) continue;
            float a = j * 2.4F + sd, q = 1 - exp(-u * 0.4F), r = (0.35F + 0.8F * p.h(j, sd + 9)) * q * m;
            Vector3f z = v(c.x - 0.35F * p.h(j, sd) * q * m, Math.max(0.03F, c.y + sin(a) * r - u * u * 0.006F), c.z + cos(a) * r);
            if (u < 2.2F) p.seg(add(z, v(0, sin(a), cos(a)), -0.28F * m * (1 - u / 2.6F)), z, 0.045F, u < 1 ? WHITE : c0);
            else p.cube(z, 0.08F * (1 - u / life) + 0.015F, u < life * 0.55F ? c0 : c1, j + u * 0.3F);
        }
    }

    /** 後ろへ押し出される土煙(普通の明るさの塊)。 */
    private static void dust(Pen p, float s, int full, float m) {
        int n = p.n(full);
        for (int i = 0; i < n; i++) {
            float life = 9 + 9 * p.h(i, 31), u = s - p.h(i, 30) * 1.2F;
            if (u < 0 || u > life) continue;
            float q = 1 - exp(-u * 0.24F), z = (0.16F + 0.24F * p.h(i, 35)) * m * sin(Math.PI * cl(0.25F + 0.75F * u / life));
            p.box(v(0.2F + (0.4F + 2 * p.h(i, 33)) * q * m, 0.12F + (0.1F + 0.9F * p.h(i, 34)) * q * m, (p.h(i, 32) - 0.5F) * (0.5F + 2 * q)), z, z, z, rot(i, u * 0.06F + i, 0), DUST[i % 3], true);
        }
    }

    /** 地面から跳ねる足元のブロックの色の粒。 */
    private static void chip(Pen p, Vector3f at, float u, int id, float life, float sp, float up, float z, int col, boolean lit) {
        if (u < 0 || u > life) return;
        float a = id * 2.4F;
        Vector3f q = bounce(at, cos(a) * sp * p.h(id, 101), up * (0.5F + p.h(id, 102)), sin(a) * sp * p.h(id, 103), u, 0.021F);
        float sz = z * (1 - u / life) + 0.012F, r = id + u * 0.3F;
        if (lit) p.cubeLit(q, sz, col, r); else p.cube(q, sz, col, r);
    }

    private static Vector3f spot(int i) {
        float[] q = SPOT[Math.floorMod(i, SPOT.length)];
        return v(-0.38F, q[0], q[1]);
    }

    /** 連撃の途中の当たり。 */
    private static void mini(Pen p, float s, BookShows.Show w) {
        int i = w.mini;
        Vector3f c = spot(i);
        int dn = i % 2 == 0 ? 1 : -1;
        switch (w.art) {
            case FANG -> {
                if (s < 5) {
                    float ro = dn * 0.5F, g = 0.42F * (1 - ez((s + 0.35F) / 0.9F)) + 0.05F, wd = 0.26F * (1 - s / 5.2F);
                    Vector3f ey = v(0, cos(ro), sin(ro)), ez2 = v(0, -sin(ro), cos(ro));
                    for (int sg = -1; sg <= 1; sg += 2)
                        p.band(add(c, ez2, sg * (g - 0.54F)), new Vector3f(ez2).mul(sg), ey, 0.62F, -0.95F, 0.95F, t -> wd * sin(Math.PI * t), s < 1 ? new int[]{WHITE, WHITE, w.pale} : w.cols, 1, 0, 14);
                }
                pops(p, c, s, 9, 0.7F, w.pale, w.deep, i);
            }
            case SHADE -> {
                Vector3f d = v(0, -0.5F * dn, -0.87F).normalize();
                if (s < 4) p.slit(c, d, cross(X, d), 2.2F, 8 * (1 - s / 4), WHITE, s < 1 ? w.pale : w.deep, 0, 26);
                for (int j = 0; j < p.n(7); j++) {
                    float life = 6 + 6 * p.h(i, j + 60), q = 1 - exp(-s * 0.4F), a = j * 2.4F + i;
                    if (s > life) continue;
                    p.box(v(c.x - 0.5F * p.h(j, i + 61) * q, Math.max(0.04F, c.y + sin(a) * 0.75F * q - s * s * 0.006F), c.z + cos(a) * 0.75F * q), 0.16F * (1 - s / life), 0.05F, 0.1F, rot(a + s * 0.3F, s * 0.25F, a), SOOT[j % 3], true);
                }
            }
            case VENOM -> {
                Vector3f d = v(0, -0.5F * dn, -0.87F).normalize();
                if (s < 4.5F) p.slit(c, d, cross(X, d), 2.1F, 8.5F * (1 - s / 4.5F), WHITE, s < 1 ? POISON[1] : POISON[3], 0, 26);
                for (int j = 0; j < p.n(6); j++) drop(p, c, s, i * 9 + j, 0.09F, 0.09F);
            }
            case THOUSAND -> {
                Vector3f d = v(0.1F, 0.6F * -dn + (p.h(i, 5) - 0.5F) * 0.6F, -0.8F).normalize();
                line(p, s, add(c, Z, (p.h(i, 6) - 0.5F) * 0.8F), d, 2.3F + p.h(i, 7), 2.6F, 5, 2, w);
                if (i % 2 == 0) pops(p, c, s, 5, 0.6F, w.pale, w.deep, i);
            }
            case STITCH -> stitchMark(p, s, w, i, c, dn);
            default -> {
                Vector3f d = v(0, -0.55F * dn, i % 3 == 2 ? -0.9F : 0.85F * -dn).normalize();
                gash(p, s, add(CUT, Y, (p.h(i, 3) - 0.5F) * 0.4F), d, 2.8F, 5, WHITE, w.pale);
                pops(p, v(-0.42F, 1.12F, 0), s, 8, 0.7F, w.pale, w.mid, i);
            }
        }
    }

    // ================================================================== 剣

    /** 割れ刃: 振った弧が薄い刃になり、当たった瞬間に割れて振った向きへ飛ぶ。 */
    private static void shardArc(Pen p, float s, BookShows.Show w) {
        shards(p, s, D1, 0, w);
        if (w.crit) shards(p, s, D2, 1, w);
        cuts(p, s, w, 7);
        pops(p, CUT, s, 14, 1, w.pale, w.mid, 5);
    }

    private static void shards(Pen p, float s, Vector3f d, int sd, BookShows.Show w) {
        int n = 15;
        float grow = cl((s + 1.6F) / 1.6F), r = 1.75F, a0 = -1.3F, a1 = 1.25F;
        Vector3f c = v(-1.55F, 1.35F, 0);
        for (int i = 0; i < n; i++) {
            int j = i + sd * 40;
            float k0 = i / (float) n, ke = Math.min((i + 1) / (float) n, grow);
            if (k0 > grow) break;
            float w0 = 0.56F * pow(sin(Math.PI * k0), 0.7), w1 = 0.56F * pow(sin(Math.PI * cl(ke)), 0.7), sk = (p.h(j, 1) - 0.5F) * 0.03F;
            Vector3f o0 = arcAt(c, d, r, mix(a0, a1, k0)), o1 = arcAt(c, d, r, mix(a0, a1, ke)), m0 = arcAt(c, d, r - w0 * (0.3F + 0.4F * p.h(j, 2)), mix(a0, a1, k0 + sk)),
                    m1 = arcAt(c, d, r - w1 * (0.3F + 0.4F * p.h(j + 1, 2)), mix(a0, a1, ke + sk)), n0 = arcAt(c, d, r - w0, mix(a0, a1, k0)), n1 = arcAt(c, d, r - w1, mix(a0, a1, ke));
            Vector3f[][] parts = {{o0, o1, m1, m0}, {m0, m1, n1, n1}, {m0, n1, n0, n0}};
            float an = mix(a0, a1, k0);
            for (int q = 0; q < 3; q++) {
                int id = j * 3 + q;
                float u = s - i * 0.04F - p.h(id, 3) * 0.3F, life = 9 + 8 * p.h(id, 4);
                if (u > life) continue;
                Vector3f g = new Vector3f();
                for (Vector3f z : parts[q]) g.add(z);
                g.div(4);
                int col = q == 0 ? mix(w.pale, WHITE, 0.7F) : q == 1 ? (i % 2 == 0 ? w.pale : mix(w.pale, w.mid, 0.4F)) : i % 2 == 0 ? w.mid : mix(w.mid, w.deep, 0.3F);
                float sc = 1, al = q == 0 ? 0.95F : 0.82F;
                Quaternionf ro = new Quaternionf();
                Vector3f mv = new Vector3f();
                if (u > 0) {
                    float dr = 1 - exp(-u * 0.2F), sp = 1.1F + 1.5F * p.h(id, 5);
                    mv = add(v((0.6F + 1.2F * p.h(id, 6)) * dr, (p.h(id, 7) - 0.35F) * 0.8F * dr - u * u * 0.0085F, (p.h(id, 8) - 0.5F) * 1.1F * dr), X, -sin(an) * sp * dr * 0.75F, d, cos(an) * sp * dr * 0.75F);
                    ro = rot(u * (0.2F + 0.4F * p.h(id, 9)), u * 0.35F * p.h(id, 10), u * 0.3F);
                    sc = 1 - 0.75F * (u / life) * (u / life);
                    col = u < 1 || sin(u * 1.1F + id) > 0.55F ? WHITE : u < life * 0.4F ? col : u < life * 0.7F ? w.mid : w.deep;
                    al = 1;
                }
                Vector3f[] z = new Vector3f[4];
                for (int e = 0; e < 4; e++) {
                    z[e] = new Vector3f(parts[q][e]).sub(g).mul(sc).rotate(ro).add(g).add(mv);
                    if (z[e].y < 0.02F) z[e].y = 0.02F;
                }
                p.quad(z[0], z[1], z[2], z[3], col, al);
            }
        }
    }

    private static Vector3f arcAt(Vector3f c, Vector3f d, float r, float a) {
        return add(c, X, cos(a) * r, d, sin(a) * r);
    }

    /** 火花斬り: 当たった所で弾け、斬り筋が真ん中から両端へ焼けて冷める。 */
    private static void sparkCut(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        float l = 3.5F, big = w.crit ? 1.25F : 1;
        Vector3f u = cross(X, D1);
        int[] heat = {mix(w.pale, WHITE, 0.8F), mix(w.pale, w.mid, 0.3F), w.mid, w.deep, mix(w.deep, 0, 0.5F)};
        for (int i = 0; i < 48; i++) {
            float t = (i + 0.5F) / 48, off = Math.abs(t - 0.5F) * 2, dt = s - off * 0.5F, taper = pow(sin(Math.PI * t), 0.5);
            if (dt < 0 || dt > 11 * taper) continue;
            float wd = (dt < 3 ? 4 - dt * 0.7F : 1.6F) * taper * big / 24F;
            int col = heat[dt < 0.7F ? 0 : dt < 1.8F ? 1 : dt < 3.6F ? 2 : dt < 6.5F ? 3 : 4];
            Vector3f a = add(CUT, D1, (t - 0.5F) * l - l / 96), b = add(a, D1, l / 48);
            p.quad(add(a, u, wd / 2), add(b, u, wd / 2), add(b, u, -wd / 2), add(a, u, -wd / 2), col);
            p.quad(add(a, X, wd / 2), add(b, X, wd / 2), add(b, X, -wd / 2), add(a, X, -wd / 2), col);
        }
        wedges(p, s, w.crit ? 13 : 9, 0.85F * big, heat[0], w.mid, CUT);
        int n = p.n(w.crit ? 96 : 60);
        for (int i = 0; i < n; i++) {
            boolean ball = i % 2 == 0;
            float q = p.h(i, 1), a = s - (ball ? 0 : q * 0.5F), life = 8 + 10 * p.h(i, 6), an = i * 2.4F, sp = (0.07F + 0.15F * p.h(i, 13)) * big;
            if (a < 0 || a > life) continue;
            float sg = i % 4 < 2 ? 1 : -1, bx = ball ? (p.h(i, 14) - 0.6F) * sp : -0.015F - 0.05F * p.h(i, 5), by = ball ? sin(an) * sp + 0.05F : 0.02F, bz = ball ? cos(an) * sp : 0;
            Vector3f from = ball ? CUT : add(CUT, D1, sg * q * l / 2), vel = ball ? v(bx, by, bz) : add(v(bx, by, bz), u, (p.h(i, 4) - 0.5F) * 2 * sp, D1, -sg * sp * 0.7F);
            float z = a / life;
            p.seg(bounce(from, vel.x, vel.y, vel.z, Math.max(0, a - 1.1F), 0.02F), bounce(from, vel.x, vel.y, vel.z, a, 0.02F), 0.045F * (1 - z * 0.6F), heat[z < 0.2F ? 0 : z < 0.45F ? 1 : z < 0.75F ? 2 : 3]);
        }
    }

    /** 重ね刃: 角度の違う斬り筋が同時に光り、真ん中から切れて両端へ抜ける。 */
    private static void layerCut(Pen p, float s, BookShows.Show w) {
        float[] ang = {-2.17F, 2.35F, 1.65F, 0.45F, 2.9F, 1.2F};
        int n = w.crit ? 6 : 3;
        for (int i = 0; i < n; i++) {
            float a = s - i * 0.12F, snap = s - 1.7F - i * 0.05F;
            if (a < 0) continue;
            Vector3f d = v(i == 0 ? 0 : (p.h(i, 2) - 0.5F) * 0.7F, cos(ang[i]), sin(ang[i])).normalize(), c = v(-0.42F - 0.05F * i, 1.12F + (p.h(i, 3) - 0.5F) * 0.45F, (p.h(i, 4) - 0.5F) * 0.4F), u = cross(X, d);
            if (snap < 5) p.slit(c, d, u, 4.1F, (a < 0.9F ? 5 : 3.6F) * (snap > 0 ? 1.4F - snap / 5 : 1), s < 2.3F ? WHITE : w.pale, w.mid, snap > 0 ? ez(snap / 3.5F) * 1.04F : 0, 42);
            if (snap > 0) for (int j = 0; j < p.n(7); j++) {
                float life = 5 + 8 * p.h(i, j + 20), q = 1 - exp(-snap * 0.3F);
                if (snap > life) continue;
                Vector3f z = add(c, d, (j % 2 == 0 ? -1 : 1) * (0.25F + 1.9F * p.h(i, j + 30)) * (0.35F + 0.65F * q), u, (p.h(i, j + 40) - 0.5F) * 0.5F * q);
                z.y = Math.max(0.03F, z.y - snap * snap * 0.005F);
                p.cube(z, 0.05F * (1 - snap / life) + 0.015F, snap < life * 0.4F ? WHITE : w.pale, j + snap * 0.3F);
            }
        }
    }

    /** 風抜け: 風の刃が体を通って背中の向こうへ抜け、通り道の草と土が舞う。 */
    private static void windCut(Pen p, float s, BookShows.Show w) {
        cuts(p, s, w, 6);
        gust(p, s, D1, 0, w);
        if (w.crit) gust(p, s, D2, 7, w);
    }

    private static void gust(Pen p, float s, Vector3f d, int sd, BookShows.Show w) {
        if (s < 0) return;
        Vector3f nrm = cross(X, d);
        float[][] l = {{0, 1.25F, 1}, {0.35F, 0.95F, -0.12F}, {0.7F, 1.45F, 0.16F}, {1.2F, 0.8F, 0.05F}};
        int[] cols = {WHITE, w.pale, w.mid};
        for (int i = 0; i < 4; i++) {
            float a = s - l[i][0], q = a / 8;
            if (a < 0 || q > 1) continue;
            float x = -1.35F + 4.4F * (1 - pow(1 - q, 1.8)), gr = 0.75F + 0.7F * q, r = l[i][1] * gr, th = 0.52F * (1 - q * 0.9F) * (i > 0 ? 0.65F : 1);
            p.band(add(v(x - r * 0.75F, 1.12F, 0), nrm, (i > 0 ? l[i][2] : 0) * 1.5F), X, d, r, -1.05F, 1.05F, t -> th * (1 - (t * 2 - 1) * (t * 2 - 1)), cols, 1 - q * 0.6F, q * 0.75F, 20);
        }
        for (int i = 0; i < 12; i++) {
            float a = s - 0.4F - p.h(i, sd + 50) * 2.5F;
            if (a < 0 || a > 5) continue;
            float x = -0.75F + 0.85F * a, y = 0.35F + 1.7F * p.h(i, sd + 51), z = (p.h(i, sd + 52) - 0.5F) * 2;
            p.seg(v(x, y, z), v(x + 0.7F * (1 - a / 5), y, z), 0.022F, w.pale);
        }
        for (int i = 0; i < p.n(64); i++) {
            float q = p.h(i, sd + 60), a = s - 0.2F - q * 1.4F, life = 14 + 12 * p.h(i, sd + 61);
            if (a < 0 || a > Math.min(life, 21)) continue;
            float dr = 1 - exp(-a * 0.16F), f = Math.min(1, (life - a) / 4);
            Vector3f c = v(-0.35F + 3 * q + 0.9F * dr, Math.max(0.03F, 0.05F + (0.1F + 0.13F * p.h(i, sd + 62)) * a - 0.0055F * a * a), (p.h(i, sd + 63) - 0.5F) * 0.5F + (p.h(i, sd + 64) - 0.5F) * 1.6F * dr + sin(a * 0.4F + i) * 0.07F);
            p.box(c, 0.07F * f, (i % 3 == 0 ? 0.08F : 0.17F) * f, 0.04F * f, rot(a * 0.3F + i, a * 0.22F, i), p.dirt[i % 3 == 0 ? 1 : 0], true);
        }
    }

    /** 三日月: 厚みのある弧が敵を通り抜けながら振った向きへ回り、尾から欠ける。 */
    private static void crescent(Pen p, float s, BookShows.Show w) {
        cuts(p, s, w, 4);
        moon(p, s, D1, 0.36F, 1, w);
        if (w.crit) moon(p, s, D2, -0.36F, 1.15F, w);
    }

    private static void moon(Pen p, float s, Vector3f d, float tilt, float m, BookShows.Show w) {
        if (s < 0) return;
        Vector3f ex = new Vector3f(X).rotateAxis(tilt, d.x, d.y, d.z), c = v(-1.55F, 1.5F, 0);
        float adv = 0.75F * ez(s / 5), r = (1.55F + 0.4F * ez(s / 4)) * m, a0 = -1.35F + adv + 1.7F * pow(cl((s - 1.5F) / 7), 1.2), a1 = 1.15F + adv, wm = 0.7F * m * (1 - s / 8.5F * 0.75F) * ez((s + 0.5F) / 0.8F);
        if (s < 8.5F && a1 > a0) p.band(c, ex, d, r, a0, a1, t -> wm * pow(sin(Math.PI * pow(t, 0.8)), 0.8), s < 1 ? new int[]{WHITE, WHITE, w.pale} : w.cols, 1, cl((s - 4) / 5) * 0.7F, 26);
        for (int i = 0; i < p.n(26); i++) {
            float u = s - 1.5F - 5.5F * i / 26, life = 6 + 6 * p.h(i, 3), a = mix(-1.35F + adv, a1, i / 26F);
            if (u < 0 || u > life) continue;
            Vector3f q = add(add(c, ex, cos(a) * (r - 0.15F), d, sin(a) * (r - 0.15F)), Y, -u * u * 0.007F, X, u * 0.03F);
            q.y = Math.max(0.03F, q.y);
            p.cube(q, 0.075F * (1 - u / life) + 0.015F, u < 2 ? WHITE : w.pale, i + u * 0.3F);
        }
    }

    /** しぶき斬り: 斬り筋の両側へ舌のように跳ね、ちぎれて玉になって落ちる。 */
    private static void splashCut(Pen p, float s, BookShows.Show w) {
        cuts(p, s, w, 3.5F);
        splash(p, s, D1, w.crit ? 1.3F : 1, 0, w);
        if (w.crit) splash(p, s, D2, 1.3F, 1, w);
    }

    private static void splash(Pen p, float s, Vector3f d, float m, int sd, BookShows.Show w) {
        if (s < 0) return;
        Vector3f up = cross(X, d);
        int n = 15;
        int[] c3 = {w.pale, mix(w.pale, w.mid, 0.75F), mix(w.mid, w.deep, 0.35F)};
        for (int i = 0; i < n; i++) {
            int id = i + sd * 30, sv = i % 3 != 0 ? 1 : -1;
            float t = (i + 0.5F) / n - 0.5F, l = (0.75F + 1.15F * p.h(id, 4)) * m * (sv > 0 ? 1 : 0.7F), out = ez((s + 0.4F) / 2) * l + s * 0.03F, in = l * pow(cl((s - 1.6F) / 5), 0.8), wd = 0.16F * m * (0.6F + 0.6F * p.h(id, 5)) * (1 - s / 11);
            Vector3f dir = add(add(new Vector3f(), d, 0.25F + 0.75F * p.h(id, 1), X, 0.15F + 0.5F * p.h(id, 2)), up, sv * (0.55F + 0.6F * p.h(id, 3)), Y, 0.1F), base = add(CUT, d, t * 2.1F), vn = new Vector3f(dir).normalize(), sw = cross(vn, X);
            if (s < 9 && out > in) {
                Vector3f[] pr = null;
                for (int j = 0; j <= 8; j++) {
                    float f = j / 8F, x = mix(in, out, f), ww = wd * (in > 0.05F ? sin(Math.PI * mix(0.12F, 0.9F, f)) : f < 0.7F ? 1 - f * 0.95F : 0.335F + 0.55F * sin((f - 0.7F) / 0.3F * 2.4F));
                    Vector3f c = tongue(base, vn, up, x, l, s, id);
                    Vector3f[] o = {add(c, sw, ww), add(c, sw, ww * 0.3F), add(c, sw, -ww * 0.35F), add(c, sw, -ww), add(c, X, ww * 0.8F), add(c, X, -ww * 0.8F)};
                    if (pr != null) {
                        for (int z = 0; z < 3; z++) p.quad(pr[z], o[z], o[z + 1], pr[z + 1], s < 1 ? WHITE : c3[z]);
                        p.quad(pr[4], o[4], o[5], pr[5], c3[1], 0.9F);
                    }
                    pr = o;
                }
            }
            for (int j = 0; j < p.n(4); j++) {
                float u = s - 1 - j * 0.5F, life = 11 + 8 * p.h(id, j + 10), sp = (0.07F + 0.1F * p.h(id, j + 20)) * m;
                if (u < 0 || u > life) continue;
                Vector3f q = bounce(tongue(base, vn, up, l * (0.4F + 0.2F * j), l, s, id), vn.x * sp, vn.y * sp + 0.03F, vn.z * sp, u, 0.02F);
                p.cube(q, (0.12F - 0.018F * j) * (1 - u / life * 0.7F), c3[(j + i) % 2], 0);
            }
        }
    }

    private static Vector3f tongue(Vector3f base, Vector3f dir, Vector3f up, float x, float l, float s, int id) {
        return add(base, dir, x, Y, -0.013F * s * s * (x / l) - 0.12F * x * x / l, up, sin(x * 4.2F + id * 1.7F - s * 0.35F) * 0.11F * (x / l));
    }

    /** 一周斬り: 自分を囲む刃の帯。頭が当たりの瞬間に相手へ届き、回った順に欠ける。半径は届く距離に合わせる。 */
    private static void lapCut(Pen p, float s, BookShows.Show w) {
        float r = Math.max(1.4F, w.dist - 0.35F);
        lap(p, s, 1.1F, r, 0.06F, 0.1F, w.crit ? 1.15F : 1, 7, w);
        if (w.crit) lap(p, s, 1.15F, r * 1.1F, -0.2F, -0.32F, 0.8F, 57, w);
        gash(p, s, CUT, v(0, 0.1F, -1).normalize(), 3, 5, WHITE, w.pale);
    }

    private static void lap(Pen p, float s, float y, float r0, float tx, float tz, float m, int key, BookShows.Show w) {
        float t0 = cl((s + 2.4F) / 2.2F), hd = s < 0 ? 6.283F * (sm((s + 2.4F) / 2.4F) - 1) : 0.75F * ez(s / 4), len = 6.1F * t0, cut = s > 1.5F ? cl((s - 1.5F) / 7) * len : 0, g = 1 + 0.16F * ez(s / 6), wm = 0.62F * m * (s < 0 ? 0.55F + 0.45F * cl((s + 2.4F) / 2.4F) : 1 - 0.75F * cl(s / 9)), cx = -w.dist;
        if (len < 0.1F) return;
        int n = 44;
        Vector3f[] pr = null;
        if (s < 9) for (int i = 0; i <= n; i++) {
            float t = i / (float) n, a = hd - len * (1 - t);
            if (len * t < cut) { pr = null; continue; }
            float wd = wm * pow(sin(Math.PI * pow(t, 1.7) * 0.93), 0.6) * (0.35F + 0.65F * t) + 0.01F, hole = cl((s - 2.5F) / 6) * 0.6F;
            Vector3f[] q = new Vector3f[4];
            for (int j = 0; j < 4; j++) {
                float f = new float[]{0, 0.3F, 0.66F, 1}[j], rr = r0 * g - wd * f * 0.75F, x = cos(a) * rr, z = sin(a) * rr;
                q[j] = v(cx + x, Math.max(0.05F, y + x * tx + z * tz + wd * (0.35F - f) * 0.9F), z);
            }
            if (pr != null) for (int j = 0; j < 3; j++) if (p.h(i, j + key) >= hole) p.quad(pr[j], q[j], q[j + 1], pr[j + 1], s > -0.4F && s < 1.1F ? (j == 2 ? w.pale : WHITE) : w.cols[j]);
            pr = q;
        }
        if (s > -1) for (int i = 0; i < p.n(46); i++) {
            float u = s - 1 - i / 46F * 5, life = 6 + 7 * p.h(i, key + 3), sw = hd - len * (1 - i / 46F) + u * 0.07F, rr = r0 * g + 0.13F * u;
            if (u < 0 || u > life) continue;
            Vector3f q = v(cx + cos(sw) * rr, Math.max(0.03F, y + cos(sw) * rr * tx + sin(sw) * rr * tz - u * u * 0.008F), sin(sw) * rr);
            if (u < 3) p.seg(add(q, v(-sin(sw), 0, cos(sw)), -0.3F * (1 - u / 4)), q, 0.035F, WHITE);
            else p.cube(q, 0.07F * (1 - u / life) + 0.012F, w.pale, i + u * 0.3F);
        }
    }

    /** 飛び刃: 三日月の刃が剣から離れて敵を通り抜け、奥(len)まで飛ぶ。通った下の土が裂ける。 */
    private static void flyCut(Pen p, float s, BookShows.Show w) {
        flyer(p, s, D1, 0, 1, w);
        if (w.crit) flyer(p, s, D2, 30, 1.08F, w);
        cuts(p, s, w, 3);
    }

    private static void flyer(Pen p, float s, Vector3f d, int sd, float m, BookShows.Show w) {
        float u = s + 1.8F, start = -w.dist + 0.7F, far = Math.max(2.5F, w.len - w.dist);
        if (u < 0) return;
        float x = s < 0 ? mix(start, 0.1F, u / 1.8F) : 0.1F + far * (1 - pow(1 - cl(s / 9), 1.6)), g = mix(0.55F, 1, ez(u / 1.8F)) * m * (1 + 0.03F * Math.max(0, s)), f = 1 - cl(s / 9) * cl(s / 9), r = 1.42F * g;
        Vector3f nrm = cross(X, d);
        float[][] l = {{0, 0.8F, 1}, {0.5F, 0.3F, 0.86F}, {0.95F, 0.17F, 0.7F}};
        if (s < 9) for (int i = 0; i < 3; i++) {
            if (i > 0 && u < 0.8F) continue;
            float wd = l[i][1] * g * f;
            Vector3f c = v(x - r - l[i][0] * g, 1.15F, 0);
            p.band(c, X, d, r * (i > 0 ? 0.94F : 1), -1.25F * l[i][2], 1.25F * l[i][2], t -> wd * pow(sin(Math.PI * t), 0.75), i > 0 ? new int[]{w.pale, mix(w.pale, w.mid, 0.5F), w.mid} : s > -0.3F && s < 1 ? new int[]{WHITE, WHITE, w.pale} : w.cols,
                    i > 0 ? 0.8F : 1, i > 0 ? 0.25F : cl((s - 4) / 6) * 0.6F, 24);
            if (i == 0) {
                Vector3f[] pr = null;
                for (int j = 0; j <= 18; j++) {
                    float t = j / 18F, a = mix(-1.25F, 1.25F, t), z = 0.085F * g * f * sin(Math.PI * t);
                    Vector3f o = add(c, X, cos(a) * r, d, sin(a) * r);
                    Vector3f[] q = {add(o, nrm, z), add(o, nrm, -z)};
                    if (pr != null) p.quad(pr[0], q[0], q[1], pr[1], WHITE);
                    pr = q;
                }
            }
        }
        int n = p.n(54);
        for (int i = 0; i < n; i++) {
            float x0 = start + (far - start) * i / n, at = x0 < 0 ? (x0 - start) / -start * 1.8F : 1.8F + 9 * (1 - pow(1 - cl(x0 / far), 1 / 1.6)), a = u - at, life = 10 + 8 * p.h(i, sd + 3);
            if (a < 0 || a > life) continue;
            float z = Math.min(1, (life - a) / 4);
            Vector3f q = bounce(v(x0, 0.05F, (p.h(i, sd + 4) - 0.5F) * 0.3F), 0.03F, 0.1F + 0.12F * p.h(i, sd + 5), (p.h(i, sd + 6) - 0.5F) * 0.16F, a, 0.016F);
            p.box(q, 0.08F * z, 0.12F * z, 0.06F * z, rot(a * 0.3F + i, a * 0.2F, i), p.dirt[i % 3 == 0 ? 1 : 0], true);
        }
    }

    // ================================================================== 重い打撃

    /** 打痕: 打った向きへ岩の板が突き抜け、熱いひびが走って砕ける。 */
    private static void rockMark(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int n = w.crit ? 11 : 7;
        float big = w.crit ? 1.35F : 1;
        Vector3f o = v(-0.25F, 1.05F, 0);
        for (int i = 0; i < n; i++) {
            float a = (i + 0.5F) / n * 6.283F + 0.4F, sp = i == 0 ? 0.05F : 0.42F + 0.3F * p.h(i, 21), l = (i == 0 ? 2.5F : 1.5F + 0.75F * p.h(i, 22)) * big;
            Vector3f d = v(1, sin(a) * sp + 0.12F, cos(a) * sp * 1.25F).normalize();
            if (o.y + d.y * l < 0.06F) l = (o.y - 0.06F) / -d.y;
            if (s < 6) {
                p.rock(o, d, l * ez((s + 0.35F) / 1.1F), 0.2F * big, p.h(i, 9) * 3);
                float cr = cl((s - 2.6F) / 2.6F);
                Vector3f q = o;
                for (int j = 1; j <= 6 && cr > 0; j++) {
                    if (j / 6F > cr + 0.05F) break;
                    Vector3f b = add(o, d, l * j / 6.4F).add((p.h(i, j) - 0.5F) * 0.12F, (p.h(i, j + 9) - 0.5F) * 0.2F + 0.05F, (p.h(i, j + 18) - 0.5F) * 0.2F);
                    p.seg(q, b, 0.06F, j / 6F > cr - 0.2F ? mix(w.pale, WHITE, 0.6F) : w.mid);
                    q = b;
                }
                continue;
            }
            float u = s - 6, g = 0.022F;
            for (int j = 0; j < p.n(9); j++) {
                int id = i * 13 + j;
                float life = 15 + 11 * p.h(id, 6), t = 0.15F + 0.85F * (j + p.h(id, 4)) / 9;
                if (u > life) continue;
                float vel = 0.06F + 0.11F * t;
                Vector3f q = bounce(add(o, d, l * t), d.x * vel, d.y * vel + 0.05F + 0.05F * p.h(id, 12), d.z * vel, u, g);
                p.cubeLit(q, (0.2F - 0.1F * t) * (0.7F + 0.6F * p.h(id, 11)) * Math.min(1, (life - u) / (life * 0.3F)), STONE[id % 3], id + Math.min(u, 12) * 0.35F);
                if (p.h(id, 15) > 0.86F && u < 6) p.cube(add(q, Y, 0.08F), 0.05F, u < 3 ? w.pale : w.mid, 0);
            }
        }
        wedges(p, s * 1.6F, 11, 0.85F * big, mix(w.pale, WHITE, 0.7F), w.mid, v(-0.62F, 1.08F, 0));
        dust(p, s - 0.5F, 26, 0.9F);
    }

    /** 地砕き: 足元から奥へ、地面のブロックが次々に跳ね上がって元へ戻る。w.len = 奥までの長さ。 */
    private static void groundPop(Pen p, float s, BookShows.Show w) {
        wedges(p, s, 6, 0.7F, WHITE, w.pale, v(-0.5F, 1.0F, 0));
        float big = w.crit ? 1.5F : 1, z = 0.4F;
        int half = w.crit ? 2 : 1, n = Math.min(26, Math.max(10, Math.round(w.len / z)));
        for (int i = -1; i < n; i++) for (int j = -half; j <= half; j++) {
            int id = i * 7 + j + 20;
            float u = s - Math.max(0, i) * 0.28F - Math.abs(j) * 0.35F, life = 11 + 2.5F * p.h(id, 3);
            if (Math.abs(j) == half && p.h(id, 9) < 0.35F || Math.abs(j) > half * (1 - i / (n * 1.6F)) + 0.1F || u < 0 || u > life) continue;
            popBlock(p, v(w.start + 0.05F + i * z, 0, j * z), z, u, u / life, (0.55F + 0.75F * p.h(id, 1)) * big * (1 - i * 0.55F / n), id, null, big);
        }
    }

    /** 跳ねる地面の塊 1 つ。out = 外への向き(無ければ前へ倒れる)。 */
    private static void popBlock(Pen p, Vector3f at, float z, float u, float t, float high, int id, Vector3f out, float big) {
        float amp = pow(sin(Math.PI * Math.min(1, t)), 0.8);
        Quaternionf q = out == null ? rot((p.h(id, 4) - 0.5F) * 1.1F * amp, (p.h(id, 5) - 0.5F) * 0.7F * amp, -0.55F * amp * (0.5F + p.h(id, 6)))
                : new Quaternionf().rotationAxis(0.62F * amp * (0.5F + p.h(id, 6)), out.z, 0, -out.x).mul(rot(0, (p.h(id, 5) - 0.5F) * 0.9F * amp, 0));
        Vector3f c = add(at, Y, z / 2 - z + high * amp, out == null ? X : out, 0.13F * amp);
        p.box(v(at.x, 0.012F, at.z), z * 0.98F, 0.01F, z * 0.98F, null, 0x2A1B10, true);
        p.block(c, z * 0.97F, q);
        for (int f = 0; f < p.n(2); f++) {
            float b = u - 0.5F, life = 9 + 5 * p.h(id, f + 11);
            if (b < 0 || b > life) continue;
            Vector3f e = bounce(v(at.x, 0.05F, at.z), (p.h(id, f + 13) - 0.3F) * 0.1F, (0.13F + 0.12F * p.h(id, f + 15)) * (float) Math.sqrt(big), (p.h(id, f + 17) - 0.5F) * 0.13F, b, 0.022F);
            p.cubeLit(e, 0.09F * (1 - b / life) + 0.02F, p.dirt[f == 0 ? 0 : 1], id + b * 0.3F);
        }
    }

    /** 衝撃くさび: 太い光のくさびが放射状に開き、後ろへ土煙が押し出される。 */
    private static void wedgeBurst(Pen p, float s, BookShows.Show w) {
        wedges(p, s, w.crit ? 14 : 9, w.crit ? 1.45F : 1.12F, mix(w.pale, WHITE, 0.8F), w.mid, v(-0.55F, 1.08F, 0));
        dust(p, s, w.crit ? 60 : 38, w.crit ? 1.25F : 1);
    }

    /** 地うねり: 自分の周りの地面が輪になって跳ね、外へ走る。w.len = 半径。 */
    private static void groundWave(Pen p, float s, BookShows.Show w) {
        wedges(p, s, 6, 0.6F, WHITE, w.pale, v(-0.5F, 1.0F, 0));
        float big = w.crit ? 1.4F : 1, z = 0.46F, rm = Math.min(4.6F, w.len), ox = -w.dist, near = Math.min(rm * 0.5F, 1.75F);
        int m = (int) Math.ceil(rm / z);
        for (int i = -m; i <= m; i++) for (int j = -m; j <= m; j++) {
            int id = i * 23 + j + 300;
            float x = i * z, zz = j * z, rr = (float) Math.sqrt(x * x + zz * zz), u = s - Math.max(0, rr - near) * 2 - 0.5F * p.h(id, 2), life = 7 + 2.5F * p.h(id, 3);
            if (rr < 0.75F || rr > rm + 0.3F * p.h(id, 8) || p.h(id, 9) < 0.3F || u < 0 || u > life) continue;
            popBlock(p, v(ox + x, 0, zz), z, u, u / life, (0.3F + 0.55F * p.h(id, 1)) * big * (1.12F - rr / rm * 0.6F), id, v(x / rr, 0, zz / rr), big);
        }
    }

    /** 押し壁: 盾の前に光る板を並べた湾曲した壁が出て敵ごと押し、外側から剥がれて砕ける。 */
    private static void pressWall(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        float m = w.crit ? 1.4F : 1, z = 0.34F * m, x0 = -0.62F + 1.7F * m * (1 - exp(-s * 0.3F));
        boolean hot = s < 1;
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            int id = (i + 5) * 11 + j + 5;
            float rr = (float) Math.hypot(i / 3F, j / 3F), zz = (i + (j & 1) * 0.5F) * z, yy = 1.18F + j * z * 0.92F, br = 2 + 5.5F * (1 - rr) + 1.6F * p.h(id, 1), u = s - br, life = 9 + 7 * p.h(id, 2);
            if (rr > 1.12F || u > life || yy < 0.12F) continue;
            float sag = (zz * zz + (yy - 1.18F) * (yy - 1.18F)) * 0.42F / m, ya = (float) Math.atan(zz * 0.84F / m), pi = (float) Math.atan((yy - 1.18F) * 0.84F / m), f = 1;
            Vector3f c = v((u > 0 ? -0.62F + 1.7F * m * (1 - exp(-br * 0.3F)) : x0) - sag, yy, zz);
            Quaternionf q = rot(0, ya, pi);
            if (u > 0) {
                c = bounce(c, 0.05F + 0.08F * p.h(id, 3), 0.02F + 0.09F * p.h(id, 4), zz * 0.06F + (p.h(id, 5) - 0.5F) * 0.07F, u, 0.02F);
                q = rot(u * 0.3F * p.h(id, 6), ya + u * 0.25F, u * 0.35F * p.h(id, 7));
                f = 1 - pow(u / life, 1.6);
            }
            int light = mix(w.pale, WHITE, 0.6F), col = hot ? WHITE : u > 0 ? u < 2 ? w.pale : id % 2 == 0 ? w.mid : mix(w.mid, w.deep, 0.5F) : s < 2 ? light : id % 2 == 0 ? w.pale : rr > 0.8F ? w.mid : mix(w.pale, w.mid, 0.5F);
            float size = z * 0.93F * f * ez((s + 0.7F - rr * 0.5F) / 0.6F);
            p.box(c, 0.055F * m * f, size * 0.95F, size, q, col, false);
            if (u <= 1 && !hot) {
                p.bias += 0.05F;
                p.box(c, 0.07F * m, size * 0.52F, size * 0.52F, q, light, false);
                p.bias -= 0.05F;
            }
        }
        for (int i = 0; i < 16; i++) {
            float a = i * 2.4F, u = s - p.h(i, 41) * 2.5F, r = (0.3F + 0.9F * p.h(i, 42)) * m, x = 0.3F + u * 0.4F, y = 1.18F + sin(a) * r;
            if (u >= 0 && u < 5 && y > 0.1F) p.seg(v(x, y, cos(a) * r), v(x + 0.75F * (1 - u / 5), y, cos(a) * r), 0.03F, w.pale);
        }
        dust(p, s - 0.5F, 18, 0.9F);
    }

    // ================================================================== 短剣

    /** 縫い跡の傷: 締めの一撃(w.hold tick 後)まで残り、前の傷と糸でつながる。 */
    private static void stitchMark(Pen p, float s, BookShows.Show w, int i, Vector3f c, int dn) {
        float left = w.hold - s;
        if (left > 0) {
            Vector3f d = v(0, -0.55F * dn, -0.85F).normalize();
            boolean fresh = s < 1.3F;
            p.slit(c, d, cross(X, d), fresh ? 1.8F : 1.4F, fresh ? 8 : 4.4F, fresh ? WHITE : w.pale, fresh ? w.mid : w.deep, 0, 22);
            if (i > 0) p.seg(spot(i - 1), c, 0.022F, w.pale);
            pops(p, c, s, 6, 0.6F, w.pale, w.mid, i);
        } else burstFlower(p, -left, c, 0.62F, w, i);
    }

    private static void burstFlower(Pen p, float u, Vector3f c, float m, BookShows.Show w, int i) {
        wedges(p, u * 1.25F, 7, m, mix(w.pale, WHITE, 0.6F), w.mid, add(c, X, -0.12F));
        for (int j = 0; j < p.n(13); j++) {
            float life = 8 + 10 * p.h(i, j + 3), a = j / 13F * 6.283F + i, q = 1 - exp(-u * 0.32F), r = (0.5F + 0.75F * p.h(j, i + 9)) * q * m * 1.5F;
            if (u < 0 || u > life) continue;
            Vector3f z = v(c.x - 0.35F * p.h(j, i) * q, Math.max(0.03F, c.y + sin(a) * r - u * u * 0.0055F), c.z + cos(a) * r + sin(u * 0.5F + j) * 0.05F);
            p.box(z, 0.1F, 0.03F, 0.07F, rot(j + u * 0.35F, u * 0.3F + j, j), u < life * 0.3F ? w.pale : u < life * 0.7F ? w.mid : w.deep, false);
        }
    }

    /** 縫い跡の締め: 当たると同時に全部の傷が弾ける(傷は連撃の側が弾けさせる)。 */
    private static void stitch(Pen p, float s, BookShows.Show w) {
        gash(p, s, CUT, D1, 3.4F, 7, WHITE, w.mid);
        burstFlower(p, s, v(-0.38F, 1.1F, 0), w.crit ? 1.3F : 1, w, 9);
    }

    /** 牙: 上下から太い牙が閉じる。 */
    private static void fang(Pen p, float s, BookShows.Show w) {
        float m = w.crit ? 1.3F : 1;
        Vector3f c = v(-0.2F, 1.1F, 0);
        if (s >= 0 && s < 7) {
            float g = 0.95F * (1 - ez(s + 0.35F)), f = 1 - pow(cl((s - 2) / 5), 1.5);
            float[][] t = {{1, -0.36F, 1.15F}, {1, 0.36F, 1.15F}, {1, 0, 0.72F}, {-1, -0.2F, 0.98F}, {-1, 0.2F, 0.98F}, {-1, 0.55F, 0.6F}, {-1, -0.55F, 0.6F}};
            for (int i = 0; i < t.length; i++) {
                float l = t[i][2] * m, sg = t[i][0], wd = 0.2F * m * (0.6F + 0.4F * t[i][2]) * f;
                Vector3f b = add(c, Y, sg * (g + l * 0.72F + 0.12F), Z, t[i][1] * m, X, -0.05F * i), d = v(0.05F, -sg, -t[i][1] * 0.28F).normalize();
                p.kite(b, d, -l * 0.12F, l * 1.08F, wd * 1.45F, s < 0.7F ? w.pale : w.deep, Z, 0.13F);
                p.bias += 0.06F;
                p.kite(b, d, -l * 0.05F, l, wd, w.mid, Z, 0.13F);
                p.bias += 0.06F;
                p.kite(b, d, 0, l * 0.96F, wd * 0.6F, WHITE, Z, 0.13F);
                p.bias -= 0.12F;
            }
        }
        pops(p, c, s, w.crit ? 46 : 30, 1.5F * m, w.pale, w.deep, 77);
    }

    /** 影散らし: 元の所(w.from)と今の所で体が影のかけらに崩れ、交差した斬り筋が敵を貫く。 */
    private static void shade(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        if (w.from != null) smoke(p, add(w.from, Y, 0.95F), s + 1.5F, 34, 41);
        smoke(p, v(-w.dist, 0.95F, 0), s, 26, 51);
        if (s < 5.5F) for (Vector3f d : new Vector3f[]{D1, D2}) {
            float wd = 11 * pow(1 - s / 5.5F, 1.1);
            for (int i = -1; i <= 1; i += 2) p.slit(v(i * 0.42F, 1.1F, 0), d, cross(X, d), 4.1F, wd, s < 2 ? WHITE : w.pale, s < 1 ? w.pale : w.deep, 0, 42);
        }
        for (int j = 0; j < p.n(w.crit ? 50 : 30); j++) {
            float life = 8 + 9 * p.h(j, 71), q = 1 - exp(-s * 0.32F), a = j * 2.4F, f = 1 - s / life;
            if (f < 0) continue;
            p.box(v((p.h(j, 72) - 0.35F) * 1.8F * q, Math.max(0.04F, 1.1F + sin(a) * 1.2F * q * p.h(j, 73) - s * s * 0.005F), cos(a) * 1.3F * q), 0.22F * f, 0.06F * f + 0.01F, 0.13F * f, rot(a + s * 0.3F, s * 0.2F, a), j % 4 != 0 ? SOOT[j % 3] : w.pale, j % 4 != 0);
        }
    }

    private static void smoke(Pen p, Vector3f o, float u, int full, int sd) {
        for (int i = 0; i < p.n(full); i++) {
            float life = 7 + 8 * p.h(i, sd), a = i * 2.4F, q = 1 - exp(-u * 0.35F), z = (0.12F + 0.24F * p.h(i, sd + 1)) * (1 - u / life) + 0.01F;
            if (u < 0 || u > life) continue;
            p.box(v(o.x + cos(a) * 0.7F * q * p.h(i, sd + 2), Math.max(0.05F, o.y + (p.h(i, sd + 3) - 0.5F) * 1.6F + 0.05F * u), o.z + sin(a) * 0.7F * q * p.h(i, sd + 4)), z, z, z, rot(i, u * 0.15F + i, i), SOOT[i % 3], true);
        }
    }

    private static void drop(Pen p, Vector3f at, float u, int id, float sp, float up) {
        float life = 11 + 8 * p.h(id, 61), a = id * 2.4F;
        if (u < 0 || u > life) return;
        Vector3f q = bounce(at, -0.03F + cos(a) * sp * p.h(id, 62), up * (0.3F + p.h(id, 63)), sin(a) * sp, u, 0.021F);
        float z = (0.05F + 0.07F * p.h(id, 64)) * (1 - (u / life) * (u / life));
        if (q.y < 0.06F) p.box(v(q.x, 0.02F, q.z), z * 2.4F, 0.02F, z * 2.4F, null, POISON[2], false);
        else p.cube(q, z, POISON[id % 3 != 0 ? 1 : 2], id);
    }

    /** 毒しぶき: 体から毒の泡が一斉に膨らみ、次々に割れて滴が飛ぶ。 */
    private static void venom(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int n = p.n(w.crit ? 40 : 27);
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F, rr = 0.22F + 0.6F * p.h(i, 2), pop = 2.6F + 8 * pow(p.h(i, 3), 1.2), z = (0.3F + 0.62F * pow(p.h(i, 4), 1.6)) * (w.crit ? 1.15F : 1), u = s - pop;
            Vector3f b = v(cos(a) * rr - 0.1F, 0.35F + 1.55F * p.h(i, 1) + 0.028F * s, sin(a) * rr * 1.15F);
            if (u < 0) {
                float e = z * 22 / 24F * ez((s + 0.55F) / 0.9F) * (1 + 0.06F * sin(s * 1.4F + i)) * (u > -0.7F ? 1.25F : 1);
                p.face(BUBBLES[i % 3], 0, 1, 0, 1, b, e, e, 0);
                continue;
            }
            if (u < 1.6F) for (int j = 0; j < 7; j++) {
                float q = j / 7F * 6.283F + i, r = (0.16F + 0.16F * u) * z;
                Vector3f a0 = add(b, p.right, cos(q) * r, p.up, sin(q) * r);
                p.seg(a0, add(a0, p.right, cos(q) * 0.13F, p.up, sin(q) * 0.13F), 0.045F, u < 0.8F ? WHITE : POISON[1]);
            }
            for (int j = 0; j < 4; j++) drop(p, b, u, i * 5 + j + 200, 0.08F, 0.1F);
        }
        for (int i = 0; i < p.n(30); i++) drop(p, v(-0.2F, 1.1F, 0), s, i + 400, 0.17F, 0.17F);
        if (w.dist < 5) gash(p, s, CUT, D1, 3.4F, 8, WHITE, s < 1 ? POISON[1] : POISON[2]);
    }

    /** 細い斬り筋: いつも目の方を向く面で光り、sn tick で真ん中から切れて両端へ抜ける。 */
    private static void line(Pen p, float u, Vector3f c, Vector3f d, float l, float w0, float life, float sn, BookShows.Show w) {
        if (u < 0 || u > life) return;
        Vector3f f = new Vector3f(p.cam).sub(c).cross(d);
        if (f.lengthSquared() < 1.0E-4F) return;
        float q = u > sn ? (u - sn) / (life - sn) : 0;
        p.slit(c, d, f.normalize(), l, w0 * (u < 0.7F ? 1.35F : 1) * (1 - 0.6F * q), u < sn + 0.6F ? WHITE : w.pale, w.mid, ez(q), 28);
    }

    /** 千筋: 敵の周り(半径 w.len)の空間が、角度の違う細い筋で一度に埋まる。 */
    private static void thousand(Pen p, float s, BookShows.Show w) {
        int n = w.crit ? 26 : 16;
        float r = Math.max(1.35F, w.len);
        for (int i = 0; i < n; i++) {
            float st = i < 5 ? 0 : (i - 5) / (float) n * 2.6F, a = i * 2.4F, rr = i < 3 ? 0.1F : 0.25F + (r - 0.25F) * p.h(i, 3), th = p.h(i, 5) * 6.283F, l = i < 3 ? 4.4F : 2.5F + 1.8F * p.h(i, 7);
            Vector3f c = v(cos(a) * rr, 0.95F + 0.75F * (p.h(i, 4) - 0.35F), sin(a) * rr), d = v(cos(th), (p.h(i, 6) - 0.5F) * 1.5F, sin(th)).normalize();
            if (i == 0) d = v(0.15F, 0.62F, 0.8F).normalize();
            if (i == 1) d = v(-0.2F, -0.7F, 0.7F).normalize();
            if (i == 2) d = v(0.3F, 0.12F, 1).normalize();
            line(p, s - st, c, d, l, i < 3 ? 4.6F : 2.6F, 6.5F, 2.2F + 0.05F * i, w);
            for (int j = 0; j < p.n(4); j++) {
                float u = s - st - 2, life = 6 + 9 * p.h(i, j + 9);
                if (u < 0 || u > life) continue;
                Vector3f q = add(c, d, (p.h(i, j + 20) - 0.5F) * l * (0.6F + 0.4F * ez(u / 5)));
                q.y = Math.max(0.03F, q.y - u * u * 0.006F);
                p.cube(q, 0.055F * (1 - u / life) + 0.012F, u < life * 0.4F ? WHITE : w.pale, j + u * 0.3F);
            }
        }
    }

    // ================================================================== 槍・弓

    /** 芯抜き: 暗い芯を明るい縁で包んだ筋が背中へ抜け、背中側へ大きく噴き出す。 */
    private static void corePierce(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        float big = w.crit ? 1.4F : 1, y = 1.18F, l = Math.max(5, w.len), x0 = -Math.min(w.dist, 2.2F);
        int f = (int) s;
        if (f < TUBE_N) {
            Vector3f c = v(x0 + l / 2, y, 0);
            p.sprite(tex("tube", w.pal), 0, 1, f, TUBE_N, 0, 1, c, X, Y, l, 22 / 24F * big);
            p.sprite(tex("tube", w.pal), 0, 1, f, TUBE_N, 0, 1, c, X, Z, l, 22 / 24F * big);
        }
        for (int hx = 0; hx < (w.crit ? 2 : 1); hx++) for (int i = 0; i < 46; i++) {
            float t = i / 46F, a = s - t * 1.6F, r = (0.2F + 0.05F * a) * big, th = t * 15 - s * 0.35F + hx * 3.1416F;
            if (a >= 0 && a < 7 + 2 * t) p.cube(v(x0 + 0.3F + t * (l - 1), y + sin(th) * r, cos(th) * r), 0.075F * (1 - a / 10), a < 1.5F ? WHITE : a < 4 ? w.mid : w.deep, 0);
        }
        wedges(p, s, 8, 0.62F * big, WHITE, w.mid, v(-0.45F, y, 0));
        for (int i = 0; i < p.n(w.crit ? 58 : 40); i++) {
            float life = 7 + 11 * p.h(i, 12), u = s - 0.5F, a = i * 2.4F, sp = 0.12F + 0.5F * p.h(i, 11), r = (0.8F + 2.5F * p.h(i, 13)) * (1 - exp(-u * 0.33F)) * big;
            if (u < 0 || u > life) continue;
            Vector3f d = v(1, sin(a) * sp, cos(a) * sp).normalize(), q = add(v(0.2F, y - u * u * 0.0075F, 0), d, r);
            q.y = Math.max(0.03F, q.y);
            int col = u < life * 0.25F ? WHITE : u < life * 0.65F ? w.pale : w.mid;
            if (u < life * 0.5F) p.seg(add(q, d, -Math.min(r * 0.5F, 0.65F * (1 - u / life))), q, 0.05F, col);
            else p.cube(q, 0.07F, col, i + u * 0.2F);
        }
    }

    private static float cone(float x, float s) {
        return (x < 0 ? 0.1F + 0.06F * Math.max(0, x + 1.05F) : 0.18F + 0.3F * pow(x, 1.25)) * (1 + s * 0.02F);
    }

    /** らせん穿ち: ねじれた帯が敵を貫き、背中側でラッパのように開いて、手元の側からほどける。 */
    private static void drill(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int n = w.crit ? 5 : 3, m = 44;
        float y = 1.18F, x0 = -Math.min(w.dist, 3) + 0.3F, l = 3.35F - x0, hd = x0 + l * ez((s + 0.2F) / 1.3F), tl = x0 + (l + 0.2F) * pow(cl((s - 3) / 8), 1.3);
        for (int q = 0; q < n; q++) {
            Vector3f[] pr = null;
            for (int i = 0; i <= m; i++) {
                float x = x0 + l * i / m, th = x * 3.4F - s * 0.75F + q / (float) n * 6.283F, wd = 0.6F - 0.05F * x, hole = cl((s - 4) / 9 - (x - tl) * 0.12F);
                if (x > hd || x < tl) { pr = null; continue; }
                Vector3f[] o = new Vector3f[4];
                for (int j = 0; j < 4; j++) {
                    float f = new float[]{0, 0.3F, 0.7F, 1}[j], a = th + f * wd * 1.6F, r = cone(x, s) * (1 + 0.12F * f);
                    o[j] = v(x, y + sin(a) * r, cos(a) * r);
                }
                if (pr != null && p.h(i, q + 3) >= hole) for (int j = 0; j < 3; j++) p.quad(pr[j], o[j], o[j + 1], pr[j + 1], s < 1.3F ? (j == 2 ? w.pale : WHITE) : w.cols[j]);
                pr = o;
            }
        }
        if (s < 4) p.seg(v(Math.max(x0, tl), y, 0), v(hd + 0.2F, y, 0), 0.11F * (1 - s / 4), WHITE);
        wedges(p, s, 6, 0.32F, WHITE, w.pale, v(-0.42F, y, 0));
        for (int i = 0; i < p.n(34); i++) {
            float life = 7 + 9 * p.h(i, 12), u = s - 0.6F, a = i * 2.4F + u * 0.25F, x = 0.3F + (0.6F + 2.6F * p.h(i, 13)) * (1 - exp(-u * 0.3F)), r = cone(x, s) * (0.9F + 0.5F * p.h(i, 14));
            if (u >= 0 && u < life) p.cube(v(x, Math.max(0.03F, y + sin(a) * r - u * u * 0.004F), cos(a) * r), 0.075F * (1 - u / life) + 0.015F, u < life * 0.4F ? WHITE : w.pale, i + u * 0.3F);
        }
    }

    /** 束ね針: 細い針の束が体を貫いて背中側へ抜ける。 */
    private static void needles(Pen p, float s, BookShows.Show w) {
        int n = w.crit ? 20 : 11;
        for (int i = 0; i < n; i++) {
            float r = i == 0 ? 0 : 0.12F + 0.4F * (float) Math.sqrt(i / (float) n), a = i * 2.4F, u = s - p.h(i, 3) * 0.7F, vel = 0.55F + 0.35F * p.h(i, 4), hx = -0.35F + 3.2F * ez((u + 0.25F) / (3.5F / vel)) + u * 0.06F, sp = 1 + 0.55F * cl(hx / 3), l = (1.5F + 0.7F * p.h(i, 5)) * (1 - cl((u - 4) / 7) * 0.8F), f = 1 - cl((u - 5) / 6), c = 1.16F;
            if (u < -0.2F || f <= 0) continue;
            Vector3f tail = v(hx - l, c + sin(a) * r * mix(1, sp, 0.7F), cos(a) * r * mix(1, sp, 0.7F)), d = v(hx, c + sin(a) * r * sp, cos(a) * r * sp).sub(tail).normalize();
            p.seg(add(tail, d, -0.9F * f), tail, 0.018F, w.mid);
            p.kite(tail, d, 0, l, 0.06F * f + 0.008F, u < 1.4F ? mix(w.pale, WHITE, 0.6F) : w.pale, Y, 0.4F);
            p.bias += 0.03F;
            p.kite(tail, d, l * 0.45F, l * 1.02F, 0.035F * f + 0.004F, WHITE, Y, 0.4F);
            p.bias -= 0.03F;
            for (int j = 0; j < p.n(2); j++) {
                float b = u - 0.5F, life = 7 + 6 * p.h(i, j + 20);
                if (b < 0 || b > life) continue;
                p.cube(bounce(v(0.35F, c + sin(a) * r, cos(a) * r), 0.08F + 0.16F * p.h(i, j + 22), (p.h(i, j + 24) - 0.4F) * 0.15F, (p.h(i, j + 26) - 0.5F) * 0.16F, b, 0.014F), 0.06F * (1 - b / life) + 0.012F, b < 3 ? w.pale : w.mid, i + b * 0.3F);
            }
        }
        wedges(p, s, 8, 0.62F, WHITE, w.mid, v(-0.45F, 1.16F, 0));
    }

    /** 竜落とし: 翼の付いた光の槍が空から地面まで貫き、足元から岩が突き出す。 */
    private static void dive(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        float m = w.crit ? 1.35F : 1, l = 4.7F * m, cut = pow(cl((s - 1.6F) / 6.5F), 1.1), f = 1 - cl(s / 9) * 0.8F, wm = 0.3F * m * f;
        Vector3f d = v(0.5F, -1, 0).normalize(), tip = v(0.1F, 0.04F, 0), sd = cross(d, Z);
        boolean hot = s < 1;
        int rim = hot ? mix(w.pale, WHITE, 0.6F) : w.mid;
        if (cut < 1) {
            for (Vector3f ax : new Vector3f[]{Z, sd}) {
                Vector3f[] pr = null;
                for (int i = 0; i <= 26; i++) {
                    float t = i / 26F * (1 - cut), q = wm * (t < 0.13F ? t / 0.13F : 1 - pow((t - 0.13F) / 0.87F, 0.8)) + 0.004F;
                    Vector3f c = add(tip, d, -l * t);
                    Vector3f[] o = {add(c, ax, q * 1.5F), add(c, ax, q * 0.85F), add(c, ax, -q * 0.85F), add(c, ax, -q * 1.5F)};
                    if (pr != null) {
                        p.quad(pr[0], o[0], o[1], pr[1], rim);
                        p.quad(pr[1], o[1], o[2], pr[2], WHITE);
                        p.quad(pr[2], o[2], o[3], pr[3], rim);
                    }
                    pr = o;
                }
            }
            float[][] wing = {{0.2F, 1.05F}, {0.31F, 0.85F}, {0.42F, 0.62F}};
            for (int i = 0; i < 3; i++) {
                if (wing[i][0] > 1 - cut) continue;
                float g = ez((s + 0.5F - i * 0.15F) / 0.9F) * wing[i][1] * m;
                for (int sg = -1; sg <= 1; sg += 2) {
                    Vector3f e = add(add(tip, d, -l * wing[i][0]), Z, sg * wm * 0.5F), u = v(-d.x * (0.95F + 0.2F * i), -d.y * (0.95F + 0.2F * i), sg).normalize();
                    p.kite(e, u, 0, g, 0.13F * m * f, rim, sd, 0.25F);
                    p.bias += 0.04F;
                    p.kite(e, u, 0, g * 0.9F, 0.075F * m * f, WHITE, sd, 0.25F);
                    p.bias -= 0.04F;
                }
            }
        }
        int n = w.crit ? 11 : 7;
        for (int i = 0; i < n; i++) {
            float a = i / (float) n * 6.283F + 0.3F, r = 0.34F + 0.2F * p.h(i, 3), rl = (1.2F + 0.7F * p.h(i, 4)) * m;
            Vector3f u = v(cos(a) * 0.75F, 0.75F + 0.5F * p.h(i, 5), sin(a) * 0.75F).normalize(), o = v(tip.x + cos(a) * r, -0.32F, sin(a) * r);
            if (s < 7.5F) p.rock(o, u, rl * ez((s + 0.35F) / 0.9F), 0.22F * m, i);
            else for (int j = 0; j < p.n(8); j++) {
                int id = i * 9 + j;
                float b = s - 7.5F, life = 9 + 8 * p.h(id, 6);
                if (b > life) continue;
                p.cubeLit(bounce(add(o, u, rl * (0.35F + 0.65F * j / 8)), cos(a) * 0.06F + (p.h(id, 7) - 0.5F) * 0.06F, 0.03F + 0.06F * p.h(id, 8), sin(a) * 0.06F + (p.h(id, 9) - 0.5F) * 0.06F, b, 0.022F), (0.19F - 0.012F * j) * (1 - (b / life) * (b / life)), STONE[id % 3], id + b * 0.25F);
            }
        }
        for (int i = 0; i < p.n(34); i++) chip(p, v(tip.x, 0.1F, 0), s - 0.2F, i, 9 + 8 * p.h(i, 31), 0.2F, 0.17F, 0.09F, i % 3 != 0 ? w.pale : w.mid, false);
        for (int i = 0; i < p.n(26); i++) {
            float u = s - 0.3F, life = 10 + 7 * p.h(i, 51), a = i * 2.4F, q = 1 - exp(-u * 0.2F), z = (0.14F + 0.2F * p.h(i, 52)) * sin(Math.PI * cl(0.25F + 0.75F * u / life));
            if (u >= 0 && u < life) p.box(v(tip.x + cos(a) * (0.5F + 1.6F * q * p.h(i, 53)), 0.1F + 0.5F * p.h(i, 54) * q, sin(a) * (0.5F + 1.6F * q * p.h(i, 55))), z, z, z, rot(i, u * 0.05F, 0), DUST[i % 2], true);
        }
    }

    private static void arrow(Pen p, Vector3f tip, Vector3f d, float k, float tr, int pale) {
        Vector3f a = add(tip, d, -0.95F * k), e = cross(d, X), f = cross(d, e);
        p.seg(a, tip, 0.045F * k, 0x8A6038, true);
        p.seg(add(tip, d, -0.05F), add(tip, d, 0.12F * k), 0.08F * k, 0xCFD7E0, true);
        for (Vector3f u : new Vector3f[]{e, f}) p.litQuad(Pen.WHITE, add(a, u, 0.09F * k), add(a, d, 0.26F * k, u, 0.09F * k), add(a, d, 0.32F * k, u, -0.09F * k), add(a, d, 0.03F, u, -0.09F * k), Y, 0xF1ECE0, 0, 0, 1, 1);
        if (tr <= 0) return;
        Vector3f b = add(a, d, 0.2F), back = new Vector3f(d).negate();
        p.kite(b, back, 0, 2.1F * tr, 0.05F, pale, null, 0.12F);
        p.kite(b, back, 0, 1.4F * tr, 0.028F, WHITE, null, 0.12F);
    }

    /** 矢しぐれ: 最初の 1 束が敵に当たり、続けて一帯(半径 w.len)へ降って刺さる。 */
    private static void arrowRain(Pen p, float s, BookShows.Show w) {
        int n = p.n(w.crit ? 44 : 26);
        float r = Math.max(2.2F, w.len);
        Vector3f d = v(0.3F, -1, 0.05F).normalize();
        for (int i = 0; i < n; i++) {
            boolean first = i < 7;
            float st = first ? p.h(i, 1) * 0.5F : 1 + 8.5F * (i - 7) / Math.max(1, n - 7) + p.h(i, 1), a = i * 2.4F, rr = first ? 0.42F * (float) Math.sqrt(i / 7F) : 0.5F + (r - 0.5F) * (float) Math.sqrt(p.h(i, 2)), u = s - st;
            if (u < -2.6F) continue;
            boolean body = first && i < 4;
            Vector3f g = v(cos(a) * rr * (first ? 0.7F : 1), body ? 0.95F + 0.28F * i : 0.12F, sin(a) * rr), dd = v(d.x + (p.h(i, 3) - 0.5F) * 0.14F, d.y, d.z + (p.h(i, 4) - 0.5F) * 0.14F).normalize();
            if (u < 0) {
                arrow(p, add(g, dd, u * 2.2F), dd, 1, 1, w.pale);
                continue;
            }
            float fade = 22 - s + p.h(i, 6) * 4;
            Vector3f q = new Vector3f(dd).rotateZ(sin(u * 5) * 0.12F * exp(-u * 0.5F));
            if (body ? u < 6 : fade > 0) arrow(p, body ? g : add(g, q, 0.12F), q, body ? 1 : Math.min(1, fade / 3), 0.8F * (1 - u), w.pale);
            if (u < 1.8F) for (int j = 0; j < 6; j++) {
                float z = j / 6F * 6.283F + i, r0 = 0.05F + 0.13F * u;
                p.kite(g, v(cos(z), 0.55F, sin(z)).normalize(), r0, r0 + 0.34F * (1 - u / 2.2F), 0.035F, u < 0.8F ? WHITE : w.pale, null, 0.4F);
            }
            for (int j = 0; j < p.n(5); j++) chip(p, v(g.x, 0.06F, g.z), u, i * 5 + j, 8 + 5 * p.h(j, i), 0.1F, 0.12F, 0.075F, p.dirt[j % 2], true);
        }
        wedges(p, s, 7, 0.55F, WHITE, w.pale, v(-0.2F, 1.35F, 0));
    }

    // ================================================================== 魔法

    /** 色移り: 大きな花が 1 tick で咲き、明るい色が穴から溶けて濃い色へ。去り方は属性ごと。 */
    private static void bloom(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int[] e = EL[w.pal];
        int el = e[3], n = w.crit ? 8 : 6;
        float big = w.crit ? 1.35F : 1, bs = new float[]{1.15F, 1.1F, 0.84F, 0.92F, 1.1F}[el];
        Vector3f o = v(-0.1F, 1.15F, 0);
        if (el == 2) bolts(p, s, o, e, big);
        for (int q = 0; q < n && !(el == 2 && s > 2.4F && (int) (s * 1.3F) % 3 == 1); q++) {
            float u = s - (q > 0 ? 0.3F + q * 0.45F : 0), a = q * 2.1F + 0.5F + w.seed, r = q > 0 ? (0.5F + 0.3F * p.h(q, 8)) * big : 0;
            if (u < 0 || (int) u >= BLOOM_N) continue;
            Vector3f c = add(o, v(q > 0 ? -0.25F + 0.5F * p.h(q, 3) : -0.35F, sin(a) * r * 0.75F, cos(a) * r), 1);
            if (el == 4) c = mid(c, o, cl(u / 12));
            if (el == 3) c.z -= u * 0.04F;
            float z = (q > 0 ? 0.42F + 0.2F * p.h(q, 9) : 0.95F) * big * bs * 80 / 24F;
            p.face(tex("bloom", w.pal), (int) u, BLOOM_N, q % BLOOM_V, BLOOM_V, c, z, z, q * 1.3F * (el == 0 || el == 3 ? 0.15F : 1));
        }
        for (int i = 0; i < p.n(34); i++) {
            float life = 12 + 16 * p.h(i, 41), u = s - 1, a = i * 2.4F, q = 1 - exp(-u * 0.25F), t = u / life;
            if (u < 0 || t > 1) continue;
            int col = t < 0.3F ? e[0] : t < 0.65F ? e[1] : e[2];
            if (el == 0) p.cube(add(o, v(cos(a) * 0.8F * q * p.h(i, 42), (p.h(i, 43) - 0.5F) * 0.9F * q + u * 0.055F * (0.5F + p.h(i, 44)), sin(a) * 0.95F * q + sin(u * 0.35F + i) * 0.1F), 1), 0.08F * (1 - t) + 0.02F, col, i);
            else if (el == 4) {
                float k = pow(cl((s - 2 - 7 * p.h(i, 61)) / 7), 1.7), r = 1.7F * (1 - k) * big, b = a + k * 3.5F;
                if (k > 0 && k < 1) p.cube(add(o, v(cos(b) * r, (p.h(i, 62) - 0.5F) * 1.3F * (1 - k), sin(b) * r), 1), 0.09F * (1 - k * 0.5F), i % 3 != 0 ? e[1] : e[2], i + u);
            } else if (el == 1) {
                Vector3f c = bounce(v(o.x, 1.1F + 0.5F * (p.h(i, 53) - 0.5F), 0), cos(a) * 0.09F * p.h(i, 51), 0.05F + 0.1F * p.h(i, 52), sin(a) * 0.12F * p.h(i, 54), u, 0.021F);
                p.pyr(c, v(cos(a), 1.2F - u * 0.12F, sin(a)).normalize(), (0.2F + 0.25F * p.h(i, 55)) * (1 - t), 0.05F, e, i);
            } else p.cube(bounce(o, cos(a) * 0.12F * p.h(i, 42), 0.05F + 0.1F * p.h(i, 43), sin(a) * 0.14F, u, 0.016F), 0.07F * (1 - t) + 0.01F, col, i + u * 0.3F);
        }
        if (el == 3) for (int i = 0; i < 5; i++) {
            float u = s - 0.4F - i * 0.8F, q = u / 15, a = i * 1.7F + u * 0.3F;
            if (u >= 0 && q < 1) p.band(add(o, v(0, (i - 2) * 0.3F, -u * 0.07F), 1), X, Z, 0.8F + u * 0.05F, a, a + 2.2F, t -> 0.3F * (1 - q * 0.8F) * sin(Math.PI * t), e, 0.95F, q * 0.6F, 16);
        }
    }

    /** 雷の枝: 1.5 tick ごとに形を変える。 */
    private static void bolts(Pen p, float s, Vector3f o, int[] e, float big) {
        if (s > 13) return;
        int f = (int) (s / 1.5F), n = 7;
        for (int i = 0; i < 9; i++) {
            if (p.h(i, f) < 0.12F + s * 0.055F) continue;
            float a = i / 9F * 6.283F + p.h(f, i) * 1.2F, len = (1.1F + 1.1F * p.h(i, f + 7)) * big;
            Vector3f d = v(cos(a), (p.h(i, f + 3) - 0.38F) * 1.5F, sin(a)), c = o;
            for (int j = 1; j <= n; j++) {
                float w = 0.12F * (1 - j / (float) n * 0.75F) * (1 - s / 22);
                Vector3f q = add(o, d, j / (float) n * len).add((p.h(i + j, f) - 0.5F) * 0.42F, (p.h(i + j, f + 5) - 0.5F) * 0.42F, (p.h(i + j, f + 9) - 0.5F) * 0.42F);
                q.y = Math.max(0.04F, q.y);
                p.wire(c, q, w, e[1]);
                if (j == 3) p.wire(q, add(q, v(p.h(i, f + j) - 0.5F, p.h(i, f + j + 2) - 0.6F, p.h(i, f + j + 4) - 0.5F), 1.1F), w * 0.6F, e[1]);
                c = q;
            }
        }
    }

    private static int tone(int[] e, float t) {
        t = cl(t) * 3;
        return t < 1 ? mix(e[0], e[1], t) : t < 2 ? mix(e[1], e[2], t - 1) : mix(e[2], 0, (t - 2) * 0.5F);
    }

    /** ざらつき(見本の vn と同じ)。 */
    private static float noise(Pen p, float x, float y) {
        float i = (float) Math.floor(x), j = (float) Math.floor(y), a = sm(x - i), b = sm(y - j);
        return mix(mix(p.h(i, j), p.h(i + 1, j), a), mix(p.h(i, j + 1), p.h(i + 1, j + 1), a), b);
    }

    /** 砕け玉: 小さな立方体でできた球(半径 w.len に合わせる)が 1 tick で膨らみ、属性ごとに散る。 */
    private static void voxelBall(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int[] e = EL[w.pal];
        int el = e[3], n = Math.max(60, p.n(w.crit ? 260 : 170));
        float big = w.crit ? 1.35F : 1, r0 = 0.95F * big * ez((s + 0.35F) / 1.2F);
        Vector3f o = v(0, 1.12F, 0);
        if (el == 2) bolts(p, s, o, e, big);
        for (int i = 0; i < n; i++) {
            float yy = 1 - 2 * (i + 0.5F) / n, rr = (float) Math.sqrt(1 - yy * yy), a = i * 2.39996F, u = s - 1.7F - 1.2F * p.h(i, 2), life = (el == 2 ? 5 : 10) + 9 * p.h(i, 3), t = u / life;
            if (t > 1) continue;
            Vector3f d = v(cos(a) * rr, yy, sin(a) * rr);
            float lump = 0.62F + 0.66F * noise(p, d.x * 2.6F + 5, d.y * 2.6F + d.z * 2.1F + 5), z = 0.2F * big * (0.75F + 0.5F * p.h(i, 4)) * (float) Math.sqrt(170F / n * (w.crit ? 1.5F : 1)), ro = i;
            Vector3f c = add(o, d, r0 * lump);
            if (u > 0) {
                float q = 1 - exp(-u * 0.22F), x = c.x - o.x, zz = c.z;
                ro = i + u * 0.2F;
                switch (el) {
                    case 0 -> c = add(c, d, 0.35F * q, Y, u * 0.075F * (0.4F + p.h(i, 5)), X, sin(u * 0.5F + i) * 0.05F);
                    case 1 -> c = bounce(c, d.x * 0.07F, 0.05F + d.y * 0.05F, d.z * 0.09F, u, 0.024F);
                    case 2 -> c = add(c, d, 1.5F * q * p.h(i, 6), Y, (p.h(i, (int) s) - 0.5F) * 0.25F, Z, (p.h(i, (int) s + 9) - 0.5F) * 0.25F);
                    case 3 -> {
                        float t2 = u * 0.24F, g = 1 + 0.09F * u;
                        c = v(o.x + (x * cos(t2) - zz * sin(t2)) * g, c.y + u * 0.03F * d.y, (x * sin(t2) + zz * cos(t2)) * g - u * 0.05F);
                    }
                    default -> {
                        float f = 1 - pow(t, 1.3), t2 = (1 - f) * 3.2F;
                        c = v(o.x + (x * cos(t2) - zz * sin(t2)) * f, o.y + (c.y - o.y) * f, (x * sin(t2) + zz * cos(t2)) * f);
                    }
                }
                z *= 1 - pow(t, 1.5);
            }
            c.y = Math.max(z * 0.4F, c.y);
            float tn = noise(p, d.x * 3 + 9, d.y * 3 + d.z * 2 + 9);
            p.cube(c, z, s < 0.45F ? e[0] : tone(e, s / 9 * 1.1F + (tn - 0.5F) * 0.75F + (0.95F - lump) * 0.35F), ro * 0.7F);
        }
        if (s < 3) p.face(tex("orb", w.pal), 0, 1, 0, 1, o, 2.4F * big * (1 - s / 3), 2.4F * big * (1 - s / 3), 0);
    }

    /** 柱: 足元から属性の柱が立つ(火柱・氷の結晶・落雷・竜巻・闇の渦)。 */
    private static void pillar(Pen p, float s, BookShows.Show w) {
        if (s < 0) return;
        int[] e = EL[w.pal];
        int el = e[3];
        float m = w.crit ? 1.35F : 1;
        Vector3f rt = v(p.right.x, 0, p.right.z), to = v(p.cam.x, 0, p.cam.z);
        if (rt.lengthSquared() < 1.0E-4F) rt.set(0, 0, 1);
        if (to.lengthSquared() < 1.0E-4F) to.set(1, 0, 0);
        rt.normalize();
        to.normalize();
        if (el == 0 || el == 4) {
            float[][] c = {{0, 1, 0.32F}, {-0.5F, 0.62F, 0.5F}, {0.52F, 0.66F, 0.1F}};
            for (int i = 0; i < 3; i++) {
                float u = s - i * 0.5F, k = m * c[i][1];
                if (u >= 0 && (int) u < PILLAR_N) flame(p, w.pal, (int) u, i, add(new Vector3f(), rt, c[i][0] * m, to, c[i][2]), rt, k);
            }
            for (int i = 0; i < p.n(36); i++) {
                float life = 11 + 12 * p.h(i, 41), u = s - p.h(i, 40) * 5, q = u / life, a = i * 2.4F + u * (el == 4 ? 0.28F : 0.05F), r = el == 0 ? 0.35F + 0.65F * q * p.h(i, 42) : 1.5F * (1 - q) + 0.1F;
                if (u >= 0 && q < 1) p.cube(v(cos(a) * r, el == 0 ? 0.2F + u * 0.13F * (0.5F + p.h(i, 43)) : 0.2F + 2.4F * p.h(i, 43) * (1 - q * 0.5F), sin(a) * r), 0.09F * (1 - q) + 0.015F, q < 0.35F ? e[0] : q < 0.7F ? e[1] : e[2], i + u * 0.2F);
            }
        } else if (el == 1) {
            for (int i = 0; i < 9; i++) {
                float a = i * 2.4F, r = i > 0 ? 0.2F + 0.42F * p.h(i, 3) : 0, l = (i > 0 ? 1.0F + 1.1F * p.h(i, 4) : 2.5F) * m;
                spike(p, v(cos(a) * r * m, -0.1F, sin(a) * r * m), v(cos(a) * r * 0.75F, 1, sin(a) * r * 0.75F).normalize(), l, 0.24F * m, s, 12, i, e);
            }
        } else if (el == 2) {
            if (s < 9 && !(s > 2 && (int) (s * 1.2F) % 3 == 1)) {
                int f = (int) (s / 1.5F);
                Vector3f c = v((p.h(f, 1) - 0.5F) * 1.4F, 7, (p.h(f, 2) - 0.5F) * 1.4F);
                for (int j = 1; j <= 11; j++) {
                    float t = j / 11F, sp = 0.75F * (1 - t * 0.8F);
                    Vector3f q = v((p.h(j, f + 3) - 0.5F) * sp, 7 * (1 - t), (p.h(j, f + 5) - 0.5F) * sp);
                    p.wire(c, q, 0.25F * m * (1 - s / 13), e[1]);
                    if (j > 3 && p.h(j, f + 8) > 0.45F) p.wire(q, add(q, v(p.h(j, f) - 0.5F, -0.35F, p.h(j, f + 1) - 0.5F), 1.3F), 0.1F * m, e[1]);
                    c = q;
                }
                for (int i = 0; i < 7; i++) {
                    float a = i / 7F * 6.283F + f;
                    Vector3f g = v(0, 0.05F, 0);
                    for (int j = 1; j <= 3; j++) {
                        Vector3f q = v(cos(a) * 0.42F * j * m + (p.h(i, j + f) - 0.5F) * 0.3F, 0.05F + 0.08F * p.h(j, i), sin(a) * 0.42F * j * m + (p.h(j, i + f) - 0.5F) * 0.3F);
                        p.wire(g, q, 0.09F * (1 - j * 0.22F), e[1]);
                        g = q;
                    }
                }
            }
            wedges(p, s, 8, 0.8F * m, WHITE, e[1], v(-0.4F, 0.9F, 0));
            for (int i = 0; i < p.n(30); i++) chip(p, v(0, 0.3F, 0), s, i, 7 + 9 * p.h(i, 31), 0.17F, 0.2F, 0.07F, s < 3 ? WHITE : e[1], false);
        } else {
            float f = 1 - cl((s - 9) / 8), g = ez((s + 0.3F) / 1.8F);
            for (int i = 0; i < 9 && f > 0; i++) {
                float t = i / 8F, r = (0.28F + 0.85F * pow(t, 1.3)) * m, a = -s * (0.85F - 0.3F * t) + i * 1.9F, y = 0.12F + 2.9F * t * m, dx = sin(s * 0.3F + t * 3) * 0.12F * t, dz = cos(s * 0.27F + t * 3) * 0.12F * t;
                if (t > g) break;
                Vector3f[] pr = null;
                for (int j = 0; j <= 18; j++) {
                    float q = j / 18F, z = a + 4.2F * q, wd = 0.17F * m * f * sin(Math.PI * q);
                    Vector3f o = v(dx + cos(z) * r, y, dz + sin(z) * r);
                    Vector3f[] x = {add(o, Y, wd), add(o, Y, wd * 0.6F), add(o, Y, -wd * 0.1F), add(o, Y, -wd)};
                    if (pr != null && p.h(j, i) >= cl((s - 6) / 10)) for (int c = 0; c < 3; c++) p.quad(pr[c], x[c], x[c + 1], pr[c + 1], c == 0 ? WHITE : e[c], 0.92F);
                    pr = x;
                }
            }
            for (int i = 0; i < p.n(40); i++) {
                float life = 14 + 8 * p.h(i, 51), u = s - p.h(i, 52) * 4, y = 0.1F + u * 0.15F * (0.5F + p.h(i, 53)), r = (0.5F + 0.35F * y + 0.03F * u) * m, a = -u * 0.5F + i * 2.4F;
                if (u >= 0 && u < life) p.box(v(cos(a) * r, y, sin(a) * r), 0.06F, 0.15F * (1 - u / life) + 0.02F, 0.04F, rot(a, u * 0.3F, i), p.dirt[i % 2], true);
            }
        }
    }

    /** 火・闇の柱の絵を地面に立てる。 */
    private static void flame(Pen p, int pal, int frame, int variant, Vector3f base, Vector3f rt, float k) {
        p.sprite(tex("pillar", pal), frame, PILLAR_N, variant % PILLAR_V, PILLAR_V, 0, 1, add(base, Y, 92 / 48F * k), rt, Y, 56 / 24F * k, 92 / 24F * k);
    }

    /** 地面から突き出し、end tick で崩れる結晶。 */
    private static void spike(Pen p, Vector3f o, Vector3f d, float l, float wd, float u, float end, int id, int[] e) {
        if (u < 0) return;
        if (u < end) {
            p.pyr(o, d, l * ez((u + 0.4F) / 0.9F), wd, u < 0.9F ? new int[]{WHITE, WHITE, e[0]} : new int[]{e[0], e[1], e[2]}, id);
            return;
        }
        boolean dark = e[3] == 4;
        for (int j = 0; j < p.n(6); j++) {
            float b = u - end, life = 7 + 7 * p.h(id, j + 4);
            if (b > life) continue;
            Vector3f c = add(o, d, l * (0.1F + 0.85F * j / 6));
            p.cube(dark ? add(c, Y, b * 0.05F) : bounce(c, (p.h(id, j + 7) - 0.5F) * 0.12F, 0.05F * p.h(id, j + 8), (p.h(id, j + 9) - 0.5F) * 0.12F, b, 0.022F), (0.18F - 0.015F * j) * (1 - b / life), e[j % 2 + (dark ? 1 : 0)], id + b * 0.25F);
        }
    }

    /** 光線: 使った人の所(w.from)から原点を貫いて w.len 先まで。属性ごとに周りの形が違う。 */
    private static void beam(Pen p, float s, BookShows.Show w) {
        if (s < 0 || s >= BEAM_N || w.from == null) return;
        int[] e = EL[w.pal];
        int el = e[3], f = (int) s;
        float m = w.wide, l = w.len, hd = ez((s + 0.5F) / 0.9F), th = cl((s - 7) / 5), on = 1 - th, r = 0.3F * m * (1 - th * 0.7F);
        Vector3f a = w.from, d = new Vector3f(a).negate();
        if (d.lengthSquared() < 1.0E-4F) return;
        d.normalize();
        Vector3f side = cross(d, Math.abs(d.y) > 0.95F ? X : Y), up = cross(side, d);
        int parts = Math.max(1, (int) Math.ceil(l / 6.2F));
        for (int i = 0; i < parts; i++) {
            float t0 = i / (float) parts, t1 = Math.min((i + 1) / (float) parts, hd);
            if (t1 <= t0) break;
            float cut = (t1 - t0) * parts;
            Vector3f c = add(a, d, l * (t0 + t1) / 2);
            p.sprite(tex("beam", w.pal), 0, 1, f, BEAM_N, 0, cut, c, d, up, l * (t1 - t0), 34 / 24F * m);
            p.sprite(tex("beam", w.pal), 0, 1, f, BEAM_N, 0, cut, c, d, side, l * (t1 - t0), 34 / 24F * m);
        }
        if (el == 3 && on > 0.05F) for (int q = 0; q < 3; q++) {
            Vector3f[] pr = null;
            for (int i = 0; i <= 50; i++) {
                float x = l * hd * i / 50, an = x * 2.6F - s * 1.1F + q * 2.094F, rr = r * 1.4F;
                Vector3f[] o = new Vector3f[3];
                for (int j = 0; j < 3; j++) o[j] = add(a, d, x + j * 0.07F, up, sin(an + j * 0.4F) * rr, side, cos(an + j * 0.4F) * rr);
                if (pr != null && p.h(i, q) > th) for (int j = 0; j < 2; j++) p.quad(pr[j], o[j], o[j + 1], pr[j + 1], j == 0 ? WHITE : e[1]);
                pr = o;
            }
        }
        if (el == 2 && on > 0) for (int q = 0; q < 4; q++) {
            int g = (int) (s / 1.2F) + q * 7;
            Vector3f pr = null;
            for (int i = 0; i <= 13; i++) {
                Vector3f o = add(a, d, l * hd * i / 13, up, (p.h(i, g) - 0.5F) * 1.05F * m, side, (p.h(i, g + 3) - 0.5F) * 1.05F * m);
                if (pr != null && p.h(i, g + 5) > 0.2F) p.wire(pr, o, 0.055F * on + 0.01F, e[1]);
                pr = o;
            }
        }
        if (el == 1) for (int i = 0; i < 22; i++) {
            float x = l * (i + 0.5F) / 22, u = s - x * 0.12F - 0.2F, an = i * 2.4F, len = (0.32F + 0.3F * p.h(i, 3)) * ez(u / 1.4F) * (1 - cl((s - 9) / 4)) * m;
            if (u < 0) continue;
            Vector3f q = add(new Vector3f(d).mul(0.55F), up, sin(an), side, cos(an)).normalize();
            p.pyr(add(a, d, x, q, r * 0.7F), q, len, 0.07F, e, i);
        }
        for (int i = 0; i < p.n(60); i++) {
            float t = 7 + 5 * p.h(i, 11), ph = (s + p.h(i, 12) * t) % t, st = s - ph, an = i * 2.4F, rr = r * (0.9F + 0.13F * ph) + (el == 4 ? 0.7F * (1 - ph / t) : 0);
            if (st > 8 || s < 0.5F) continue;
            p.cube(add(a, d, l * p.h(i, 13 + (int) st) + ph * 0.09F, up, sin(an) * rr, side, cos(an) * rr).add(0, el == 0 ? ph * 0.05F : el == 1 ? -ph * 0.05F : 0, 0), 0.085F * (1 - ph / t) + 0.012F, ph < 2 ? e[0] : ph < 5 ? e[1] : e[2], i + s * 0.2F);
        }
        if (s < 9 && w.crit) wedgesAt(p, s, e, m, new Vector3f(), d, up, side);
        float o = (s < 1 ? 1.1F : 0.8F + 0.1F * sin(s * 3)) * on * 0.85F * m;
        if (o > 0) p.face(tex("orb", w.pal), 0, 1, 0, 1, a, o, o, 0);
    }

    /** 光線が当たり続ける所の星(1 tick ごとに形が変わる)。 */
    private static void wedgesAt(Pen p, float s, int[] e, float m, Vector3f at, Vector3f d, Vector3f up, Vector3f side) {
        for (int i = 0; i < 9; i++) {
            float an = i * 0.698F + (int) s * 0.5F, l = (0.45F + 0.5F * p.h(i, (int) s)) * m * (1 - s / 10);
            Vector3f q = add(new Vector3f(d).mul(-0.45F), up, sin(an), side, cos(an)).normalize();
            p.kite(add(at, d, -0.36F), q, 0.1F, l, 0.075F * m, e[1], null, 0.4F);
            p.bias += 0.04F;
            p.kite(add(at, d, -0.36F), q, 0.08F, l * 0.8F, 0.04F * m, WHITE, null, 0.4F);
            p.bias -= 0.04F;
        }
    }

    /** 地走り: 足元から相手へ属性の棘が順に突き出し、相手の真下で一番大きい。 */
    private static void runner(Pen p, float s, BookShows.Show w) {
        int[] e = EL[w.pal];
        int el = e[3];
        float m = w.crit ? 1.35F : 1, x0 = -w.dist + 0.8F;
        int na = Math.max(3, Math.min(12, Math.round(-x0 / 0.5F))), n = na + 1 + 4;
        for (int i = 0; i < n; i++) {
            boolean main = i == na;
            float x = i <= na ? x0 * (1 - i / (float) na) : 0.62F * (i - na), st = i <= na ? -4 + 4 * i / (float) na : (i - na) * 0.7F, u = s - st, end = 13 - st * 0.3F + (main ? 2 : 0), big = (main ? 2.0F : i < na ? 0.55F + 0.6F * i / na : 0.95F - 0.16F * (i - na)) * m, bz = main ? 0 : (i % 2 == 0 ? -1 : 1) * 0.12F, sq = pow(big, 0.7);
            if (u < 0) continue;
            switch (el) {
                case 1, 4 -> {
                    for (int j = 0; j < (main ? 7 : 4); j++) {
                        int id = i * 9 + j;
                        float a = j * 2.4F + i, r = j > 0 ? (0.13F + 0.2F * p.h(id, 1)) * sq : 0;
                        Vector3f d = v(cos(a) * r * 1.1F + (el == 4 ? -0.35F * (1 - j * 0.1F) : 0.18F), 1, sin(a) * r * 1.5F).normalize();
                        spike(p, v(x + cos(a) * r, -0.06F, bz + sin(a) * r), d, (j > 0 ? 0.55F + 0.35F * p.h(id, 2) : 1) * big * 1.05F, (0.1F + 0.05F * p.h(id, 3)) * sq, u, end - st, id, e);
                    }
                }
                case 0 -> {
                    float t = u * (main ? 1 : 1.25F);
                    Vector3f rt = v(p.right.x, 0, p.right.z);
                    if (rt.lengthSquared() < 1.0E-4F) rt.set(0, 0, 1);
                    if ((int) t < PILLAR_N) flame(p, w.pal, (int) t, i, v(x, 0, bz), rt.normalize(), big * 0.44F);
                }
                case 2 -> {
                    int f = (int) ((s + 4) / 1.2F);
                    if (u < 8 && p.h(i, f) > 0.1F + u * 0.08F) for (int j = 0; j < (main ? 6 : 3); j++) {
                        float a = j / (main ? 6F : 3F) * 6.283F + p.h(i, f) * 3, l = big * (0.7F + 0.5F * p.h(j, f)), bb = pow(big, 0.6);
                        Vector3f c = v(x, 0.04F, bz);
                        for (int q = 1; q <= 5; q++) {
                            Vector3f o = v(x + cos(a) * 0.11F * q * bb + (p.h(q, f + j) - 0.5F) * 0.24F, 0.04F + l * q / 5, bz + sin(a) * 0.11F * q * bb + (p.h(q, f + j + 4) - 0.5F) * 0.24F);
                            p.wire(c, o, 0.11F * (1 - q * 0.13F) * (1 - u / 10) * (main ? 1.5F : 1), e[1]);
                            c = o;
                        }
                    }
                }
                default -> {
                    float f = 1 - pow(cl(u / 11), 1.4), r = 0.62F * Math.min(big, 1.45F * m) * ez(u + 0.4F) * 1.6F, wd = 0.36F * pow(big, 0.8) * f, uu = u;
                    if (u < 11) for (int sg = -1; sg <= 1; sg++) p.band(v(x - 0.1F, main ? -0.1F : 0.02F, bz + sg * (main ? 0.16F : 0.1F)), v(0.45F, 1, sg * 0.35F).normalize(), v(1, -0.2F, 0).normalize(), r, -0.75F, 0.95F, t -> wd * sin(Math.PI * t), uu < 0.8F ? new int[]{WHITE, WHITE, e[0]} : new int[]{WHITE, e[1], e[2]}, 0.95F, cl((u - 5) / 7), 14);
                }
            }
            for (int j = 0; j < p.n(3); j++) chip(p, v(x, 0.06F, bz), u, i * 6 + j, 8 + 6 * p.h(i, j), 0.09F, 0.11F + 0.04F * big, 0.085F, p.dirt[j % 2], true);
        }
    }
}
