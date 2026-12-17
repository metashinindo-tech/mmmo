package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.NarikaneLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 霧の鐘の村ナリカネ(村割り A 鐘の塔の輪): 小山と鐘の塔と大鐘・家の輪・導きの鐘が揃い、広場から全部の家と塔の扉と東の入口へ歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NarikaneGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void narikaneIsBuilt(GameTestHelper helper) {
        render();
        int cx = NarikaneLayout.CX, cz = NarikaneLayout.CZ, g = NarikaneLayout.G;
        int lx = cx + NarikaneLayout.LODE_U, lz = cz + NarikaneLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 塔と大鐘(鐘の間に銅)、導きの鐘
        int bel = g + 3 + NarikaneLayout.TOWER_BODY + NarikaneLayout.BELFRY;
        T.check(WorldShape.blockAt(cx, bel - 3, cz).is(Blocks.WEATHERED_CUT_COPPER), "大鐘が無い");
        T.check(NarikaneLayout.GUIDE_BELLS.size() >= 8, "導きの鐘が少ない");
        int[] gb = NarikaneLayout.GUIDE_BELLS.get(0);
        T.check(WorldShape.blockAt(cx + gb[0] + 1, g + 4, cz + gb[1]).is(Blocks.WEATHERED_CUT_COPPER), "導きの鐘に鐘が無い");
        BlockPos plaza = new BlockPos(lx, g + 1, lz + 1);
        T.check(Paths.walk(plaza, cx, cz + 4, 0) >= 0, "塔の扉の前へ行けない");
        int houses = 0;
        for (NarikaneLayout.Building b : NarikaneLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            boolean roofed = false;
            for (int y = g + b.h(); y <= g + b.h() + 10; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(WorldShape.blockAt(x, g + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == NarikaneLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 12, "家が少ない: " + houses);
        T.check(Paths.walk(plaza, cx + NarikaneLayout.R, cz, 1) >= 0, "東の入口から出られない");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = NarikaneLayout.CX, cz = NarikaneLayout.CZ, g = NarikaneLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 3, g + 40, false, 6), "png", new File(dir, "narikane_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 3, g + 40, true, 6), "png", new File(dir, "narikane_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ナリカネの絵を書けない: {}", e.toString());
        }
    }
}
