package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.ValmeLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 峠の湯ヴァルメ(P4、グラシエ山脈): 街道の南北の端から広場へ、橋を渡って川の西の宿へ、全部の建物の戸口へ歩いて行ける。
 * 湯の川・源泉・湯船・足湯の水と、湯けむりを出す所(hotWater)が水の所と合う。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ValmeGameTests {

    private static final int CX = ValmeLayout.CX, CZ = ValmeLayout.CZ, G = ValmeLayout.G;

    @GameTest(template = "empty", timeoutTicks = 300, batch = "valme")
    public static void valmeIsBuilt(GameTestHelper helper) {
        render();
        T.check(Continent.regionAt(CX, CZ) == Continent.Region.GLACIE, "グラシエの中でない");
        T.check(WorldShape.blockAt(CX + ValmeLayout.LODE_U, G + 1, CZ + ValmeLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos plaza = new BlockPos(CX + ValmeLayout.LODE_U, G + 1, CZ + ValmeLayout.LODE_V + 1);
        T.check(WorldShape.open(plaza.getX(), plaza.getY(), plaza.getZ()), "広場に立てない");
        T.check(Paths.walk(plaza, CX, CZ - 70, 2) >= 0 && Paths.walk(plaza, CX + 30, CZ + 70, 3) >= 0, "街道の南北の端へ出られない");
        for (int b : ValmeLayout.BRIDGES) T.check(Paths.walk(plaza, CX + ValmeLayout.WALK_E, CZ + b, 0) >= 0, "橋を渡れない: " + b);
        int houses = 0;
        for (ValmeLayout.Building b : ValmeLayout.BUILDINGS) {
            if (b.kind() == ValmeLayout.Kind.HOUSE) houses++;
            int[] c = b.center();
            boolean roofed = false;
            for (int i = G + b.h(); i <= G + b.h() + 22; i++) roofed |= !WorldShape.blockAt(CX + c[0], i, CZ + c[1]).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            int[] d = b.outsideDoor();
            T.check(Paths.walk(plaza, CX + d[0], CZ + d[1], 1) >= 0, b.id() + " の戸口へ行けない");
        }
        T.check(houses >= 20, "宿が少ない: " + houses);
        // 湯けむりの所(hotWater)は、どれもその高さが水
        int hot = 0, bad = 0;
        for (int dx = -ValmeLayout.R; dx <= ValmeLayout.R; dx++) for (int dz = -ValmeLayout.R; dz <= ValmeLayout.R; dz++) {
            int y = ValmeLayout.hotWater(CX + dx, CZ + dz);
            if (y < 0) continue;
            hot++;
            if (!WorldShape.blockAt(CX + dx, y, CZ + dz).is(Blocks.WATER)) bad++;
        }
        T.check(hot >= 500 && bad == 0, "湯の所: " + hot + " 水でない所: " + bad);
        T.check(WorldShape.blockAt(CX + ValmeLayout.SPRING_U, G - 1, CZ + ValmeLayout.SPRING_V).is(Blocks.WATER), "源泉が無い");
        int[] detail = SilvaraGameTests.detail(CX, CZ, G, 52);
        T.check(detail[0] >= 40 && detail[1] >= 10 && detail[2] >= 2, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 62, G - 4, G + 40, false, 5), "png", new File(dir, "valme_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 62, G - 4, G + 40, true, 5), "png", new File(dir, "valme_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ヴァルメの絵を書けない: {}", e.toString());
        }
    }
}
