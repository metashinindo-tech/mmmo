package com.mmmo.ui;

/**
 * レイドのボスの登場演出の時間割(純関数。tick。描画は client/ui/hud/RaidIntroHud)。
 * 依頼者の指示 2026-12-12「画面真ん中にデカデカと出して、レイドの登場時の演出凝って」(映画の黒帯とカメラワーク・咆哮の衝撃・名前の登場を派手に・ボスごとの粒、帯はシンプルで不気味に):
 * 0〜ROAR: 上下の黒帯が入り、カメラはボスの足元の斜め前から、回り込みつつ顔へなめ上げる。
 * ROAR: 咆哮。閃光・揺れ・衝撃の輪・縁のにじみ。カメラは一気に押し込む(PUSH tick)。
 * ROAR + NAME_DELAY: 名前が画面の真ん中へ叩きつけられる(SLAM tick で大きい → 1)。その後は名前の上を光が走る。
 * END − FADE: 名前が薄れ、END − BARS で黒帯が引き、END でカメラを戻す。
 */
public final class RaidIntroTimeline {

    public static final int ROAR = 56, PUSH = 10, NAME_DELAY = 3, SLAM = 6, SWEEP = 16, END = 132, FADE = 14, BARS = 12;
    /** 揺れ・閃光・衝撃の輪・にじみの長さ(咆哮から)。 */
    public static final int SHAKE_LEN = 26, FLASH_LEN = 9, RING_LEN = 16, BLOOM_LEN = 40;
    /** なめ上げの初めの回り込み(度)と、カメラの距離の倍率(なめ上げの初め → 咆哮 → 押し込んだ後 → 終わり)。 */
    public static final float ORBIT = 38F, DIST_START = 1.7F, DIST_ROAR = 1.4F, DIST_PUSH = 1.08F, DIST_END = 1.0F;
    /** 名前が叩きつけられる時の、初めの大きさの倍率。 */
    public static final float SLAM_FROM = 3.2F;

    private RaidIntroTimeline() {}

    /** 演出の間か(カメラを借りている間)。 */
    public static boolean active(float age) {
        return age >= 0F && age < END;
    }

    /** 全部が終わったか。 */
    public static boolean done(float age) {
        return age >= END;
    }

    /** 上下の黒帯の出具合(0〜1)。 */
    public static float bars(float age) {
        if (!active(age)) return 0F;
        return ease(Math.min(age, END - age) / BARS);
    }

    /** なめ上げの進み(0 = 足元 〜 1 = 顔。咆哮で 1)。 */
    public static float rise(float age) {
        return smooth(clamp(age / ROAR));
    }

    /** 回り込みの角度(度。咆哮で 0 = 正面)。 */
    public static float orbit(float age) {
        return ORBIT * (1F - rise(age));
    }

    /** カメラの距離の倍率(寄せ終わりの距離 frameDistance に掛ける)。 */
    public static float distance(float age) {
        if (age < ROAR) return DIST_START + (DIST_ROAR - DIST_START) * rise(age);
        if (age < ROAR + PUSH) return DIST_ROAR + (DIST_PUSH - DIST_ROAR) * ease((age - ROAR) / PUSH);
        return DIST_PUSH + (DIST_END - DIST_PUSH) * clamp((age - ROAR - PUSH) / (END - ROAR - PUSH));
    }

    /** 咆哮からの時間で減っていく強さ(0〜1。len で 0)。咆哮の前は 0。 */
    public static float after(float age, int len) {
        if (age < ROAR || age >= ROAR + len) return 0F;
        float k = 1F - (age - ROAR) / len;
        return k * k;
    }

    /** 衝撃の輪の広がり(0〜1。咆哮の前と後は −1)。 */
    public static float ring(float age) {
        return age < ROAR || age >= ROAR + RING_LEN ? -1F : ease((age - ROAR) / RING_LEN);
    }

    /** 名前の叩きつけの進み(0〜1。出る前は −1)。 */
    public static float slam(float age) {
        float t = age - ROAR - NAME_DELAY;
        return t < 0F ? -1F : clamp(t / SLAM);
    }

    /** 名前の大きさの倍率(叩きつけ: SLAM_FROM → 1 を少し行き過ぎて戻る)。 */
    public static float nameScale(float age) {
        float k = slam(age);
        if (k < 0F) return SLAM_FROM;
        if (k < 1F) return SLAM_FROM + (0.94F - SLAM_FROM) * ease(k);
        float t = age - ROAR - NAME_DELAY - SLAM;
        return t < 4F ? 0.94F + 0.06F * smooth(t / 4F) : 1F;
    }

    /** 名前の濃さ(0〜1)。叩きつけで現れ、終わりの FADE で薄れる。 */
    public static float nameAlpha(float age) {
        float k = slam(age);
        if (k < 0F) return 0F;
        return Math.min(clamp(k * 2.5F), clamp((END - FADE * 0.3F - age) / FADE));
    }

    /** 名前の上を走る光の位置(0〜1。走っていない時は −1)。 */
    public static float sweep(float age) {
        float t = age - ROAR - NAME_DELAY - SLAM - 2F;
        return t < 0F || t >= SWEEP ? -1F : t / SWEEP;
    }

    // ---- 顔へ寄せるカメラの置き場所(2026-11-26 の直し: 当たり判定の箱でなく、模型の頭を狙う)

    /** 画面の縦に入れる大きさ = 頭の大きさ × FRAME_HEAD(下限 FRAME_MIN、上限は模型の高さ)。頭の先からカメラまでの最小の空き(ブロック)。 */
    public static final double FRAME_HEAD = 3.2, FRAME_MIN = 3.0, NEAR = 2.0;

    /**
     * 寄せ終わった時のカメラの、頭の付け根からの距離(ブロック)。headSize・height = 描いた大きさの頭と模型の高さ、
     * front = 頭の付け根から頭の先(鼻先・嘴)までの前への長さ、fov = 縦の視野角(度)。頭の先より NEAR だけ前に置く。
     */
    public static double frameDistance(double headSize, double height, double front, double fov) {
        double frame = Math.max(FRAME_MIN, Math.min(Math.max(FRAME_MIN, height), headSize * FRAME_HEAD));
        double fit = frame / 2 / Math.tan(Math.toRadians(Math.max(10, Math.min(170, fov)) / 2));
        return Math.max(fit, Math.max(0, front) + NEAR);
    }

    /**
     * 模型の中の点(ブロックの単位。GeckoLib の模型は -z が前)を、体の向き bodyYaw(度)と大きさ scale で、実体の足元からのずれへ。
     * GeckoLib の描画と同じく、Y 軸で 180 − bodyYaw 回す。
     */
    public static net.minecraft.world.phys.Vec3 modelToWorld(net.minecraft.world.phys.Vec3 p, double scale, float bodyYaw) {
        return p.scale(scale).yRot((float) Math.toRadians(180F - bodyYaw));
    }

    public static float clamp(float k) {
        return Math.max(0F, Math.min(1F, k));
    }

    public static float ease(float k) {
        float c = clamp(k);
        return 1F - (1F - c) * (1F - c) * (1F - c);
    }

    public static float smooth(float k) {
        float c = clamp(k);
        return c * c * (3F - 2F * c);
    }
}
