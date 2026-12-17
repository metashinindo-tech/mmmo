package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.OribeLayout;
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

/** 半ば沈んだ村オリベ(村割り A 屋根の上の村): 水に沈んだ地面と家の 1 階、板の道と 2 階、鐘楼、屋根だけの家が揃い、台から全部の家と西の縁へ歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class OribeGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void oribeIsBuilt(GameTestHelper helper) {
        render();
        int cx = OribeLayout.CX, cz = OribeLayout.CZ, g = OribeLayout.G;
        int lx = cx + OribeLayout.LODE_U, lz = cz + OribeLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 沈んだ地面(水面の 5 つ下まで水)と鐘楼(水面より 20 以上高い)
        T.check(WorldShape.blockAt(cx + 22, WorldShape.SEA - OribeLayout.SUNK + 1, cz + 24).is(Blocks.WATER)
                || WorldShape.blockAt(cx - 20, WorldShape.SEA - OribeLayout.SUNK + 1, cz - 22).is(Blocks.WATER), "村が沈んでいない");
        boolean tall = false;
        for (int y = g + 20; y <= g + 30; y++) tall |= !WorldShape.blockAt(cx, y, cz).isAir();
        T.check(tall, "鐘楼が無い");
        BlockPos start = new BlockPos(lx, g + 1, lz + 1);
        int houses = 0, sunken = 0;
        for (OribeLayout.Building b : OribeLayout.BUILDINGS) {
            if (b.kind() == OribeLayout.Kind.SUNKEN) {
                sunken++;
                continue;
            }
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1];
            boolean roofed = false;
            for (int y = g + b.h(); y <= g + b.h() + 6; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(WorldShape.blockAt(x, g + 1, z).isAir(), b.id() + " の中が空いていない");
            T.check(WorldShape.blockAt(x, g - 1, z).is(Blocks.WATER), b.id() + " の 1 階が水の中でない");
            T.check(Paths.walk(start, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == OribeLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 8, "家が少ない: " + houses);
        Mmmo.LOGGER.info("オリベ: 家 {} 屋根だけ {}", houses, sunken);
        T.check(sunken >= 3, "屋根だけの家が少ない: " + sunken);
        T.check(Paths.walk(start, cx - OribeLayout.R + 2, cz, 1) >= 0, "西の板の道で出られない");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = OribeLayout.CX, cz = OribeLayout.CZ, g = OribeLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 7, g + 30, false, 6), "png", new File(dir, "oribe_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 7, g + 30, true, 6), "png", new File(dir, "oribe_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("オリベの絵を書けない: {}", e.toString());
        }
    }
}
