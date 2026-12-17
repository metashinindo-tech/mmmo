package com.mmmo.loot;

import com.mmmo.playerclass.Stat;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 装備の補正値(追加効果の行)の種類。Wynncraft の補正値(ID)を土台にした物(属性の物は 2026-11-16 に足した)。
 * 数値は基準表(Baseline.affixValue。基準値と出やすさは baseline.json の growth.affix.ids)。
 */
public enum AffixType implements StringRepresentable {
    STRENGTH("str", Stat.STRENGTH, Scale.STAT),
    INTELLECT("int", Stat.INTELLECT, Scale.STAT),
    DEXTERITY("dex", Stat.DEXTERITY, Scale.STAT),
    DEFENSE("def", Stat.DEFENSE, Scale.STAT),
    AGILITY("agi", Stat.AGILITY, Scale.STAT),
    MAX_HP("max_hp", null, Scale.HP),
    MAX_MANA("max_mana", null, Scale.MANA),
    CRIT_DAMAGE("crit_damage", null, Scale.PCT),
    // ---- Wynncraft 式で足した種類
    /** 通常攻撃の傷 +割合。 */
    MELEE_PCT("melee_pct", null, Scale.PCT),
    /** 通常攻撃の傷 +固定(1 回の命中ごと)。 */
    MELEE_RAW("melee_raw", null, Scale.DPS),
    /** スキルの傷 +割合。 */
    SPELL_PCT("spell_pct", null, Scale.PCT),
    /** スキルの傷 +固定(1 回の命中ごと)。 */
    SPELL_RAW("spell_raw", null, Scale.DPS),
    /** スキルの枠 1〜4 のマナの消費 −割合。 */
    SPELL_COST_1("spell_cost_1", null, Scale.PCT),
    SPELL_COST_2("spell_cost_2", null, Scale.PCT),
    SPELL_COST_3("spell_cost_3", null, Scale.PCT),
    SPELL_COST_4("spell_cost_4", null, Scale.PCT),
    /** 5 秒ごとに体力を回復(量)。 */
    HP_REGEN("hp_regen", null, Scale.HP),
    /** 通常攻撃が当たると体力を回復(量)。 */
    LIFE_STEAL("life_steal", null, Scale.HP),
    /** 5 秒ごとにマナを回復(量)。 */
    MANA_REGEN("mana_regen", null, Scale.MANA),
    /** 通常攻撃が当たるとマナを回復(量)。 */
    MANA_STEAL("mana_steal", null, Scale.MANA),
    /** 移動速度 +割合。 */
    WALK_SPEED("walk_speed", null, Scale.PCT),
    /** 通常攻撃が当たると 3 秒かけて傷(合計の量)。 */
    POISON("poison", null, Scale.DPS),
    /** 倒した敵が確率で爆発し、周りの敵に傷。 */
    EXPLODING("exploding", null, Scale.PCT),
    /** 近接の攻撃を受けると、相手へ受けた傷の割合を返す。 */
    THORNS("thorns", null, Scale.PCT),
    /** 弾や魔法を受けると、相手へ受けた傷の割合を返す。 */
    REFLECTION("reflection", null, Scale.PCT),
    /** 装備の落とし物の確率 +割合。 */
    LOOT_BONUS("loot_bonus", null, Scale.PCT),
    /** 通常攻撃が当たると確率でヴェルを盗む。 */
    STEALING("stealing", null, Scale.PCT),
    /** 敵を倒した経験値 +割合(依頼には効かない)。 */
    XP_BONUS("xp_bonus", null, Scale.PCT),
    /** 攻撃速度 ±段(依頼者の決定 2026-11-13。Wynncraft と同じく個体差なし。combat/weapon/AttackSpeed)。 */
    ATTACK_SPEED("attack_speed", null, Scale.TIER),
    // ---- 属性(依頼者の決定 2026-11-16: Wynncraft と同じ。上の「属性の物は入れない」は置き換え。combat/element/Elements)
    /** その属性の傷 +割合(武器の属性の分だけに効く)。 */
    EARTH_DAMAGE("earth_damage", null, Scale.PCT),
    THUNDER_DAMAGE("thunder_damage", null, Scale.PCT),
    WATER_DAMAGE("water_damage", null, Scale.PCT),
    FIRE_DAMAGE("fire_damage", null, Scale.PCT),
    AIR_DAMAGE("air_damage", null, Scale.PCT),
    /** その属性の守り +割合(Wynncraft と同じく、防具の素の守りの合計の絶対値に掛けて足す。素が無ければ効かない)。 */
    EARTH_DEFENSE("earth_defense", null, Scale.PCT),
    THUNDER_DEFENSE("thunder_defense", null, Scale.PCT),
    WATER_DEFENSE("water_defense", null, Scale.PCT),
    FIRE_DEFENSE("fire_defense", null, Scale.PCT),
    AIR_DEFENSE("air_defense", null, Scale.PCT),
    /** 全属性の傷 +割合(Wynncraft の Elemental Damage %)。 */
    ELEMENTAL_DAMAGE("elemental_damage", null, Scale.PCT),
    /** 全属性の守り +割合(Wynncraft の Elemental Defence %)。 */
    ELEMENTAL_DEFENSE("elemental_defense", null, Scale.PCT);

    /** 基準値に掛ける物。STAT = ステータスの点の式、HP = 想定の体力、MANA = 想定のマナ、PCT = そのまま(割合)、DPS = 想定の秒間ダメージ、TIER = 段(基準値そのまま。個体差なし)。 */
    public enum Scale { STAT, HP, MANA, PCT, DPS, TIER }

    public static final Codec<AffixType> CODEC = StringRepresentable.fromEnum(AffixType::values);
    private final String id;
    private final Stat stat;
    private final Scale scale;

    AffixType(String id, Stat stat, Scale scale) {
        this.id = id;
        this.stat = stat;
        this.scale = scale;
    }

    /** ステータスの行ならそのステータス。違えば null。 */
    /** 属性の傷・属性の守り(全属性を含む)か。装備の追加効果には付けない(依頼者の指示 2026-11-28)。前に付いた装備の行は残って効く。 */
    /** 消した種類(盗み。依頼者の指示 2026-12-09「盗み消して」)。付かず、前の装備の行は読む時に外す(GearData)。 */
    public boolean removed() {
        return this == STEALING;
    }

    public boolean element() {
        return name().endsWith("_DAMAGE") && this != CRIT_DAMAGE || name().endsWith("_DEFENSE") && this != DEFENSE;
    }

    public Stat stat() {
        return stat;
    }

    public Scale scale() {
        return scale;
    }

    /** 基準表の名前(baseline.json の growth.affix.ids の鍵)。 */
    public String id() {
        return id;
    }

    /** 表示のキー(affix.mmmo.&lt;名前&gt;。引数は数値)。 */
    public String nameKey() {
        return "affix.mmmo." + id;
    }

    /** スキルの枠(0〜3)のマナの消費の種類。 */
    public static AffixType spellCost(int slot) {
        return switch (slot) {
            case 0 -> SPELL_COST_1;
            case 1 -> SPELL_COST_2;
            case 2 -> SPELL_COST_3;
            default -> SPELL_COST_4;
        };
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
