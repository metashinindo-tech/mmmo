package com.mmmo.casino.table;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** 机 1 つの遊びの進行(サーバー)。押された場所と毎 tick を受ける。 */
public interface TableGame {

    /** 机の上の (u, v) を押した。 */
    void click(ServerPlayer p, double u, double v);

    /** 毎 tick。 */
    void tick(ServerLevel level);

    /** 抜ける人の後始末(受付の間の賭けを返す、など)。 */
    void logout(ServerPlayer p);

    /** 今の様子を p へ送る。 */
    void send(ServerPlayer p);

    /** 遊びの途中か(様子を定期的に送り直す)。 */
    boolean active();

    /** 誰も遊んでいない間も様子を送り続けるか(魔物レース・闘技: 次の回の顔ぶれと倍率を、賭ける前から机に出す)。 */
    default boolean always() {
        return false;
    }
}
