package com.mmmo.mount;

import net.minecraft.world.phys.Vec3;

/**
 * 騎乗用のワイバーンの飛び方の決まり(依頼者の決定 2026-11-21「自由に飛ぶ(スタミナ制)」。数値は私の判断)。
 * 地上で跳ぶキー = 飛び立つ。空で跳ぶキー = 昇る、前 = 見ている向きへ飛ぶ(下を向けば降りる)。何も押さなければ滑空してゆっくり降りる。
 * 羽ばたく間(昇る・下を向かずに前へ飛ぶ)はスタミナが減り、滑空では減らない。地上で戻る。尽きたら疲れて羽ばたけず、滑空で降りるだけになる。
 * 攻撃のキー = ダッシュ(速く飛ぶ。スタミナの減りが 2 倍)。計算は乗り手のクライアント(WyvernEntity.travel)。
 */
public final class WyvernRules {

    /** スタミナの最大(刻み。羽ばたき続けて 30 秒)。地上で 1 刻みに戻る量。疲れから戻る割合。 */
    public static final int STAMINA_MAX = 600;
    public static final double RECOVER = 5, TIRED_RECOVER = 0.3;
    /** 羽ばたく時の 1 刻みの減り(ダッシュで 2 倍)。 */
    public static final double FLAP_COST = 1;
    /** 速さ(ブロック / 刻み): 飛ぶ・ダッシュ・昇る・滑空の前・滑空の降下・飛び立つ時の上向き。速さの寄せ方(1 刻みに目標へ寄せる割合)。 */
    public static final double FLY_SPEED = 0.7, DASH_SPEED = 1.1, ASCEND = 0.45, GLIDE_SPEED = 0.55, GLIDE_FALL = 0.12, TAKEOFF_VY = 0.6, ACCEL = 0.15;
    /** これより下を向いて前へ飛ぶ間は、羽ばたかずに滑り降りる(度。正 = 下向き)。 */
    public static final float DIVE_PITCH = 15F;
    /** 地上の歩きの速さ(属性)と、ダッシュの倍率。 */
    public static final double WALK_SPEED = 0.18, GROUND_DASH = 1.6;   // 0.3 → 0.18(依頼者の指示 2026-11-22「足遅くして」)

    /**
     * 竜乗りエイナルの強化の品(依頼者の選択 2026-11-22「強化の品」。段と上がり幅は私の判断): スタミナ・速さをそれぞれ MAX_LV 段まで。
     * 1 段でスタミナの最大 +STAMINA_STEP、空を飛ぶ・ダッシュの速さ ×(1 + SPEED_STEP)。
     */
    public static final int MAX_LV = 5;
    public static final double STAMINA_STEP = 0.12, SPEED_STEP = 0.04;

    private WyvernRules() {}

    /** スタミナの最大(強化の段 lv)。 */
    public static double staminaMax(int lv) {
        return STAMINA_MAX * (1 + STAMINA_STEP * Math.max(0, Math.min(MAX_LV, lv)));
    }

    /** 飛ぶ・ダッシュの速さの倍率(強化の段 lv)。 */
    public static double speedMul(int lv) {
        return 1 + SPEED_STEP * Math.max(0, Math.min(MAX_LV, lv));
    }

    /** 羽ばたいているか(スタミナを使うか)。 */
    public static boolean flapping(boolean up, double forward, float pitch, boolean tired) {
        return !tired && (up || (forward > 0 && pitch < DIVE_PITCH));
    }

    /** 1 刻みのスタミナ: 羽ばたけば減り、地上なら戻る。滑空は変わらない。 */
    public static double staminaStep(double stamina, boolean flying, boolean flap, boolean dash, boolean onGround) {
        return staminaStep(stamina, flying, flap, dash, onGround, STAMINA_MAX);
    }

    /** 同じ(最大 max)。 */
    public static double staminaStep(double stamina, boolean flying, boolean flap, boolean dash, boolean onGround, double max) {
        if (flying && flap) return Math.max(0, stamina - FLAP_COST * (dash ? 2 : 1));
        if (!flying && onGround) return Math.min(max, stamina + RECOVER);
        return stamina;
    }

    /** 疲れているか(尽きたら疲れ、TIRED_RECOVER まで戻ったら治る)。 */
    public static boolean tired(boolean tired, double stamina) {
        return tired(tired, stamina, STAMINA_MAX);
    }

    /** 同じ(最大 max)。 */
    public static boolean tired(boolean tired, double stamina, double max) {
        if (stamina <= 0) return true;
        return tired && stamina < max * TIRED_RECOVER;
    }

    /** 飛び立てるか: 地上で跳ぶキーを押し、疲れていない。 */
    public static boolean takesOff(boolean up, boolean onGround, boolean tired) {
        return up && onGround && !tired;
    }

    /**
     * 空での目標の速さ。look = 乗り手の見ている向き(長さ 1)、forward = 前の入力(正 = 前)、up = 跳ぶキー。
     * 羽ばたけば見ている向きへ(昇るキーで上へ)、羽ばたかなければ(疲れ・無入力・下向き)滑空して降りる。
     */
    public static Vec3 airTarget(Vec3 look, double forward, boolean up, boolean dash, boolean tired, float pitch) {
        return airTarget(look, forward, up, dash, tired, pitch, 1);
    }

    /** 同じ(飛ぶ・ダッシュの速さに mul を掛ける。強化の品)。 */
    public static Vec3 airTarget(Vec3 look, double forward, boolean up, boolean dash, boolean tired, float pitch, double mul) {
        boolean flap = flapping(up, forward, pitch, tired);
        double speed = (dash && !tired ? DASH_SPEED : FLY_SPEED) * mul;
        if (flap) {
            Vec3 v = forward > 0 ? look.scale(speed) : Vec3.ZERO;
            return up ? new Vec3(v.x, Math.max(v.y, ASCEND), v.z) : v;
        }
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() > 1e-6 ? flat.normalize() : Vec3.ZERO;
        if (forward > 0 && !tired && pitch >= DIVE_PITCH) {
            // 下を向いて前へ: 見ている向きへ滑り降りる(滑空より速い)
            Vec3 v = look.scale(speed);
            return new Vec3(v.x, Math.min(v.y, -GLIDE_FALL), v.z);
        }
        Vec3 h = flat.scale(forward > 0 ? GLIDE_SPEED : GLIDE_SPEED * 0.4);
        return new Vec3(h.x, -GLIDE_FALL, h.z);
    }

    /** 今の速さを目標へ寄せる。 */
    public static Vec3 approach(Vec3 now, Vec3 target) {
        return now.add(target.subtract(now).scale(ACCEL));
    }
}
