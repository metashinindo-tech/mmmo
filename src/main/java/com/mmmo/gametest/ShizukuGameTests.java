package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.ShizukuLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 願いを奪われた廃村シズク(P4): 干上がった泉(水が無い)、色の抜けた輪、崩れた家(扉が無い・屋根が欠ける・蜘蛛の巣)、
 * 入口の野営の転移地点から、泉・祈り場・墓所・全部の家の中へ歩いて行ける(倒れた木は越えられる)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShizukuGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void shizukuIsBuilt(GameTestHelper helper) {
        render();
        int cx = ShizukuLayout.CX, cz = ShizukuLayout.CZ, g = ShizukuLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        int lx = cx + ShizukuLayout.LODE_U, lz = cz + ShizukuLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos camp = new BlockPos(lx, g + 1, lz + 1);
        T.check(Paths.walk(new BlockPos(cx, g + 1, cz + ShizukuLayout.R - 1), lx, lz + 1, 0) >= 0, "南の入口から野営へ行けない");
        // 泉: 水が無く、底は 2 段下。南の石段から下りられる
        int water = 0;
        for (int du = -4; du <= 4; du++) for (int dv = -4; dv <= 4; dv++) for (int y = g - 3; y <= g + 1; y++) if (WorldShape.blockAt(cx + du, y, cz + dv).is(Blocks.WATER)) water++;
        T.check(water == 0, "泉に水がある: " + water);
        T.check(WorldShape.blockAt(cx, g - 2, cz).is(Blocks.CRYING_OBSIDIAN), "泉の芯が無い");
        T.check(Paths.walk(camp, cx + 2, cz + 2, 0) >= 0, "泉の底へ下りられない");
        // 色の抜けた輪(泉の周りの地面に草が無い)
        int grass = 0, drained = 0;
        for (int a = 0; a < 360; a += 15) {
            int x = cx + (int) Math.round(Math.cos(Math.toRadians(a)) * 11), z = cz + (int) Math.round(Math.sin(Math.toRadians(a)) * 11);
            var s = WorldShape.blockAt(x, g, z);
            if (s.is(Blocks.GRASS_BLOCK)) grass++;
            if (s.is(Blocks.TUFF) || s.is(Blocks.GRAVEL) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.CALCITE) || s.is(Blocks.DIRT) || s.is(Blocks.ROOTED_DIRT)) drained++;
        }
        T.check(grass <= 3 && drained >= 16, "色の抜けた輪が無い: 草 " + grass + " 抜けた " + drained);
        // 祈り場と墓所へ行ける
        T.check(Paths.walk(camp, cx + 2, cz - 30, 1) >= 0, "祈り場へ行けない");
        T.check(WorldShape.blockAt(cx, g + 2, cz - 35).is(Blocks.CAULDRON), "祭壇の水盤が無い");
        T.check(Paths.walk(camp, cx - 25, cz - 9, 1) >= 0, "墓所へ行けない");
        // 崩れた家: 扉が無い、蜘蛛の巣がある、中へ入れる
        int webs = 0;
        for (ShizukuLayout.Ruin r : ShizukuLayout.RUINS) {
            for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = g + 1; y <= g + r.h() + 4; y++) {
                var s = WorldShape.blockAt(cx + u, y, cz + v);
                T.check(!(s.getBlock() instanceof DoorBlock), r.id() + " に扉がある");
                if (s.is(Blocks.COBWEB)) webs++;
            }
            int[] c = r.center();
            T.check(Paths.walk(camp, cx + c[0], cz + c[1], 0) >= 0, r.id() + " の中へ入れない");
        }
        T.check(webs >= 10, "蜘蛛の巣が少ない: " + webs);
        PlanChecks.check(ShizukuLayout.PLAN, cx, g, cz, camp, "tove", "alden");   // 型の建物(作り直し 2026-11-18)
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = ShizukuLayout.G - 4, y1 = ShizukuLayout.G + 14;
            ImageIO.write(SilvaraGameTests.iso(ShizukuLayout.CX, ShizukuLayout.CZ, 46, y0, y1, false, 7), "png", new File(dir, "shizuku_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(ShizukuLayout.CX, ShizukuLayout.CZ, 46, y0, y1, true, 7), "png", new File(dir, "shizuku_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(ShizukuLayout.CX, ShizukuLayout.CZ, 46, y0, ShizukuLayout.G + 3, false, 7), "png", new File(dir, "shizuku_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("シズクの絵を書けない: {}", e.toString());
        }
    }
}
