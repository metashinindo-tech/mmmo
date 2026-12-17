package com.mmmo.client.casino;

import com.mmmo.casino.Slots;
import net.minecraft.util.Mth;

/**
 * リーチの 3 つ目のリールの動き(スロットとパチンコで同じ。依頼者の指示 2026-11-26「射幸心を煽るように」)。
 * 2 つ目が止まってから少しずつ遅くなり、揃う絵柄が窓をゆっくり通る。強いリーチは 1 つ手前で止まりかけ(外れは揃った絵柄、当たりは別の絵柄)、少し待って次へ滑る。
 * 位置は絵柄の数(整数で絵柄が窓の真ん中)。止まった時に END。出目と払い戻しは変えない(見せ方だけ)。
 */
public final class ReachReel {

    public static final int END = 1000;
    /** 強いリーチの止まりかけの長さと、滑る長さ(tick)。 */
    public static final int SLIP_HOLD = 9, SLIP_MOVE = 6;

    private ReachReel() {}

    /** age = 回し始めてから、second = 2 つ目が止まる時刻、end = 3 つ目が止まる時刻、speed = 回っている時の速さ(絵柄 / tick)。 */
    public static float position(int reach, float age, float second, float end, float speed) {
        float stopAt = reach == 2 ? end - SLIP_HOLD - SLIP_MOVE : end;
        float base = reach == 2 ? END - 1 : END;
        if (reach == 2 && age >= stopAt) {
            if (age < end - SLIP_MOVE) return base;
            float t = Mth.clamp((age - (end - SLIP_MOVE)) / SLIP_MOVE, 0F, 1F);
            return base + t * t * (3 - 2 * t);
        }
        float span = stopAt - second;
        if (age >= second) return base - speed * (stopAt - age) * (stopAt - age) / (2F * span);
        return base - speed * span / 2F - speed * (second - age);
    }

    /** j 番目の絵柄。END が出目(result[2])、その 1 つ手前が「惜しい」絵柄(外れなら揃う絵柄、当たりなら別の絵柄)。seed で並びを変える。 */
    public static int symbol(int[] result, long seed, int j) {
        int want = result[0], n = Slots.SYMBOLS.length;
        if (j == END) return result[2];
        if (j == END - 1) return result[2] != want ? want : Math.floorMod(want + 1 + (int) Math.floorMod(seed, (long) (n - 1)), n);
        int k = Math.floorMod(j * 5 + 2 + (int) Math.floorMod(seed, 7L), n);
        return k == want && j > END - 4 ? (k + 2) % n : k;
    }
}
