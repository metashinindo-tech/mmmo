package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.WadiaLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 崖の町ワディア(P4 第2章の町 3): 崖と岩陰(上に岩、中に部屋)、段々の家、扉のある部屋へ転移地点から歩いて行け、街道から道で着ける。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WadiaGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void wadiaIsBuilt(GameTestHelper helper) {
        render();
        int cx = WadiaLayout.CX, cz = WadiaLayout.CZ, g = WadiaLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.CALM, "カルムに無い");
        T.check(WorldShape.blockAt(cx + WadiaLayout.LODE_U, g + 1, cz + WadiaLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos lode = new BlockPos(cx + WadiaLayout.LODE_U, g + 1, cz + WadiaLayout.LODE_V + 1);
        // 崖: 岩陰の外は崖の上まで岩。岩陰の中は床から天井の下まで空き、天井の上は岩
        T.check(!WorldShape.blockAt(cx + 40, g + 20, cz + WadiaLayout.CLIFF_V - 6).isAir(), "崖が無い");
        int ax = cx, az = cz + WadiaLayout.CLIFF_V - 4;
        T.check(WorldShape.open(ax, g + 1, az + 2), "岩陰の中に立てない");
        T.check(!WorldShape.blockAt(ax, g + WadiaLayout.CLIFF_TOP - 2, az).isAir(), "岩陰の上に岩が無い");
        // 建物(作り直し 2026-11-18: 型): 人の立つ所へ歩ける・部屋ごとに家具・NPC は型の所・全部の戸口へ歩ける。段々の家の数と高さ
        PlanChecks.check(WadiaLayout.PLAN, cx, g, cz, lode, "farid", "faris", "hala", "huda", "zayd");
        PlanChecks.doors(WadiaLayout.PLAN, cx, cz, lode);
        int pueblo = 0, tall = 0;
        for (com.mmmo.world.Town1.B b : WadiaLayout.PLAN.buildings) {
            if (!b.id().startsWith("pueblo_")) continue;
            pueblo++;
            if (b.wallTop() >= 12) tall++;
            int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
            T.check(!WorldShape.blockAt(cx + mu, g + b.wallTop(), cz + mv).isAir(), b.id() + " に屋根が無い");
        }
        T.check(pueblo >= 30 && tall >= 8, "段々の家が少ない: " + pueblo + "・高い " + tall);
        // 街道から道で着ける
        BlockPos hw = new BlockPos(-1400, WorldShape.standY(-1400, -3000), -3000);
        T.check(hw.getY() > 0 && Paths.walk(hw, cx + 58, cz + WadiaLayout.EW_V, 2) >= 0, "街道からワディアへ歩いて行けない");
        int furniture = 0;
        for (int dx = -56; dx <= 56; dx++) for (int dz = -56; dz <= 56; dz++) {
            BlockState s = WorldShape.blockAt(cx + dx, g + 1, cz + dz);
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) furniture++;
        }
        T.check(furniture >= 40, "家具が少ない: " + furniture);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = WadiaLayout.CX, cz = WadiaLayout.CZ, g = WadiaLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 36, false, 4), "png", new File(dir, "wadia_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 36, true, 4), "png", new File(dir, "wadia_iso_sw.png"));
            // 岩陰の中(天井の下まで)
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 30, 26, g - 1, g + 12, false, 7), "png", new File(dir, "wadia_alcove.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 36, cz + 4, 22, g - 1, g + 18, false, 7), "png", new File(dir, "wadia_pueblo.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ワディアの絵を書けない: {}", e.toString());
        }
    }
}
