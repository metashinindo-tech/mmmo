package com.mmmo.client.fx.book;

import com.mmmo.client.fx.book.Ember.Cut;
import org.joml.Vector3f;

import static com.mmmo.client.fx.book.Pen.X;
import static com.mmmo.client.fx.book.Pen.Y;
import static com.mmmo.client.fx.book.Pen.Z;
import static com.mmmo.client.fx.book.Pen.add;
import static com.mmmo.client.fx.book.Pen.cl;
import static com.mmmo.client.fx.book.Pen.cos;
import static com.mmmo.client.fx.book.Pen.cross;
import static com.mmmo.client.fx.book.Pen.exp;
import static com.mmmo.client.fx.book.Pen.ez;
import static com.mmmo.client.fx.book.Pen.mix;
import static com.mmmo.client.fx.book.Pen.sin;
import static com.mmmo.client.fx.book.Pen.v;

/**
 * 28 案の描き直し(依頼者の指示 2026-12-26「動画のように」)。案の名前・スキルの割り当て・出る場所と時刻は BookFx・BookShows のまま、絵だけを Ember の部品に替えた。
 * 剣の弧は、使った人を中心に振り抜く。s = 当たってからの tick。座標は相手の前の足元が原点、使った人は x = -dist(Pen)。
 */
final class EmberArts {

    /** 体の真ん中(当たりの星と火花の出どころ)。 */
    private static final Vector3f BODY = new Vector3f(-0.45F, 1.12F, 0);
    private static final float TAU = 6.2831853F;

    private EmberArts() {}

    static void draw(Pen p, float s, BookShows.Show w) {
        if (w.mini >= 0) {
            mini(p, s, w);
            return;
        }
        switch (w.art) {
            case SHARD_ARC -> {
                swing(p, s, w, Cut.HEAVY, 0.55F, 1, 1.15F, 70);
                if (w.crit) swing(p, s - 0.3F, w, Cut.HEAVY, -0.6F, -1, 1.1F, 50);
                struck(p, s, w, w.crit ? 1.7F : 1.25F, 34);
                dust(p, s, w, 10, 0.8F);
            }
            case SPARK_CUT -> {
                swing(p, s, w, Cut.CUT0, 0.3F, 1, 1.35F, 80);
                struck(p, s, w, w.crit ? 1.6F : 1.3F, 70);
            }
            case LAYER_CUT -> {
                float[] tilt = {0.62F, -0.62F, 0.05F, 1.15F, -1.1F, 0.3F};
                int n = w.crit ? 6 : 3;
                for (int i = 0; i < n; i++) swing(p, s - i * 0.35F, w, i % 2 == 0 ? Cut.CUT0 : Cut.CUT1, tilt[i], i % 2 == 0 ? 1 : -1, 1.05F, 22);
                struck(p, s, w, w.crit ? 1.6F : 1.2F, 30);
            }
            case WIND_CUT -> windCut(p, s, w);
            case CRESCENT -> {
                rise(p, s, w, Cut.HEAVY, 0.22F, 1.2F, 60);
                if (w.crit) rise(p, s - 0.4F, w, Cut.CUT1, -0.35F, 1.2F, 30);
                struck(p, s, w, w.crit ? 1.6F : 1.25F, 26);
                dust(p, s, w, 10, 0.9F);
            }
            case SPLASH_CUT -> {
                swing(p, s, w, Cut.HEAVY, 0.15F, 1, 1.25F, 60);
                swing(p, s - 0.3F, w, Cut.CUT1, -0.45F, -1, 1.2F, 30);
                struck(p, s, w, 1.6F, 60);
                dust(p, s, w, 12, 1F);
            }
            case LAP_CUT -> lap(p, s, w);
            case FLY_CUT -> flyCut(p, s, w);
            case ROCK_MARK -> {
                BookArts.rockMark(p, s, w);
                blow(p, s, w, w.crit ? 1.7F : 1.35F, 50);
            }
            case GROUND_POP -> {
                BookArts.groundPop(p, s, w);
                for (int i = 0; i < 3; i++) {
                    float x = w.len * (0.15F + 0.32F * i), u = s - i * 1.6F;
                    Ember.ring(p, u, v(x, 0.02F * i, 0), 2.6F, w.pal);
                    Ember.sparks(p, u, 16, v(x, 0.2F, 0), Y, 0.16F, 0.7F, w.pal, 30 + i * 9);
                    Ember.dustRing(p, u, 6, v(x, 0, 0), 0.4F, 1.5F, 0.9F, 60 + i * 7);
                }
            }
            case WEDGE_BURST -> {
                blow(p, s, w, w.crit ? 1.9F : 1.5F, 60);
                rays(p, s, BODY, w.crit ? 11 : 8, 1.9F, 0.9F, w.pal, 5);
            }
            case GROUND_WAVE -> {
                BookArts.groundWave(p, s, w);
                Vector3f c = v(-w.dist, 0, 0);
                Ember.ring(p, s, c, w.len * 2.1F, w.pal);
                if (w.crit) Ember.ring(p, s - 2, add(c, Y, 0.02F), w.len * 1.5F, w.pal);
                Ember.dustRing(p, s, 26, c, 0.6F, w.len, 1.25F, 11);
                for (int i = 0; i < 3; i++) Ember.sparks(p, s - i, 26, add(c, Y, 0.25F), Y, 0.2F, 1.1F, w.pal, 70 + i * 13);
            }
            case PRESS_WALL -> {
                BookArts.pressWall(p, s, w);
                Ember.hit(p, s, BODY, 2.6F, w.pal, 0.4F);
                Ember.sparks(p, s, 60, v(-0.4F, 1.1F, 0), X, 0.24F, 0.9F, w.pal, 3);
                Ember.dustRing(p, s, 12, v(-0.2F, 0, 0), 0.5F, 2.2F, 1.1F, 21);
            }
            case STITCH -> {
                for (int i = 0; i < 4; i++) swing(p, s - i * 0.25F, w, i % 2 == 0 ? Cut.CUT0 : Cut.CUT1, i % 2 == 0 ? 0.7F - i * 0.2F : -0.8F + i * 0.2F, i % 2 == 0 ? 1 : -1, 0.8F, 14);
                struck(p, s, w, 1.5F, 44);
            }
            case FANG -> {
                fang(p, s, BODY, 1.15F, w.pal, w.crit);
                struck(p, s - 0.4F, w, w.crit ? 1.6F : 1.3F, 40);
            }
            case SHADE -> {
                if (w.from != null) BookArts.smoke(p, w.from, s, 20, 5);
                BookArts.smoke(p, v(-w.dist, 0, 0), s, 12, 9);
                swing(p, s, w, Cut.CUT0, 0.6F, 1, 1.15F, 26);
                swing(p, s - 0.35F, w, Cut.CUT1, -0.6F, -1, 1.15F, 26);
                struck(p, s, w, 1.25F, 30);
            }
            case VENOM -> {
                swing(p, s, w, Cut.CUT0, 0.45F, 1, 1.1F, 24);
                BookArts.venom(p, s, w);
                struck(p, s, w, 1.2F, 30);
            }
            case THOUSAND -> thousand(p, s, w);
            case CORE_PIERCE -> pierce(p, s, w, Cut.HEAVY, w.crit ? 1.35F : 1F);
            case DRILL -> drill(p, s, w);
            case NEEDLES -> needles(p, s, w);
            case DIVE -> dive(p, s, w);
            case ARROW_RAIN -> arrowRain(p, s, w);
            case BLOOM -> bloom(p, s, w);
            case VOXEL_BALL -> ball(p, s, w);
            case PILLAR -> pillar(p, s, w);
            case BEAM -> beam(p, s, w);
            case RUNNER -> {
                BookArts.runner(p, s, w);
                for (int i = 0; i < 4; i++) {
                    float x = mix(-w.dist * 0.8F, w.len * 0.3F, i / 3F), u = s + 3 - i;
                    Ember.sparks(p, u, 14, v(x, 0.25F, 0), Y, 0.15F, 0.8F, w.pal, 40 + i * 11);
                    Ember.dustRing(p, u, 5, v(x, 0, 0), 0.2F, 1.1F, 0.85F, 80 + i * 5);
                }
                Ember.ring(p, s, v(0, 0, 0), 3.2F, w.pal);
                Ember.hit(p, s, v(-0.3F, 0.8F, 0), 1.9F, w.pal, 0.3F);
            }
        }
    }

    // ---- 部品

    private static Vector3f hands(BookShows.Show w) {
        return v(-w.dist, mix(1.2F, 1.2F / w.k, 0.6F), 0);
    }

    private static float reach(BookShows.Show w) {
        return Math.max(2.1F, w.dist + 0.35F);
    }

    /** 横から斜めの振り。tilt = 面の傾き(0 = 水平)、dir = 振る向き。t = 0 が当たり。 */
    private static void swing(Pen p, float t, BookShows.Show w, Cut k, float tilt, int dir, float size, int sparks) {
        if (t < 0) return;
        Vector3f c = hands(w), ey = v(0, sin(tilt) * dir, cos(tilt) * dir);
        float r = reach(w);
        c.y += 0.12F * sin(tilt * 3);
        Ember.arc(p, k, t + 0.35F, c, X, ey, r, -1.3F, 1.3F, size, w.pal);
        if (sparks > 0) Ember.arcSparks(p, t, sparks, c, X, ey, r, -1.0F, 1.35F, 1.3F, 0.17F, w.pal, 7 + Math.round(tilt * 10) * dir);
    }

    /** 下から上への振り。lean = 横への傾き。 */
    private static void rise(Pen p, float t, BookShows.Show w, Cut k, float lean, float size, int sparks) {
        if (t < 0) return;
        Vector3f c = hands(w), ey = v(0, cos(lean), sin(lean));
        float r = reach(w);
        Ember.arc(p, k, t + 0.35F, c, X, ey, r, -0.75F, 1.75F, size, w.pal);
        Ember.arcSparks(p, t, sparks, c, X, ey, r, -0.6F, 1.7F, 1.4F, 0.18F, w.pal, 17);
    }

    /** 当たり: 星と、奥へ噴く火花。 */
    private static void struck(Pen p, float s, BookShows.Show w, float big, int sparks) {
        if (s < 0) return;
        Ember.hit(p, s, BODY, 2.1F * big, w.pal, p.h(3, 5) * 1.5F);
        Ember.sparks(p, s, sparks, BODY, X, 0.15F * big, 0.85F, w.pal, 23);
    }

    /** 重い打撃: 大きな星、立った輪、奥へ押し出される火花と土けむり。 */
    private static void blow(Pen p, float s, BookShows.Show w, float big, int sparks) {
        if (s < 0) return;
        Ember.hit(p, s, BODY, 2.4F * big, w.pal, p.h(3, 5) * 1.5F);
        upright(p, s, add(BODY, X, 0.25F), 3.0F * big, w.pal);
        Ember.sparks(p, s, sparks, BODY, X, 0.2F * big, 1F, w.pal, 23);
        Ember.dustRing(p, s, 14, v(0, 0, 0), 0.4F, 2.0F * big, 1.15F, 33);
    }

    /** 立った輪(打った向きに垂直)。 */
    private static void upright(Pen p, float t, Vector3f c, float size, int pal) {
        Ember.face(p, t, c, Z, Y, size, pal);
    }

    private static void dust(Pen p, float s, BookShows.Show w, int n, float size) {
        Ember.dustArc(p, s, n, hands(w), X, Z, reach(w), -1.2F, 1.2F, 1.5F, size, 41);
    }

    /** 放射状の筋。 */
    private static void rays(Pen p, float s, Vector3f c, int n, float len, float size, int pal, int sd) {
        for (int i = 0; i < n; i++) {
            float a = (i + 0.4F * p.h(i, sd)) / n * TAU, l = len * (0.6F + 0.6F * p.h(i, sd + 1));
            Vector3f d = v(0.35F - 0.5F * p.h(i, sd + 2), sin(a), cos(a)).normalize(), b = add(c, d, l);
            if (b.y < 0.05F) b.y = 0.05F;
            Ember.line(p, Cut.LINE, s, add(c, d, 0.25F), b, null, size, pal);
        }
    }

    /** 連撃の途中の当たり: 角度を変えた細い振りと、小さな星。 */
    private static void mini(Pen p, float s, BookShows.Show w) {
        if (w.mini >= BookShows.IMPACT) {
            impact(p, s, w, (w.mini - BookShows.IMPACT) % 10, w.mini >= BookShows.IMPACT + 10);
            return;
        }
        int i = w.mini, dir = i % 2 == 0 ? 1 : -1;
        Vector3f c = add(BODY, Y, (p.h(i, 3) - 0.5F) * 0.5F, Z, (p.h(i, 4) - 0.5F) * 0.4F);
        switch (w.art) {
            case THOUSAND, CORE_PIERCE, DRILL, NEEDLES -> {
                Vector3f d = v(0.5F, 0.6F * -dir + (p.h(i, 5) - 0.5F) * 0.6F, -0.8F * dir).normalize();
                if (w.art != com.mmmo.skill.fx.BookFx.Art.THOUSAND) d = v(1, (p.h(i, 5) - 0.5F) * 0.3F, (p.h(i, 6) - 0.5F) * 0.3F).normalize();
                Ember.line(p, Cut.LINE, s, add(c, d, -1.5F), add(c, d, 1.6F), null, 1, w.pal);
            }
            case FANG -> fang(p, s, c, 0.8F, w.pal, false);
            default -> swing(p, s, w, dir > 0 ? Cut.CUT0 : Cut.CUT1, dir * (0.25F + 0.55F * p.h(i, 9)), dir, 0.75F, 10);
        }
        if (w.art == com.mmmo.skill.fx.BookFx.Art.SHADE) BookArts.smoke(p, v(-0.2F, 0, 0), s, 5, i + 3);
        Ember.hit(p, s, c, 1.35F, w.pal, i * 1.1F);
        Ember.sparks(p, s, 12, c, X, 0.13F, 0.9F, w.pal, 50 + i * 7);
    }

    /** 当たりだけ(BookShows.impact)。段階で大きさと数を変える。 */
    private static void impact(Pen p, float s, BookShows.Show w, int grade, boolean blade) {
        float m = grade == 0 ? 0.8F : grade == 1 ? 1.15F : 1.6F, a = p.h(7, 3) * TAU;
        Ember.hit(p, s, BODY, 1.9F * m, w.pal, a);
        if (blade) {
            Vector3f d = v(0.1F, sin(a), cos(a)).normalize();
            Vector3f from = add(BODY, d, -1.15F * m), to = add(BODY, d, 1.25F * m);
            Ember.line(p, grade == 0 ? Cut.LINE : Cut.CUT0, s + 0.3F, from, to, null, 0.9F * m, w.pal);
        }
        if (grade > 0) Ember.face(p, s, BODY, Z, Y, 2.1F * m, w.pal);
        Ember.sparks(p, s, grade == 0 ? 12 : grade == 1 ? 24 : 42, BODY, X, 0.15F * m, 0.95F, w.pal, 23);
    }

    // ---- 剣と短剣

    private static void windCut(Pen p, float s, BookShows.Show w) {
        swing(p, s, w, Cut.CUT0, 0.18F, 1, 1.2F, 24);
        if (w.crit) swing(p, s - 0.35F, w, Cut.CUT1, -0.5F, -1, 1.15F, 20);
        for (int i = 0; i < 6; i++) {                                     // 体を抜けて奥へ流れる風の筋
            float y = 0.35F + 1.5F * p.h(i, 2), z = (p.h(i, 3) - 0.5F) * 1.7F, l = 2.6F + 2.2F * p.h(i, 4);
            Vector3f a = v(-1.2F, y, z * 0.6F), b = v(l, y + (p.h(i, 5) - 0.3F) * 0.5F, z * 1.25F);
            Ember.line(p, Cut.LINE, s - i * 0.25F, a, b, null, 0.85F, w.pal);
        }
        struck(p, s, w, 1.2F, 30);
        Ember.sparks(p, s, 30, v(0.2F, 0.5F, 0), X, 0.26F, 0.4F, w.pal, 61);
        dust(p, s, w, 9, 0.85F);
    }

    /** 自分を囲む一周。頭が当たりの瞬間に相手の前を通る。 */
    private static void lap(Pen p, float s, BookShows.Show w) {
        float t = s + 2.2F, r = reach(w) + 0.25F, a0 = -0.67F * TAU;
        Vector3f c = hands(w), ey = v(0, 0.10F, 1).normalize();
        c.y -= 0.15F;
        Ember.arc(p, Cut.LAP, t, c, X, ey, r, a0, a0 + TAU * 0.98F, 1.25F, w.pal);
        Ember.arcSparks(p, t, 90, c, X, ey, r, a0, a0 + TAU, 3.4F, 0.16F, w.pal, 3);
        Vector3f low = v(c.x, 0.55F, c.z), ey2 = v(0, -0.08F, 1).normalize();
        Ember.arc(p, Cut.LAP, t - 0.9F, low, X, ey2, r * 0.72F, a0, a0 + TAU * 0.98F, w.crit ? 0.8F : 0.4F, w.pal);
        Ember.dustArc(p, t, 20, c, X, Z, r, a0, a0 + TAU, 3.4F, 0.95F, 13);
        if (s >= 0) Ember.ring(p, s, v(-w.dist, 0, 0), r * 1.5F, w.pal);
        struck(p, s, w, 1.2F, 26);
    }

    /** 飛ぶ斬撃。白いまま進み、行き着いた所で冷めて崩れる。 */
    private static void flyCut(Pen p, float s, BookShows.Show w) {
        float fly = Math.max(3, (w.len + w.dist) / 1.55F), u = s + 1.8F, x = mix(-w.dist + 0.4F, w.len, cl(u / fly)), t = u < fly ? 1.7F + (u % 1.5F) * 0.5F : 2.4F + (u - fly);
        int n = w.crit ? 2 : 1;
        for (int i = 0; i < n; i++) {
            float tilt = i == 0 ? 0.35F : -0.9F;
            Ember.arc(p, Cut.HEAVY, t, v(x - 1.3F, 1.15F, 0), X, v(0, sin(tilt), cos(tilt)), 1.75F, -1.35F, 1.35F, 1.1F, w.pal);
        }
        int steps = Math.max(4, Math.round(w.len + w.dist));
        for (int i = 0; i < steps; i++) {                                  // 通った下の土けむりと火花
            float q = (i + 0.5F) / steps, at = mix(-w.dist + 0.4F, w.len, q), k = u - q * fly;
            Ember.puff(p, k, i + 3, v(at, 0.35F, (p.h(i, 7) - 0.5F) * 1.1F), 0.95F, 8, Pen.mix(p.dirt[0], 0xF4EAD4, 0.72F));
            Ember.sparks(p, k, 7, v(at, 0.9F, 0), v(-1, 0.2F, 0), 0.1F, 0.9F, w.pal, 90 + i * 3);
        }
        if (s >= 0) struck(p, s, w, 1.2F, 24);
    }

    /** 上下から閉じる牙。 */
    private static void fang(Pen p, float s, Vector3f c, float m, int pal, boolean crit) {
        float shut = ez((s + 0.4F) / 1.1F), g = mix(0.75F, 0.06F, shut) * m;
        for (int sg = -1; sg <= 1; sg += 2) {
            Vector3f up = v(0, sg, 0);
            for (int i = 0; i < (crit ? 3 : 2); i++) {
                float z = (i - (crit ? 1 : 0.5F)) * 0.55F * m;
                Vector3f tip = add(c, up, g - 0.12F, Z, z * 0.6F), root = add(c, up, g + 1.45F * m, Z, z * 1.6F).add(-0.25F, 0, 0);
                if (root.y < 0.05F) root.y = 0.05F;
                Ember.line(p, Cut.HEAVY, s + 1.2F, root, tip, null, 0.8F * m, pal);
            }
        }
    }

    /** 千筋: 半径 w.len の空間に、角度の違う細い筋が次々に走る。 */
    private static void thousand(Pen p, float s, BookShows.Show w) {
        int n = p.n(w.crit ? 26 : 16);
        float r = Math.max(1.2F, w.len);
        for (int i = 0; i < n; i++) {
            float u = s - 3.4F * i / n, a = i * 2.4F, q = r * (float) Math.sqrt(p.h(i, 2));
            Vector3f c = v(cos(a) * q * 0.9F - 0.2F, 0.5F + 1.5F * p.h(i, 3), sin(a) * q * 0.9F), d = v(p.h(i, 4) - 0.5F, (p.h(i, 5) - 0.5F) * 1.3F, p.h(i, 6) - 0.5F).normalize();
            float l = 1.3F + 0.35F * r;
            Vector3f from = add(c, d, -l), to = add(c, d, l);
            if (from.y < 0.05F) from.y = 0.05F;
            if (to.y < 0.05F) to.y = 0.05F;
            Ember.line(p, i % 4 == 0 ? Cut.CUT0 : Cut.LINE, u, from, to, null, i % 4 == 0 ? 0.8F : 1.15F, w.pal);
            Ember.sparks(p, u - 0.6F, 4, to, d, 0.12F, 0.6F, w.pal, 100 + i * 5);
        }
        Ember.hit(p, s, v(-0.2F, 1.1F, 0), 2.8F, w.pal, 0.6F);
        Ember.ring(p, s, v(0, 0, 0), r * 2, w.pal);
        Ember.dustRing(p, s, 14, v(0, 0, 0), 0.5F, r, 1F, 51);
    }

    // ---- 槍と弓

    private static void pierce(Pen p, float s, BookShows.Show w, Cut k, float m) {
        Vector3f a = v(-w.dist + 0.3F, 1.15F, 0), b = v(Math.max(3, w.len), 1.15F, 0);
        Ember.line(p, k, s + 0.4F, a, b, null, 1.25F * m, w.pal);
        Ember.line(p, Cut.LINE, s, add(a, Z, 0.35F), add(b, Z, 0.6F, X, -0.8F), null, 1, w.pal);
        Ember.line(p, Cut.LINE, s, add(a, Z, -0.35F), add(b, Z, -0.6F, X, -0.8F), null, 1, w.pal);
        for (int i = 0; i < 3; i++) upright(p, s - i * 0.8F, v(0.15F + i * 1.2F, 1.15F, 0), (2.3F - i * 0.45F) * m, w.pal);
        Ember.sparks(p, s, 60, v(0.4F, 1.15F, 0), X, 0.34F * m, 0.35F, w.pal, 71);
        struck(p, s, w, 1.3F * m, 24);
        Ember.dustRing(p, s, 8, v(0.6F, 0, 0), 0.3F, 1.6F, 0.9F, 34);
    }

    /** らせん穿ち: 筋に帯が巻き付いて奥へ抜ける。 */
    private static void drill(Pen p, float s, BookShows.Show w) {
        float len = Math.max(3.2F, w.len * 0.9F) + w.dist;
        int n = 40;
        for (int k = 0; k < 2; k++) {
            Vector3f[] at = new Vector3f[n + 1], out = new Vector3f[n + 1];
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n, a = k * 3.1416F + t * 11 - s * 0.35F, r = 0.22F + 0.75F * t * t + 0.05F * s;
                out[i] = v(0, sin(a), cos(a));
                at[i] = add(v(-w.dist + 0.4F + len * t, 1.15F, 0), out[i], r);
            }
            Ember.path(p, Cut.LAP, s + 2, at, out, 0.85F, w.pal);
        }
        pierce(p, s, w, Cut.CUT0, w.crit ? 1.25F : 1F);
    }

    private static void needles(Pen p, float s, BookShows.Show w) {
        int n = w.crit ? 9 : 6;
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F, r = i == 0 ? 0 : 0.16F + 0.12F * p.h(i, 2);
            Vector3f o = v(0, 1.1F + sin(a) * r, cos(a) * r), b = v(1.9F + 1.4F * p.h(i, 3), 1.1F + sin(a) * r * 3.4F, cos(a) * r * 3.4F);
            Ember.line(p, i == 0 ? Cut.CUT0 : Cut.LINE, s - i * 0.12F + 0.4F, add(o, X, -1.7F), b, null, i == 0 ? 0.8F : 0.95F, w.pal);
        }
        upright(p, s, v(0.3F, 1.1F, 0), 1.7F, w.pal);
        struck(p, s, w, w.crit ? 1.2F : 0.95F, 26);
    }

    /** 竜落とし: 空から地面まで貫き、輪と岩と土けむりが開く。 */
    private static void dive(Pen p, float s, BookShows.Show w) {
        float m = w.crit ? 1.3F : 1;
        Vector3f foot = v(-0.2F, 0.05F, 0);
        Ember.line(p, Cut.HEAVY, s + 0.8F, v(-1.2F, 7.5F * m, 0), foot, null, 1.7F * m, w.pal);
        for (int i = 0; i < 4; i++) {
            float a = i * TAU / 4 + 0.6F;
            Ember.line(p, Cut.LINE, s, v(cos(a) * 0.5F - 0.7F, 5.5F * m, sin(a) * 0.5F), add(foot, v(cos(a), 0, sin(a)), 0.7F), null, 1.1F, w.pal);
        }
        for (int i = 0; i < 9; i++) {                                     // 突き出す岩
            float a = (i + 0.5F * p.h(i, 1)) / 9 * TAU, up = ez(s / 1.6F) * cl((22 - s) / 6), r = (0.8F + 0.55F * p.h(i, 2)) * m;
            if (up > 0.02F && s >= 0) p.rock(v(cos(a) * r, -0.15F, sin(a) * r), v(cos(a) * 0.55F, 1, sin(a) * 0.55F).normalize(), (0.6F + 0.8F * p.h(i, 3)) * m * up, 0.2F * m, a);
        }
        Ember.ring(p, s, v(0, 0, 0), 5.6F * m, w.pal);
        Ember.ring(p, s - 1.5F, v(0, 0.02F, 0), 3.6F * m, w.pal);
        Ember.hit(p, s, v(-0.2F, 0.7F, 0), 3.2F * m, w.pal, 0.3F);
        Ember.sparks(p, s, 80, v(0, 0.25F, 0), Y, 0.24F * m, 1F, w.pal, 81);
        Ember.dustRing(p, s, 22, v(0, 0, 0), 0.5F, 2.8F * m, 1.3F, 31);
    }

    private static void arrowRain(Pen p, float s, BookShows.Show w) {
        BookArts.arrowRain(p, s, w);
        int n = p.n(w.crit ? 16 : 10);
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F, q = w.len * (float) Math.sqrt((i + 0.3F) / n), u = s - (i == 0 ? 0 : 7F * i / n);
            Vector3f at = i == 0 ? v(-0.2F, 0.6F, 0) : v(cos(a) * q, 0.05F, sin(a) * q);
            Ember.line(p, i % 3 == 0 ? Cut.CUT0 : Cut.LINE, u + 1, add(at, v(-0.25F, 1, 0.08F).normalize(), 4.4F), at, null, i % 3 == 0 ? 0.7F : 1, w.pal);
            Ember.ring(p, u, v(at.x, 0.01F * (i % 4), at.z), 1.7F, w.pal);
            Ember.sparks(p, u, 7, at, Y, 0.13F, 0.8F, w.pal, 120 + i * 7);
            Ember.dustRing(p, u, 3, v(at.x, 0, at.z), 0.15F, 0.7F, 0.75F, 130 + i * 3);
        }
        struck(p, s, w, 1.2F, 20);
    }

    // ---- 魔法

    /** 色の付いた煙の玉(火は炎、氷は冷気)。熱い色から冷めて散る。 */
    private static void cloud(Pen p, float s, int n, Vector3f c, float r, float size, float life, int pal, int sd) {
        int keep = p.light;
        p.light = Pen.FULL;
        n = p.n(n);
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F + sd, y = 1 - 2 * (i + 0.5F) / n, q = (float) Math.sqrt(Math.max(0, 1 - y * y)), u = s - 0.8F * p.h(i, sd), g = r * (0.35F + 0.65F * p.h(i, sd + 1)) * (1 - exp(-Math.max(0, u) * 0.55F)), l = life * (0.6F + 0.5F * p.h(i, sd + 2));
            Ember.puff(p, u, i + sd, v(c.x + cos(a) * q * g, Math.max(0.1F, c.y + y * g + 0.02F * u), c.z + sin(a) * q * g), size * (0.7F + 0.6F * p.h(i, sd + 3)), l, Ember.heat(pal, 0.05F + 0.30F * p.h(i, sd + 4) + 0.80F * cl(u / l)));
        }
        p.light = keep;
    }

    /** 四方へ刺さる結晶のかけら。 */
    private static void shards(Pen p, float s, int n, Vector3f c, float len, float w, int pal, int sd) {
        if (s < 0 || s > 13) return;
        int[] r = Ember.ramp(pal);
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F + sd, y = 1 - 2 * (i + 0.5F) / n, q = (float) Math.sqrt(1 - y * y), g = ez((s + 0.4F) / 1.1F) * cl((13 - s) / 5);
            Vector3f d = v(cos(a) * q, y * 0.8F, sin(a) * q).normalize();
            float l = len * (0.5F + 0.7F * p.h(i, sd + 1)) * g;
            p.pyr(add(c, d, 0.15F), d, l, w * (0.6F + 0.6F * p.h(i, sd + 2)) * g, s < 1 ? new int[]{r[0], r[0], r[1]} : new int[]{r[1], r[2], r[3]}, i);
        }
    }

    private static void bloom(Pen p, float s, BookShows.Show w) {
        float m = w.crit ? 1.35F : 1;
        Ember.hit(p, s, BODY, 2.9F * m, w.pal, p.h(1, 2) * 1.5F);
        switch (BookArts.EL[w.pal][3]) {
            case 0 -> cloud(p, s, 22, BODY, 1.25F * m, 0.95F * m, 12, w.pal, 3);
            case 1 -> {
                shards(p, s, 16, BODY, 1.35F * m, 0.13F * m, w.pal, 4);
                cloud(p, s, 8, BODY, 1.1F * m, 0.75F * m, 10, w.pal, 5);
            }
            case 2 -> {
                BookArts.bolts(p, s, BODY, BookArts.EL[w.pal], 1.2F * m);
                rays(p, s, BODY, 7, 1.7F * m, 0.9F, w.pal, 8);
            }
            case 3 -> {
                for (int i = 0; i < 3; i++) Ember.arc(p, Cut.LAP, s + 2 - i * 0.4F, add(BODY, Y, -0.5F + 0.5F * i), X, Z, 0.75F * m + 0.25F * i, i * 2.1F, i * 2.1F + TAU * 0.95F, 0.7F, w.pal);
                Ember.dustRing(p, s, 8, v(0, 0, 0), 0.4F, 1.6F, 0.9F, 14);
            }
            default -> {
                rays(p, s, BODY, 9, 1.8F * m, 1, w.pal, 9);
                cloud(p, s, 8, BODY, 0.95F * m, 0.8F * m, 11, w.pal, 6);
            }
        }
        Ember.face(p, s, BODY, p.right, p.up, 3.1F * m, w.pal);
        Ember.sparks(p, s, 56, BODY, null, 0.17F * m, 1, w.pal, 25);
        Ember.ring(p, s, v(0, 0, 0), 2.8F * m, w.pal);
    }

    /** 爆発: 白い芯、色の付いた煙、半球の殻、地面の輪。 */
    private static void ball(Pen p, float s, BookShows.Show w) {
        Vector3f c = v(-0.1F, 1.12F, 0);
        Ember.hit(p, s, c, 4.2F, w.pal, 0.4F);
        cloud(p, s, 30, c, 1.75F, 1.25F, 14, w.pal, 3);
        Ember.dome(p, s, v(0, 0, 0), 2.7F, 9, w.pal, w.crit ? 4 : 3, 0.4F);
        Ember.ring(p, s, v(0, 0, 0), 5.2F, w.pal);
        Ember.sparks(p, s, 90, c, null, 0.24F, 1, w.pal, 25);
        Ember.dustRing(p, s, 18, v(0, 0, 0), 0.6F, 2.6F, 1.2F, 15);
        if (BookArts.EL[w.pal][3] == 1) shards(p, s, 14, c, 1.8F, 0.17F, w.pal, 4);
        if (BookArts.EL[w.pal][3] == 2) BookArts.bolts(p, s, c, BookArts.EL[w.pal], 1.7F);
    }

    /** 落ちる柱: 空からの光の筒、足元の魔法の輪、半球の殻。 */
    private static void pillar(Pen p, float s, BookShows.Show w) {
        float open = s < 0 ? 0 : s < 4 ? 1 : cl(1 - (s - 4) / 3.2F), m = w.crit ? 1.25F : 1;
        Vector3f foot = v(0, 0.02F, 0);
        Ember.tube(p, s, v(0, 11, 0), foot, 0.85F * m, Math.max(open, s >= 0 && s < 9 ? 0.09F * cl((9 - s) / 2) : 0), w.pal);
        Ember.circle(p, s, 7, v(0, 0.06F, 0), X, Z, 4.6F * m, w.pal, 0.3F, false);
        Ember.dome(p, s, foot, 2.7F * m, 8, w.pal, 3, 0.2F);
        Ember.dome(p, s - 1.5F, foot, 4.0F * m, 9, w.pal, 2, 1.1F);
        Ember.ring(p, s, foot, 5.6F * m, w.pal);
        Ember.hit(p, s, v(-0.2F, 0.9F, 0), 3.6F * m, w.pal, 0.2F);
        Ember.sparks(p, s, 80, v(0, 0.3F, 0), Y, 0.23F * m, 0.8F, w.pal, 25);
        switch (BookArts.EL[w.pal][3]) {
            case 0 -> cloud(p, s, 24, v(0, 0.7F, 0), 1.9F * m, 1.2F * m, 14, w.pal, 3);
            case 2 -> BookArts.bolts(p, s, v(0, 1.4F, 0), BookArts.EL[w.pal], 1.6F * m);
            default -> shards(p, s, 12, v(0, 0.35F, 0), 1.5F * m, 0.15F * m, w.pal, 4);
        }
        Ember.dustRing(p, s, 16, foot, 0.6F, 2.7F * m, 1.15F, 15);
    }

    /** 光線: 手元に開く魔法の輪、角ばった光の筒、当たりの星と奥への火花。 */
    private static void beam(Pen p, float s, BookShows.Show w) {
        Vector3f a = w.from != null ? w.from : v(-w.dist, 0.1F, 0), d = new Vector3f(a).negate();   // 光線の原点は狙った所そのもの(BookShows.beam)
        if (d.lengthSquared() < 0.01F) d.set(X);
        d.normalize();
        Vector3f b = add(a, d, Math.max(2, w.len)), e = cross(d, Y), f = cross(e, d);
        float open = s < 0 ? 0 : s < 6 ? 0.62F + 0.38F * ez(s / 1.2F) : cl(1 - (s - 6) / 2.2F), r = 0.42F * w.wide, thin = s >= 0 && s < 11 ? 0.12F * cl((11 - s) / 3) : 0;
        Vector3f gate = add(a, d, 0.55F);
        Ember.tube(p, s, gate, b, r, Math.max(open, thin), w.pal);
        Ember.circle(p, s + 0.1F, 8, gate, e, f, 1.9F * (0.7F + 0.3F * w.wide), w.pal, 0.2F, true);
        Ember.circle(p, s - 0.6F, 6, add(gate, d, 0.75F), e, f, 1.15F * (0.7F + 0.3F * w.wide), w.pal, 1.4F, false);
        for (int i = 0; i < 3; i++) Ember.face(p, s - 1 - i * 1.6F, add(a, d, w.dist * (0.9F + 0.25F * i)), e, f, 2.0F * w.wide, w.pal);
        Ember.hit(p, s, new Vector3f(d).mul(-0.35F), 2.6F * (0.6F + 0.4F * w.wide), w.pal, 0.4F);
        int n = 5;
        for (int i = 0; i < n; i++) Ember.sparks(p, s - i * 0.9F, 13, add(a, d, w.len * (0.2F + 0.8F * i / n)), d, 0.2F, 0.5F, w.pal, 30 + i * 9);
        if (BookArts.EL[w.pal][3] == 1) shards(p, s - 0.5F, 10, v(0, 0, 0), 1.1F, 0.12F, w.pal, 4);
    }
}
