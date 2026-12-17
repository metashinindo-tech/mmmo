package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.CalmardLayout;
import com.mmmo.world.Paths;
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

/** 砂の都カルマード(P4 第2章): 城壁と門、鋳造所の紋、塔の家と屋上の橋、市場の日よけ、全部の建物へ広場から歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmardGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void calmardIsBuilt(GameTestHelper helper) {
        render();
        int cx = CalmardLayout.CX, cz = CalmardLayout.CZ, g = CalmardLayout.G;
        // 転移地点(広場の真ん中)
        T.check(WorldShape.blockAt(cx, g + 1, cz).is(Blocks.LODESTONE) && WorldShape.open(cx, g + 1, cz + 1), "転移地点が無い");
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 1);
        // 城壁と門: 壁の上は高さ WALL_H、門は通れて、門の外から広場へ歩ける
        T.check(!WorldShape.blockAt(cx + 30, g + CalmardLayout.WALL_H, cz - CalmardLayout.OUT).isAir(), "北の城壁が無い");
        int[][] gates = {{CalmardLayout.GATE_S, CalmardLayout.OUT + 2}, {CalmardLayout.OUT + 2, CalmardLayout.GATE_E}, {CalmardLayout.GATE_N, -CalmardLayout.OUT - 2}};
        for (int[] gt : gates) {
            T.check(WorldShape.open(cx + gt[0], g + 1, cz + gt[1]), "門の外に立てない: " + gt[0] + "," + gt[1]);
            T.check(Paths.walk(new BlockPos(cx + gt[0], g + 1, cz + gt[1]), cx, cz + 1, 1) >= 0, "門から広場へ行けない: " + gt[0] + "," + gt[1]);
        }
        T.check(!WorldShape.blockAt(cx + CalmardLayout.CORNER, g + CalmardLayout.WALL_H + 3, cz + CalmardLayout.CORNER).isAir(), "四隅の塔が無い");
        // 鋳造所: 南の面の紋(金の輪と器)、塔の高さ
        int gold = 0, raw = 0;
        for (int du = -5; du <= 5; du++) for (int y = 1; y <= CalmardLayout.MINT_H; y++) {
            BlockState s = WorldShape.blockAt(cx + du, g + y, cz + CalmardLayout.MINT_V1);
            if (s.is(Blocks.GOLD_BLOCK)) gold++;
            if (s.is(Blocks.RAW_GOLD_BLOCK)) raw++;
        }
        T.check(gold >= 12 && raw >= 3, "鋳造所の紋が無い: 金 " + gold + "・器 " + raw);
        T.check(!WorldShape.blockAt(cx + CalmardLayout.MINT_T0, g + CalmardLayout.MINT_TOP, cz + CalmardLayout.MINT_TV0).isAir(), "鋳造所の塔が低い");
        // 鋳造所と祈りの塔(Java)の中へ広場から
        for (CalmardLayout.Building b : CalmardLayout.BUILDINGS) {
            int[] in = b.inside();
            T.check(WorldShape.open(cx + in[0], g + 1, cz + in[1]), b.id() + " の中に立てない");
            T.check(Paths.walk(plaza, cx + in[0], cz + in[1], 0) >= 0, b.id() + " へ行けない");
        }
        // 型の建物(作り直し 2026-11-18): 戸口と人の立つ所へ広場から、部屋ごとの家具、塔の屋上、NPC の場所
        var plan = CalmardLayout.PLAN;
        PlanChecks.check(plan, cx, g, cz, plaza, "laila", "tariq", "rashid", "jamil", "nour", "fatima", "omar", "salma", "hakim", "amina", "khalid",
                "zaynab", "yasmin");
        PlanChecks.doors(plan, cx, cz, plaza);
        int towers = 0, tall = 0, bridges = 0;
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            if (b.kind().equals("bridge")) {
                bridges++;
                int mu = (b.u0() + b.u1()) / 2, mid = (b.v0() + b.v1()) / 2, y = b.top() - 1;
                T.check(WorldShape.blockAt(cx + mu, g + y, cz + mid).is(Blocks.JUNGLE_PLANKS), "橋の板が無い: " + b.id());
                T.check(WorldShape.open(cx + mu, g + y + 1, cz + b.v0() - 1) && WorldShape.open(cx + mu, g + y + 1, cz + b.v1() + 1), "橋の口が塞がる: " + b.id());
                continue;
            }
            if (!b.kind().equals("house")) continue;
            towers++;
            if (b.wallTop() >= 28) tall++;
            int mu = (b.u0() + b.u1()) / 2, mv = (b.v0() + b.v1()) / 2;
            T.check(!WorldShape.blockAt(cx + mu, g + b.wallTop(), cz + mv).isAir(), b.id() + " の屋上が無い");
        }
        T.check(towers >= 80, "塔の家が少ない: " + towers);
        T.check(tall >= 15, "高い塔(7 階以上)が少ない: " + tall);
        T.check(bridges >= 8, "屋上の橋が少ない: " + bridges);
        // 市場の通りの日よけ(色の布)
        int awning = 0;
        for (int du = 14; du < 60; du++) {
            int dv = -Math.round(du * 13F / 78F);
            BlockState s = WorldShape.blockAt(cx + du, g + CalmardLayout.AWNING_Y, cz + dv);
            if (s.is(Blocks.ORANGE_WOOL) || s.is(Blocks.RED_WOOL) || s.is(Blocks.WHITE_WOOL) || s.is(Blocks.YELLOW_WOOL)) awning++;
        }
        T.check(awning >= 30, "市場の日よけが少ない: " + awning);
        // 家具と通りの物
        int furniture = 0;
        for (int dx = -62; dx <= 62; dx++) for (int dz = -62; dz <= 62; dz++) {
            BlockState s = WorldShape.blockAt(cx + dx, g + 1, cz + dz);
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("handcrafted")) furniture++;
        }
        T.check(furniture >= 150, "家具が少ない: " + furniture);
        helper.succeed();
    }

    /** 斜め上から見た絵。mmmo.preview が決まっている時だけ。 */
    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = CalmardLayout.CX, cz = CalmardLayout.CZ, g = CalmardLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 94, g - 3, g + 46, false, 3), "png", new File(dir, "calmard_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 94, g - 3, g + 46, true, 3), "png", new File(dir, "calmard_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 28, 22, g - 1, g + 40, false, 7), "png", new File(dir, "calmard_mint.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 35, cz - 40, 26, g - 1, g + 36, false, 6), "png", new File(dir, "calmard_towers.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + 25, cz - 4, 24, g - 1, g + 8, false, 7), "png", new File(dir, "calmard_souk.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + 14, cz + 50, 18, g - 1, g + 10, false, 8), "png", new File(dir, "calmard_inn.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 30, cz + 8, 34, g - 1, g + 26, true, 5), "png", new File(dir, "calmard_facilities.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("カルマードの絵を書けない: {}", e.toString());
        }
    }
}
