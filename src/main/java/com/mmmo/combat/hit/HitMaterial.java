package com.mmmo.combat.hit;

/** 当たった相手の材質(打撃演出で重ねる音の種類)。クライアントは相手の実体から引く(通信に載せない)。 */
public enum HitMaterial {
    /** 肉(獣・人)。 */
    FLESH,
    /** ぷよぷよした物(スライム)。 */
    SLIME,
    /** 硬い物(岩・鎧)。 */
    HARD
}
