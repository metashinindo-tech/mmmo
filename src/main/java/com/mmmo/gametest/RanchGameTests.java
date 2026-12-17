package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.RanchLayout;
import com.mmmo.world.Town1;
import com.mmmo.world.TravelPoints;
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

/**
 * リーフェ T1 牧場の町ハルヴェン(作り直し 2026-11-18: 最初の町と同じ作り方)。転移地点・水路と水車・若草色の屋根・干し草、
 * 街道から門をくぐって広場へ、広場から全部の建物の戸口と人の立つ所へ歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RanchGameTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void ranchIsBuilt(GameTestHelper helper) {
        render();
        int cx = RanchLayout.CX, cz = RanchLayout.CZ, g = RanchLayout.G;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.RIEFE, "リーフェの中でない");
        T.check(WorldShape.blockAt(cx, g + 1, cz).isAir() && TravelPoints.plaza("ranch") != null, "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        T.check(RanchLayout.PLAN.buildings.size() >= 14, "町の型の一覧が読めていない: " + RanchLayout.PLAN.buildings.size());
        int wheel = 0, hay = 0, copper = 0, water = 0;
        for (int dx = -60; dx <= 60; dx++) for (int dz = -60; dz <= 60; dz++) {
            if (WorldShape.blockAt(cx + dx, g - 1, cz + dz).is(Blocks.WATER) && dx > 18 && dx < 30) water++;
            for (int y = g - 3; y <= g + 30; y++) {
                var st = WorldShape.blockAt(cx + dx, y, cz + dz);
                if (st.is(Blocks.STRIPPED_SPRUCE_LOG) && dx > 15 && dx < 30) wheel++;
                if (st.is(Blocks.HAY_BLOCK)) hay++;
                if (st.is(Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS)) copper++;
            }
        }
        T.check(water > 300, "水路に水が無い: " + water);
        T.check(wheel > 6, "水車が無い: " + wheel);
        T.check(hay > 20, "干し草が少ない: " + hay);
        T.check(copper > 300, "若草色の屋根が少ない: " + copper);
        BlockPos plaza = new BlockPos(cx + 3, g + 1, cz + 3);
        T.check(Paths.walk(new BlockPos(cx - 66, WorldShape.height(cx - 66, cz) + 1, cz), cx + 3, cz + 3, 0) >= 0, "街道から門をくぐって広場へ行けない");
        // 大通り(幅 7)は門の内から水路の橋の先まで空いている
        for (int u = -40; u <= 50; u += 5) for (int v = -2; v <= 2; v++)
            T.check(WorldShape.open(cx + u, g + 1, cz + v) || WorldShape.blockAt(cx + u, g + 1, cz + v).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(),
                    "大通りが塞がっている: " + u + "," + v);
        for (Town1.B b : RanchLayout.PLAN.buildings) {
            for (Town1.Door d : b.doors()) T.check(Paths.walk(plaza, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない: " + d.ou() + "," + d.ov());
            for (var e : b.spots().entrySet()) {
                Town1.Spot s = e.getValue();
                int x = cx + s.u(), y = g + s.y(), z = cz + s.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(!WorldShape.blockAt(x, y - 1, z).isAir(), e.getKey() + " の足元が無い(床下)");
                T.check(Paths.walk(plaza, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (Town1.Room r : b.rooms()) {
                int n = 0;
                for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                    BlockState st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r.role() + " に家具が少ない: " + n);
            }
        }
        // 町の NPC は型の立つ所にいる
        for (String id : new String[] {"bruno", "greer", "tam", "nell"}) {
            JsonObject o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] s = RanchLayout.PLAN.spot(id);
            T.check(s != null && o.get("x").getAsInt() == s[0] && o.get("y").getAsInt() == s[1] && o.get("z").getAsInt() == s[2], id + " の場所が町の型と違う");
        }
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = RanchLayout.G - 6, y1 = RanchLayout.G + 45;
            ImageIO.write(SilvaraGameTests.iso(RanchLayout.CX, RanchLayout.CZ, 64, y0, y1, false, 5), "png", new File(dir, "ranch_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(RanchLayout.CX, RanchLayout.CZ, 64, y0, y1, true, 5), "png", new File(dir, "ranch_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("牧場の町の絵を書けない: {}", e.toString());
        }
    }
}
