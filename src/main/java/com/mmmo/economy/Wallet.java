package com.mmmo.economy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 所持金(通貨ヴェル)の記録(添付データ mmmo:wallet。死んでも残る。死亡で失わない)。形を変える時は VERSION を上げる。
 *
 * @param version 保存した時の形の版
 * @param vel     所持金
 */
public record Wallet(int version, long vel) {

    public static final int VERSION = 1;
    public static final Wallet NEW = new Wallet(VERSION, 0L);

    public static final Codec<Wallet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(Wallet::version),
            Codec.LONG.optionalFieldOf("vel", 0L).forGetter(Wallet::vel)
    ).apply(i, (version, vel) -> new Wallet(VERSION, Math.max(0L, vel))));
}
