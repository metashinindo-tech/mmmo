package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.HisokaLayout;
import com.mmmo.world.MinamoLayout;
import com.mmmo.world.MiokuriLayout;
import com.mmmo.world.NamoriLayout;
import com.mmmo.world.NarikaneLayout;
import com.mmmo.world.NigayomoLayout;
import com.mmmo.world.NoctiaLayout;
import com.mmmo.world.OribeLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import com.mmmo.world.YoshikaLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * ノクト湿地の都と町と村の中(作り直し 2026-11-19): 全部の建物の部屋に家具 3 つ以上と灯り、外に立っていた NPC は建物の中で、転移地点から歩いて行ける。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctInteriorGameTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void noctBuildingsAreFurnished(GameTestHelper helper) {
        List<String> bare = new ArrayList<>();
        for (NoctiaLayout.Building b : NoctiaLayout.BUILDINGS)
            if (b.kind() != NoctiaLayout.Kind.HALL && !b.id().equals("chapel"))
                room(bare, "noctia:" + b.id(), NoctiaLayout.CX, NoctiaLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), NoctiaLayout.G + b.floor());
        for (MiokuriLayout.Building b : MiokuriLayout.BUILDINGS)
            room(bare, "miokuri:" + b.id(), MiokuriLayout.CX, MiokuriLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), MiokuriLayout.G);
        for (YoshikaLayout.Building b : YoshikaLayout.BUILDINGS)
            room(bare, "yoshika:" + b.id(), YoshikaLayout.CX, YoshikaLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), YoshikaLayout.G + b.floor());
        for (NigayomoLayout.Building b : NigayomoLayout.BUILDINGS)
            if (b.kind() != NigayomoLayout.Kind.SHED) room(bare, "nigayomo:" + b.id(), NigayomoLayout.CX, NigayomoLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), NigayomoLayout.G);
        for (MinamoLayout.Building b : MinamoLayout.BUILDINGS)
            room(bare, "minamo:" + b.id(), MinamoLayout.CX, MinamoLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), MinamoLayout.G);
        for (NarikaneLayout.Building b : NarikaneLayout.BUILDINGS)
            room(bare, "narikane:" + b.id(), NarikaneLayout.CX, NarikaneLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), NarikaneLayout.G);
        for (OribeLayout.Building b : OribeLayout.BUILDINGS)
            if (b.kind() != OribeLayout.Kind.SUNKEN) room(bare, "oribe:" + b.id(), OribeLayout.CX, OribeLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), OribeLayout.G);
        for (NamoriLayout.Building b : NamoriLayout.BUILDINGS)
            room(bare, "namori:" + b.id(), NamoriLayout.CX, NamoriLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1(), b.floor());
        T.check(NarikaneLayout.BUILDINGS.stream().filter(b -> b.kind() == NarikaneLayout.Kind.FACILITY).count() == 3, "ナリカネの鐘守の家・店・宿が置けていない");
        T.check(bare.isEmpty(), "家具か灯りの無い部屋: " + bare);
        // 外に立っていた NPC(と渡し守の館の 2 人)は建物の中
        String[][] npcs = {{"narikane", "kaneyoshi"}, {"narikane", "tsuzumi"}, {"hisoka", "gensai"}, {"hisoka", "nagi"}, {"miokuri", "sada"}, {"miokuri", "rokurou"}};
        for (String[] n : npcs) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + n[1] + ".json").getAsJsonObject();
            int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
            boolean in = switch (n[1]) {
                case "kaneyoshi" -> foot(NarikaneLayout.BUILDINGS.stream().filter(b -> b.id().equals("ringer")).findFirst().map(b -> new int[] {b.u0(), b.v0(), b.u1(), b.v1()})
                        .orElse(null), x - NarikaneLayout.CX, z - NarikaneLayout.CZ);
                case "tsuzumi" -> foot(NarikaneLayout.BUILDINGS.stream().filter(b -> b.id().equals("shop")).findFirst().map(b -> new int[] {b.u0(), b.v0(), b.u1(), b.v1()})
                        .orElse(null), x - NarikaneLayout.CX, z - NarikaneLayout.CZ);
                case "gensai", "nagi" -> HisokaLayout.HUTS.stream().anyMatch(h -> Math.hypot(x - HisokaLayout.CX - h.cu(), z - HisokaLayout.CZ - h.cv()) < h.r() - 0.5);
                default -> foot(MiokuriLayout.BUILDINGS.stream().filter(b -> b.id().equals("ferry_hall")).findFirst().map(b -> new int[] {b.u0(), b.v0(), b.u1(), b.v1()})
                        .orElse(null), x - MiokuriLayout.CX, z - MiokuriLayout.CZ);
            };
            T.check(in && WorldShape.open(x, y, z), n[1] + " が建物の中に立てない: " + x + "," + y + "," + z);
            TravelPoints.Point tp = TravelPoints.plaza(n[0]);
            T.check(Paths.walk(new BlockPos(tp.x(), tp.y(), tp.z() + 1), x, z, 1) >= 0, n[1] + " へ転移地点から行けない");
        }
        helper.succeed();
    }

    private static boolean foot(int[] box, int u, int v) {
        return box != null && u > box[0] && u < box[2] && v > box[1] && v < box[3];
    }

    /** 部屋(壁の内)の床の上 2 段に家具 3 つ以上、床から 6 段の内に灯り。 */
    private static void room(List<String> bare, String id, int cx, int cz, int u0, int v0, int u1, int v1, int ground) {
        int furn = 0, lamp = 0;
        for (int u = u0 + 1; u < u1; u++) for (int v = v0 + 1; v < v1; v++) {
            for (int y = 1; y <= 2; y++) if (TownGameTests.furniture(WorldShape.blockAt(cx + u, ground + y, cz + v))) furn++;
            for (int y = 1; y <= 6; y++) {
                var s = WorldShape.blockAt(cx + u, ground + y, cz + v);
                if (s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.OCHRE_FROGLIGHT) || s.is(Blocks.VERDANT_FROGLIGHT) || s.is(Blocks.PEARLESCENT_FROGLIGHT)) lamp++;
            }
        }
        if (furn < 3 || lamp < 1) bare.add(id + "(" + furn + "," + lamp + ")");
    }
}
