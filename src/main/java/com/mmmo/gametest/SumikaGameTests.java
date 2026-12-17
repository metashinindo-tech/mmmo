package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.SumikaLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 炭焼きの野営地スミカ(P4): 窯 3 基(煙・積みかけ・崩した炭)、口を窯へ向けた円錐の小屋、店と宿へ広場から歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SumikaGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void sumikaIsBuilt(GameTestHelper helper) {
        render();
        int cx = SumikaLayout.CX, cz = SumikaLayout.CZ, g = SumikaLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx, g + 1, cz + SumikaLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos plaza = new BlockPos(cx + 2, g + 1, cz + SumikaLayout.LODE_V + 1);
        T.check(Paths.walk(new BlockPos(cx, g + 1, cz + SumikaLayout.R - 1), cx + 2, cz + SumikaLayout.LODE_V + 1, 0) >= 0, "南の入口から広場へ行けない");
        // 窯: 焼いている窯のてっぺんに煙、積みかけの窯は薪、崩した窯は炭
        for (SumikaLayout.Kiln k : SumikaLayout.KILNS) {
            int top = g + 1;
            while (!WorldShape.blockAt(cx + k.u(), top + 1, cz + k.v()).isAir() && top < g + 10) top++;
            var b = WorldShape.blockAt(cx + k.u(), top, cz + k.v());
            switch (k.state()) {
                case BURNING -> T.check(b.is(Blocks.CAMPFIRE), "焼いている窯に煙が無い: " + b);
                case BUILDING -> T.check(b.is(Blocks.SPRUCE_FENCE), "積みかけの窯に柱が無い: " + b);
                case OPENED -> T.check(top > g, "崩した窯に炭の山が無い");
            }
            T.check(Paths.walk(plaza, cx + k.u(), cz + k.v(), 7) >= 0, "窯へ行けない: " + k);
        }
        // 小屋: 屋根があり、口から中へ入れる
        for (SumikaLayout.Hut h : SumikaLayout.HUTS) {
            T.check(!WorldShape.blockAt(cx + h.u(), g + SumikaLayout.HUT_H, cz + h.v()).isAir(), "小屋に屋根が無い: " + h);
            T.check(WorldShape.blockAt(cx + h.u(), g + 1, cz + h.v()).isAir() && WorldShape.blockAt(cx + h.u(), g + 2, cz + h.v()).isAir(), "小屋の中が空いていない: " + h);
            T.check(Paths.walk(plaza, cx + h.u(), cz + h.v(), 0) >= 0, "小屋の中へ入れない: " + h);
        }
        for (SumikaLayout.Building b : SumikaLayout.BUILDINGS) {
            int[] c = b.center();
            boolean roofed = false;
            for (int y = g + 5; y <= g + 12; y++) roofed |= !WorldShape.blockAt(cx + c[0], y, cz + c[1]).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(Paths.walk(plaza, cx + c[0], cz + c[1], 0) >= 0, b.id() + " へ行けない");
        }
        PlanChecks.check(SumikaLayout.PLAN, cx, g, cz, plaza, "suzu", "hotaru", "kuro");   // 型の建物(作り直し 2026-11-18)
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = SumikaLayout.G - 4, y1 = SumikaLayout.G + 16;
            ImageIO.write(SilvaraGameTests.iso(SumikaLayout.CX, SumikaLayout.CZ, 46, y0, y1, false, 7), "png", new File(dir, "sumika_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(SumikaLayout.CX, SumikaLayout.CZ, 46, y0, y1, true, 7), "png", new File(dir, "sumika_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(SumikaLayout.CX, SumikaLayout.CZ, 46, y0, SumikaLayout.G + 7, false, 7), "png", new File(dir, "sumika_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("スミカの絵を書けない: {}", e.toString());
        }
    }
}
