package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.QuarryLayout;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** リーフェ T2 石切りの段町グラニア: 段 3 つと石段、城壁と赤い屋根の塔、石切り場の穴、街道から東の門をくぐって広場へ。建物(作り直し 2026-11-18)の戸口・人・家具・NPC の場所。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class QuarryGameTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void quarryIsBuilt(GameTestHelper helper) {
        render();
        int cx = QuarryLayout.CX, cz = QuarryLayout.CZ, g = QuarryLayout.G, s = QuarryLayout.STEP;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.RIEFE, "リーフェの中でない");
        int ly = g + s + 1, lv = cz + QuarryLayout.MAIN_V;
        T.check(WorldShape.blockAt(cx, ly, lv).isAir() && TravelPoints.plaza("quarry") != null, "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        T.check(ground(cx - 34, cz - 40, g) == g + 2 * s && ground(cx - 46, cz + 2, g) == g + s && ground(cx - 28, cz + 40, g) == g,
                "段が無い: " + (ground(cx - 34, cz - 40, g) - g) + " " + (ground(cx - 46, cz + 2, g) - g) + " " + (ground(cx - 28, cz + 40, g) - g));
        T.check(ground(cx + 30, cz - 36, g) <= g + 2 * s - 9, "石切り場の穴が浅い: " + (ground(cx + 30, cz - 36, g) - g));
        int red = 0;
        for (int dx = -60; dx <= 60; dx++) for (int dz = -60; dz <= 60; dz++) for (int y = g + 10; y <= g + 45; y++)
            if (WorldShape.blockAt(cx + dx, y, cz + dz).is(Blocks.RED_NETHER_BRICKS)) red++;
        T.check(red > 150, "塔の赤い屋根が少ない: " + red);
        BlockPos plaza = new BlockPos(cx + 3, ly, lv + 3);
        T.check(Paths.walk(new BlockPos(cx + 66, WorldShape.height(cx + 66, lv) + 1, lv), cx + 3, lv + 3, 0) >= 0, "街道から門をくぐって広場へ行けない");
        // 大通り(幅 7)は西の城壁の内から東の門まで空いている(広場の中を除く)
        for (int u = -48; u <= 52; u += 5) for (int v = -3; v <= 3; v++) if (Math.hypot(u, v) > QuarryLayout.PLAZA_R)   // 広場の中は生産台(CraftSites)
            T.check(WorldShape.open(cx + u, ly, lv + v) || WorldShape.blockAt(cx + u, ly, lv + v).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(),
                    "大通りが塞がっている: " + u + "," + v + " " + WorldShape.blockAt(cx + u, ly - 1, lv + v) + " / " + WorldShape.blockAt(cx + u, ly, lv + v) + " / " + WorldShape.blockAt(cx + u, ly + 1, lv + v));
        // 建物(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う
        T.check(QuarryLayout.PLAN.buildings.size() >= 17, "町の型の一覧が読めていない: " + QuarryLayout.PLAN.buildings.size());
        for (com.mmmo.world.Town1.B b : QuarryLayout.PLAN.buildings) {
            for (com.mmmo.world.Town1.Door d : b.doors()) T.check(Paths.walk(plaza, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない: " + d.ou() + "," + d.ov());
            for (var e : b.spots().entrySet()) {
                com.mmmo.world.Town1.Spot sp = e.getValue();
                int x = cx + sp.u(), y = g + sp.y(), z = cz + sp.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(!WorldShape.blockAt(x, y - 1, z).isAir(), e.getKey() + " の足元が無い(床下)");
                T.check(Paths.walk(plaza, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            for (com.mmmo.world.Town1.Room r : b.rooms()) {
                int n = 0;
                for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                    var st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && TownGameTests.furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r.role() + " に家具が少ない: " + n);
            }
        }
        for (String id : new String[] {"magnus", "petra", "gideon", "wren"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = QuarryLayout.PLAN.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が町の型と違う");
        }
        helper.succeed();
    }

    /** 地面の一番上(草・壁などの飾りの下)。 */
    static int ground(int x, int z, int g) {
        for (int y = g + 30; y > g - 20; y--) {
            var st = WorldShape.blockAt(x, y, z);
            if (!st.isAir() && !st.is(Blocks.SHORT_GRASS) && !st.is(Blocks.STONE_BRICK_WALL)) return y;
        }
        return -999;
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = QuarryLayout.G - 6, y1 = QuarryLayout.G + 55;
            ImageIO.write(SilvaraGameTests.iso(QuarryLayout.CX, QuarryLayout.CZ, 64, y0, y1, false, 5), "png", new File(dir, "quarry_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(QuarryLayout.CX, QuarryLayout.CZ, 64, y0, y1, true, 5), "png", new File(dir, "quarry_iso_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("石切り場の町の絵を書けない: {}", e.toString());
        }
    }
}
