package com.mmmo.desaria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;

/**
 * 願いの定義(data/mmmo/rpg/desaria/wishes/<名前>.json。tools/gen_desaria.py が書く。JSON だけが正)。
 *
 * @param growth   P2c の成長(レベル 1 つごとの量)。作り直し(2026-11-13)の後は使わない(強さは補正のランク・部品・武器の性能で決まる)
 * @param records  行動の集計からの傾向の重み(点 = Σ 集計 × 重み。進化の候補の 1 つの願いを決める)
 * @param stats    補正のランクを上げやすいステータスの重み(Stat の名前 → 重み)
 * @param titles   銘の候補(言語ファイルの desaria.mmmo.title.<名前>)
 * @param motifs   モチーフ名の候補(言語ファイルの desaria.mmmo.motif.<名前>)
 * @param ultimate 必殺スキルの型(strike = 今の武器の一撃、state・field・summon = 見本の必殺技)
 * @param hidden   最後の形態の隠し条件の候補("集計:数")
 */
public record WishDef(Map<DesariaStat, Double> growth, Map<String, Double> records, Map<String, Double> stats, List<String> titles, List<String> motifs,
                      String ultimate, List<String> hidden) {

    public static final Codec<WishDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(DesariaStat.CODEC, Codec.doubleRange(0, 10)).optionalFieldOf("growth", Map.of()).forGetter(WishDef::growth),
            Codec.unboundedMap(Codec.STRING, Codec.doubleRange(0, 1e6)).optionalFieldOf("records", Map.of()).forGetter(WishDef::records),
            Codec.unboundedMap(Codec.STRING, Codec.doubleRange(0, 100)).optionalFieldOf("stats", Map.of()).forGetter(WishDef::stats),
            Codec.STRING.listOf().optionalFieldOf("titles", List.of()).forGetter(WishDef::titles),
            Codec.STRING.listOf().optionalFieldOf("motifs", List.of()).forGetter(WishDef::motifs),
            Codec.STRING.optionalFieldOf("ultimate", "strike").forGetter(WishDef::ultimate),
            Codec.STRING.listOf().optionalFieldOf("hidden", List.of()).forGetter(WishDef::hidden)
    ).apply(i, WishDef::new));

    /** 集計からの点。 */
    public double score(Map<String, Long> counts) {
        double sum = 0;
        for (Map.Entry<String, Double> e : records.entrySet()) sum += counts.getOrDefault(e.getKey(), 0L) * e.getValue();
        return sum;
    }
}
