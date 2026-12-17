package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.world.Paths;
import com.mmmo.world.Town1;
import com.mmmo.world.TownLayout;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 最初の町(城壁の内側は作り直し: 依頼者の指示 2026-11-18「ファンタジーライフを参考に区画整理、内装・床下の人・狭い道・欠けとはみ出しを直す」)。
 * 城壁と門、大通りの幅、全部の建物の戸口と中、人の立つ所(床の上・頭の上が空き・広場から歩いて行ける)、部屋ごとの家具、施設の決め手、売り家の札。
 * 見た目の確認用の絵を書く(tools/preview/town_*.png)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void townIsBuilt(GameTestHelper helper) {
        render();
        int cx = TownLayout.CX, cz = TownLayout.CZ, g = TownLayout.G;
        BlockPos spawn = WorldLayout.spawn();
        T.check(WorldShape.open(spawn.getX(), spawn.getY(), spawn.getZ()), "復活の場所に立てない");
        T.check(Town1.BUILDINGS.size() >= 25, "町の型の一覧が読めていない: " + Town1.BUILDINGS.size());
        // 城壁: 斜めの所は壁、4 つの門は開いていて、門から外の道の端まで歩ける
        int mid = (TownLayout.WALL_IN + TownLayout.FENCE_R) / 2;
        for (double a = 0.4; a < Math.PI * 2; a += Math.PI / 2) {
            int x = cx + (int) Math.round(Math.cos(a) * mid), z = cz + (int) Math.round(Math.sin(a) * mid);
            for (int y = 1; y <= TownLayout.WALL_H; y++) T.check(!WorldShape.blockAt(x, g + y, z).isAir(), "城壁が無い: " + (x - cx) + "," + (z - cz));
        }
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int[] d : dirs) {
            int gx = cx + d[0] * mid, gz = cz + d[1] * mid;
            T.check(WorldShape.open(gx, g + 1, gz), "門が開いていない: " + d[0] + "," + d[1]);
            int ox = cx + d[0] * (TownLayout.EDGE + 2), oz = cz + d[1] * (TownLayout.EDGE + 2);
            T.check(Paths.walk(spawn, ox, oz, 3) >= 0, "門から外へ出られない: " + d[0] + "," + d[1]);
        }
        // 大通り(幅 7)は門から広場まで空いている(ギルドの時計塔の下の抜け道は幅 5)
        for (int t = 24; t <= 60; t += 4) {
            for (int[] d : dirs) {
                for (int s = -3; s <= 3; s++) {
                    int u = d[0] * t + d[1] * s, v = d[1] * t + d[0] * s;
                    boolean arch = d[1] == -1 && t <= 40 && Math.abs(s) == 3;
                    if (arch) continue;
                    T.check(WorldShape.open(cx + u, g + 1, cz + v) || isLow(WorldShape.blockAt(cx + u, g + 1, cz + v)), "大通りが塞がっている: " + u + "," + v);
                }
            }
        }
        // 全部の建物: 戸口の外へ広場から歩ける。人の立つ所は床の上で頭の上が空き、広場から行ける
        int houses = 0;
        for (Town1.B b : Town1.BUILDINGS) {
            if (b.kind().equals("house")) houses++;
            for (Town1.Door d : b.doors()) T.check(Paths.walk(spawn, cx + d.ou(), cz + d.ov(), 1) >= 0, b.id() + " の戸口へ行けない: " + d.ou() + "," + d.ov());
            for (var e : b.spots().entrySet()) {
                Town1.Spot s = e.getValue();
                int x = cx + s.u(), y = g + s.y(), z = cz + s.v();
                T.check(WorldShape.open(x, y, z), e.getKey() + " の立つ所が空いていない");
                T.check(!WorldShape.blockAt(x, y - 1, z).isAir(), e.getKey() + " の足元が無い(床下)");
                T.check(Paths.walk(spawn, x, z, 1) >= 0, "広場から " + e.getKey() + " へ行けない");
            }
            // 部屋ごとの家具(壁と床を除いた物が 3 つ以上)
            for (Town1.Room r : b.rooms()) {
                int n = 0;
                for (int u = r.u0(); u <= r.u1(); u++) for (int v = r.v0(); v <= r.v1(); v++) for (int y = r.y(); y <= r.y() + 1; y++) {
                    BlockState st = WorldShape.blockAt(cx + u, g + y, cz + v);
                    if (!st.isAir() && furniture(st)) n++;
                }
                T.check(n >= 3, b.id() + " の " + r.role() + " に家具が少ない: " + n);
            }
        }
        T.check(houses >= 15, "住まいが少ない: " + houses);
        // 町の NPC は型の立つ所にいる(NPC の一覧と合う)
        for (String id : new String[] {"rina", "garou", "ord", "mira", "dolg", "selma", "harlan", "greta", "eldwin", "bertram", "clara", "tobin", "hanna", "elsie"}) {
            JsonObject o = T.resourceJson("/data/mmmo/rpg/npcs/" + id + ".json").getAsJsonObject();
            int[] s = Town1.spot(id);
            T.check(s != null && o.get("x").getAsInt() == s[0] && o.get("y").getAsInt() == s[1] && o.get("z").getAsInt() == s[2], id + " の場所が町の型と違う");
        }
        // 施設の決め手: ギルドの抜け道と時計の文字盤、鍛冶屋の炉と金床、鑑定士の紫水晶、銀行の地下の金庫、取引所の売り台、宿の札遊びの卓、
        // 教会の色ガラスと長椅子、墓地、貸し馬屋の馬房の戸
        Town1.B guild = Town1.byId("guild");
        int gv = cz + (guild.v0() + guild.v1()) / 2;
        T.check(WorldShape.open(cx, g + 1, gv) && WorldShape.blockAt(cx, g + 3, gv).isAir() && WorldShape.blockAt(cx, g + 4, gv).isAir(), "ギルドの抜け道が通れない");
        T.check(count(guild, 12, 20, Blocks.BLACK_CONCRETE) >= 8, "時計の文字盤が無い");
        T.check(count(Town1.byId("smith"), 1, 2, Blocks.LAVA_CAULDRON) >= 1 && count(Town1.byId("smith"), 1, 1, Blocks.ANVIL) >= 1, "鍛冶屋の炉と金床が無い");
        T.check(count(Town1.byId("appraiser"), 1, 12, Blocks.AMETHYST_CLUSTER) >= 2, "鑑定士の紫水晶が無い");
        Town1.B bank = Town1.byId("bank");
        T.check(count(bank, bank.vaultY(), -1, Blocks.GOLD_BLOCK) >= 3, "銀行の金庫が無い");
        T.check(count(Town1.byId("market"), 1, 1, BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("handcrafted:spruce_counter"))) >= 12, "取引所の売り台が少ない");
        T.check(count(Town1.byId("inn"), 1, 1, com.mmmo.core.registry.ModBlocks.CARD_TABLE.get()) == 6, "宿の札遊びの卓が無い");
        Town1.B church = Town1.byId("church");
        T.check(count(church, 2, 8, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE) + count(church, 2, 8, Blocks.YELLOW_STAINED_GLASS_PANE) >= 8, "教会の窓が少ない");
        T.check(count(church, 1, 1, Blocks.DARK_OAK_STAIRS) >= 16, "教会の長椅子が少ない");
        T.check(count(Town1.byId("cemetery"), 1, 1, Blocks.MOSSY_COBBLESTONE_WALL) >= 20, "墓地の石垣が無い");
        T.check(count(Town1.byId("stable"), 1, 1, Blocks.SPRUCE_FENCE_GATE) >= 4, "馬房の戸が無い");
        // 売り家: 印の緑の札が 1 つずつ
        for (String id : new String[] {"house_manor", "house_merchant", "house_villa", "house_brick", "house_rectory"}) {
            Town1.B h = Town1.byId(id);
            T.check(h != null && h.sale(), id + " が売り家でない");
            int sale = 0;
            for (int u = h.u0() - 2; u <= h.u1() + 2; u++) for (int v = h.v0() - 2; v <= h.v1() + 2; v++) if (WorldShape.blockAt(cx + u, g + 2, cz + v).is(Blocks.LIME_WOOL)) sale++;
            T.check(sale == 1, id + " に売り家の札が無い: " + sale);
        }
        // 屋根: 屋根のある建物は、真ん中の頭の上に何かある(天井か屋根)
        for (Town1.B b : Town1.BUILDINGS) {
            if (Set.of("cemetery", "market").contains(b.id())) continue;
            int u = (b.u0() + b.u1()) / 2, v = (b.v0() + b.v1()) / 2;
            boolean roof = false;
            for (int y = g + 3; y <= g + b.top() && !roof; y++) roof = !WorldShape.blockAt(cx + u, y, cz + v).isAir();
            T.check(roof, b.id() + " に屋根が無い");
        }
        helper.succeed();
    }

    /** 作り直しで町の区画を直すと、純関数の通りに全部のブロックが置かれる(置く順の形の更新で欠けない)。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void townMigratesWhole(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel w = helper.getLevel();
        int cx = TownLayout.CX, cz = TownLayout.CZ, g = TownLayout.G, bad = 0;
        StringBuilder first = new StringBuilder();
        for (String id : new String[] {"house_brick", "smith", "estate", "armor", "general", "guild", "stable"}) {
            Town1.B b = Town1.byId(id);
            int[] box = b.stamp().box();
            for (int qx = box[0] >> 4; qx <= box[2] >> 4; qx++) for (int qz = box[1] >> 4; qz <= box[3] >> 4; qz++) {
                net.minecraft.world.level.chunk.LevelChunk c = w.getChunk(qx, qz);
                c.setData(com.mmmo.core.registry.ModAttachments.TERRAIN_VERSION, 0);
                com.mmmo.world.WorldMigration.migrate(w, c);
            }
            for (int x = box[0]; x <= box[2]; x++) for (int z = box[1]; z <= box[3]; z++) for (int y = g - 2; y <= g + b.top() + 2; y++) {
                BlockState want = WorldShape.blockAt(x, y, z), got = w.getBlockState(new BlockPos(x, y, z));
                if (want.getBlock() != got.getBlock()) {   // つながりの形(窓・柵・棚の並び)は置いた後に周りに合わせて変わるので見ない
                    if (bad++ < 12) first.append(id).append(' ').append(x - cx).append(',').append(y - g).append(',').append(z - cz).append(' ').append(want).append(" -> ").append(got).append('\n');
                }
            }
        }
        if (bad > 0) Mmmo.LOGGER.warn("町の作り直しの食い違い {} 件:\n{}", bad, first);
        T.check(bad == 0, "作り直した町が純関数と違う: " + bad);
        helper.succeed();
    }

    /** 歩いて越えられる低い物(絨毯・花など)。 */
    private static boolean isLow(BlockState s) {
        return s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** 家具か(壁・床・窓・戸・灯り・絨毯を除く物)。 */
    static boolean furniture(BlockState s) {
        Block b = s.getBlock();
        String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("handcrafted")) return true;
        return n.contains("barrel") || n.contains("bookshelf") || n.contains("table") || n.contains("furnace") || n.contains("smoker") || n.contains("anvil")
                || n.contains("lectern") || n.contains("cauldron") || n.contains("campfire") || n.contains("loom") || n.contains("grindstone")
                || n.contains("amethyst") || n.contains("gold_block") || n.contains("hay_block") || n.contains("composter") || n.contains("stairs")
                || n.contains("counter") || n.contains("brewing") || n.contains("candle") || n.contains("quartz") || n.contains("cake")
                || n.contains("beehive") || n.contains("melon") || n.contains("pumpkin") || n.contains("kelp") || n.contains("shavings") || n.contains("feeder")
                || n.contains("trough") || n.contains("locker") || n.contains("iron_block") || n.contains("bars") || n.contains("rod") || n.contains("cartography")
                || n.contains("smithing") || n.contains("fletching") || n.contains("stonecutter") || n.contains("enchanting") || n.contains("card_table");
    }

    private static int count(Town1.B b, int y0, int y1, Block block) {
        // 型の全体(離れ・庭を含む)の箱
        int n = 0, g = TownLayout.G;
        int[] box = b.stamp().box();
        for (int x = box[0]; x <= box[2]; x++) for (int z = box[1]; z <= box[3]; z++) for (int y = y0; y <= y1; y++)
            if (WorldShape.blockAt(x, g + y, z).is(block)) n++;
        return n;
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        int cx = TownLayout.CX, cz = TownLayout.CZ, g = TownLayout.G;
        try {
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 92, g - 3, g + 34, false, 4), "png", new File(dir, "town_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz, 92, g - 3, g + 34, true, 4), "png", new File(dir, "town_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(cx, cz - 2, 24, g - 1, g + 26, false, 10), "png", new File(dir, "town_square.png"));
            ImageIO.write(SilvaraGameTests.iso(cx + TownLayout.WM_U, cz + TownLayout.WM_V, 14, g - 1, g + 18, false, 12), "png", new File(dir, "town_windmill.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("最初の町の絵を書けない: {}", e.toString());
        }
    }
}
