package com.mmmo.combat.hit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 打撃演出の定義(段階ごと)。正は data/mmmo/rpg/hit_feel/&lt;段階&gt;.json。
 *
 * @param stopTicks  ヒットストップ(tick)。攻撃した側と受けた側の動きだけを止める(サーバー全体は止めない)
 * @param shake      カメラの揺れ幅(度)
 * @param shakeTicks カメラの揺れの長さ(tick)
 * @param flash      閃光の大きさ(ブロック)
 * @param ring       衝撃の輪の大きさ(ブロック)
 * @param sparks     火花の数
 * @param volume     命中音の音量
 * @param pitch      命中音の高さ
 */
public record HitFeelDef(int stopTicks, float shake, int shakeTicks, float flash, float ring, int sparks, float volume, float pitch) {

    /** 既定値。JSON と同じ値にする(GameTest の hitFeelJsonMatchesDefaults が見張る)。ヒットストップは指示書の値(通常2・強4・必殺6)。他は私(AI)の判断。 */
    public static final HitFeelDef LIGHT = new HitFeelDef(1, 0.25F, 4, 1.05F, 1.1F, 8, 0.55F, 1.1F);
    public static final HitFeelDef HEAVY = new HitFeelDef(2, 0.6F, 6, 1.6F, 1.8F, 13, 0.7F, 0.95F);
    public static final HitFeelDef ULTIMATE = new HitFeelDef(3, 1.1F, 9, 2.2F, 3.0F, 22, 0.85F, 0.85F);

    public static final Codec<HitFeelDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, HitStop.MAX_TICKS).fieldOf("stop_ticks").forGetter(HitFeelDef::stopTicks),
            Codec.floatRange(0F, 10F).fieldOf("shake").forGetter(HitFeelDef::shake),
            Codec.intRange(0, 40).fieldOf("shake_ticks").forGetter(HitFeelDef::shakeTicks),
            Codec.floatRange(0F, 16F).fieldOf("flash").forGetter(HitFeelDef::flash),
            Codec.floatRange(0F, 16F).fieldOf("ring").forGetter(HitFeelDef::ring),
            Codec.intRange(0, 64).fieldOf("sparks").forGetter(HitFeelDef::sparks),
            Codec.floatRange(0F, 2F).fieldOf("volume").forGetter(HitFeelDef::volume),
            Codec.floatRange(0.5F, 2F).fieldOf("pitch").forGetter(HitFeelDef::pitch)
    ).apply(i, HitFeelDef::new));

    /** ヒットストップだけを抜いた定義(プレイヤーの通常攻撃。依頼者の指示 2026-12-23)。 */
    public HitFeelDef withoutStop() {
        return new HitFeelDef(0, shake, shakeTicks, flash, ring, sparks, volume, pitch);
    }

    /** 段階の既定値。 */
    public static HitFeelDef defaultOf(HitGrade grade) {
        return switch (grade) {
            case LIGHT -> LIGHT;
            case HEAVY -> HEAVY;
            case ULTIMATE -> ULTIMATE;
        };
    }
}
