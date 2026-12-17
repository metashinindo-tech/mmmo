package com.mmmo.casino;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * カジノのコインの記録(添付データ mmmo:casino。死んでも残る)。コインは数だけで持ち、物にはしない(人に渡せない・売れない = ヴェルに戻せない)。
 * 形を変える時は VERSION を上げる。
 */
public record CasinoData(int version, long coins) {

    public static final int VERSION = 1;
    public static final CasinoData NEW = new CasinoData(VERSION, 0L);

    public static final Codec<CasinoData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(CasinoData::version),
            Codec.LONG.optionalFieldOf("coins", 0L).forGetter(CasinoData::coins)
    ).apply(i, (version, coins) -> new CasinoData(VERSION, Math.max(0L, coins))));
}
