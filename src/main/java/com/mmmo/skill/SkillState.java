package com.mmmo.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * プレイヤーの戦闘の記録(保存する物)。今は必殺ゲージだけ。クールタイムは保存しない(SkillRunner)。
 *
 * @param version 保存した時の形の版
 * @param gauge   必殺ゲージ(0〜SkillRunner.GAUGE_MAX)
 */
public record SkillState(int version, float gauge) {

    public static final int VERSION = 1;
    public static final SkillState NEW = new SkillState(VERSION, 0F);

    public static final Codec<SkillState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(SkillState::version),
            Codec.FLOAT.optionalFieldOf("gauge", 0F).forGetter(SkillState::gauge)
    ).apply(i, (v, g) -> new SkillState(VERSION, Math.max(0F, Math.min(SkillRunner.GAUGE_MAX, g)))));
}
