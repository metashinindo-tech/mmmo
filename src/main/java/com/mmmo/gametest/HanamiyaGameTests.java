package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.HanamiyaLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 桜の社の町ハナミヤ(P4): 石垣の段 4 つ、入口から石段だけで社まで登れ、全部の建物へ広場から歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class HanamiyaGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void hanamiyaIsBuilt(GameTestHelper helper) {
        render();
        int cx = HanamiyaLayout.CX, cz = HanamiyaLayout.CZ, g = HanamiyaLayout.G, step = HanamiyaLayout.STEP;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx, g + step + 1, cz + HanamiyaLayout.PLAZA_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 段は 4 つ(北ほど高い)。境は石垣
        for (int k = 0; k < 4; k++) {
            int v = k == 0 ? 44 : k == 1 ? 14 : k == 2 ? -13 : -32;   // 段の通り(作り直し 2026-11-18: 通りの外は建物)
            T.check(WorldShape.open(cx + 8, g + step * k + 1, cz + v), "段 " + k + " の高さが違う");
        }
        T.check(HanamiyaLayout.wall(20, 27) || HanamiyaLayout.wall(20, 26) || HanamiyaLayout.wall(20, 28), "1 段目と 2 段目の間に石垣が無い");
        // 入口の大鳥居から、石段だけで境内(拝殿の前)へ登れる
        T.check(WorldShape.blockAt(cx + 4, g + 3, cz + 59).is(Blocks.RED_CONCRETE), "入口の鳥居が無い");   // 柱は u = ±4(参道を幅 7 に)
        int steps = Paths.walk(new BlockPos(cx, g + 1, cz + 60), cx, cz - 33, 0);
        T.check(steps > 80, "入口から境内へ登れない: " + steps);
        // 三重の塔と拝殿・本殿(Java)に屋根がある
        for (HanamiyaLayout.Building b : HanamiyaLayout.BUILDINGS) {
            int[] c = b.center();
            boolean roofed = false;
            for (int i = b.ground() + b.h() + 1; i <= b.ground() + b.h() + 16; i++) roofed |= !WorldShape.blockAt(cx + c[0], i, cz + c[1]).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
        }
        // 型の町(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う
        BlockPos plaza = new BlockPos(cx, g + step + 1, cz + HanamiyaLayout.PLAZA_V + 2);   // 生産台は縦横の線を空ける(CraftSites)
        var plan = HanamiyaLayout.PLAN;
        java.util.Map<String, Integer> styles = new java.util.HashMap<>();
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            if (b.kind().equals("house")) styles.merge(b.id(), 1, Integer::sum);
            for (com.mmmo.world.Town1.Door d : b.doors()) T.check(Paths.walk(plaza, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない");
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
        T.check(styles.size() >= 30, "家が少ない: " + styles.size());
        for (String id : new String[] {"chiyo", "mizuho", "tetsu", "tsubaki"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
        // 白壁と黒瓦(家の屋根の多くは深板岩の瓦・黒い石)
        int tiles = 0, white = 0;
        for (int dx = -56; dx <= 56; dx += 2) for (int dz = -30; dz <= 56; dz += 2) for (int y = g + 3; y <= g + 26; y++) {
            var st = WorldShape.blockAt(cx + dx, y, cz + dz);
            if (st.is(Blocks.DEEPSLATE_TILE_STAIRS) || st.is(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS) || st.is(Blocks.DEEPSLATE_BRICK_STAIRS)) tiles++;
            if (st.is(Blocks.CALCITE)) white++;
        }
        T.check(tiles > 300 && white > 300, "白壁・黒瓦が少ない: " + tiles + " / " + white);
                // 密度と情報量(2026-11-13): 家具(Handcrafted)・通りと空き地の物・地面のばらつき
        int[] detail = SilvaraGameTests.detail(HanamiyaLayout.CX, HanamiyaLayout.CZ, HanamiyaLayout.G, 54);
        T.check(detail[0] >= 40 && detail[1] >= 30 && detail[2] >= 3, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int y0 = HanamiyaLayout.G - 6, y1 = HanamiyaLayout.G + 40;
            ImageIO.write(SilvaraGameTests.iso(HanamiyaLayout.CX, HanamiyaLayout.CZ, 68, y0, y1, false, 5), "png", new File(dir, "hanamiya_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(HanamiyaLayout.CX, HanamiyaLayout.CZ, 68, y0, y1, true, 5), "png", new File(dir, "hanamiya_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(HanamiyaLayout.CX, HanamiyaLayout.CZ - 40, 28, HanamiyaLayout.G + 10, y1, false, 9), "png", new File(dir, "hanamiya_shrine.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ハナミヤの絵を書けない: {}", e.toString());
        }
    }
}
