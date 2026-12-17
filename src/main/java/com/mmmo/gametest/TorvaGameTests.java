package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.TorvaLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 川港の町トルヴァ(P4。作り直し 2026-11-18): 川が町を流れて外へ続き、橋で両岸を渡れ、全部の戸口と人の立つ所へ広場から歩いて行ける。部屋ごとの家具。見た目の確認用の絵を書く。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TorvaGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void torvaIsBuilt(GameTestHelper helper) {
        render();
        int cx = TorvaLayout.CX, cz = TorvaLayout.CZ, g = TorvaLayout.G, sea = WorldShape.SEA;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx + TorvaLayout.PLAZA_U, g + 1, cz).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        // 町の中の川(水面の上は空いている)
        for (int v : new int[] {-40, -12, 18, 46}) {
            int x = cx + (int) Math.round(TorvaLayout.cu(v));
            T.check(WorldShape.blockAt(x, sea, cz + v).is(Blocks.WATER) && WorldShape.blockAt(x, sea + 1, cz + v).isAir(), "川が無い: v = " + v);
        }
        // 川は町の外へ続く(北と南)
        for (int v : new int[] {-TorvaLayout.R - 12, TorvaLayout.R + 12}) {
            boolean wet = false;
            int c = (int) Math.round(TorvaLayout.cu(v));
            for (int u = c - 20; u <= c + 20 && !wet; u++) wet = WorldShape.blockAt(cx + u, sea, cz + v).is(Blocks.WATER);
            T.check(wet, "川が町の外へ続いていない: v = " + v);
        }
        // 大通りの石橋と、屋根付きの橋で両岸を渡れる
        T.check(Paths.walk(new BlockPos(cx - 58, g + 1, cz), cx + 58, cz, 0) >= 0, "大通りで川を渡れない");
        int cv = TorvaLayout.COVERED_V, cc = (int) Math.round(TorvaLayout.cu(cv));
        T.check(Paths.walk(new BlockPos(cx + cc - 24, g + 1, cz + cv), cx + cc + 24, cz + cv, 0) >= 0, "屋根付きの橋で川を渡れない");
        // 型の町(作り直し 2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う
        BlockPos plaza = new BlockPos(cx + TorvaLayout.PLAZA_U, g + 1, cz + 2);   // 生産台は縦横の線を空ける(CraftSites)
        var plan = TorvaLayout.PLAN;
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
        for (String id : new String[] {"nadia", "hugo", "wendel", "kael"}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] sp = plan.spot(id);
            T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], id + " の場所が型と違う");
        }
        // 高床の家(川の上は杭で支える)
        int stilts = 0;
        for (com.mmmo.world.Town1.B b : plan.buildings) {
            if (!b.id().startsWith("stilt_")) continue;
            boolean post = false;
            for (int u = b.u0(); u <= b.u1() && !post; u++) for (int v = b.v0(); v <= b.v1() && !post; v++)
                post = TorvaLayout.dw(u, v) < TorvaLayout.WET && WorldShape.blockAt(cx + u, sea, cz + v).is(Blocks.SPRUCE_LOG);
            if (post) stilts++;
        }
        T.check(stilts >= 3, "高床の家が少ない: " + stilts);
        int[] detail = SilvaraGameTests.detail(cx, cz, g, 56);
        T.check(detail[0] >= 40 && detail[1] >= 30 && detail[2] >= 3, "家具・物・地面: " + java.util.Arrays.toString(detail));
        // 水車の輪(水面より上に出る)
        int wheels = 0;
        for (int[] m : TorvaLayout.MILLS) {
            int vc = m[1];
            for (int u = -12; u <= 12; u++) if (WorldShape.blockAt(cx + (int) Math.round(TorvaLayout.cu(vc)) + u, TorvaLayout.WHEEL_Y + TorvaLayout.WHEEL_R, cz + vc).is(Blocks.SPRUCE_PLANKS)) wheels++;
        }
        T.check(wheels >= 2, "水車が無い: " + wheels);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(TorvaLayout.CX, TorvaLayout.CZ, 70, WorldShape.SEA - 6, TorvaLayout.G + 24, false, 5), "png", new File(dir, "torva_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(TorvaLayout.CX, TorvaLayout.CZ, 70, WorldShape.SEA - 6, TorvaLayout.G + 24, true, 5), "png", new File(dir, "torva_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(TorvaLayout.CX + TorvaLayout.PLAZA_U + 10, TorvaLayout.CZ - 8, 26, TorvaLayout.G - 1, TorvaLayout.G + 16, false, 9), "png", new File(dir, "torva_close.png"));
            ImageIO.write(SilvaraGameTests.iso(TorvaLayout.CX + (int) Math.round(TorvaLayout.cu(-44)) + 4, TorvaLayout.CZ - 44, 18, WorldShape.SEA - 6, TorvaLayout.G + 8, false, 12), "png",
                    new File(dir, "torva_pens.png"));
            ImageIO.write(SilvaraGameTests.iso(TorvaLayout.CX + (int) Math.round(TorvaLayout.cu(TorvaLayout.GATE_V)), TorvaLayout.CZ + TorvaLayout.GATE_V, 16, WorldShape.SEA - 6,
                    TorvaLayout.G + 22, false, 12), "png", new File(dir, "torva_gate.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("トルヴァの絵を書けない: {}", e.toString());
        }
    }
}
