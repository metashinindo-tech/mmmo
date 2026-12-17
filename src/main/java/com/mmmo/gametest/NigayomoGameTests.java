package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.NigayomoLayout;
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

/** 薬師と泥炭の町ニガヨモ(町割り A 薬草園と泥炭の段): 施設・家・薬草園・泥炭の掘り跡が揃い、広場から全部の建物と薬草園と掘り場へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NigayomoGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void nigayomoIsBuilt(GameTestHelper helper) {
        render();
        int cx = NigayomoLayout.CX, cz = NigayomoLayout.CZ, g = NigayomoLayout.G;
        int lx = cx + NigayomoLayout.LODE_U, lz = cz + NigayomoLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos plaza = new BlockPos(lx, g + 1, lz + 1);
        int houses = 0;
        for (NigayomoLayout.Building b : NigayomoLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            boolean roofed = false;
            for (int y = g + b.h() - 1; y <= g + b.h() + 16; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            if (b.kind() != NigayomoLayout.Kind.SHED) T.check(WorldShape.blockAt(x, g + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(Paths.walk(plaza, x, z, 2) >= 0, b.id() + " へ行けない");
            if (b.kind() == NigayomoLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 16, "家が少ない: " + houses);
        // 薬草園: 畝に草が植わり、門から中へ歩いて行ける
        int herbs = 0;
        for (int u = NigayomoLayout.GARDEN_U0; u <= NigayomoLayout.GARDEN_U1; u++) for (int v = NigayomoLayout.GARDEN_V0; v <= NigayomoLayout.GARDEN_V1; v++) {
            if (WorldShape.blockAt(cx + u, g + 1, cz + v).is(Blocks.ROOTED_DIRT)) herbs++;
        }
        T.check(herbs >= 120, "薬草園の畝が少ない: " + herbs);
        T.check(Paths.walk(plaza, cx + NigayomoLayout.GARDEN_U0 + 3, cz + (NigayomoLayout.GARDEN_V0 + NigayomoLayout.GARDEN_V1) / 2, 1) >= 0, "薬草園へ行けない");
        // 泥炭の掘り跡(地面より下がっている)と掘り場の道
        T.check(NigayomoLayout.CUTS.size() >= 6, "掘り跡が少ない: " + NigayomoLayout.CUTS.size());
        NigayomoLayout.Cut c = NigayomoLayout.CUTS.get(0);
        T.check(WorldShape.blockAt(cx + (c.u0() + c.u1()) / 2, g, cz + c.v1()).isAir() || WorldShape.blockAt(cx + (c.u0() + c.u1()) / 2, g, cz + c.v1()).is(Blocks.WATER), "掘り跡が掘られていない");
        T.check(Paths.walk(plaza, cx + 20, cz + 30, 1) >= 0, "掘り場へ行けない");
        T.check(Paths.walk(plaza, cx + NigayomoLayout.ST_U, cz - NigayomoLayout.R, 1) >= 0, "北の入口から出られない");
        int[] d = SilvaraGameTests.detail(cx, cz, g, 58);
        T.check(d[0] >= 30, "家具が少ない: " + d[0]);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = NigayomoLayout.CX, cz = NigayomoLayout.CZ, g = NigayomoLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 5, g + 24, false, 4), "png", new File(dir, "nigayomo_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 5, g + 24, true, 4), "png", new File(dir, "nigayomo_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + 22, cz - 24, 26, g - 2, g + 18, false, 7), "png", new File(dir, "nigayomo_garden.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz + 28, 30, g - 5, g + 12, false, 6), "png", new File(dir, "nigayomo_peat.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ニガヨモの絵を書けない: {}", e.toString());
        }
    }
}
