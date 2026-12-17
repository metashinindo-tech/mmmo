package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.CanopiaLayout;
import com.mmmo.world.Continent;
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

/** 樹上の村カノピア(P4): 大木 6 本の足場と小屋、吊り橋で輪につながり、南の 2 本の階段で地上と行き来でき、地上の建物へ広場から歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CanopiaGameTests {

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void canopiaIsBuilt(GameTestHelper helper) {
        render();
        int cx = CanopiaLayout.CX, cz = CanopiaLayout.CZ, g = CanopiaLayout.G, plat = g + CanopiaLayout.PLAT;
        T.check(Continent.regionAt(cx, cz) == Continent.Region.ELDA, "エルダの中でない");
        T.check(WorldShape.blockAt(cx, g + 1, cz).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        for (int k = 0; k < 6; k++) {
            int[] t = CanopiaLayout.TREES[k], h = CanopiaLayout.hut(k);
            T.check(WorldShape.blockAt(cx + t[0], g + 10, cz + t[1]).is(Blocks.DARK_OAK_LOG), "大木 " + k + " の幹が無い");
            // 足場(小屋の反対側)と小屋の中に立てる
            int px = cx + t[0] - (h[0] - t[0]), pz = cz + t[1] - (h[1] - t[1]);
            T.check(WorldShape.open(px, plat + 1, pz), "大木 " + k + " の足場に立てない");
            boolean roofed = false;
            for (int y = plat + 4; y <= plat + 7; y++) roofed |= !WorldShape.blockAt(cx + h[0], y, cz + h[1]).isAir();
            T.check(roofed, "大木 " + k + " の小屋に屋根が無い");
            // 吊り橋(隣の大木との真ん中)
            int[] n = CanopiaLayout.TREES[(k + 1) % 6];
            int mu = (t[0] + n[0]) / 2, mv = (t[1] + n[1]) / 2;
            double[] br = CanopiaLayout.bridge(k, mu, mv);
            T.check(br != null && WorldShape.open(cx + mu, plat - (int) br[0] + 1, cz + mv), "吊り橋 " + k + " に立てない");
        }
        // 階段のある大木の足場から、地上の広場へ下りられる
        for (int k : CanopiaLayout.STAIR_TREES) {
            int[] t = CanopiaLayout.TREES[k], h = CanopiaLayout.hut(k);
            BlockPos deck = new BlockPos(cx + t[0] - (h[0] - t[0]), plat + 1, cz + t[1] - (h[1] - t[1]));
            int steps = Paths.walk(deck, cx, cz + 2, 0);
            T.check(steps > 25, "大木 " + k + " の足場から下りられない: " + steps);
        }
        // 地上の建物へ広場から。南の入口から広場へ
        BlockPos plaza = new BlockPos(cx, g + 1, cz + 2);
        T.check(Paths.walk(new BlockPos(cx, g + 1, cz + CanopiaLayout.R), cx, cz + 2, 0) >= 0, "南の入口から広場へ行けない");
        for (CanopiaLayout.Building b : CanopiaLayout.BUILDINGS) {
            boolean roofed = false;
            for (int y = g + b.h() + 1; y <= g + b.h() + 6; y++) roofed |= !WorldShape.blockAt(cx + b.cu(), y, cz + b.cv()).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            T.check(Paths.walk(plaza, cx + b.cu(), cz + b.cv(), 1) >= 0, b.id() + " へ行けない");
        }
        // 型の建物(作り直し 2026-11-18): 人の立つ所へ広場から歩ける、部屋ごとの家具、NPC の場所が型と合う
        var plan = CanopiaLayout.PLAN;
        T.check(plan.buildings.size() == CanopiaLayout.BUILDINGS.size(), "型の建物の数が違う");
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
        for (String id : new String[] {"timo", "hazel", "willow"}) {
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
            int y0 = CanopiaLayout.G - 4, y1 = CanopiaLayout.G + 40;
            ImageIO.write(SilvaraGameTests.iso(CanopiaLayout.CX, CanopiaLayout.CZ, 46, y0, y1, false, 7), "png", new File(dir, "canopia_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CanopiaLayout.CX, CanopiaLayout.CZ, 46, y0, CanopiaLayout.G + CanopiaLayout.PLAT + 5, true, 7), "png", new File(dir, "canopia_platforms.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("カノピアの絵を書けない: {}", e.toString());
        }
    }
}
