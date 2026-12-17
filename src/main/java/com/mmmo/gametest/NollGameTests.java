package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.NollLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 丘の穴の村ノル(P4): 丘 4 つ、穴の家は丸い扉から中の部屋へ広場から歩いて行け、部屋の上は丘で覆われている。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NollGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void nollIsBuilt(GameTestHelper helper) {
        render();
        int cx = NollLayout.CX, cz = NollLayout.CZ, g = NollLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx, g + 1, cz + NollLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        for (NollLayout.Hill h : NollLayout.HILLS) T.check(WorldShape.height(cx + h.cu(), cz + h.cv()) >= 0 && !WorldShape.blockAt(cx + h.cu(), g + 6, cz + h.cv()).isAir(), "丘が無い: " + h);
        BlockPos plaza = new BlockPos(cx + 2, g + 1, cz + NollLayout.LODE_V);
        T.check(Paths.walk(new BlockPos(cx + NollLayout.R - 1, g + 1, cz + 2), cx + 2, cz + NollLayout.LODE_V, 0) >= 0, "東の入口から広場へ行けない");
        for (NollLayout.Burrow b : NollLayout.BURROWS) {
            // 施設の穴は扉を外して広い口にする(world/FacilityFronts。依頼者の指示 2026-11-25)
            T.check(WorldShape.blockAt(cx + b.fu(), g + 1, cz + b.fv()).getBlock() instanceof DoorBlock || WorldShape.blockAt(cx + b.fu(), g + 1, cz + b.fv()).isAir(), b.id() + " に扉が無い");
            int[] c = b.center();
            T.check(WorldShape.open(cx + c[0], g + 1, cz + c[1]), b.id() + " の部屋に立てない");
            T.check(!WorldShape.blockAt(cx + c[0], g + NollLayout.ROOM_H + 1, cz + c[1]).isAir(), b.id() + " の部屋に天井が無い");
            T.check(Paths.walk(plaza, cx + c[0], cz + c[1], 0) >= 0, b.id() + " の部屋へ行けない");
        }
        // 型の家(作り直し 2026-11-18): 人の立つ所へ広場から歩ける、部屋ごとの家具、NPC の場所が型と合う
        var plan = NollLayout.PLAN;
        T.check(plan.buildings.size() == NollLayout.BURROWS.size() + NollLayout.COTTAGES.size(), "型の家の数が違う");
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            for (var e : b.spots().entrySet()) {
                var sp = e.getValue();
                int x = cx + sp.u(), y = g + sp.y(), z = cz + sp.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(Paths.walk(plaza, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (com.mmmo.world.Town1.Room r2 : b.rooms()) {
                int n = 0;
                for (int u = r2.u0(); u <= r2.u1(); u++) for (int v = r2.v0(); v <= r2.v1(); v++) for (int y = r2.y(); y <= r2.y() + 1; y++) {
                    var st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r2.role() + " に家具が少ない: " + n);
            }
        }
        for (String id : new String[] {"pip", "hob"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = NollLayout.G - 4, y1 = NollLayout.G + 24;
            ImageIO.write(SilvaraGameTests.iso(NollLayout.CX, NollLayout.CZ, 46, y0, y1, false, 7), "png", new File(dir, "noll_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(NollLayout.CX, NollLayout.CZ, 46, y0, y1, true, 7), "png", new File(dir, "noll_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ノルの絵を書けない: {}", e.toString());
        }
    }
}
