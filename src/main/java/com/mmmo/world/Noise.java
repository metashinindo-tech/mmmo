package com.mmmo.world;

/** 座標のハッシュから作る雑音(乱数を使わない。何度呼んでも同じ値。KNOWHOW §9.4)。 */
public final class Noise {

    private Noise() {}

    public static int hash(int x, int z, int seed) {
        int h = x * 0x27d4eb2d ^ z * 0x165667b1 ^ seed * 0x9e3779b9;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    /** 0〜1。 */
    public static double rand01(int x, int z, int seed) {
        return (hash(x, z, seed) & 0xFFFFFF) / (double) 0x1000000;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    /** 格子の値を滑らかに補間した雑音(0〜1)。 */
    public static double value(double x, double z, int seed) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double tx = smooth(x - x0), tz = smooth(z - z0);
        double a = rand01(x0, z0, seed), b = rand01(x0 + 1, z0, seed), c = rand01(x0, z0 + 1, seed), d = rand01(x0 + 1, z0 + 1, seed);
        return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * tz;
    }

    /** 重ねた雑音(0〜1)。 */
    public static double fbm(double x, double z, int octaves, int seed) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += value(x * f, z * f, seed + i * 101) * amp;
            norm += amp;
            amp *= 0.5;
            f *= 2;
        }
        return sum / norm;
    }
}
