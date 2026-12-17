package com.mmmo.desaria;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * デザリアが伸ばす物(成長・副効果・主効果の中身)。値は全部割合(攻撃力 +3% = 0.03)。
 * 能力値で済む物は Progression.applyStats が補正を付け、それ以外は Desarias の関数とイベントで掛ける。
 */
public enum DesariaStat implements StringRepresentable {
    ATTACK("attack"),
    SPELL("spell"),
    CRIT_CHANCE("crit_chance"),
    CRIT_DAMAGE("crit_damage"),
    HP("hp"),
    /** 瀕死(体力が基準表の low_hp 以下)の間、受ける傷の軽減。 */
    LOW_HP_REDUCTION("low_hp_reduction"),
    REDUCTION("reduction"),
    /** ガードの最中の、マナの消費の軽減。 */
    GUARD_COST("guard_cost"),
    SPEED("speed"),
    EVASION("evasion"),
    HEAL("heal"),
    MANA("mana"),
    MANA_REGEN("mana_regen"),
    /** 敵を倒した時のヴェル。 */
    VEL("vel"),
    /** 装備の落とし物の確率。 */
    DROP("drop"),
    /** 自分のスキルが付ける状態異常の持続。 */
    STATUS_DURATION("status_duration"),
    /** 状態異常の敵へ与える傷。 */
    STATUS_DAMAGE("status_damage"),
    COOLDOWN("cooldown"),
    /** 必殺技の威力。 */
    ULTIMATE("ultimate"),
    /** 必殺ゲージの増える量。 */
    GAUGE("gauge");

    public static final Codec<DesariaStat> CODEC = StringRepresentable.fromEnum(DesariaStat::values);

    private final String id;

    DesariaStat(String id) {
        this.id = id;
    }

    public String nameKey() {
        return "desaria.mmmo.stat." + id;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
