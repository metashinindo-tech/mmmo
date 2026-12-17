package com.mmmo.ui;

import net.minecraft.world.phys.Vec3;

/**
 * 灰に沈む王を倒した後の終わりの演出の時間割とカメラの道筋(純関数。tick。描画は client/ui/hud/AshEnding)。
 * 依頼者の指示 2026-11-30「王を倒した後の演出は壮大に。視点が段々遠くなって世界を一望できる画角まで広がって終わり」。
 * <ol>
 * <li>0〜LOOK: 自分の目の所から、王の胸(願いの昇る所)へ向きを変える。</li>
 * <li>LOOK〜NEAR: 王の正面 NEAR_D の所へ寄り、昇る願いを見上げる。語りの 1・2 行目。</li>
 * <li>NEAR〜RISE: 王から後ろへ・上へ、だんだん速く遠ざかりながら(ゆっくり回る)、見下ろす角度を深めて世界を一望する所まで。語りの 3〜5 行目(4 行目は侍従長オルヴェンの結末。2026-11-30)。</li>
 * <li>RISE〜HOLD: 一望したまま止まる。HOLD から暗くなる。</li>
 * <li>MAP〜END: 全体地図の絵(client/ui/menu/MapTexture)へ切り替え、王の所から大陸全体まで引いていく(ZOOM_FROM〜ZOOM_TO)。
 *     全体が収まったら題名「灰都に静寂が戻った / 終章 完」(TITLE_AT)。最後に暗くなり、END で元の視点へ。</li>
 * </ol>
 * 地図へ切り替える訳(依頼者の決定 2026-12-09「1」): 大陸は約 4,100 × 3,600 ブロックで、全体を 3D で映すには高さ約 3,000 まで上げる必要があるが、
 * 描かれるのはプレイヤーの周りの読み込み済みの区画だけ(描画距離は最大 512 ブロック)。3D で引けるところまで引いてから、地図で大陸全体を見せる。
 */
public final class AshEndingTimeline {

    public static final int LOOK = 50, NEAR = 190, RISE = 470, HOLD = 520, FADE = 40, TITLE_IN = 20;
    /** 地図を描き始める時(暗いまま)・明け始める時・引き始める時・引き終わる時・題名の出る時・終わり。 */
    public static final int MAP = HOLD + FADE, MAP_OPEN = MAP + 10, ZOOM_FROM = MAP_OPEN + 10, ZOOM_TO = ZOOM_FROM + 260, TITLE_AT = ZOOM_TO + 10, END = TITLE_AT + 140;
    /** 地図の始めの広さ(画面の高さに入るブロック。王の周り)と、題名の後ろの暗がりの濃さ。 */
    public static final double MAP_START_SPAN = 420, TITLE_DIM = 0.45;
    /**
     * 王の正面の寄る距離、胸の高さ、一望する所の後ろへの距離と高さの上限、回る角度(度)、一望する時に見る所(王の向こうへ、後ろの距離の割合)、
     * 後ろへの距離と高さの描画距離に対する割合(地面の霧は横の距離で決まる: 高く遠すぎると見下ろした地面が霧に沈む)、高さの下限。
     */
    public static final double NEAR_D = 15, CHEST = 4.5, FAR_BACK = 140, FAR_UP = 170, ORBIT = 50, AHEAD = 0.35, REACH = 0.35, LIFT = 0.6, MIN_UP = 40;
    /** 語りの行の出る時と長さ。 */
    public static final int[] LINES = {70, 140, 230, 320, 410};
    public static final int LINE_LEN = 90, LINE_FADE = 15;

    private AshEndingTimeline() {}

    public static float ease(float k) {
        k = Math.max(0F, Math.min(1F, k));
        return k * k * (3F - 2F * k);
    }

    /** 遠ざかるほど速くなり、最後はゆっくり止まる。 */
    public static double accel(double k) {
        k = Math.max(0, Math.min(1, k));
        return k * k * k * (k * (6 * k - 15) + 10);
    }

    /** 一望する所の後ろへの距離と高さ(描画距離 view ブロックで縮める)。 */
    public static double back(double view) {
        return Math.max(NEAR_D * 2, Math.min(FAR_BACK, view * REACH));
    }

    public static double up(double view) {
        return Math.max(MIN_UP, Math.min(FAR_UP, view * LIFT));
    }

    /** 遠ざかる割合(NEAR〜RISE で 0 → 1)。 */
    public static double rise(float age) {
        return accel((Math.min(Math.max(age, NEAR), RISE) - NEAR) / (double) (RISE - NEAR));
    }

    /** カメラの場所。eye = 始めの目の所、king = 王の足元、yaw = 王の向き(度。正面へ寄る)、view = 描画距離(ブロック)。 */
    public static Vec3 position(float age, Vec3 eye, Vec3 king, float yaw, double view) {
        if (age < LOOK) return eye;
        if (age < NEAR) return lerp(eye, near(king, yaw), ease((age - LOOK) / (NEAR - LOOK)));
        double k = rise(age);
        double a = Math.toRadians(yaw + ORBIT * k);
        double back = NEAR_D + (back(view) - NEAR_D) * k, up = CHEST + 2 + (up(view) - CHEST - 2) * k;
        return king.add(-Math.sin(a) * back, up, Math.cos(a) * back);
    }

    /** カメラの見る所: 寄るまでは王の胸、遠ざかるにつれ王の向こうの地面へ(見下ろして世界を一望する)。 */
    public static Vec3 target(float age, Vec3 king, float yaw, double view) {
        Vec3 chest = king.add(0, CHEST + 3, 0);
        if (age < NEAR) return chest;
        double k = rise(age);
        double a = Math.toRadians(yaw + ORBIT * k);
        double ahead = back(view) * AHEAD * k;
        Vec3 far = king.add(Math.sin(a) * ahead, 0, -Math.cos(a) * ahead);
        return lerp(chest, far, (float) k);
    }

    /** 王の正面の寄る所。 */
    public static Vec3 near(Vec3 king, float yaw) {
        double a = Math.toRadians(yaw);
        return king.add(-Math.sin(a) * NEAR_D, CHEST + 2, Math.cos(a) * NEAR_D);
    }

    /** 画面の暗さ(0〜1)。HOLD から暗くなり、地図で明け、題名の後にまた暗くなって、END の前に元の視点で明ける。 */
    public static float black(float age) {
        if (age < HOLD) return 0F;
        if (age < MAP) return ease((age - HOLD) / FADE);
        if (age < MAP_OPEN) return 1F;
        if (age < MAP_OPEN + FADE) return ease((MAP_OPEN + FADE - age) / FADE);
        if (age < END - 2 * FADE) return 0F;
        if (age < END - FADE) return ease((age - (END - 2 * FADE)) / FADE);
        return ease((END - age) / FADE);
    }

    /** 題名の出具合(0〜1)。地図が大陸全体まで引いてから出て、終わりの暗転の前に消える。 */
    public static float title(float age) {
        float a = age - TITLE_AT;
        if (a < 0F) return 0F;
        if (a < TITLE_IN) return ease(a / TITLE_IN);
        return Math.max(0F, Math.min(1F, (END - 2 * FADE - age) / LINE_FADE));
    }

    /** 地図を描くか(MAP から、終わりの暗転が真っ暗になるまで)。 */
    public static boolean mapShown(float age) {
        return age >= MAP && age < END - FADE;
    }

    /** 地図の引き具合(0 = 王の周り、1 = 大陸全体)。 */
    public static double mapZoom(float age) {
        return ease((age - ZOOM_FROM) / (float) (ZOOM_TO - ZOOM_FROM));
    }

    /** 地図の画面の高さに入るブロック(全体 = full。引く速さが同じに見えるよう、広さの対数で進める)。 */
    public static double mapSpan(float age, double full) {
        double k = mapZoom(age);
        return Math.exp(Math.log(MAP_START_SPAN) + (Math.log(full) - Math.log(MAP_START_SPAN)) * k);
    }

    /** 地図の真ん中(x, z)。王の所から大陸の真ん中へ。 */
    public static double[] mapCenter(float age, double kingX, double kingZ, double centerX, double centerZ) {
        double k = mapZoom(age);
        return new double[] {kingX + (centerX - kingX) * k, kingZ + (centerZ - kingZ) * k};
    }

    /** 題名の後ろで地図を暗くする濃さ(0〜1)。 */
    public static float mapDim(float age) {
        return (float) (title(age) * TITLE_DIM);
    }

    /** 語りの i 行目の濃さ(0〜1)。 */
    public static float line(int i, float age) {
        float a = age - LINES[i];
        if (a < 0F || a > LINE_LEN) return 0F;
        return Math.min(1F, Math.min(a / LINE_FADE, (LINE_LEN - a) / LINE_FADE));
    }

    public static boolean done(float age) {
        return age >= END;
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float k) {
        return a.add(b.subtract(a).scale(k));
    }
}
