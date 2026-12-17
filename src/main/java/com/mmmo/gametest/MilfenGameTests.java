package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.MilfenLayout;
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

/** 交易都市ミルフェン(P4 リーフェ): 城壁・水路・島・城が揃い、広場から城の中と 2 つの門の外へ歩いて行ける。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MilfenGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void milfenIsBuilt(GameTestHelper helper) {
        render();
        int cx = MilfenLayout.CX, cz = MilfenLayout.CZ, g = MilfenLayout.G;
        T.check(WorldShape.blockAt(cx, g + 1, cz).is(Blocks.LODESTONE) && WorldShape.open(cx, g + 1, cz + 1), "転移地点が無い");
        // 水路(島と城壁の間)
        int r = (MilfenLayout.MOAT_IN + MilfenLayout.WALL_IN) / 2;
        T.check(WorldShape.blockAt(cx, g + MilfenLayout.WATER, cz + r).is(Blocks.WATER), "南の水路に水が無い");
        // 城: 大屋根の青緑と、正面の扉の中
        int warped = 0;
        for (int dx = -80; dx <= 0; dx += 2) for (int dz = -80; dz <= -10; dz += 2)
            for (int y = g + 40; y <= g + 70; y += 2) if (WorldShape.blockAt(cx + dx, y, cz + dz).is(Blocks.WARPED_PLANKS)) warped++;
        T.check(warped > 100, "城の屋根が無い: " + warped);
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 1);
        T.check(Paths.walk(plaza, cx - 34, cz - 27, 0) >= 0, "城の中へ行けない");
        // 町(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う
        var plan = MilfenLayout.PLAN;
        long houses = plan.buildings.stream().filter(b -> b.kind().equals("house")).count();
        T.check(houses >= 30, "家が少ない: " + houses);
        for (com.mmmo.world.Town1.B b : plan.buildings) {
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
        // 施設 7(ギルド・宿・店・銀行・鍛冶・鑑定所・交易組合)と、NPC の場所が型と合う
        for (String id : new String[] {"aldric", "lysa", "corvin", "osric", "brunhild", "mabel", "edmund", "ines"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
        // 塔の上の像 8 と帆船、木、畑、木の橋
        int quartz = 0, red = 0;
        for (var p : MilfenLayout.outer()) {
            int[] b = p.box();
            for (int x = b[0]; x <= b[2]; x++) for (int z = b[1]; z <= b[3]; z++) for (int y = p.y(); y <= p.y() + 30; y++) {
                var st = WorldShape.blockAt(x, y, z);
                if (st.is(Blocks.SMOOTH_QUARTZ)) quartz++;
                if (st.is(Blocks.RED_WOOL)) red++;
            }
        }
        T.check(MilfenLayout.outer().size() == 9 && quartz > 400, "塔の上の像が無い: " + quartz);
        T.check(red > 30, "帆船の帆が無い: " + red);
        T.check(MilfenLayout.decor().size() >= 20, "木が少ない: " + MilfenLayout.decor().size());   // 町の所の木は PLAN が植える
        int farm = 0, deck = 0;
        for (int dx = -112; dx <= 112; dx++) for (int dz = -112; dz <= 112; dz++)
            for (int y = g - 4; y <= g + 8; y++) {
                var st = WorldShape.blockAt(cx + dx, y, cz + dz);
                if (st.is(Blocks.FARMLAND)) farm++;
                if (st.is(Blocks.SPRUCE_PLANKS) && y >= g + 1 && y <= g + 2 && Math.abs(dx - 89) <= 8 && Math.abs(dz + 22) <= 8) deck++;   // 小川の木の橋
            }
        T.check(farm > 200, "畑が少ない: " + farm);
        T.check(deck > 10, "木の橋が無い: " + deck);
        // 門の外へ(北北東・西南西)
        T.check(Paths.walk(plaza, cx + (int) Math.round(138 * 0.247), cz - (int) Math.round(138 * 0.969), 1) >= 0, "北北東の門の外へ行けない");
        T.check(Paths.walk(plaza, cx - (int) Math.round(138 * 0.894), cz + (int) Math.round(138 * 0.447), 1) >= 0, "西南西の門の外へ行けない");
        helper.succeed();
    }

    static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = MilfenLayout.CX, cz = MilfenLayout.CZ, g = MilfenLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 142, g - 8, g + 140, false, 3), "png", new File(dir, "milfen_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 142, g - 8, g + 140, true, 3), "png", new File(dir, "milfen_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx - 38, cz - 46, 48, g + 10, g + 140, false, 6), "png", new File(dir, "milfen_castle.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.error("ミルフェンの絵を書けない", e);
        }
    }
}
