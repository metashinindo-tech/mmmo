package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.ui.ObliqueMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 斜めの全体地図(2026-12-13): 世界 → 地図の面 → 世界が戻ること、背の高い柱の後ろは手前の柱が選ばれること、絵の大きさ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ObliqueMapGameTests {

    /** 試しの地形: 海面より 10 高い原に、z 100〜110 の所だけ高さ 160 の壁。 */
    private static double ground(double x, double z) {
        return z >= 100 && z < 110 ? 160 : ObliqueMap.BASE + 10;
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void obliqueRoundTrip(GameTestHelper helper) {
        // 壁より手前(南)と壁の上は、そのまま戻る
        for (double z : new double[] {-300, -100, 104, 160, 400}) {   // z 0〜100 は壁の後ろで隠れる
            for (double x : new double[] {-50, 0, 75}) {
                double py = ObliqueMap.py(z, ground(x, z));
                double back = ObliqueMap.pickZ(x, py, ObliqueMapGameTests::ground, 256, 1);
                T.check(Math.abs(back - z) <= 1.01, "(" + x + ", " + z + ") が " + back + " に戻った");
            }
        }
        // 壁のすぐ奥(北)は壁に隠れる: 画面のその点は壁(z 100〜110)を指す
        double hidden = ObliqueMap.pickZ(0, ObliqueMap.py(95, ground(0, 95)), ObliqueMapGameTests::ground, 256, 1);
        T.check(hidden >= 100 && hidden < 110, "壁の後ろの点が壁を指さない: " + hidden);
        // 高いほど上(画面の縦が小さい)、南ほど下
        T.check(ObliqueMap.py(0, 160) < ObliqueMap.py(0, 80) && ObliqueMap.py(10, 80) > ObliqueMap.py(0, 80), "持ち上げと奥行きの向き");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void obliquePaintSize(GameTestHelper helper) {
        int cells = 8, margin = 1, n = cells + margin * 2;
        int[] rgb = new int[n * n], top = new int[n * n];
        java.util.Arrays.fill(rgb, 0x7FB238);
        java.util.Arrays.fill(top, ObliqueMap.BASE + 20);
        ObliqueMap.Picture pic = ObliqueMap.paint(cells, margin, 2, 2.0, rgb, top, true, 0, 0);
        int lift = (int) Math.round(ObliqueMap.lift(ObliqueMap.BASE + 20) * 2);
        T.check(pic.width() == 32, "幅: " + pic.width());
        T.check(pic.headroom() >= lift, "上の余白が柱より低い: " + pic.headroom() + " < " + lift);
        // 一番上の行(余白)は透明、上面の色は塗られている
        T.check(pic.argb()[0] == 0, "余白が透明でない");
        int y = pic.headroom() - lift + 1;
        T.check((pic.argb()[y * pic.width() + 5] >>> 24) == 0xFF, "上面が塗られていない(行 " + y + ")");
        helper.succeed();
    }

    /** 平らな絵(軽い地図とミニマップ 2026-12-14): 持ち上げが無く、余白は 1 画素だけで、縦横が同じ。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void flatPaintSize(GameTestHelper helper) {
        int cells = 8, margin = 1, n = cells + margin * 2;
        int[] rgb = new int[n * n], top = new int[n * n];
        java.util.Arrays.fill(rgb, 0x7FB238);
        java.util.Arrays.fill(top, 200);
        ObliqueMap.Picture pic = ObliqueMap.paint(cells, margin, 2, 2.0, rgb, top, true, 0, 0, 1, 0);
        T.check(pic.headroom() == 1 && pic.width() == 32 && pic.height() == 33, "平らな絵の大きさ: " + pic.width() + "x" + pic.height() + " 余白 " + pic.headroom());
        T.check((pic.argb()[pic.width() + 3] >>> 24) == 0xFF && (pic.argb()[(pic.height() - 1) * pic.width() + 3] >>> 24) == 0xFF, "平らな絵が隙間なく塗られていない");
        helper.succeed();
    }
}
