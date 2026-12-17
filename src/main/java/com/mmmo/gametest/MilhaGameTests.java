package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.MilhaLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import com.mmmo.world.ZahraLayout;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 塩の町ミルハ(P4 第2章の町 2): 段の丘・塩田・塩の山、全部の建物(丘の上の段も)へ転移地点から歩いて行け、ザハラから道で着ける。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MilhaGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void milhaIsBuilt(GameTestHelper helper) {
        render();
        int cx = MilhaLayout.CX, cz = MilhaLayout.CZ, g = MilhaLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.CALM, "カルムに無い");
        T.check(WorldShape.blockAt(cx + MilhaLayout.LODE_U, g + 1, cz + MilhaLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos lode = new BlockPos(cx + MilhaLayout.LODE_U, g + 1, cz + MilhaLayout.LODE_V + 1);
        T.check(WorldShape.open(lode.getX(), lode.getY(), lode.getZ()), "転移地点の脇に立てない");
        // 丘の段(1 段目・2 段目の地面の高さ)と、塩田の水
        int mx = cx + MilhaLayout.MOUND_U, mz = cz + MilhaLayout.MOUND_V;
        T.check(WorldShape.open(mx + 24, g + 1 + MilhaLayout.STEP, mz), "丘の 1 段目の道に立てない");
        T.check(WorldShape.open(mx, g + 1 + 2 * MilhaLayout.STEP, mz + 7), "丘の 2 段目に立てない");
        int water = 0;
        for (int u = MilhaLayout.PAN_U0; u <= MilhaLayout.PAN_U1; u++) for (int v = MilhaLayout.PAN_V0; v <= MilhaLayout.PAN_V1; v++)
            if (WorldShape.blockAt(cx + u, g, cz + v).is(Blocks.WATER)) water++;
        T.check(water >= 300, "塩田が小さい: " + water);
        // 建物(作り直し 2026-11-18: 型): 人の立つ所へ歩ける・部屋ごとに家具・NPC は型の所・全部の戸口へ歩ける
        PlanChecks.check(MilhaLayout.PLAN, cx, g, cz, lode, "idris", "kamal", "nabil", "nasra", "safiya");
        PlanChecks.doors(MilhaLayout.PLAN, cx, cz, lode);
        int houses = 0, mound = 0;
        for (com.mmmo.world.Town1.B b : MilhaLayout.PLAN.buildings) {
            if (b.kind().equals("house")) houses++;
            if (Math.hypot((b.u0() + b.u1()) / 2.0 - MilhaLayout.MOUND_U, (b.v0() + b.v1()) / 2.0 - MilhaLayout.MOUND_V) < MilhaLayout.LEVEL1_R) mound++;
        }
        T.check(houses >= 20, "家が少ない: " + houses);
        T.check(mound >= 6, "丘の上の建物が少ない: " + mound);
        // 煙突の形の塔
        T.check(!WorldShape.blockAt(cx - 9, g + 2 * MilhaLayout.STEP + 20, cz - 13).isAir(), "ギルドの塔が無い");
        // ザハラの西の門から道で着ける
        BlockPos zahraWest = new BlockPos(ZahraLayout.CX - 58, ZahraLayout.G + 1, ZahraLayout.CZ + ZahraLayout.EW_V);
        T.check(Paths.walk(zahraWest, cx + 58, cz + MilhaLayout.EW_V, 2) >= 0, "ザハラからミルハへ歩いて行けない");
        int furniture = 0;
        for (int dx = -52; dx <= 52; dx++) for (int dz = -52; dz <= 52; dz++) {
            for (int y = g + 1; y <= g + 8; y++) {
                BlockState s = WorldShape.blockAt(cx + dx, y, cz + dz);
                if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) {
                    furniture++;
                    break;
                }
            }
        }
        T.check(furniture >= 40, "家具が少ない: " + furniture);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = MilhaLayout.CX, cz = MilhaLayout.CZ, g = MilhaLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 34, false, 4), "png", new File(dir, "milha_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 34, true, 4), "png", new File(dir, "milha_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 10, 28, g - 1, g + 32, false, 7), "png", new File(dir, "milha_mound.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 43, cz, 14, g - 2, g + 6, false, 9), "png", new File(dir, "milha_pans.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ミルハの絵を書けない: {}", e.toString());
        }
    }
}
