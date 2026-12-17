package com.mmmo.mob.ai;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * ボスの型と、技の連携・溜めの変化(2026-11-30。依頼者の指示「4 と 5 は入れて」= 連携とタメの変化・ボスごとに尖らせる)。
 * 表は data/mmmo/rpg/boss_styles/&lt;モブ&gt;.json。無いモブは今のまま(型なし・連携なし・溜めの変化なし)。
 * <ul>
 * <li>style: 一言の型(突進・狩人・重撃・術・空中・地中・搦め手・守り など)。表の読み手のための名前で、動きは下の数で決まる。</li>
 * <li>weights: 技の選ばれやすさの倍率(技の名前 → 倍。書かない技は 1)。型に合う技を上げ、合わない技を下げる。</li>
 * <li>combos: 技の後隙の at tick 目で、chance の割合で次の技へ繋ぐ(後隙を切って、すぐ次の構えへ)。</li>
 * <li>holds: 構えの途中(HOLD_AT の所)で、chance の割合で min〜max tick だけ動きを止めてから振る(早く避けた相手に当たる)。予兆の範囲もその分長く出る。</li>
 * <li>windup・recover・area(2026-11-30。依頼者の決定「技の性質を型で変える」): 全部の技の構え・後隙・範囲の倍。構えは動きの再生の速さも合わせる。</li>
 * </ul>
 */
public record BossStyle(String style, Map<String, Float> weights, List<Combo> combos, Map<String, Hold> holds, float windup, float recover, float area) {

    /** 溜めの変化で止める所(構えの長さの割合)。 */
    public static final float HOLD_AT = 0.6F;
    /** 連携の次の技は、間合いの上限のこの倍まで許す(少し遠くても繋ぐ)。 */
    public static final double COMBO_REACH = 1.15;

    public record Combo(String from, String to, float chance, int at) {
        public static final Codec<Combo> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("from").forGetter(Combo::from),
                Codec.STRING.fieldOf("to").forGetter(Combo::to),
                Codec.floatRange(0F, 1F).fieldOf("chance").forGetter(Combo::chance),
                Codec.intRange(0, 100).optionalFieldOf("at", 2).forGetter(Combo::at)
        ).apply(i, Combo::new));
    }

    public record Hold(float chance, int min, int max) {
        public static final Codec<Hold> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0F, 1F).fieldOf("chance").forGetter(Hold::chance),
                Codec.intRange(1, 60).fieldOf("min").forGetter(Hold::min),
                Codec.intRange(1, 60).fieldOf("max").forGetter(Hold::max)
        ).apply(i, Hold::new));
    }

    public static final Codec<BossStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("style", "").forGetter(BossStyle::style),
            Codec.unboundedMap(Codec.STRING, Codec.floatRange(0F, 10F)).optionalFieldOf("weights", Map.of()).forGetter(BossStyle::weights),
            Combo.CODEC.listOf().optionalFieldOf("combos", List.of()).forGetter(BossStyle::combos),
            Codec.unboundedMap(Codec.STRING, Hold.CODEC).optionalFieldOf("holds", Map.of()).forGetter(BossStyle::holds),
            Codec.floatRange(0.5F, 2F).optionalFieldOf("windup", 1F).forGetter(BossStyle::windup),
            Codec.floatRange(0.5F, 2F).optionalFieldOf("recover", 1F).forGetter(BossStyle::recover),
            Codec.floatRange(0.5F, 2F).optionalFieldOf("area", 1F).forGetter(BossStyle::area)
    ).apply(i, BossStyle::new));

    public static final RpgJsonLoader<BossStyle> LOADER = new RpgJsonLoader<>("boss_styles", CODEC, Map.of());

    @Nullable
    public static BossStyle of(String mob) {
        return LOADER.get(Mmmo.id(mob));
    }

    public float weight(String move) {
        return weights.getOrDefault(move, 1F);
    }

    @Nullable
    public Hold hold(String move) {
        return holds.get(move);
    }
}
