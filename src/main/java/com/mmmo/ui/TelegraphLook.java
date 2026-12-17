package com.mmmo.ui;

/**
 * 攻撃の予兆の地面の印の色(純関数。描画は client/fx/TelegraphFx。依頼者の指示 2026-11-24: 手本の動画のボスの予兆のように、ドット調で
 * 「最初は少し薄い赤 → 発動が迫るにつれ真ん中から外へ濃い赤が埋まって伸びる → 発動と同時に真っ赤」)。全部の敵の予兆で使う。
 * ドット調: 升(client の CELL)ごとに 1 色で、濃さと色は段で変わる(なめらかに混ぜない)。縁は動画と同じぎざぎざの明るい帯で、発動が迫るほど太く濃くなる。
 * 色は ARGB で返す(透明は 0)。
 */
public final class TelegraphLook {

    /** 段の数(濃さを何段で上げるか)。 */
    public static final int STEPS = 6;
    /** 下地(まだ埋まっていない所): 薄い赤。濃さは t = 0 → 1 で BASE_A0 → BASE_A1。 */
    public static final int BASE_RGB = 0xF07878;
    public static final float BASE_A0 = 0.12F, BASE_A1 = 0.28F;
    /** 埋まった所: 濃い赤。濃さは FILL_A0 → FILL_A1。 */
    public static final int FILL_RGB = 0xA80C16;
    public static final float FILL_A0 = 0.32F, FILL_A1 = 0.68F;
    /** 埋まる前線(今埋まっている所の外側の帯): 明るい赤。幅は順番の 0〜1 の中で。 */
    public static final int FRONT_RGB = 0xFF5A5A;
    public static final float FRONT_W = 0.07F, FRONT_A = 0.62F;
    /** 縁のぎざぎざの帯: 外側の明るい色と内側の色。太さ(ブロック)は RIM0 → RIM1、歯の深さは太さの TOOTH。 */
    public static final int RIM_OUT_RGB = 0xFF8C8C, RIM_IN_RGB = 0xE83848;
    public static final float RIM0 = 0.2F, RIM1 = 0.85F, TOOTH = 0.45F, RIM_A0 = 0.30F, RIM_A1 = 0.85F;
    /** 発動の真っ赤。 */
    public static final int FLASH_RGB = 0xFF1818;
    public static final float FLASH_A = 0.82F;

    private TelegraphLook() {}

    /** 0〜1 を STEPS 段に丸める(段で変わる)。 */
    public static float step(float v) {
        float c = Math.max(0F, Math.min(1F, v));
        return (float) Math.floor(c * STEPS) / STEPS;
    }

    /**
     * 升 1 つの色。
     *
     * @param t     発動までの進み(0 = 出た時、1 = 発動)
     * @param edge  縁までの距離(ブロック。内側は 0 以下)
     * @param order 埋まる順(0 = 真ん中、1 = 縁)
     * @param tooth 縁に沿った歯の位置(0〜1 で 1 本の歯)
     * @param flash 発動の後の光(1 = 発動の瞬間 → 0 で消える。発動の前は 0)
     */
    public static int cell(float t, float edge, float order, float tooth, float flash) {
        if (edge > 0F) return 0;
        float s = step(t);
        if (flash > 0F) {
            float a = FLASH_A * step(flash);
            return argb(a, FLASH_RGB);
        }
        // 縁のぎざぎざの帯(発動が迫るほど太く濃い)
        float rim = (RIM0 + (RIM1 - RIM0) * s) * (1F - TOOTH * (1F - Math.abs(tooth * 2F - 1F)));
        if (-edge <= rim) {
            boolean outer = -edge <= rim * 0.5F;
            return argb(RIM_A0 + (RIM_A1 - RIM_A0) * s, outer ? RIM_OUT_RGB : RIM_IN_RGB);
        }
        if (order <= t) return argb(FILL_A0 + (FILL_A1 - FILL_A0) * s, FILL_RGB);
        if (order <= t + FRONT_W) return argb(FRONT_A, FRONT_RGB);
        return argb(BASE_A0 + (BASE_A1 - BASE_A0) * s, BASE_RGB);
    }

    /** 縁の線の色(薄い赤 → 濃い赤、発動で真っ赤)。 */
    public static int line(float t, float flash) {
        if (flash > 0F) return argb(0.95F * step(flash), FLASH_RGB);
        float s = step(t);
        int r = 0xFF, g = (int) (0x90 - 0x60 * s), b = (int) (0x90 - 0x60 * s);
        return argb(0.45F + 0.5F * s, r << 16 | g << 8 | b);
    }

    public static int argb(float a, int rgb) {
        int ai = Math.round(Math.max(0F, Math.min(1F, a)) * 255F);
        return ai << 24 | (rgb & 0xFFFFFF);
    }
}
