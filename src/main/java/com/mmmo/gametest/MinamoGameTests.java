package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.MinamoLayout;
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

/** 湖上の高床の漁村ミナモ(村割り A 湖の真ん中の村): 湖・板の通り道・水上の市・高床の家が揃い、通り道で村を抜けられ、市から全部の家へ渡しで行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MinamoGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void minamoIsBuilt(GameTestHelper helper) {
        render();
        int cx = MinamoLayout.CX, cz = MinamoLayout.CZ, g = MinamoLayout.G;
        int lx = cx + MinamoLayout.LODE_U, lz = cz + MinamoLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        T.check(WorldShape.blockAt(cx + 20, WorldShape.SEA, cz - 25).is(Blocks.WATER) || WorldShape.blockAt(cx - 22, WorldShape.SEA, cz + 22).is(Blocks.WATER), "湖が無い");
        // 通り道で村の北東の縁から南西の縁まで歩ける(街道の線の上)
        int ne = 38, sw = -38;
        double dx = -380 / 484.0, dz = 300 / 484.0;
        BlockPos from = new BlockPos(cx - (int) Math.round(dx * ne), g + 1, cz - (int) Math.round(dz * ne));
        T.check(WorldShape.open(from.getX(), from.getY(), from.getZ()), "通り道の北東の端に立てない");
        T.check(Paths.walk(from, cx - (int) Math.round(dx * sw), cz - (int) Math.round(dz * sw), 1) >= 0, "通り道で村を抜けられない");
        BlockPos plaza = new BlockPos(lx, g + 1, lz + 1);
        int houses = 0;
        for (MinamoLayout.Building b : MinamoLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            boolean roofed = false;
            for (int y = g + b.h(); y <= g + b.h() + 6; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(WorldShape.blockAt(x, g + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == MinamoLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 8, "家が少ない: " + houses);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = MinamoLayout.CX, cz = MinamoLayout.CZ, g = MinamoLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 6, g + 12, false, 6), "png", new File(dir, "minamo_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 6, g + 12, true, 6), "png", new File(dir, "minamo_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ミナモの絵を書けない: {}", e.toString());
        }
    }
}
