package com.mmmo.mob;

/**
 * 死に際: 崩れた姿のまま、頭から順に灰になって崩れる(Modular Staves の迷宮のモンスターの灰化の移植)。
 * ここは時刻と範囲の数値だけ(純関数。サーバーでもテストできる)。粒を出すのは client/fx/DeathAshFx。
 * 灰の色は足元のブロックの地図の色(足元が空気の時は GREY)。
 */
public final class DeathAsh {

    /** 灰が出始める deathTime(tick)と、頭から足元まで崩れ切るまでの長さ(tick)。バニラは deathTime 20 で実体を消す。 */
    public static final int START = 4, SPAN = 15;
    /** 足元に灰の跡を残す deathTime。 */
    public static final int STAIN_AT = 18;
    /** 1 tick に出す組(煙 1 + 粒 1)の数。 */
    public static final int PER_TICK = 5;
    /** 足元が空気の時の灰の色と、煙を暗くする時に混ぜる色。 */
    public static final int GREY = 0x8A8A8A, SOOT = 0x303030, STAIN_SOOT = 0x202020;

    private DeathAsh() {}

    /** まだ灰を出さない間は false。 */
    public static boolean active(int deathTime) {
        return deathTime >= START;
    }

    /** 灰を出す範囲の上の端(頭から順に下がる)。 */
    public static double top(double minY, double maxY, int deathTime) {
        double k = Math.min(1.0, Math.max(0.0, (deathTime - START) / (double) SPAN));
        return maxY - (maxY - minY) * k;
    }

    /** 2 色を混ぜる(t = 0 で a、1 で b)。 */
    public static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
