package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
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

/** 隊商の町ザハラ(P4 第2章の町 1): 池・壁と門・隊商宿・屋敷が揃い(作り直し 2026-11-18: 型)、全部の建物へ転移地点から歩いて行け、カルマードから道で着ける。絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ZahraGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void zahraIsBuilt(GameTestHelper helper) {
        render();
        int cx = ZahraLayout.CX, cz = ZahraLayout.CZ, g = ZahraLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.CALM, "カルムに無い");
        T.check(WorldShape.blockAt(cx + ZahraLayout.LODE_U, g + 1, cz + ZahraLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos lode = new BlockPos(cx + ZahraLayout.LODE_U, g + 1, cz + ZahraLayout.LODE_V + 1);
        T.check(WorldShape.open(lode.getX(), lode.getY(), lode.getZ()), "転移地点の脇に立てない");
        // 池(水)と、町の壁
        T.check(WorldShape.blockAt(cx + ZahraLayout.POOL_U, g, cz + ZahraLayout.POOL_V).is(Blocks.WATER), "池が無い");
        T.check(!WorldShape.blockAt(cx + 38, g + 3, cz - 38).isAir(), "町の壁が無い");
        // 門: 東西南北から転移地点へ
        int[][] gates = {{0, 58}, {0, -58}, {58, ZahraLayout.EW_V}, {-58, ZahraLayout.EW_V}};
        for (int[] gt : gates) {
            BlockPos at = new BlockPos(cx + gt[0], WorldShape.standY(cx + gt[0], cz + gt[1]), cz + gt[1]);
            T.check(at.getY() > 0 && Paths.walk(at, lode.getX(), lode.getZ(), 1) >= 0, "門から転移地点へ行けない: " + gt[0] + "," + gt[1]);
        }
        // 建物(作り直し 2026-11-18: 型): 人の立つ所へ歩ける・部屋ごとに家具・NPC は型の所・全部の戸口へ歩ける・屋敷の数と屋根
        PlanChecks.check(ZahraLayout.PLAN, cx, g, cz, lode, "basim", "dalia", "jamila", "rahim");
        PlanChecks.doors(ZahraLayout.PLAN, cx, cz, lode);
        int villas = 0;
        for (com.mmmo.world.Town1.B b : ZahraLayout.PLAN.buildings) {
            if (!b.kind().equals("house")) continue;
            villas++;
            int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
            T.check(!WorldShape.blockAt(cx + mu, g + b.wallTop(), cz + mv).isAir() || !WorldShape.blockAt(cx + mu + 1, g + b.wallTop(), cz + mv + 1).isAir(),
                    b.id() + " に屋根が無い");
        }
        T.check(villas >= 12, "屋敷が少ない: " + villas);
        T.check(ZahraLayout.PLAN.byId("inn") != null && ZahraLayout.PLAN.byId("guild") != null && ZahraLayout.PLAN.byId("shop") != null
                && ZahraLayout.PLAN.byId("smith") != null, "施設が足りない");
        // カルマードの北の門から道で着ける
        BlockPos calmardNorth = new BlockPos(com.mmmo.world.CalmardLayout.CX, com.mmmo.world.CalmardLayout.G + 1, com.mmmo.world.CalmardLayout.CZ - 70);
        T.check(Paths.walk(calmardNorth, cx, cz + 58, 2) >= 0, "カルマードからザハラへ歩いて行けない");
        // 家具
        int furniture = 0;
        for (int dx = -52; dx <= 52; dx++) for (int dz = -52; dz <= 52; dz++) {
            BlockState s = WorldShape.blockAt(cx + dx, g + 1, cz + dz);
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) furniture++;
        }
        T.check(furniture >= 40, "家具が少ない: " + furniture);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = ZahraLayout.CX, cz = ZahraLayout.CZ, g = ZahraLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 22, false, 4), "png", new File(dir, "zahra_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 64, g - 3, g + 22, true, 4), "png", new File(dir, "zahra_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + 24, cz - 24, 16, g - 1, g + 20, false, 9), "png", new File(dir, "zahra_caravan.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 26, cz - 22, 14, g - 1, g + 20, false, 9), "png", new File(dir, "zahra_guild.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 38, cz + 6, 16, g - 1, g + 14, true, 9), "png", new File(dir, "zahra_villas.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ザハラの絵を書けない: {}", e.toString());
        }
    }
}
