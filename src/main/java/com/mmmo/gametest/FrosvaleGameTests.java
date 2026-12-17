package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.FrosvaleLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 寒冷の都フロスヴェイル(P4、グラシエ山脈): 広場から西と東の門の外へ、全部の建物の戸口へ歩いて行ける。屋根、家の数、
 * 聖堂(色ガラス・長椅子・金の鐘・尖塔)、売り家の札、湯の所(hotWater)が水、城壁と塔。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FrosvaleGameTests {

    private static final int CX = FrosvaleLayout.CX, CZ = FrosvaleLayout.CZ, G = FrosvaleLayout.G;

    @GameTest(template = "empty", timeoutTicks = 600, batch = "frosvale")
    public static void frosvaleIsBuilt(GameTestHelper helper) {
        render();
        T.check(Continent.regionAt(CX, CZ) == Continent.Region.GLACIE, "グラシエの中でない");
        T.check(WorldShape.blockAt(CX, G + 1, CZ).is(Blocks.LODESTONE), "転移地点が無い");
        BlockPos plaza = new BlockPos(CX, G + 1, CZ + 1);
        T.check(WorldShape.open(plaza.getX(), plaza.getY(), plaza.getZ()), "広場に立てない");
        T.check(Paths.walk(plaza, CX - 92, CZ, 2) >= 0, "西の門の外へ出られない");
        T.check(Paths.walk(plaza, CX + 92, CZ, 2) >= 0, "東の門の外へ出られない");
        int houses = 0;
        for (FrosvaleLayout.Building b : FrosvaleLayout.BUILDINGS) {
            if (b.kind() == FrosvaleLayout.Kind.HOUSE || b.id().startsWith("house_sale")) houses++;
            int[] d = b.outsideDoor();
            T.check(Paths.walk(plaza, CX + d[0], CZ + d[1], 1) >= 0, b.id() + " の戸口へ行けない");
            if (b.h() == 0 || b.id().equals("church")) continue;
            int[] c = b.center();
            boolean roofed = false;
            for (int i = G + b.h(); i <= G + b.h() + 22; i++) roofed |= !WorldShape.blockAt(CX + c[0], i, CZ + c[1]).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
        }
        T.check(houses >= 40, "家(売り家を含む)が少ない: " + houses);
        // 全部の階に家具と灯り(作り直し 2026-11-19)。上の階へは梯子。司祭は聖堂の中、巻物屋は取引所の中
        java.util.List<String> bare = new java.util.ArrayList<>();
        for (FrosvaleLayout.Building b : FrosvaleLayout.BUILDINGS) {
            if (b.h() == 0 || b.id().equals("church") || b.id().equals("market") || b.id().equals("stable") || b.id().equals("bathhouse")) continue;
            int[] fl = FrosvaleLayout.floors(b);
            for (int f : fl) {
                int furn = 0, lamp = 0;
                for (int u = b.u0() + 1; u < b.u1(); u++) for (int v = b.v0() + 1; v < b.v1(); v++) {
                    for (int y = f + 1; y <= f + 2; y++) if (TownGameTests.furniture(WorldShape.blockAt(CX + u, G + y, CZ + v))) furn++;
                    for (int y = f + 1; y <= f + 6; y++) if (WorldShape.blockAt(CX + u, G + y, CZ + v).is(Blocks.LANTERN)) lamp++;
                }
                if (furn < 3 || lamp < 1) bare.add(b.id() + "@" + f + "(" + furn + "," + lamp + ")");
            }
            if (fl.length > 1) {
                int[] ld = FrosvaleLayout.ladderCell(b);
                T.check(WorldShape.blockAt(CX + ld[0], G + fl[fl.length - 1], CZ + ld[1]).is(Blocks.LADDER), b.id() + " に上の階への梯子が無い");
            }
        }
        T.check(bare.isEmpty(), "家具か灯りの無い階: " + bare);
        for (String[] np : new String[][] {{"eira", "church"}, {"oddny", "market"}}) {
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + np[0] + ".json").getAsJsonObject();
            int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
            T.check(FrosvaleLayout.building(np[1]).foot(x - CX, z - CZ) && WorldShape.open(x, y, z), np[0] + " が " + np[1] + " の中に立てない");
            T.check(Paths.walk(plaza, x, z, 1) >= 0, np[0] + " へ行けない");
        }
        // 聖堂
        FrosvaleLayout.Building church = FrosvaleLayout.building("church");
        T.check(count(church, 3, 14, Blocks.LIGHT_BLUE_STAINED_GLASS) >= 40, "聖堂の窓が少ない");
        T.check(count(church, 1, 1, Blocks.DARK_OAK_STAIRS) >= 40, "聖堂の長椅子が少ない");
        T.check(WorldShape.blockAt(CX, G + FrosvaleLayout.BELFRY0 + 1, CZ + FrosvaleLayout.BELL_V).is(Blocks.GOLD_BLOCK), "鐘楼の鐘が無い");
        boolean spire = false;
        for (int y = G + FrosvaleLayout.TOWER_TOP + 10; y <= G + FrosvaleLayout.TOWER_TOP + 24; y++) spire |= WorldShape.blockAt(CX, y, CZ + FrosvaleLayout.BELL_V).is(Blocks.LIGHTNING_ROD);
        T.check(spire, "鐘楼の尖塔が無い");
        T.check(count(FrosvaleLayout.building("cemetery"), 1, 1, Blocks.COBBLESTONE_WALL) + count(FrosvaleLayout.building("cemetery"), 1, 1, Blocks.MOSSY_COBBLESTONE_WALL) >= 40,
                "墓地が無い");
        for (String id : new String[] {"house_sale_w", "house_sale_e", "house_sale_n", "house_sale_s"}) {
            FrosvaleLayout.Building h = FrosvaleLayout.building(id);
            int sale = 0;
            for (int u = h.u0() - 1; u <= h.u1() + 1; u++) for (int v = h.v0() - 1; v <= h.v1() + 1; v++)
                if (WorldShape.blockAt(CX + u, G + 2, CZ + v).is(Blocks.LIME_WOOL)) sale++;
            T.check(sale == 1, id + " に売り家の札が無い");
        }
        // 湯の所は、どれもその高さが水
        int hot = 0, bad = 0;
        for (int dx = -FrosvaleLayout.R; dx <= FrosvaleLayout.R; dx++) for (int dz = -FrosvaleLayout.R; dz <= FrosvaleLayout.R; dz++) {
            int y = FrosvaleLayout.hotWater(CX + dx, CZ + dz);
            if (y < 0) continue;
            hot++;
            if (!WorldShape.blockAt(CX + dx, y, CZ + dz).is(Blocks.WATER)) bad++;
        }
        T.check(hot >= 200 && bad == 0, "湯の所: " + hot + " 水でない所: " + bad);
        // 城壁と丸い塔(壁の上の高さ)、門の通り
        T.check(WorldShape.blockAt(CX, G + 5, CZ - 81).is(Blocks.STONE_BRICKS) || WorldShape.blockAt(CX, G + 5, CZ - 81).is(Blocks.CRACKED_STONE_BRICKS), "北の城壁が無い");
        T.check(WorldShape.open(CX - 81, G + 1, CZ) && WorldShape.open(CX + 81, G + 1, CZ), "門が開いていない");
        int[] detail = SilvaraGameTests.detail(CX, CZ, G, 72);
        T.check(detail[0] >= 60 && detail[1] >= 15 && detail[2] >= 2, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static int count(FrosvaleLayout.Building b, int y0, int y1, Block block) {
        int n = 0;
        for (int u = b.u0() - 1; u <= b.u1() + 1; u++) for (int v = b.v0() - 1; v <= b.v1() + 1; v++) for (int y = y0; y <= y1; y++)
            if (WorldShape.blockAt(CX + u, G + y, CZ + v).is(block)) n++;
        return n;
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (int v = -84; v <= 84; v += 2) {
                for (int u = -84; u <= 84; u++) {
                    char c = u * u + v * v > 80 * 80 ? ' ' : '.';
                    for (FrosvaleLayout.Building b : FrosvaleLayout.BUILDINGS) if (b.foot(u, v)) c = b.kind() == FrosvaleLayout.Kind.HOUSE ? 'h' : 'F';
                    sb.append(c);
                }
                sb.append('\n');
            }
            java.nio.file.Files.writeString(new File(dir, "frosvale_map.txt").toPath(), sb);
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 92, G - 4, G + 60, false, 4), "png", new File(dir, "frosvale_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 92, G - 4, G + 60, true, 4), "png", new File(dir, "frosvale_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 45, 32, G - 2, G + 60, false, 7), "png", new File(dir, "frosvale_cathedral.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 45, CZ, 32, G - 2, G + 30, true, 7), "png", new File(dir, "frosvale_hot_street.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("フロスヴェイルの絵を書けない: {}", e.toString());
        }
    }
}
