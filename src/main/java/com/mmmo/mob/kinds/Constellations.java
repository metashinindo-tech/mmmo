package com.mmmo.mob.kinds;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * 星降りの大角羊の「星座の線」に使う実際の星座(依頼者の指示 2026-11-20: 実際の星座と同じ位置に水晶の柱を落とし、星座の線で結ぶ)。
 * 星の位置は赤経(時)・赤緯(度)。空を見上げた向きに平面へ写し(東が左)、北を -z にして、中心からの一番遠い星が半径に来るよう縮める。
 * 主な星だけ(明るい星と、星座の形を作る星)。位置は J2000 の概略値。
 */
public final class Constellations {

    private Constellations() {}

    /** 星座: 名前(言語の鍵の末尾)・星(赤経 時, 赤緯 度)・線(星の番号の組)。 */
    public record Sky(String id, double[][] stars, int[][] lines) {}

    private static double ra(int h, double m) {
        return h + m / 60.0;
    }

    /** 牡羊座: 41 Ari・ハマル・シェラタン・メサルティム。 */
    public static final Sky ARIES = new Sky("aries",
            new double[][] {{ra(2, 50.0), 27.26}, {ra(2, 7.2), 23.46}, {ra(1, 54.6), 20.81}, {ra(1, 53.5), 19.29}},
            new int[][] {{0, 1}, {1, 2}, {2, 3}});
    /** 北斗七星(大熊座の背と尾): ドゥーベ・メラク・フェクダ・メグレズ・アリオト・ミザール・アルカイド。 */
    public static final Sky DIPPER = new Sky("dipper",
            new double[][] {{ra(11, 3.7), 61.75}, {ra(11, 1.8), 56.38}, {ra(11, 53.8), 53.69}, {ra(12, 15.4), 57.03}, {ra(12, 54.0), 55.96},
                    {ra(13, 23.9), 54.93}, {ra(13, 47.5), 49.31}},
            new int[][] {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {3, 4}, {4, 5}, {5, 6}});
    /** カシオペヤ座: カフ・シェダル・ガンマ・ルクバー・セギン(W の形)。 */
    public static final Sky CASSIOPEIA = new Sky("cassiopeia",
            new double[][] {{ra(0, 9.2), 59.15}, {ra(0, 40.5), 56.54}, {ra(0, 56.7), 60.72}, {ra(1, 25.8), 60.24}, {ra(1, 54.4), 63.67}},
            new int[][] {{0, 1}, {1, 2}, {2, 3}, {3, 4}});
    /** オリオン座: ベテルギウス・ベラトリックス・アルニタク・アルニラム・ミンタカ・サイフ・リゲル。 */
    public static final Sky ORION = new Sky("orion",
            new double[][] {{ra(5, 55.2), 7.41}, {ra(5, 25.1), 6.35}, {ra(5, 40.8), -1.94}, {ra(5, 36.2), -1.20}, {ra(5, 32.0), -0.30},
                    {ra(5, 47.8), -9.67}, {ra(5, 14.5), -8.20}},
            new int[][] {{0, 1}, {0, 2}, {1, 4}, {2, 3}, {3, 4}, {2, 5}, {4, 6}});
    /** 白鳥座: デネブ・サドル・ギェナー・デルタ・アルビレオ(十字)。 */
    public static final Sky CYGNUS = new Sky("cygnus",
            new double[][] {{ra(20, 41.4), 45.28}, {ra(20, 22.2), 40.26}, {ra(20, 46.2), 33.97}, {ra(19, 45.0), 45.13}, {ra(19, 30.7), 27.96}},
            new int[][] {{0, 1}, {1, 4}, {3, 1}, {1, 2}});

    public static final List<Sky> ALL = List.of(ARIES, DIPPER, CASSIOPEIA, ORION, CYGNUS);

    /** 星座の星を平面に並べる(純関数)。中心は星の重心、一番遠い星が radius。戻り値は中心からのずれ(x, 0, z)。 */
    public static List<Vec3> layout(Sky sky, double radius) {
        double ra0 = 0, dec0 = 0;
        for (double[] s : sky.stars()) {
            ra0 += s[0];
            dec0 += s[1];
        }
        ra0 /= sky.stars().length;
        dec0 /= sky.stars().length;
        double cos = Math.cos(Math.toRadians(dec0));
        List<double[]> flat = new ArrayList<>();
        double far = 1e-6;
        for (double[] s : sky.stars()) {
            double x = -(s[0] - ra0) * 15.0 * cos, y = s[1] - dec0;
            flat.add(new double[] {x, y});
            far = Math.max(far, Math.hypot(x, y));
        }
        List<Vec3> out = new ArrayList<>();
        for (double[] p : flat) out.add(new Vec3(p[0] / far * radius, 0, -p[1] / far * radius));
        return out;
    }
}
