package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.HisokaLayout;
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

/** 隠者の庵ヒソカ(村割り B 石の小屋の庵): 台と石垣・石の小屋・礼拝所・墓地・板の道が揃い、転移地点から全部の小屋と南の縁へ歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class HisokaGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void hisokaIsBuilt(GameTestHelper helper) {
        render();
        int cx = HisokaLayout.CX, cz = HisokaLayout.CZ, g = HisokaLayout.G;
        int lx = cx + HisokaLayout.LODE_U, lz = cz + HisokaLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 3, lz).isAir() && WorldShape.open(lx, g + 3, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos start = new BlockPos(lx, g + 3, lz + 1);
        int huts = 0;
        for (HisokaLayout.Hut h : HisokaLayout.HUTS) {
            int base = g + h.floor(), x = cx + h.cu(), z = cz + h.cv();
            T.check(WorldShape.blockAt(x, base + 1, z).isAir() || WorldShape.blockAt(x, base + 1, z).is(Blocks.CANDLE), h.id() + " の中が空いていない");
            boolean roofed = false;
            for (int y = base + 2; y <= base + h.r() * 2 + 2; y++) roofed |= WorldShape.blockAt(x, y, z).isSolid();
            T.check(roofed, h.id() + " に屋根が無い");
            T.check(Paths.walk(start, x, z, 1) >= 0, h.id() + " へ行けない");
            if (h.kind() == HisokaLayout.Kind.HUT) huts++;
        }
        T.check(huts >= 6, "石の小屋が少ない: " + huts);
        T.check(Paths.walk(start, cx, cz + HisokaLayout.R - 1, 1) >= 0, "南の板の道で出られない");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = HisokaLayout.CX, cz = HisokaLayout.CZ, g = HisokaLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 38, g - 3, g + 16, false, 7), "png", new File(dir, "hisoka_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 2, 18, g, g + 16, true, 12), "png", new File(dir, "hisoka_huts.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ヒソカの絵を書けない: {}", e.toString());
        }
    }
}
