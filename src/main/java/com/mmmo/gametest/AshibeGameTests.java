package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.AshibeLayout;
import com.mmmo.world.Continent;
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

/** 池の高床の村アシベ(P4): 池の上の十字の板の通りで東西南北へ渡れ、高床の家と岸の店・宿へ広場から歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshibeGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void ashibeIsBuilt(GameTestHelper helper) {
        render();
        int cx = AshibeLayout.CX, cz = AshibeLayout.CZ, g = AshibeLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx + AshibeLayout.PLAZA_U, g + 1, cz).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        T.check(WorldShape.blockAt(cx + 10, g - 1, cz + 18).is(Blocks.WATER), "池が無い");
        BlockPos plaza = new BlockPos(cx + AshibeLayout.PLAZA_U, g + 1, cz + 2);
        // 板の通り: 東の入口へ、北と南の岸へ、真ん中の東屋へ
        T.check(Paths.walk(plaza, cx + AshibeLayout.R - 1, cz, 0) >= 0, "東の入口へ渡れない");
        T.check(Paths.walk(plaza, cx + AshibeLayout.POND_U, cz - 22, 0) >= 0, "北の岸へ渡れない");
        T.check(Paths.walk(plaza, cx + AshibeLayout.POND_U, cz + 22, 0) >= 0, "南の岸へ渡れない");
        T.check(Paths.walk(plaza, cx + AshibeLayout.POND_U + 2, cz + 2, 0) >= 0, "東屋へ行けない");
        int stilts = 0;
        for (AshibeLayout.Building b : AshibeLayout.BUILDINGS) {
            int[] c = b.center();
            if (b.stilt()) stilts++;
            boolean roofed = false;
            for (int y = g + 5; y <= g + 12; y++) roofed |= !WorldShape.blockAt(cx + c[0], y, cz + c[1]).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(Paths.walk(plaza, cx + c[0], cz + c[1], 0) >= 0, b.id() + " へ行けない");
        }
        T.check(stilts >= 8, "高床の家が少ない: " + stilts);
        PlanChecks.check(AshibeLayout.PLAN, cx, g, cz, plaza, "yoshi", "fuki", "nami");   // 型の建物(作り直し 2026-11-18)
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = AshibeLayout.G - 6, y1 = AshibeLayout.G + 14;
            ImageIO.write(SilvaraGameTests.iso(AshibeLayout.CX, AshibeLayout.CZ, 46, y0, y1, false, 7), "png", new File(dir, "ashibe_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(AshibeLayout.CX, AshibeLayout.CZ, 46, y0, y1, true, 7), "png", new File(dir, "ashibe_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("アシベの絵を書けない: {}", e.toString());
        }
    }
}
