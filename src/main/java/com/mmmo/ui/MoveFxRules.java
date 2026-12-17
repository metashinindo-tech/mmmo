package com.mmmo.ui;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 加速の演出の決まり(純関数。依頼者の指示 2026-11-26「移動の手触り。加速している時は演出を付けて世界の一体感を出す(ブレス オブ ザ ワイルドの馬)」)。
 * 対象: 馬のダッシュ(プレイヤーの走りは外した: 2026-11-26「通常のダッシュの演出は抜いて」)。演出: 足元の土煙と草しぶき(地面の材質で変える。加速の瞬間は大きく弾ける)・画面の端の風の筋・視野が広がる・音。
 * 描くのは client/fx/MoveFx。
 */
public final class MoveFxRules {

    private MoveFxRules() {}

    /** 加速の種類。 */
    public enum Kind {
        /** 馬のダッシュ。 */
        HORSE(1.0F, 3, 16, 1.12F, 0.75F, 0.45F);

        /** 強さ(0〜1。風の筋の濃さに掛ける)・1 tick の土煙の数・踏み込みの土煙の数・視野の倍率・風の筋の濃さの上限・風の音の大きさ。 */
        public final float strength;
        public final int dustPerTick, burst;
        public final float fov, streakAlpha, windVolume;

        Kind(float strength, int dustPerTick, int burst, float fov, float streakAlpha, float windVolume) {
            this.strength = strength;
            this.dustPerTick = dustPerTick;
            this.burst = burst;
            this.fov = fov;
            this.streakAlpha = streakAlpha;
            this.windVolume = windVolume;
        }
    }

    /** 足元の材質(土煙の見た目)。 */
    public enum Ground { SOIL, GRASS, SAND, SNOW, STONE, WATER, NONE }

    /** 入りと抜けの速さ(1 tick に動く割合)。入りは速く、抜けはゆっくり。 */
    public static final float RISE = 0.25F, FALL = 0.08F;

    /** 0〜1 の強さを 1 tick 進める。 */
    public static float step(float level, boolean on) {
        return on ? Math.min(1F, level + RISE) : Math.max(0F, level - FALL);
    }

    /** 視野の倍率(強さ level と、マイクラの「視野の効果」の設定 scale を掛ける)。 */
    public static float fov(Kind kind, float level, float scale) {
        return 1F + (kind.fov - 1F) * level * scale;
    }

    /** 足元の材質。feet = 足の高さのブロック(草花・雪の層・水)、below = その下のブロック。 */
    public static Ground ground(BlockState feet, BlockState below) {
        if (feet.getFluidState().isSource() || below.is(Blocks.WATER)) return Ground.WATER;
        if (feet.is(Blocks.SNOW) || below.is(Blocks.SNOW_BLOCK) || below.is(Blocks.POWDER_SNOW) || below.is(BlockTags.ICE)) return Ground.SNOW;
        if (below.is(BlockTags.SAND) || below.is(Blocks.GRAVEL) || below.is(Blocks.SANDSTONE) || below.is(Blocks.RED_SANDSTONE) || below.is(BlockTags.TERRACOTTA)) return Ground.SAND;
        if (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.MOSS_BLOCK) || below.is(BlockTags.LEAVES)) return Ground.GRASS;
        if (below.is(BlockTags.DIRT) || below.is(Blocks.MUD) || below.is(Blocks.DIRT_PATH) || below.is(Blocks.FARMLAND)) return Ground.SOIL;
        if (below.isAir()) return Ground.NONE;
        return Ground.STONE;
    }

    /** 材質ごとの土煙の濃さ(石の上は薄く、砂と雪は濃く)。 */
    public static float dustScale(Ground g) {
        return switch (g) {
            case SAND, SNOW -> 1.3F;
            case SOIL -> 1.0F;
            case GRASS -> 0.7F;
            case STONE -> 0.5F;
            case WATER -> 1.0F;
            case NONE -> 0F;
        };
    }
}
