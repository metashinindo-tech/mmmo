package com.mmmo.passive;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * パッシブスキル(data/mmmo/rpg/passives/&lt;id&gt;.json。tools/gen_passives.py が書く。依頼者の指示 2026-11-16)。
 *
 * @param tier    normal(通常・町の巻物屋)・rare(レア・露天商)・hidden(隠れ・条件は非公開)
 * @param level   値段の目安のレベル
 * @param effects 効き目(Passives が読む。形は gen_passives.py の頭の説明)
 * @param counter 隠れ: 数える物(kill_〜・dodge・parry・guard_hit・skill_lowmana・craft_star3・hurt_low)
 * @param need    隠れ: 覚えるまでの数
 * @param quest   レア: 終えると書を貰えるサブクエ(露天商でも買える。依頼者の指示 2026-11-16)
 */
public record PassiveDef(String tier, int level, List<Effect> effects, String counter, long need, String quest) {

    public static final String NORMAL = "normal", RARE = "rare", HIDDEN = "hidden";

    /** 効き目 1 つ(type = stat・affix・hit・guard・kill・special)。 */
    public record Effect(String type, String key, double value) {
        public static final Codec<Effect> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Effect::type),
                Codec.STRING.fieldOf("key").forGetter(Effect::key),
                Codec.DOUBLE.fieldOf("value").forGetter(Effect::value)
        ).apply(i, Effect::new));
    }

    public static final Codec<PassiveDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("tier").forGetter(PassiveDef::tier),
            Codec.INT.optionalFieldOf("level", 1).forGetter(PassiveDef::level),
            Effect.CODEC.listOf().fieldOf("effects").forGetter(PassiveDef::effects),
            Codec.STRING.optionalFieldOf("counter", "").forGetter(PassiveDef::counter),
            Codec.LONG.optionalFieldOf("need", 0L).forGetter(PassiveDef::need),
            Codec.STRING.optionalFieldOf("quest", "").forGetter(PassiveDef::quest)
    ).apply(i, PassiveDef::new));

    public static String nameKey(String id) {
        return "passive.mmmo." + id;
    }

    public static String descKey(String id) {
        return "passive.mmmo." + id + ".desc";
    }
}
