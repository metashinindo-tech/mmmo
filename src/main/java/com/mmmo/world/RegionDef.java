package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 地域の定義(data/mmmo/rpg/regions/&lt;名前&gt;.json)。P2b は推奨レベルと章だけ(同行補正と関所が使う)。境の形は地域が増える P3 で足す。
 *
 * @param levelMin 推奨レベルの下限(同行補正で、低いレベルの仲間をここまで上げる)
 * @param levelMax 推奨レベルの上限(同行補正で、高いレベルの仲間をここまで下げる)
 * @param chapter  この地域のメインクエストの章(序章 = 0)
 */
public record RegionDef(int levelMin, int levelMax, int chapter) {

    public static final Codec<RegionDef> CODEC = RecordCodecBuilder.<RegionDef>create(i -> i.group(
            Codec.intRange(1, 1000).fieldOf("level_min").forGetter(RegionDef::levelMin),
            Codec.intRange(1, 1000).fieldOf("level_max").forGetter(RegionDef::levelMax),
            Codec.intRange(0, 100).optionalFieldOf("chapter", 0).forGetter(RegionDef::chapter)
    ).apply(i, RegionDef::new)).validate(r -> r.levelMin() <= r.levelMax() ? DataResult.success(r) : DataResult.error(() -> "level_min が level_max より大きい"));
}
