package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.NamoriLayout;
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

/** 墓守の村ナモリ(村割り A 名を描く骨堂の段): 3 つの段、礼拝堂・骨堂(頭骨の棚)・死者の都への門があり、広場から全部の家・礼拝堂・骨堂・北の門の先へ歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NamoriGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void namoriIsBuilt(GameTestHelper helper) {
        render();
        int cx = NamoriLayout.CX, cz = NamoriLayout.CZ, g = NamoriLayout.G;
        int lx = cx + NamoriLayout.LODE_U, lz = cz + NamoriLayout.LODE_V;
        T.check(WorldShape.blockAt(lx, g + 1, lz).isAir() && WorldShape.open(lx, g + 1, lz + 1), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos start = new BlockPos(lx, g + 1, lz + 1);
        // 段: 上の段は地面の 9 つ上
        T.check(NamoriLayout.rise(-20, -14) == 9 && NamoriLayout.rise(-20, -5) == 6 && NamoriLayout.rise(-20, 6) == 3, "段の高さが違う");
        int houses = 0;
        for (NamoriLayout.Building b : NamoriLayout.BUILDINGS) {
            int[] c = b.center();
            int x = cx + c[0], z = cz + c[1], f = b.floor();
            boolean roofed = false;
            for (int y = f + b.h(); y <= f + b.h() + 6; y++) roofed |= !WorldShape.blockAt(x, y, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(Paths.walk(start, x, z, 1) >= 0, b.id() + " へ行けない");
            if (b.kind() == NamoriLayout.Kind.HOUSE) houses++;
        }
        T.check(houses >= 10, "家が少ない: " + houses);
        int mv = (NamoriLayout.CH_V0 + NamoriLayout.CH_V1) / 2, om = (NamoriLayout.OS_V0 + NamoriLayout.OS_V1) / 2;
        T.check(Paths.walk(start, cx + NamoriLayout.CH_U0 + 2, cz + mv, 0) >= 0, "礼拝堂の祭壇の前へ行けない");
        T.check(Paths.walk(start, cx + NamoriLayout.OS_U0 + 1, cz + om, 0) >= 0, "骨堂へ入れない");
        int skulls = 0;
        for (int u = NamoriLayout.OS_U0; u <= NamoriLayout.OS_U1; u++) for (int v = NamoriLayout.OS_V0; v <= NamoriLayout.OS_V1; v++)
            if (WorldShape.blockAt(cx + u, g + 9 + 2, cz + v).is(Blocks.BONE_BLOCK)) skulls++;
        T.check(skulls >= 8, "骨堂の棚が少ない: " + skulls);
        boolean bell = false;
        for (int y = g + 25; y <= g + 32; y++) bell |= !WorldShape.blockAt(cx + NamoriLayout.CH_U1 - 1, y, cz + mv).isAir();
        T.check(bell, "鐘の小塔が無い");
        T.check(WorldShape.blockAt(cx + 2, g + 9 + 1, cz + NamoriLayout.GATE_V).is(Blocks.DEEPSLATE_BRICKS), "死者の都への門が無い");
        T.check(Paths.walk(start, cx, cz - NamoriLayout.R + 3, 1) >= 0, "北の門から出られない");
        T.check(Paths.walk(start, cx, cz + NamoriLayout.R - 2, 1) >= 0, "南の入口から出られない");
        Mmmo.LOGGER.info("ナモリ: 家 {}", houses);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = NamoriLayout.CX, cz = NamoriLayout.CZ, g = NamoriLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 3, g + 34, false, 6), "png", new File(dir, "namori_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 44, g - 3, g + 34, true, 6), "png", new File(dir, "namori_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ナモリの絵を書けない: {}", e.toString());
        }
    }
}
