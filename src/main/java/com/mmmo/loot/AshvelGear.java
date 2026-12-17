package com.mmmo.loot;

import com.mmmo.core.balance.MobRole;

/**
 * 灰都の装備の落とし物(依頼者の決定 2026-12-09「灰都のダンジョンとボスの落とし物を増やす」)。
 * Lv51〜60 の装備は、店(Lv50 まで)・生産(Lv50 まで)・野の敵(Lv50 まで。灰都に狩場は無い)では手に入らないので、
 * Lv51 以上の敵(天空の島の敵と主・灰の不死鳥・灰の槍騎士・火口の竜・灰に沈む王)の落とす割合を上げ、ボスは複数落とす(呼ばれた手下は今までどおり何も落とさない)。
 * 割合と数は私の判断(雑魚 8% → 24%、精鋭 32% → 64%、ボス 1 つ → 3 つ)。装備のレベルは今までどおり敵のレベル。
 */
public final class AshvelGear {

    /** この敵のレベルから上が対象。 */
    public static final int FROM_LEVEL = 51;
    /** 落とす割合の倍率(雑魚・精鋭)。 */
    public static final double MINION_SCALE = 3.0, ELITE_SCALE = 2.0;
    /** ボスが落とす装備の数(1 人あたり。1 つずつ別に抽選)。 */
    public static final int BOSS_PIECES = 3;

    /** 落とす割合に掛ける倍率。 */
    public static double scale(MobRole role, int mobLevel) {
        if (mobLevel < FROM_LEVEL) return 1.0;
        return switch (role) {
            case MINION -> MINION_SCALE;
            case ELITE -> ELITE_SCALE;
            default -> 1.0;
        };
    }

    /** 抽選の回数。 */
    public static int pieces(MobRole role, int mobLevel) {
        return mobLevel >= FROM_LEVEL && role == MobRole.BOSS ? BOSS_PIECES : 1;
    }

    private AshvelGear() {
    }
}
