package com.mmmo.mob;

import com.mmmo.core.balance.MobRole;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;

/**
 * 敵の定義(data/mmmo/rpg/mobs/&lt;名前&gt;.json)。体力・攻撃力・経験値は基準表(Baseline)の役割とレベルから出し、ここの倍率を掛ける。
 *
 * @param role     役割(雑魚・精鋭・ボス)
 * @param level    既定のレベル(出現表が上書きする)
 * @param tier     強靱の段階
 * @param hpScale  体力の倍率
 * @param atkScale 攻撃力の倍率
 * @param speed    移動の速さ(能力値 movement_speed)
 * @param resist   状態異常の耐性(効果の名前 → 0〜1。1 で無効。持続が (1 - 耐性) 倍になる)
 * @param elements 属性の守り(属性の名前 → 雑魚の体力の割合。+ = 耐性: 属性の分から引く、− = 弱点: その属性を含む攻撃に足す。Wynncraft の Def・Weak。2026-11-16)。
 *                 無ければ棲む地域の既定(combat/element/Elements)
 * @param attackElement 攻撃の属性(属性の名前。"" なら棲む地域の属性)
 */
public record MobDef(MobRole role, int level, PoiseTier tier, float hpScale, float atkScale, float speed, Map<String, Float> resist, Map<String, Float> elements,
                     String attackElement) {

    public MobDef(MobRole role, int level, PoiseTier tier, float hpScale, float atkScale, float speed, Map<String, Float> resist) {
        this(role, level, tier, hpScale, atkScale, speed, resist, Map.of(), "");
    }

    public static final Codec<MobDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            MobRole.CODEC.fieldOf("role").forGetter(MobDef::role),
            Codec.intRange(1, 100).fieldOf("level").forGetter(MobDef::level),
            PoiseTier.CODEC.fieldOf("tier").forGetter(MobDef::tier),
            Codec.floatRange(0.05F, 50F).optionalFieldOf("hp_scale", 1F).forGetter(MobDef::hpScale),
            Codec.floatRange(0F, 50F).optionalFieldOf("atk_scale", 1F).forGetter(MobDef::atkScale),   // 0 = 攻撃しない(灰の頁。2026-11-20)
            Codec.floatRange(0F, 1F).optionalFieldOf("speed", 0.25F).forGetter(MobDef::speed),
            Codec.unboundedMap(Codec.STRING, Codec.floatRange(0F, 1F)).optionalFieldOf("resist", Map.of()).forGetter(MobDef::resist),
            Codec.unboundedMap(Codec.STRING, Codec.floatRange(-1F, 3F)).optionalFieldOf("elements", Map.of()).forGetter(MobDef::elements),
            Codec.STRING.optionalFieldOf("attack_element", "").forGetter(MobDef::attackElement)
    ).apply(i, MobDef::new));

    public float resistOf(String effect) {
        return resist.getOrDefault(effect, 0F);
    }
}
