package com.mmmo.combat.mana;

import net.minecraft.util.Mth;

/**
 * マナの統合の計算(純関数)。MP とスタミナを単一の「マナ」にする。
 * 正は Iron's Spells のマナ。Epic Fight のスタミナは、その写し(マナの割合 × 最大スタミナ)として毎 tick 上書きする。
 * Epic Fight 側でスタミナが増減したら(回避・ガード・技の消費、スタミナを返す技)、その差を割合でマナへ反映する。
 * Epic Fight 自身のスタミナ回復は止める(ManaBridgeEvents)。回復はマナの回復だけにする。
 */
public final class ManaBridge {

    /** これ以下の差は変化なしと見なす(浮動小数の誤差)。 */
    public static final float EPSILON = 1.0E-4F;

    /** 反映後のマナと、Epic Fight に設定するスタミナ。 */
    public record Result(float mana, float stamina) {}

    private ManaBridge() {}

    /**
     * @param expected   前回こちらが設定したスタミナ。初回や最大値が変わった直後は Float.NaN(差を取らない)
     * @param stamina    今の Epic Fight のスタミナ
     * @param maxStamina Epic Fight の最大スタミナ
     * @param mana       今の Iron's Spells のマナ
     * @param maxMana    Iron's Spells の最大マナ
     */
    public static Result reconcile(float expected, float stamina, float maxStamina, float mana, float maxMana) {
        return reconcile(expected, stamina, maxStamina, mana, maxMana, 1F);
    }

    /** spendScale = Epic Fight 側で減った分(消費)に掛ける倍率(盾を持った騎士のガード中は 1 より小さい。combat/weapon/Shield)。増えた分には掛けない。 */
    public static Result reconcile(float expected, float stamina, float maxStamina, float mana, float maxMana, float spendScale) {
        if (maxStamina <= 0F || maxMana <= 0F) return new Result(mana, stamina);
        float m = Mth.clamp(mana, 0F, maxMana);
        if (!Float.isNaN(expected)) {
            float delta = stamina - expected;
            if (delta < 0F) delta *= spendScale;
            if (Math.abs(delta) > EPSILON) m = Mth.clamp(m + delta * (maxMana / maxStamina), 0F, maxMana);
        }
        return new Result(m, m / maxMana * maxStamina);
    }
}
