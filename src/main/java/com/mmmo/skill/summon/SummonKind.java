package com.mmmo.skill.summon;

import org.jetbrains.annotations.Nullable;

/**
 * 召喚士が呼ぶ物の種類(依頼者の決定 2026-11-22: 前に消したデザリアの召喚を戻して使う)。数値は私の判断(デザリアの召喚の下級の値のまま)。
 * 傷 = 持ち主の攻撃力 × damage(1 回)、間隔 = interval tick、体力 = 持ち主の最大体力 × health、count = 1 回に呼ぶ数、range = 攻撃の届く距離(弾は射程)。
 */
public enum SummonKind {
    /** 獣: 駆けて噛みつく(狼の姿)。 */
    BEAST("beast", 1, 0.8, 20, 0.6, 2.2),
    /** 浮かぶ刃: 持ち主の周りを回り、突っ込んで斬る。 */
    BLADE("blade", 2, 0.5, 30, 0.3, 1.6),
    /** 盾: 持ち主の傷を肩代わりする(Summons.onDamage)。近くの敵を打つ。 */
    SHIELD("shield", 1, 0.4, 40, 1.0, 2.0),
    /** 結晶: 離れて光の弾を撃つ。 */
    CRYSTAL("crystal", 2, 0.5, 40, 0.3, 12.0),
    /** 精霊(精霊使い。2026-11-22): 選んだ属性(火・水・風・土)の精霊。離れた敵へ属性の力を飛ばす(Summons.spiritHit)。 */
    SPIRIT("spirit", 2, 0.6, 30, 0.4, 10.0);

    private final String id;
    public final int count, interval;
    public final double damage, health, range;

    SummonKind(String id, int count, double damage, int interval, double health, double range) {
        this.id = id;
        this.count = count;
        this.damage = damage;
        this.interval = interval;
        this.health = health;
        this.range = range;
    }

    public String id() {
        return id;
    }

    @Nullable
    public static SummonKind of(String id) {
        for (SummonKind k : values()) if (k.id.equals(id)) return k;
        return null;
    }
}
