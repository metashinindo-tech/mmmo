package com.mmmo.world.ruins;

import net.minecraft.network.chat.Component;

/**
 * 遺跡の呪い(4 枚目の黒い扉。依頼者の決定 2026-12-24「123で」の 2)。1 度受けると、帰るまで消えない。同じ呪いは 2 度出ない。
 * 呪い 1 つごとに、その後に袋へ入る品が GAIN ずつ増える。数値は私の判断の初期値。
 */
public enum Curse {
    HIDE, FANG, SWIFT, SWARM, WITHER, BURST;

    /** 呪い 1 つで増える袋の中身(割合)・黒い扉が出る確率。 */
    public static final double GAIN = 0.30, CHANCE = 0.5;
    /** 敵の体力・攻撃力・速さ、敵の数、体力の戻りの減り。 */
    public static final double HP = 0.25, ATTACK = 0.20, SPEED = 0.20, HEAL = 0.40;
    public static final int MORE = 2;
    /** 爆ぜる骸: 爆ぜるまで(tick)・半径・最大体力に対する傷。 */
    public static final int BURST_WAIT = 24;
    public static final double BURST_R = 2.6, BURST_HIT = 0.12;

    private String key() {
        return "mmmo.ruins.curse." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public Component title() {
        return Component.translatable(key());
    }

    public Component desc() {
        return Component.translatable(key() + ".desc");
    }
}
