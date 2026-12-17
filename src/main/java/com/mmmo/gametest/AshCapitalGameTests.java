package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.AshCapitalLayout;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 廃都ヴェル(灰都の大都市の跡と王の道。2026-12-01): 転移地点が生き、城壁は崩れつつ残り、門と大通りは通れ、家並みの跡があり、王の道は玉座の窪地まで歩ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AshCapitalGameTests {

    private static BlockState at(int x, int y, int z) {
        return WorldShape.blockAt(x, y, z);
    }

    private static boolean open(int x, int y, int z) {
        return at(x, y, z).isAir() && at(x, y + 1, z).isAir();
    }

    @GameTest(template = "empty", timeoutTicks = 40, batch = "ash_capital")
    public static void ruinedCapitalBuilt(GameTestHelper helper) {
        int cx = AshCapitalLayout.CX, cz = AshCapitalLayout.CZ, g = AshCapitalLayout.G;
        T.check(at(cx, g + 1, cz).is(Blocks.LODESTONE) && at(cx, g + 2, cz).isAir(), "広場の転移地点が無い");
        // 城壁: 輪の上の多くは立ち、門(街道と王の道)は開く
        int stand = 0, all = 0, roadGate = 0;
        for (int d = 0; d < 360; d++) {
            double a = Math.toRadians(d);
            int x = cx + (int) Math.round(Math.cos(a) * AshCapitalLayout.R_WALL), z = cz + (int) Math.round(Math.sin(a) * AshCapitalLayout.R_WALL);
            all++;
            if (!at(x, g + 3, z).isAir()) stand++;
            if (WorldLayout.onRoad(x, z)) {
                roadGate++;
                T.check(open(x, g + 1, z), "街道の門が塞がる " + x + "," + z);
            }
        }
        T.check(stand > all * 0.55 && stand < all * 0.98, "城壁の残り方 " + stand + "/" + all);
        T.check(roadGate > 0, "街道が城壁を通らない");
        // 大通り(真ん中の十字)は広場の外から城壁まで通れる
        for (int i = AshCapitalLayout.FORUM_R + 1; i < AshCapitalLayout.R_WALL - 2; i++) {
            T.check(open(cx + i, g + 1, cz) && open(cx - i, g + 1, cz) && open(cx, g + 1, cz + i) && open(cx, g + 1, cz - i), "大通りが塞がる " + i);
        }
        // 家並みの跡: 通りでない所の 2 割以上に壁が立つ
        int lots = 0, walls = 0;
        for (int u = -55; u <= 55; u++)
            for (int v = -55; v <= 55; v++) {
                double r = Math.hypot(u, v);
                if (r < AshCapitalLayout.FORUM_R + 2 || r > AshCapitalLayout.R_WALL - 4 || AshCapitalLayout.street(u, v) || WorldLayout.onRoad(cx + u, cz + v)
                        || AshCapitalLayout.avenue(cx + u, cz + v) <= AshCapitalLayout.AVE_HW + 4) continue;
                lots++;
                if (!at(cx + u, g + 2, cz + v).isAir()) walls++;
            }
        T.check(walls > lots * 0.2, "家並みの跡が少ない " + walls + "/" + lots);
        // 王の道: 広場の外から玉座の窪地の縁まで、段は 1 まで、上は空く
        double dx = AshCapitalLayout.AVE_X - cx, dz = AshCapitalLayout.AVE_Z - cz, len = Math.hypot(dx, dz);
        Integer last = null;
        int walked = 0;
        for (double t = AshCapitalLayout.FORUM_R + 2; t <= len; t += 1) {
            int x = (int) Math.floor(cx + dx / len * t), z = (int) Math.floor(cz + dz / len * t);
            if (EldaAltars.THRONE_PIT.covers(x, z)) break;
            int y = Math.hypot(x - cx, z - cz) <= AshCapitalLayout.R_WALL + AshCapitalLayout.OUTSIDE ? g : WorldShape.height(x, z);
            T.check(!at(x, y, z).isAir() && open(x, y + 1, z), "王の道が塞がる " + x + "," + y + "," + z + "(" + at(x, y, z) + "・" + at(x, y + 1, z) + ")");
            if (last != null) T.check(Math.abs(y - last) <= 1, "王の道の段が高い " + x + "," + z + "(" + last + " → " + y + ")");
            last = y;
            walked++;
        }
        T.check(walked > 120, "王の道が短い " + walked);
        helper.succeed();
    }
}
