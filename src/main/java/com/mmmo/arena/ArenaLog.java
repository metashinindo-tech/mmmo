package com.mmmo.arena;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 闘技場の記録(プレイヤーごと。保存する): 勝ち・負け・引き分けの数と、印を受け取った日(現実の日。日本時間)とその日の枚数。
 */
public record ArenaLog(int wins, int losses, int draws, long day, int marksToday) {

    public static final ArenaLog NEW = new ArenaLog(0, 0, 0, 0L, 0);

    public static final Codec<ArenaLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("wins", 0).forGetter(ArenaLog::wins),
            Codec.INT.optionalFieldOf("losses", 0).forGetter(ArenaLog::losses),
            Codec.INT.optionalFieldOf("draws", 0).forGetter(ArenaLog::draws),
            Codec.LONG.optionalFieldOf("day", 0L).forGetter(ArenaLog::day),
            Codec.INT.optionalFieldOf("marks_today", 0).forGetter(ArenaLog::marksToday)
    ).apply(i, ArenaLog::new));

    /** today の残りの枚数(日が変わっていれば上限まで)。 */
    public int left(long today, int cap) {
        return Math.max(0, cap - (day == today ? marksToday : 0));
    }

    /** 試合の結果(1 = 勝ち、0 = 引き分け、−1 = 負け)と、受け取った印の枚数を足す。 */
    public ArenaLog with(int result, long today, int marks) {
        return new ArenaLog(wins + (result > 0 ? 1 : 0), losses + (result < 0 ? 1 : 0), draws + (result == 0 ? 1 : 0), today,
                (day == today ? marksToday : 0) + marks);
    }
}
