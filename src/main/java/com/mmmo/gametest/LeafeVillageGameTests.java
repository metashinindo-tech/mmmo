package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.LeafeVillages;
import com.mmmo.world.Paths;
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

/** リーフェの村 5(P4 リーフェ): 転移地点、村ごとの目印(桟橋の海・灯台の灯・川と白い橋・入り江の葦・巣箱)、広場から全部の建物の前へ歩いて行ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LeafeVillageGameTests {

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void leafeVillagesAreBuilt(GameTestHelper helper) {
        render();
        for (String id : LeafeVillages.IDS) {
            var v = LeafeVillages.V.get(id);
            var pt = TravelPoints.plaza(id);
            T.check(pt != null && WorldShape.blockAt(pt.x(), pt.y(), pt.z()).isAir(), id + ": 転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
            BlockPos plaza = null;   // 広場の立てる所(転移地点のそばには生産台が並ぶ)
            for (int r = 2; r <= 5 && plaza == null; r++)
                for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}, {r, r}, {-r, r}, {r, -r}, {-r, -r}})
                    if (plaza == null && WorldShape.open(pt.x() + d[0], pt.y(), pt.z() + d[1])) plaza = new BlockPos(pt.x() + d[0], pt.y(), pt.z() + d[1]);
            T.check(plaza != null, id + ": 広場に立てない");
            for (var p : LeafeVillages.BUILDS.get(id)) {
                var st = p.stamp();
                int[] d = p.world(st.ox() + st.w() / 2, -2);
                T.check(Paths.walk(plaza, d[0], d[1], 3) >= 0, id + ": " + p.id() + " (" + p.x() + ", " + p.z() + ") の前へ行けない");
            }
            String mark = switch (id) {
                case "fishing" -> count(v, Blocks.WATER, WorldShape.SEA) > 300 ? null : "海が無い";
                case "lighthouse" -> count(v, Blocks.SEA_LANTERN, -1) >= 3 ? null : "灯台の灯が無い";
                case "ferry" -> count(v, Blocks.WATER, WorldShape.SEA) > 200 && count(v, Blocks.CALCITE, -1) > 20 ? null : "川か白い橋が無い";
                case "reeds" -> count(v, Blocks.SUGAR_CANE, -1) > 30 ? null : "葦が無い";
                case "apiary" -> count(v, Blocks.BEEHIVE, -1) >= 8 ? null : "巣箱が少ない";
                default -> null;
            };
            T.check(mark == null, id + ": " + mark);
        }
        helper.succeed();
    }

    /** 建物を作り直した村(2026-11-18): 戸口と人の立つ所へ広場から歩ける、人は床の上、部屋ごとの家具、NPC の場所が型と合う。 */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void leafeVillageBuildingsAreFurnished(GameTestHelper helper) {
        java.util.Map<String, String[]> npcs = java.util.Map.of("fishing", new String[] {"umi", "kai"}, "lighthouse", new String[] {"lior", "maris"}, "ferry", new String[] {"sendo", "kiku"}, "reeds",
                new String[] {"kaya", "gen"}, "apiary", new String[] {"melli", "bern"});
        for (var en : LeafeVillages.PLANS.entrySet()) {
            String id = en.getKey();
            var plan = en.getValue();
            var pt = TravelPoints.plaza(id);
            BlockPos plaza = null;
            for (int r = 2; r <= 5 && plaza == null; r++)
                for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}, {r, r}, {-r, r}, {r, -r}, {-r, -r}})
                    if (plaza == null && WorldShape.open(pt.x() + d[0], pt.y(), pt.z() + d[1])) plaza = new BlockPos(pt.x() + d[0], pt.y(), pt.z() + d[1]);
            T.check(plaza != null, id + ": 広場に立てない");
            T.check(!plan.buildings.isEmpty(), id + ": 型の一覧が読めていない");
            for (com.mmmo.world.Town1.B b : plan.buildings) {
                for (com.mmmo.world.Town1.Door d : b.doors()) T.check(Paths.walk(plaza, plan.cx + d.ou(), plan.cz + d.ov(), 1) >= 0, id + ": " + b.id() + " の戸口へ行けない");
                for (var e : b.spots().entrySet()) {
                    var sp = e.getValue();
                    int x = plan.cx + sp.u(), y = plan.g + sp.y(), z = plan.cz + sp.v();
                    T.check(WorldShape.open(x, y, z), id + ": " + e.getKey() + " の立つ所が空いていない");
                    T.check(Paths.walk(plaza, x, z, 1) >= 0, id + ": 広場から " + e.getKey() + " へ行けない");
                }
                for (com.mmmo.world.Town1.Room r : b.rooms()) {
                    int n = 0;
                    for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                        var st = WorldShape.blockAt(plan.cx + u, plan.g + y, plan.cz + v);
                        if (!st.isAir() && TownGameTests.furniture(st)) n++;
                    }
                    T.check(n >= 3, id + ": " + b.id() + " の " + r.role() + " に家具が少ない: " + n);
                }
            }
            for (String npc : npcs.getOrDefault(id, new String[0])) {
                var o = T.resourceJson("/data/mmmo/rpg/npcs/" + npc + ".json").getAsJsonObject();
                int[] sp = plan.spot(npc);
                T.check(sp != null && o.get("x").getAsInt() == sp[0] && o.get("y").getAsInt() == sp[1] && o.get("z").getAsInt() == sp[2], npc + " の場所が型と違う");
            }
        }
        helper.succeed();
    }

    /** 村の中のブロックの数(y が −1 なら全部の高さ)。 */
    static int count(LeafeVillages.Village v, net.minecraft.world.level.block.Block b, int y) {
        int n = 0;
        for (int dx = -LeafeVillages.R; dx <= LeafeVillages.R; dx++) for (int dz = -LeafeVillages.R; dz <= LeafeVillages.R; dz++) {
            if (dx * dx + dz * dz > LeafeVillages.R * LeafeVillages.R) continue;
            if (y >= 0) {
                if (WorldShape.blockAt(v.cx() + dx, y, v.cz() + dz).is(b)) n++;
            } else for (int yy = v.g() - 8; yy <= v.g() + 50; yy++) if (WorldShape.blockAt(v.cx() + dx, yy, v.cz() + dz).is(b)) n++;
        }
        return n;
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (String id : LeafeVillages.IDS) {
                var v = LeafeVillages.V.get(id);
                ImageIO.write(SilvaraGameTests.iso(v.cx(), v.cz(), 46, Math.min(v.g(), WorldShape.SEA) - 10, v.g() + 50, false, 6), "png", new File(dir, "village_" + id + "_se.png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("リーフェの村の絵を書けない: {}", e.toString());
        }
    }
}
