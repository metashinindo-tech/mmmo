package com.mmmo.mob.ai;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** 敵の技の時刻(tick): 溜め(予兆)・発動の後・硬直(隙)。表は tools/gen_mobs.py が動きと一緒に書く(data/mmmo/rpg/mob_moves/)。 */
public record MoveTiming(int windup, int active, int recover) {

    public static final Codec<MoveTiming> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 400).fieldOf("windup").forGetter(MoveTiming::windup),
            Codec.intRange(0, 400).fieldOf("active").forGetter(MoveTiming::active),
            Codec.intRange(0, 400).fieldOf("recover").forGetter(MoveTiming::recover)
    ).apply(i, MoveTiming::new));

    public int total() {
        return windup + active + recover;
    }
}
