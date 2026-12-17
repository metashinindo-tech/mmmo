package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.BergholmLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.SeelindeLayout;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.ValmeLayout;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * グラシエの町ベルクホルム・ゼーリンデ・ヴァルメの中(作り直し 2026-11-19): 全部の建物の全部の階に家具 3 つ以上と灯り、上の階へ梯子、
 * 外に立っていた NPC は建物の中で(グラシエの村 5 つも)、転移地点から歩いて行ける。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacieTownInteriorGameTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void glacieTownsAreFurnished(GameTestHelper helper) {
        List<String> bare = new ArrayList<>();
        for (BergholmLayout.Building b : BergholmLayout.BUILDINGS) {
            if (b.id().equals("church") || b.id().equals("smelter")) continue;
            room(bare, "bergholm:" + b.id(), BergholmLayout.CX + b.u0(), BergholmLayout.CZ + b.v0(), BergholmLayout.CX + b.u1(), BergholmLayout.CZ + b.v1(),
                    b.ground(), BergholmLayout.floors(b), BergholmLayout.CX, BergholmLayout.CZ, BergholmLayout.ladderCell(b));
        }
        for (SeelindeLayout.Building b : SeelindeLayout.BUILDINGS) {
            if (b.id().equals("church") || b.id().equals("cemetery")) continue;
            room(bare, "seelinde:" + b.id(), b.x0(), b.z0(), b.x1(), b.z1(), b.ground(), SeelindeLayout.floors(b), 0, 0, SeelindeLayout.ladderCell(b));
        }
        for (ValmeLayout.Building b : ValmeLayout.BUILDINGS) {
            if (b.id().equals("bathhouse")) continue;
            room(bare, "valme:" + b.id(), ValmeLayout.CX + b.u0(), ValmeLayout.CZ + b.v0(), ValmeLayout.CX + b.u1(), ValmeLayout.CZ + b.v1(),
                    ValmeLayout.G, ValmeLayout.floors(b), ValmeLayout.CX, ValmeLayout.CZ, ValmeLayout.ladderCell(b));
        }
        for (com.mmmo.world.GlacierVillages.Hut b : com.mmmo.world.GlacierVillages.all()) {
            if (b.look() == com.mmmo.world.GlacierVillages.Look.RUIN) continue;   // 雪に呑まれた廃村フィンデルの焼け跡は空き家のまま
            room(bare, "village:" + b.id(), b.x0(), b.z0(), b.x1(), b.z1(), b.y(), com.mmmo.world.GlacierVillages.floors(b), 0, 0,
                    com.mmmo.world.GlacierVillages.ladderCell(b));
        }
        for (com.mmmo.world.GlacionLayout.Building b : com.mmmo.world.GlacionLayout.BUILDINGS)
            for (int f : com.mmmo.world.GlacionLayout.floors(b)) beds(bare, "glacion:" + b.id(), com.mmmo.world.GlacionLayout.CX + b.u0(), com.mmmo.world.GlacionLayout.CZ + b.v0(),
                    com.mmmo.world.GlacionLayout.CX + b.u1(), com.mmmo.world.GlacionLayout.CZ + b.v1(), b.ground() + f + 1);
        for (com.mmmo.world.FrosvaleLayout.Building b : com.mmmo.world.FrosvaleLayout.BUILDINGS)
            for (int f : com.mmmo.world.FrosvaleLayout.floors(b)) beds(bare, "frosvale:" + b.id(), com.mmmo.world.FrosvaleLayout.CX + b.u0(), com.mmmo.world.FrosvaleLayout.CZ + b.v0(),
                    com.mmmo.world.FrosvaleLayout.CX + b.u1(), com.mmmo.world.FrosvaleLayout.CZ + b.v1(), com.mmmo.world.FrosvaleLayout.G + f + 1);
        T.check(bare.isEmpty(), "家具か灯りか梯子の無い階・半分の寝台: " + bare);
        String[][] npcs = {{"bergholm", "gunnar", "smelter"}, {"bergholm", "brand", "smelter"}, {"seelinde", "liv", "guild"}, {"seelinde", "vera", "guild"},
                {"valme", "haldis", "bathhouse"}, {"serak", "pema", "serak_gate"}, {"serak", "dolma", "serak_gate"}, {"isholt", "toke", "isholt_3"},
                {"kaldra", "gerd", "kaldra_watch"}, {"findel", "arne", ""}, {"findel", "sigrid", ""}, {"tarun", "altan", ""}};
        for (String[] n : npcs) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + n[1] + ".json").getAsJsonObject();
            int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
            boolean in = switch (n[0]) {
                case "bergholm" -> BergholmLayout.building(n[2]).foot(x - BergholmLayout.CX, z - BergholmLayout.CZ);
                case "seelinde" -> SeelindeLayout.building(n[2]).foot(x, z);
                case "serak", "isholt", "kaldra" -> com.mmmo.world.GlacierVillages.all().stream().anyMatch(h -> h.id().equals(n[2]) && h.foot(x, z));
                case "findel", "tarun" -> true;   // 天幕(中が空いて立てるかは open で見る)
                case "valme" -> ValmeLayout.building(n[2]).foot(x - ValmeLayout.CX, z - ValmeLayout.CZ);
                default -> false;
            };
            T.check(in && WorldShape.open(x, y, z), n[1] + " が " + n[2] + " の中に立てない");
            TravelPoints.Point tp = TravelPoints.plaza(n[0]);
            T.check(Paths.walk(new BlockPos(tp.x(), tp.y(), tp.z() + 1), x, z, 1) >= 0, n[1] + " へ転移地点から行けない");
        }
        helper.succeed();
    }

    /** 1 軒の階ごとの家具と灯り、上の階への梯子(座標は世界。ox, oz = 梯子の列の原点)。 */
    private static void room(List<String> bare, String id, int x0, int z0, int x1, int z1, int ground, int[] floors, int ox, int oz, int[] ladder) {
        for (int f : floors) {
            int furn = 0, lamp = 0;
            for (int x = x0 + 1; x < x1; x++) for (int z = z0 + 1; z < z1; z++) {
                for (int y = f + 1; y <= f + 2; y++) if (TownGameTests.furniture(WorldShape.blockAt(x, ground + y, z))) furn++;
                for (int y = f + 1; y <= f + 6; y++) if (WorldShape.blockAt(x, ground + y, z).is(Blocks.LANTERN)) lamp++;
            }
            if (furn < 3 || lamp < 1) bare.add(id + "@" + f + "(" + furn + "," + lamp + ")");
            beds(bare, id, x0, z0, x1, z1, ground + f + 1);
        }
        if (floors.length > 1 && !WorldShape.blockAt(ox + ladder[0], ground + floors[floors.length - 1], oz + ladder[1]).is(Blocks.LADDER)) bare.add(id + " 梯子");
    }

    /** 寝台の頭と足が揃っているか(高さ y の部屋の中)。 */
    private static void beds(List<String> bad, String id, int x0, int z0, int x1, int z1, int y) {
        for (int x = x0 + 1; x < x1; x++) for (int z = z0 + 1; z < z1; z++) {
            var st = WorldShape.blockAt(x, y, z);
            if (!(st.getBlock() instanceof net.minecraft.world.level.block.BedBlock)) continue;
            var f = st.getValue(net.minecraft.world.level.block.BedBlock.FACING);
            boolean head = st.getValue(net.minecraft.world.level.block.BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD;
            int px = x + (head ? -f.getStepX() : f.getStepX()), pz = z + (head ? -f.getStepZ() : f.getStepZ());
            if (!(WorldShape.blockAt(px, y, pz).getBlock() instanceof net.minecraft.world.level.block.BedBlock)) bad.add(id + " 半分の寝台 " + x + "," + y + "," + z);
        }
    }
}
