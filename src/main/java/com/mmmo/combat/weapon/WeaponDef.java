package com.mmmo.combat.weapon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/**
 * 武器ごとの強攻撃の定義(data/mmmo/rpg/weapons/&lt;アイテム名&gt;.json)。コンボの並びは武器型(WeaponTypes)が決める。
 *
 * @param charge         溜めの構えの動き(動きの表の名前)。この動きの長さが、溜められる最大の時間
 * @param heavy          放つ動き(動きの表の名前)
 * @param minChargeTicks これより早く離しても、ここまでは溜める(押してすぐ出る強攻撃にしない)
 * @param heavyScaleMin  溜めなしの威力の倍率(武器の攻撃力に掛ける)
 * @param heavyScaleMax  最大まで溜めた時の倍率
 * @param manaRegen      ある時は、強攻撃が瞑想になる(放つ動きは当たりの無い action。離した時にマナの回復が上がる)。杖
 */
public record WeaponDef(String charge, String heavy, int minChargeTicks, float heavyScaleMin, float heavyScaleMax, Optional<ManaRegen> manaRegen) {

    /**
     * 瞑想で上がるマナの回復。続く時間は溜めた割合で伸びる。
     *
     * @param multiplier マナの回復の倍率(Iron's Spells の mana_regen に掛ける)
     * @param minTicks   溜めなしで続く tick
     * @param maxTicks   最大まで溜めた時に続く tick
     */
    public record ManaRegen(float multiplier, int minTicks, int maxTicks) {
        public static final Codec<ManaRegen> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(1F, 10F).fieldOf("multiplier").forGetter(ManaRegen::multiplier),
                Codec.intRange(1, 12000).fieldOf("min_ticks").forGetter(ManaRegen::minTicks),
                Codec.intRange(1, 12000).fieldOf("max_ticks").forGetter(ManaRegen::maxTicks)
        ).apply(i, ManaRegen::new));

        /** 溜めた割合(0〜1)から続く tick。 */
        public int ticks(float ratio) {
            float r = Math.max(0F, Math.min(1F, ratio));
            return Math.round(minTicks + (maxTicks - minTicks) * r);
        }
    }

    public static final Codec<WeaponDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("charge").forGetter(WeaponDef::charge),
            Codec.STRING.fieldOf("heavy").forGetter(WeaponDef::heavy),
            Codec.intRange(0, 40).fieldOf("min_charge_ticks").forGetter(WeaponDef::minChargeTicks),
            Codec.floatRange(0.1F, 20F).fieldOf("heavy_scale_min").forGetter(WeaponDef::heavyScaleMin),
            Codec.floatRange(0.1F, 20F).fieldOf("heavy_scale_max").forGetter(WeaponDef::heavyScaleMax),
            ManaRegen.CODEC.optionalFieldOf("mana_regen").forGetter(WeaponDef::manaRegen)
    ).apply(i, WeaponDef::new));

    /**
     * 既定値。溜めなし 1.6 倍・最大 2.6 倍(私の判断)。
     * 基準: 剣の通常攻撃は1発 6.8 相当で秒間 14。溜めなしの強攻撃は 0.2 + 0.6 秒で 1.6 発ぶん(秒間 ≒ 13.6)、最大溜めは 1.0 + 0.6 秒で 2.6 発ぶん(秒間 ≒ 11)。
     * 連打しても通常攻撃を超えない。強攻撃の価値は一撃の重さ(強靱削り・構え崩し)に置く。
     */
    public static WeaponDef defaultOf(String charge, String heavy) {
        return new WeaponDef(charge, heavy, 4, 1.6F, 2.6F, Optional.empty());
    }

    /** 瞑想の既定値(依頼者の決定: 2 倍・最大 10 秒)。溜めなしの 3 秒は私の判断。威力の倍率は使わない。 */
    public static WeaponDef meditationOf(String charge, String end) {
        return new WeaponDef(charge, end, 4, 1F, 1F, Optional.of(new ManaRegen(2F, 60, 200)));
    }

    /** 溜めた割合(0〜1)から威力の倍率。 */
    public float scale(float ratio) {
        float r = Math.max(0F, Math.min(1F, ratio));
        return heavyScaleMin + (heavyScaleMax - heavyScaleMin) * r;
    }
}
