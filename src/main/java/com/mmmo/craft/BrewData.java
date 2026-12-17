package com.mmmo.craft;

import com.mmmo.core.balance.CardStat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 作った薬・料理の中身(データコンポーネント mmmo:brew)。作った時に決まる。
 *
 * @param level    レベル(主の素材の幅へ丸めた作り手のレベル)。店で買える薬・料理(品質 0)は NO_LEVEL(依頼者の指示 2026-11-27
 *                 「製作できる料理と薬はそのままで、買える薬だけレベルなくせ」): 前に買った物も読み込む時に NO_LEVEL になり、同じ中身ならレベルに関係なく重なる
 * @param power    回復薬・マナ薬の回復量(最大の割合)
 * @param boons    効き目(能力値の上がり。割合の % の整数)
 * @param duration 効き目の長さ(tick)
 * @param quality  品質(0〜1。表示用)
 */
public record BrewData(int level, float power, List<Boon> boons, int duration, float quality) {

    /** 買える薬・料理のレベル(無し)。 */
    public static final int NO_LEVEL = 0;

    public BrewData {
        if (quality <= 0F) level = NO_LEVEL;
    }

    /** 効き目 1つ。pct = 上がる量(%)。 */
    public record Boon(CardStat stat, int pct) {
        public static final Codec<Boon> CODEC = RecordCodecBuilder.create(i -> i.group(
                CardStat.CODEC.fieldOf("stat").forGetter(Boon::stat),
                Codec.intRange(1, 255).fieldOf("pct").forGetter(Boon::pct)
        ).apply(i, Boon::new));
    }

    public static final BrewData EMPTY = new BrewData(1, 0F, List.of(), 0, 0F);

    public static final Codec<BrewData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(BrewData::level),
            Codec.FLOAT.optionalFieldOf("power", 0F).forGetter(BrewData::power),
            Boon.CODEC.listOf().optionalFieldOf("boons", List.of()).forGetter(BrewData::boons),
            Codec.INT.optionalFieldOf("duration", 0).forGetter(BrewData::duration),
            Codec.FLOAT.optionalFieldOf("quality", 0F).forGetter(BrewData::quality)
    ).apply(i, (l, p, b, d, q) -> new BrewData(Math.max(NO_LEVEL, l), Math.max(0F, p), List.copyOf(b), Math.max(0, d), q)));

    public static final StreamCodec<RegistryFriendlyByteBuf, BrewData> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);
}
