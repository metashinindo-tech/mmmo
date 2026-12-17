package com.mmmo.playerclass;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import net.minecraft.server.level.ServerPlayer;

/**
 * 戦闘以外で入る経験値(依頼者の指示 2026-11-23: 採集・生産・釣り)。
 * 量 = その物のレベルの雑魚 1 体の経験値 × 割合 × 格下の減衰(敵を倒した時と同じ式)。割合は私の判断の初期値。
 */
public final class LifeExp {
    /** 採集 1 回・生産 1 回・釣り 1 匹(並の魚)の、雑魚 1 体に対する割合。 */
    public static final double GATHER = 0.5, CRAFT = 1.5, FISH = 1.0;

    private LifeExp() {}

    /** level の物で、雑魚 ratio 体分の経験値(格下の減衰あり)。 */
    public static long amount(int playerLevel, int level, double ratio) {
        if (level <= 0 || ratio <= 0) return 0;
        return Math.round(Baseline.mobExp(MobRole.MINION, level) * ratio * Baseline.rewardFactor(playerLevel, level));
    }

    /** 足す。足した量を返す。 */
    public static long grant(ServerPlayer p, int level, double ratio) {
        long exp = amount(Progression.get(p).level(), level, ratio);
        if (exp > 0) Progression.addExp(p, exp);
        return exp;
    }
}
