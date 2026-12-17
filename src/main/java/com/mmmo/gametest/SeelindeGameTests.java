package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.SeelindeLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 氷湖の町ゼーリンデ(P4、グラシエ山脈): 段 5 つ、広場から石段で教会まで登れ、桟橋から凍った湖の市へ下りられ、トンネルで高原の口まで歩ける。
 * 全部の建物へ広場から行ける。桟橋・釣り穴・トンネルの灯り。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SeelindeGameTests {

    @GameTest(template = "empty", timeoutTicks = 400, batch = "seelinde")
    public static void seelindeIsBuilt(GameTestHelper helper) {
        render();
        int[] lode = SeelindeLayout.LODE;
        int g2 = SeelindeLayout.base(2);
        T.check(Continent.regionAt(lode[0], lode[1]) == Continent.Region.GLACIE, "グラシエの中でない");
        T.check(WorldShape.blockAt(lode[0], g2 + 1, lode[1]).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos plaza = new BlockPos(lode[0], g2 + 1, lode[1] + 1);
        T.check(WorldShape.open(plaza.getX(), plaza.getY(), plaza.getZ()), "広場に立てない");
        int[][] at = {{115, 6}, {128, 6}, {138, -10}, {152, 8}, {166, 4}};
        for (int k = 1; k <= 5; k++) {
            int[] c = SeelindeLayout.at(at[k - 1][0], at[k - 1][1]);
            T.check(WorldShape.open(c[0], SeelindeLayout.base(k) + 1, c[1]), "段 " + k + " の高さが違う");
        }
        // 凍った湖の市(屋台の手前)へ、教会の戸口へ、トンネルを抜けて高原の口へ
        int[] market = SeelindeLayout.at(103, -14);
        T.check(Paths.walk(plaza, market[0], market[1], 1) >= 0, "湖の市へ下りられない");
        SeelindeLayout.Building church = SeelindeLayout.building("church");
        int[] cd = church.outsideDoor();
        T.check(Paths.walk(plaza, cd[0], cd[1], 1) > 40, "教会へ登れない");
        T.check(Paths.walk(plaza, SeelindeLayout.P0_X, SeelindeLayout.P0_Z, 2) > 150, "トンネルを抜けて高原の口へ行けない");
        int houses = 0;
        for (SeelindeLayout.Building b : SeelindeLayout.BUILDINGS) {
            if (b.kind() == SeelindeLayout.Kind.HOUSE) houses++;
            int[] c = b.center();
            if (!b.id().equals("cemetery")) {
                boolean roofed = false;
                for (int i = b.ground() + b.h(); i <= b.ground() + b.h() + 20; i++) roofed |= !WorldShape.blockAt(c[0], i, c[1]).isAir();
                T.check(roofed, b.id() + " に屋根が無い");
            }
            int[] d = b.outsideDoor();
            T.check(Paths.walk(plaza, d[0], d[1], 1) >= 0, b.id() + " の戸口へ行けない");
        }
        T.check(houses >= 20, "家が少ない: " + houses);
        int planks = 0, holes = 0, lamps = 0;
        int sea = WorldShape.SEA;
        for (int dx = -90; dx <= 90; dx++) for (int dz = -90; dz <= 90; dz++) {
            int x = SeelindeLayout.CX + dx, z = SeelindeLayout.CZ + dz;
            if (WorldShape.blockAt(x, sea + 1, z).is(Blocks.SPRUCE_PLANKS) && SeelindeLayout.r(x, z) < SeelindeLayout.EDGE[0]) planks++;
            if (WorldShape.blockAt(x, sea, z).is(Blocks.WATER) && WorldShape.blockAt(x, sea + 1, z).isAir() && SeelindeLayout.covers(x, z)) holes++;
        }
        for (double s = 0; s <= 1; s += 0.004) {
            int x = (int) Math.round(SeelindeLayout.P1[0] + s * (SeelindeLayout.P0_X - SeelindeLayout.P1[0]));
            int z = (int) Math.round(SeelindeLayout.P1[1] + s * (SeelindeLayout.P0_Z - SeelindeLayout.P1[1]));
            int f = SeelindeLayout.tunnelFloor(s);
            for (int y = f + 1; y <= f + 6; y++) if (WorldShape.blockAt(x, y, z).getBlock() == Blocks.LANTERN) lamps++;
        }
        T.check(planks >= 30 && holes >= 4 && lamps >= 5, "桟橋・釣り穴・トンネルの灯り: " + planks + " " + holes + " " + lamps);
        int[] detail = SilvaraGameTests.detail(SeelindeLayout.CX, SeelindeLayout.CZ, SeelindeLayout.base(1), 70);
        T.check(detail[0] >= 25 && detail[1] >= 10 && detail[2] >= 1, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = WorldShape.SEA - 6, y1 = WorldShape.SEA + 80;
            ImageIO.write(SilvaraGameTests.iso(SeelindeLayout.CX - 10, SeelindeLayout.CZ + 10, 80, y0, y1, false, 4), "png", new File(dir, "seelinde_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(SeelindeLayout.CX - 10, SeelindeLayout.CZ + 10, 80, y0, y1, true, 4), "png", new File(dir, "seelinde_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ゼーリンデの絵を書けない: {}", e.toString());
        }
    }
}
