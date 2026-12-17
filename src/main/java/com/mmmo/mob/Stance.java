package com.mmmo.mob;

/**
 * 敵の構え(頭の上に印を出す)。崩し方: 攻め → パリィ、守り → 強攻撃、溜め → スキル(指示書「構え崩し」)。
 * 崩すと大きな隙(MmmoMob.BREAK_TICKS の間、動けず、受ける傷が増える)。
 */
public enum Stance {
    NONE, ATTACK, GUARD, CHARGE;

    public static Stance byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : NONE;
    }
}
