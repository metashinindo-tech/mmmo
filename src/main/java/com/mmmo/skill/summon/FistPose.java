package com.mmmo.skill.summon;

import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 巨き拳(召喚士の専用スキル)の拳の位置と向き(純関数。サーバーの当たりとクライアントの描画で同じ物を使う)。
 * 座標は持ち主の足元から見た手元の向き: x = 右、y = 上、z = 前(見ている向き)。slot 0 = 左の拳、1 = 右の拳。
 * 動き(依頼者の決定 2026-11-26「案のとおり」): 1・2 撃目 = 左右交互の突き、3 撃目 = 両方で周りを薙ぎ払う、4 撃目 = 両方を振り上げて叩きつける、
 * 走りながら = 前の敵へ両方で飛びかかる。
 * 足した動き(依頼者の決定 2026-11-27「連打・アッパー・挟み打ち・掴み投げ」): 連打 = 片方ずつの短い突き(左右交互に繰り返す)、
 * アッパー = 低く沈んで前上へ突き上げる、挟み打ち = 両方を外へ開いて前で打ち合わせる、掴み投げ = 片方が相手へ伸びて掴み、持ち上げて地面へ叩きつける。
 * 構えと軌道は持ち主の後ろ(肩越しのカメラの前)へ出さない(依頼者の決定 2026-11-27「常に不透明」。前は近いと透けていた)。
 * 生き物らしく(依頼者の指示 2026-11-26「無機質的、生物の動きじゃない」): 構えは呼吸のように膨らんで揺れ、外へ傾く。
 * 技は「溜め(引いてねじる)→ 速く打つ(伸びる・行き過ぎる)→ 当たって潰れる → 揺れながら戻る」。時刻(tick)と位置は私の判断。
 */
public final class FistPose {

    /** 動き(長さ・当たる tick)。 */
    public enum Move {
        IDLE(0, -1), JAB(10, 5), SWEEP(16, 8), SLAM(24, 16), LUNGE(18, 9),
        RAPID(6, 3), UPPER(14, 6), CLAP(16, 7), GRAB(30, 8);

        public final int length, hit;

        Move(int length, int hit) {
            this.length = length;
            this.hit = hit;
        }

        public static Move of(int i) {
            Move[] all = values();
            return i >= 0 && i < all.length ? all[i] : IDLE;
        }
    }

    /**
     * 姿: 位置(手元の向き)・拳の向き(長さ 1)・向きの軸まわりのねじれ(度。正 = 拳の外側が下がる)・
     * 伸び(向きに沿った大きさの倍率。太さは 1/√伸び で体積を保つ)。
     */
    public record Pose(Vec3 pos, Vec3 dir, double roll, double stretch) {}

    /**
     * 構えの位置: 横 SIDE・高さ HEIGHT・前 FRONT・外への傾き(度)・外への開き。
     * 手本の動画: 両脇の地面すれすれに置かれ、拳が前の外側を向き(30 度ほど開く)、前腕が持ち主の後ろへ伸びる。
     */
    public static final double SIDE = 1.7, HEIGHT = 0.5, FRONT = 0.7, IDLE_ROLL = 10, IDLE_SPREAD = 0.6;
    /** 突きの高さ・伸びた所・薙ぎ払いの高さと輪の半径・振り上げの高さ・叩きつけの所。 */
    public static final double JAB_Y = 0.75, JAB_REACH = 2.7, SWEEP_Y = 0.65, SWEEP_R = 2.3, SLAM_TOP = 3.3, SLAM_FRONT = 2.3;
    /** 連打の伸びた所・アッパーの突き上げた所(高さと前)・挟み打ちの打ち合わせる所(高さと前)と開いた幅・掴み投げの持ち上げる高さ。 */
    public static final double RAPID_Y = 0.85, RAPID_REACH = 2.5, UPPER_Y = 2.7, UPPER_FRONT = 2.0, CLAP_Y = 1.0, CLAP_FRONT = 2.3, CLAP_WIDE = 2.7, GRAB_LIFT = 3.4;
    /** 掴み投げの叩きつける時刻(tick。掴むのは GRAB.hit)。 */
    public static final int GRAB_SLAM = 24;

    private FistPose() {}

    private static double sign(int slot) {
        return slot == 0 ? -1 : 1;
    }

    // ---- 緩急(0..1 → 0..1)

    private static double clamp01(double a) {
        return Mth.clamp(a, 0, 1);
    }

    /** 両端がゆっくり。 */
    private static double inOut(double a) {
        a = clamp01(a);
        return a * a * (3 - 2 * a);
    }

    /** だんだん速く(打ち下ろし・飛びかかり)。 */
    private static double in(double a) {
        a = clamp01(a);
        return a * a * a;
    }

    /** 速く出てゆっくり止まる(振り上げ)。 */
    private static double out(double a) {
        a = 1 - clamp01(a);
        return 1 - a * a * a;
    }

    /** 行き過ぎて戻る(打つ・戻る)。終わりはちょうど 1。 */
    private static double back(double a) {
        a = clamp01(a);
        double c = 1.7, b = a - 1;
        return 1 + (c + 1) * b * b * b + c * b * b;
    }

    /** 減っていく揺れ(当たった後・戻った後)。a = 経った tick。 */
    private static double wobble(double a, double freq, double decay) {
        return a < 0 ? 0 : Math.sin(a * freq) * Math.exp(-a * decay);
    }

    /** t0..t1 の間の進み(0..1)。 */
    private static double span(double t, double t0, double t1) {
        return (t - t0) / (t1 - t0);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double k) {
        return a.add(b.subtract(a).scale(k));
    }

    private static Vec3 norm(Vec3 v) {
        return v.lengthSqr() < 1.0E-8 ? new Vec3(0, 0, 1) : v.normalize();
    }

    /** 構え(age = 揺れの時刻)。呼吸のように 2 つの周期で上下・傾き・首振り。 */
    public static Pose idle(int slot, double age) {
        double s = sign(slot), ph = slot * 1.7;
        double breathe = Math.sin(age * 0.11 + ph), drift = Math.sin(age * 0.047 + ph * 2.3);
        Vec3 pos = new Vec3(s * (SIDE + 0.06 * drift), HEIGHT + 0.09 * breathe + 0.04 * drift, FRONT + 0.05 * Math.sin(age * 0.07 + ph));
        Vec3 dir = norm(new Vec3(s * (IDLE_SPREAD + 0.06 * drift), -0.1 + 0.04 * breathe, 1));
        return new Pose(pos, dir, s * (IDLE_ROLL + 5 * Math.sin(age * 0.09 + ph)), 1 + 0.025 * breathe);
    }

    /**
     * 動き move を始めてから t tick の拳の姿。target = 飛びかかる先(手元の向き。飛びかかり以外は null で良い)。
     * 動きの長さを過ぎたら構え。
     */
    public static Pose at(Move move, int slot, double t, double age, @Nullable Vec3 target) {
        Pose rest = idle(slot, age);
        if (move == Move.IDLE || t < 0 || t >= move.length) return rest;
        double s = sign(slot);
        Vec3 home = rest.pos();
        switch (move) {
            case JAB -> {
                // 溜め 0-3: 後ろへ引いて外へねじる → 打つ 3-5: 伸びて行き過ぎ、ねじりながら当たる → 5-6.5 潰れて少し跳ね返る → 戻る
                Vec3 back = new Vec3(s * 1.6, 0.4, 0.15), out = new Vec3(s * 0.5, JAB_Y, JAB_REACH);
                Vec3 inward = norm(new Vec3(-s * 0.18, 0.04, 1));
                if (t < 3) {
                    double k = inOut(span(t, 0, 3));
                    return new Pose(lerp(home, back, k), norm(lerp(rest.dir(), new Vec3(s * 0.3, -0.1, 1), k)), lerp1(rest.roll(), s * 40, k), 1 - 0.1 * k);
                }
                if (t < 5) {
                    double a = span(t, 3, 5), k = back(a);
                    return new Pose(lerp(back, out, k), inward, lerp1(s * 40, -s * 50, out(a)), 1 + 0.35 * Math.sin(Math.PI * a));
                }
                double since = t - 5;
                Vec3 recoil = out.add(0, 0.05 * wobble(since, 1.6, 0.5), -0.18 * wobble(since, 1.2, 0.6));
                if (t < 6.5) return new Pose(recoil, inward, -s * 50, 1 - 0.18 * Math.exp(-since * 1.5));
                double k = back(span(t, 6.5, 10));
                return new Pose(lerp(recoil, home, k), norm(lerp(inward, rest.dir(), k)), lerp1(-s * 50, rest.roll(), k), 1);
            }
            case SWEEP -> {
                // 溜め 0-3: 逆へ引いて低く構える → 3-11: 1 回り(中ほどが速い。曲がる向きへ体を傾ける)→ 11-16: 揺れながら戻る
                double a0 = s * Math.PI / 2 + 0.6;
                double a, r, y;
                if (t < 3) {
                    double k = inOut(span(t, 0, 3));
                    a = s * Math.PI / 2 + 0.6 * k;
                    r = Mth.lerp(k, SIDE, SWEEP_R);
                    y = Mth.lerp(k, HEIGHT, SWEEP_Y - 0.2);
                } else {
                    double k = inOut(span(t, 3, 11));
                    a = a0 - Math.PI * 2 * k;
                    r = SWEEP_R;
                    y = SWEEP_Y - 0.2 + 0.2 * Math.sin(Math.PI * clamp01(span(t, 3, 11)));
                }
                Vec3 ring = new Vec3(Math.sin(a) * r, y, Math.cos(a) * r);
                // 向き: 外向きと進む向き(角が減る向き)の間
                Vec3 radial = new Vec3(Math.sin(a), 0, Math.cos(a)), tangent = new Vec3(-Math.cos(a), 0, Math.sin(a));
                double speed = t < 3 ? 0 : Math.sin(Math.PI * clamp01(span(t, 3, 11)));
                Vec3 dir = norm(radial.scale(0.55).add(tangent.scale(0.85)));
                double roll = Mth.lerp(t < 3 ? inOut(span(t, 0, 3)) : 1, rest.roll(), 35 + 20 * speed);
                if (t < 11) return new Pose(t < 3 ? lerp(home, ring, inOut(span(t, 0, 3))) : ring, dir, roll, 1 + 0.25 * speed);
                double since = t - 11, k = back(span(t, 11, 16));
                Vec3 end = new Vec3(Math.sin(a0 - Math.PI * 2) * SWEEP_R, SWEEP_Y - 0.2, Math.cos(a0 - Math.PI * 2) * SWEEP_R);
                return new Pose(lerp(end, home, k).add(0, 0.06 * wobble(since, 1.4, 0.4), 0), norm(lerp(dir, rest.dir(), k)), lerp1(35, rest.roll(), k), 1);
            }
            case SLAM -> {
                // 振り上げ 0-10(速く出てゆっくり。上で少し後ろへ反る)→ 10-13 ためて震える → 13-16 だんだん速く打ち下ろす(伸びる)
                // → 16 で潰れて跳ねる → 19-24 戻る
                Vec3 top = new Vec3(s * 1.7, SLAM_TOP, 1.0), down = new Vec3(s * 0.7, 0.3, SLAM_FRONT);
                Vec3 up = norm(new Vec3(s * 0.15, 1, -0.3)), smash = norm(new Vec3(0, -1, 0.35));
                if (t < 10) {
                    double k = out(span(t, 0, 10));
                    return new Pose(lerp(home, top, k), norm(lerp(rest.dir(), up, inOut(span(t, 0, 7)))), lerp1(rest.roll(), s * 10, k), 1 + 0.12 * Math.sin(Math.PI * clamp01(span(t, 0, 10))));
                }
                if (t < 13) {
                    double shake = Math.sin(t * 5.1) * 0.05 * span(t, 10, 13);
                    return new Pose(top.add(shake, 0.25 * inOut(span(t, 10, 13)), 0), up, s * 10 + shake * 60, 1 - 0.08 * span(t, 10, 13));
                }
                Vec3 lifted = top.add(0, 0.25, 0);
                if (t < 16) {
                    double a = span(t, 13, 16);
                    return new Pose(lerp(lifted, down, in(a)), norm(lerp(up, smash, inOut(a * 1.4))), s * 10 * (1 - a), 1 + 0.4 * a);
                }
                double since = t - 16;
                Vec3 bounce = down.add(0, 0.28 * Math.max(0, wobble(since, 0.9, 0.35)), 0);
                if (t < 19) return new Pose(bounce, smash, 0, 1 - 0.28 * Math.exp(-since * 1.2));
                double k = back(span(t, 19, 24));
                return new Pose(lerp(bounce, home, k), norm(lerp(smash, rest.dir(), k)), lerp1(0, rest.roll(), k), 1);
            }
            case LUNGE -> {
                // 縮こまる 0-4(引いて少し上がる)→ 4-9 だんだん速く飛ぶ(伸びる)→ 9 で潰れ、跳ね返って揺れる → 12-18 弧を描いて戻る
                Vec3 aim = target != null ? target : new Vec3(0, 1, 6);
                Vec3 coil = home.add(s * 0.15, 0.3, -0.25), at = aim.add(s * 0.5, 0.1, 0);
                Vec3 toAim = norm(aim.subtract(coil));
                if (t < 4) {
                    double k = inOut(span(t, 0, 4));
                    return new Pose(lerp(home, coil, k), norm(lerp(rest.dir(), toAim, k)), lerp1(rest.roll(), s * 60, k), 1 - 0.15 * k);
                }
                if (t < 9) {
                    double a = span(t, 4, 9);
                    return new Pose(lerp(coil, at, in(a)), toAim, s * 60 * (1 - a), 0.85 + 0.55 * a);
                }
                double since = t - 9;
                Vec3 hit = at.subtract(toAim.scale(0.25 * wobble(since, 1.3, 0.5)));
                if (t < 12) return new Pose(hit, toAim, 0, 1 - 0.25 * Math.exp(-since * 1.3));
                double a = span(t, 12, 18), k = back(a);
                return new Pose(lerp(hit, home, k).add(0, 0.9 * Math.sin(Math.PI * clamp01(a)), 0), norm(lerp(toAim, rest.dir(), k)), lerp1(0, rest.roll(), k), 1);
            }
            case RAPID -> {
                // 連打: 0-1.5 少し引く → 1.5-3 速く突く(伸びる)→ 3-4 潰れる → 4-6 戻る
                Vec3 back = new Vec3(s * 1.35, 0.65, 0.35), out = new Vec3(s * 0.45, RAPID_Y, RAPID_REACH);
                Vec3 inward = norm(new Vec3(-s * 0.15, 0.02, 1));
                if (t < 1.5) {
                    double k = inOut(span(t, 0, 1.5));
                    return new Pose(lerp(home, back, k), norm(lerp(rest.dir(), inward, k)), lerp1(rest.roll(), s * 25, k), 1 - 0.08 * k);
                }
                if (t < 3) {
                    double a = span(t, 1.5, 3);
                    return new Pose(lerp(back, out, back(a)), inward, lerp1(s * 25, -s * 35, a), 1 + 0.3 * Math.sin(Math.PI * a));
                }
                if (t < 4) return new Pose(out.add(0, 0, -0.12 * (t - 3)), inward, -s * 35, 1 - 0.15 * (4 - t));
                double k = inOut(span(t, 4, 6));
                return new Pose(lerp(out.add(0, 0, -0.12), home, k), norm(lerp(inward, rest.dir(), k)), lerp1(-s * 35, rest.roll(), k), 1);
            }
            case UPPER -> {
                // アッパー: 0-4 低く沈んで前へ寄る(拳は少し下を向く)→ 4-6 前上へ速く突き上げる(伸びる)→ 6-9 上で揺れる → 9-14 戻る
                Vec3 low = new Vec3(s * 0.9, 0.05, 1.3), top = new Vec3(s * 0.35, UPPER_Y, UPPER_FRONT);
                Vec3 down = norm(new Vec3(s * 0.1, -0.35, 1)), up = norm(new Vec3(-s * 0.1, 1, 0.45));
                if (t < 4) {
                    double k = inOut(span(t, 0, 4));
                    return new Pose(lerp(home, low, k), norm(lerp(rest.dir(), down, k)), lerp1(rest.roll(), s * 70, k), 1 - 0.12 * k);
                }
                if (t < 6) {
                    double a = span(t, 4, 6);
                    return new Pose(lerp(low, top, back(a)), norm(lerp(down, up, out(a))), lerp1(s * 70, s * 85, a), 1 + 0.4 * Math.sin(Math.PI * a));
                }
                double since = t - 6;
                Vec3 hang = top.add(0, 0.12 * wobble(since, 1.2, 0.45), 0);
                if (t < 9) return new Pose(hang, up, s * 85, 1 - 0.2 * Math.exp(-since * 1.4));
                double k = back(span(t, 9, 14));
                return new Pose(lerp(hang, home, k), norm(lerp(up, rest.dir(), k)), lerp1(s * 85, rest.roll(), k), 1);
            }
            case CLAP -> {
                // 挟み打ち: 0-5 外へ大きく開いて内を向く → 5-7 だんだん速く前で打ち合わせる(伸びる)→ 7-10 潰れて少し離れる → 10-16 戻る
                Vec3 wide = new Vec3(s * CLAP_WIDE, CLAP_Y + 0.25, CLAP_FRONT - 0.6), meet = new Vec3(s * 0.55, CLAP_Y, CLAP_FRONT);
                Vec3 in = norm(new Vec3(-s, 0, 0.35)), face = norm(new Vec3(-s, 0, 0.08));
                if (t < 5) {
                    double k = out(span(t, 0, 5));
                    return new Pose(lerp(home, wide, k), norm(lerp(rest.dir(), in, k)), lerp1(rest.roll(), s * 90, k), 1 + 0.1 * Math.sin(Math.PI * clamp01(span(t, 0, 5))));
                }
                if (t < 7) {
                    double a = span(t, 5, 7);
                    return new Pose(lerp(wide, meet, in(a)), norm(lerp(in, face, a)), s * 90, 1 + 0.35 * a);
                }
                double since = t - 7;
                Vec3 apart = meet.add(s * 0.25 * Math.max(0, wobble(since, 1.1, 0.5)), 0.04 * wobble(since, 1.6, 0.6), 0);
                if (t < 10) return new Pose(apart, face, s * 90, 1 - 0.3 * Math.exp(-since * 1.3));
                double k = back(span(t, 10, 16));
                return new Pose(lerp(apart, home, k), norm(lerp(face, rest.dir(), k)), lerp1(s * 90, rest.roll(), k), 1);
            }
            case GRAB -> {
                // 掴み投げ: 0-6 相手へ伸びる(だんだん速く)→ 6-8 掴む(潰れてねじる)→ 8-17 持ち上げる → 17-20 上で震える
                // → 20-24 だんだん速く地面へ叩きつける → 24-27 潰れて跳ねる → 27-30 戻る
                Vec3 aim = target != null ? target : new Vec3(0, 1, 3);
                Vec3 at = aim.add(0, 0.2, -0.35), lift = at.add(0, GRAB_LIFT, -0.2), ground = new Vec3(at.x, 0.3, at.z + 0.2);
                Vec3 toAim = norm(at.subtract(home)), down = norm(new Vec3(0, -1, 0.3));
                if (t < 6) {
                    double a = span(t, 0, 6);
                    return new Pose(lerp(home, at, in(a)), norm(lerp(rest.dir(), toAim, inOut(a))), lerp1(rest.roll(), s * 30, a), 0.9 + 0.4 * a);
                }
                if (t < 8) return new Pose(at, toAim, s * (30 + 40 * inOut(span(t, 6, 8))), 1 - 0.2 * inOut(span(t, 6, 8)));
                if (t < 17) {
                    double k = out(span(t, 8, 17));
                    return new Pose(lerp(at, lift, k), norm(lerp(toAim, new Vec3(0, 0.3, 1), k)), s * 70, 0.85);
                }
                if (t < 20) {
                    double shake = Math.sin(t * 5.3) * 0.06;
                    return new Pose(lift.add(shake, 0, 0), norm(new Vec3(0, 0.3, 1)), s * 70 + shake * 80, 0.85);
                }
                if (t < GRAB_SLAM) {
                    double a = span(t, 20, GRAB_SLAM);
                    return new Pose(lerp(lift, ground, in(a)), norm(lerp(new Vec3(0, 0.3, 1), down, inOut(a))), s * 70 * (1 - a), 0.85 + 0.45 * a);
                }
                double since = t - GRAB_SLAM;
                Vec3 bounce = ground.add(0, 0.25 * Math.max(0, wobble(since, 0.9, 0.35)), 0);
                if (t < 27) return new Pose(bounce, down, 0, 1 - 0.28 * Math.exp(-since * 1.2));
                double k = back(span(t, 27, 30));
                return new Pose(lerp(bounce, home, k), norm(lerp(down, rest.dir(), k)), lerp1(0, rest.roll(), k), 1);
            }
            default -> {
                return rest;
            }
        }
    }

    private static double lerp1(double a, double b, double k) {
        return a + (b - a) * k;
    }

    /**
     * 当たりの中心(手元の向き)。突き = 伸びた拳、薙ぎ払い = 自分、叩きつけ = 前の地面、飛びかかり = 先、連打 = 伸びた拳、
     * アッパー = 突き上げる道の真ん中、挟み打ち = 打ち合わせる所、掴み投げ = 掴む所(叩きつけは grabSlamCenter)。
     */
    public static Vec3 hitCenter(Move move, int slot, @Nullable Vec3 target) {
        double s = sign(slot);
        return switch (move) {
            case JAB -> new Vec3(s * 0.5, JAB_Y, JAB_REACH);
            case SWEEP -> new Vec3(0, SWEEP_Y, 0);
            case SLAM -> new Vec3(0, 0.3, SLAM_FRONT);
            case LUNGE -> target != null ? target : new Vec3(0, 1, 6);
            case RAPID -> new Vec3(s * 0.45, RAPID_Y, RAPID_REACH);
            case UPPER -> new Vec3(s * 0.35, (UPPER_Y + 0.05) / 2, UPPER_FRONT);
            case CLAP -> new Vec3(0, CLAP_Y, CLAP_FRONT);
            case GRAB -> (target != null ? target : new Vec3(0, 1, 3)).add(0, 0.2, -0.35);
            default -> Vec3.ZERO;
        };
    }

    /** 掴み投げの叩きつける所(手元の向き。target = 掴んだ時の相手)。 */
    public static Vec3 grabSlamCenter(@Nullable Vec3 target) {
        Vec3 at = (target != null ? target : new Vec3(0, 1, 3)).add(0, 0.2, -0.35);
        return new Vec3(at.x, 0.3, at.z + 0.2);
    }

    /** 手元の向き → 世界の向き(yaw = 持ち主の見ている向き。度)。 */
    public static Vec3 toWorld(Vec3 local, float yaw) {
        double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
        // 前 = (−sin, 0, cos)、右 = (−cos, 0, −sin)
        return new Vec3(-cos * local.x - sin * local.z, local.y, -sin * local.x + cos * local.z);
    }

    /** 世界の向き → 手元の向き。 */
    public static Vec3 toLocal(Vec3 world, float yaw) {
        double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
        return new Vec3(-cos * world.x - sin * world.z, world.y, -sin * world.x + cos * world.z);
    }
}
