package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import com.mmmo.world.YoshikaLayout;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 葦の町ヨシカ(町割り A 岸と浮き島): 大集会所・施設・家・湖と浮き島と土手道が揃い、広場から全部の建物と 4 つの島へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class YoshikaGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void yoshikaIsBuilt(GameTestHelper helper) {
        render();
        int cx = YoshikaLayout.CX, cz = YoshikaLayout.CZ, g = YoshikaLayout.G;
        int lx = cx + YoshikaLayout.LODE_U, lz = cz + YoshikaLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 湖と浮き島(島の上は葦 = 干し草、水面の 1 つ上)
        T.check(WorldShape.blockAt(cx + 24, WorldShape.SEA, cz + 16).is(Blocks.WATER), "湖が無い");
        for (int[] s : YoshikaLayout.ISLANDS) T.check(WorldShape.blockAt(cx + s[0], WorldShape.SEA, cz + s[1]).is(Blocks.HAY_BLOCK), "浮き島が無い: " + s[0] + ", " + s[1]);
        // 大集会所はアーチ(真ん中が高く、裾が低い)
        int gu = cx - 14, gv = cz - 20, mid = 0, side = 0;
        for (int y = g + 1; y <= g + 14; y++) {
            if (!WorldShape.blockAt(gu, y, gv).isAir()) mid = y;
            if (!WorldShape.blockAt(gu - 6, y, gv).isAir()) side = y;
        }
        T.check(mid >= g + 10 && side > g && side < mid - 3, "大集会所がアーチになっていない: " + (mid - g) + ", " + (side - g));
        BlockPos plaza = new BlockPos(lx, g + 1, lz + 1);
        int houses = 0;
        for (YoshikaLayout.Building b : YoshikaLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1], fl = g + b.floor();
            boolean roofed = false;
            for (int y = fl + 2; y <= fl + b.h() + 6; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(WorldShape.blockAt(x, fl + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == YoshikaLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 20, "家が少ない: " + houses);
        for (int[] s : YoshikaLayout.ISLANDS) T.check(Paths.walk(plaza, cx + s[0], cz + s[1], 1) >= 0, "浮き島へ行けない: " + s[0] + ", " + s[1]);
        T.check(Paths.walk(plaza, cx + YoshikaLayout.ST_U, cz + YoshikaLayout.R, 1) >= 0, "南の入口から出られない");
        int[] d = SilvaraGameTests.detail(cx, cz, g, 58);
        T.check(d[0] >= 30, "家具が少ない: " + d[0]);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = YoshikaLayout.CX, cz = YoshikaLayout.CZ, g = YoshikaLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 6, g + 26, false, 4), "png", new File(dir, "yoshika_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 6, g + 26, true, 4), "png", new File(dir, "yoshika_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 14, cz - 6, 26, g - 2, g + 18, false, 7), "png", new File(dir, "yoshika_hall.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + 38, cz, 24, g - 6, g + 22, true, 7), "png", new File(dir, "yoshika_isles.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ヨシカの絵を書けない: {}", e.toString());
        }
    }
}
