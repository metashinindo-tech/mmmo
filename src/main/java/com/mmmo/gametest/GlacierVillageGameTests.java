package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.GlacierVillages;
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
 * グラシエの村 4 つ(P4): 転移地点、全部の建物の戸口へ歩いて行ける、廃村から僧院の一番上の棚まで石段で登れる、吊り橋、
 * 氷穴の洞の天井の氷と氷柱、天幕の扉と火の場。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierVillageGameTests {

    @GameTest(template = "empty", timeoutTicks = 400, batch = "gvillages")
    public static void glacierVillagesAreBuilt(GameTestHelper helper) {
        render();
        int[][] lodes = {GlacierVillages.SERAK_LODE, GlacierVillages.FINDEL_LODE, GlacierVillages.ISHOLT_LODE, GlacierVillages.TARUN_LODE};
        for (int[] l : lodes) {
            T.check(WorldShape.blockAt(l[0], l[1], l[2]).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15): " + l[0] + "," + l[2]);
            T.check(WorldShape.open(l[0], l[1], l[2] + 1), "転移地点の南に立てない: " + l[0] + "," + l[2]);
        }
        // 廃村の野営から、石段で僧院の一番上の棚(瞑想の塔の戸口)まで
        BlockPos findel = new BlockPos(GlacierVillages.FINDEL_LODE[0], GlacierVillages.FINDEL_LODE[1], GlacierVillages.FINDEL_LODE[2] + 1);
        BlockPos serak = new BlockPos(GlacierVillages.SERAK_LODE[0], GlacierVillages.SERAK_LODE[1], GlacierVillages.SERAK_LODE[2] + 1);
        T.check(Paths.walk(findel, serak.getX(), serak.getZ(), 1) > 25, "廃村から僧院へ登れない");
        // 吊り橋を渡って祈りの東屋へ
        T.check(Paths.walk(serak, GlacierVillages.PAVILION[0] + 3, GlacierVillages.PAVILION[1] + 4, 1) >= 0, "吊り橋を渡れない");
        BlockPos isholt = new BlockPos(GlacierVillages.ISHOLT_LODE[0], GlacierVillages.ISHOLT_LODE[1], GlacierVillages.ISHOLT_LODE[2] + 1);
        BlockPos kaldra = new BlockPos(GlacierVillages.KALDRA_LODE[0], GlacierVillages.KALDRA_LODE[1], GlacierVillages.KALDRA_LODE[2] + 1);
        for (GlacierVillages.Hut h : GlacierVillages.all()) {
            BlockPos from = h.id().startsWith("serak") ? serak : h.id().startsWith("findel") ? findel : h.id().startsWith("kaldra") ? kaldra : isholt;
            int[] d = h.outsideDoor();
            T.check(Paths.walk(from, d[0], d[1], 1) >= 0, h.id() + " の戸口へ行けない");
            int[] c = h.center();
            boolean roofed = false;
            for (int i = h.y() + h.h(); i <= h.y() + h.h() + 16; i++) roofed |= !WorldShape.blockAt(c[0], i, c[1]).isAir();
            T.check(roofed || h.id().startsWith("findel"), h.id() + " に屋根が無い");
        }
        T.check(WorldShape.blockAt(GlacierVillages.KALDRA_LODE[0], GlacierVillages.KALDRA_LODE[1], GlacierVillages.KALDRA_LODE[2]).isAir(), "カルドラの転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        T.check(Paths.walk(kaldra, GlacierVillages.TOWER[0] - 1, GlacierVillages.FIRE_Z, 1) >= 0, "狼煙台の戸口へ行けない");
        T.check(WorldShape.blockAt(GlacierVillages.FIRE_X, GlacierVillages.FIRE_Y, GlacierVillages.FIRE_Z).is(Blocks.LAVA_CAULDRON), "狼煙台の火が無い");
        T.check(Paths.walk(kaldra, GlacierVillages.TERR[0][0] + 1, GlacierVillages.PATH_Z0 + 1, 1) >= 0, "カルドラの一番下の段へ下りられない");
        // 崖と尾根が残る(拠点の近くで山が低くならない)
        T.check(WorldShape.height(660, -3640) > 160 && WorldShape.height(700, -3600) > 180, "僧院の崖が低い: " + WorldShape.height(660, -3640) + " " + WorldShape.height(700, -3600));
        T.check(WorldShape.height(1150, -2760) > 200, "カルドラの尾根が低い: " + WorldShape.height(1150, -2760));
        BlockPos tarun = new BlockPos(GlacierVillages.TARUN_LODE[0], GlacierVillages.TARUN_LODE[1], GlacierVillages.TARUN_LODE[2] + 1);
        for (int[] y : GlacierVillages.YURTS) {
            int[] d = GlacierVillages.yurtDoor(y);
            // 施設の天幕は、扉を外して広い口にする(world/FacilityFronts。依頼者の指示 2026-11-25)
            T.check(WorldShape.blockAt(d[0], GlacierVillages.TY + 1, d[1]).is(Blocks.SPRUCE_DOOR) || WorldShape.blockAt(d[0], GlacierVillages.TY + 1, d[1]).isAir(), "天幕の扉が無い: " + y[0] + "," + y[1]);
            T.check(Paths.walk(tarun, d[0], d[1], 1) >= 0, "天幕へ行けない: " + y[0] + "," + y[1]);
        }
        T.check(WorldShape.blockAt(GlacierVillages.TX, GlacierVillages.TY + 1, GlacierVillages.TZ).is(Blocks.LAVA_CAULDRON), "火の場が無い");
        // 洞の天井の氷・氷柱、吊り橋の板、祈りの旗
        int ice = 0, icicles = 0, planks = 0, flags = 0, snow = 0;
        for (int x = 1262; x <= 1338; x++) for (int z = -3948; z <= -3866; z++) {
            net.minecraft.world.level.block.state.BlockState[] col = WorldShape.column(x, z);
            for (int y = GlacierVillages.IY + 1; y < GlacierVillages.IY + 26; y++) {
                Block b = col[y - WorldShape.MIN_Y].getBlock();
                if (b == Blocks.BLUE_ICE || b == Blocks.PACKED_ICE) ice++;
                if (b == Blocks.LIGHT_BLUE_STAINED_GLASS_PANE) icicles++;
            }
        }
        for (int x = 595; x <= 705; x++) for (int z = -3655; z <= -3555; z++) {
            net.minecraft.world.level.block.state.BlockState[] col = WorldShape.column(x, z);
            for (int y = 85; y < 185; y++) {
                Block b = col[y - WorldShape.MIN_Y].getBlock();
                if (b == Blocks.SPRUCE_SLAB) planks++;
                if (b == Blocks.RED_WOOL || b == Blocks.YELLOW_WOOL || b == Blocks.GREEN_WOOL) flags++;
                if (b == Blocks.SNOW_BLOCK && z > -3600 && y > 86 && y < 90) snow++;
            }
        }
        T.check(ice >= 800 && icicles >= 20 && planks >= 10 && flags >= 15 && snow >= 100, "氷・氷柱・橋・旗・吹きだまり: " + ice + " " + icicles + " " + planks + " " + flags + " " + snow);
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(630, -3600, 70, 80, 200, false, 4), "png", new File(dir, "glacier_serak_findel.png"));
            ImageIO.write(SilvaraGameTests.iso(1300, -3930, 60, 82, 140, true, 5), "png", new File(dir, "glacier_isholt.png"));
            ImageIO.write(SilvaraGameTests.iso(1540, -3240, 40, 115, 140, false, 7), "png", new File(dir, "glacier_tarun.png"));
            ImageIO.write(SilvaraGameTests.iso(1090, -2720, 60, 190, 250, false, 5), "png", new File(dir, "glacier_kaldra.png"));
            StringBuilder sb = new StringBuilder();
            int[][] areas = {{520, -3800, 800, -3520}, {1000, -2800, 1460, -2640}};
            for (int[] a : areas) {
                sb.append("      ");
                for (int x = a[0]; x <= a[2]; x += 20) sb.append(String.format("%5d", x));
                sb.append('\n');
                for (int z = a[1]; z <= a[3]; z += 20) {
                    sb.append(String.format("%6d", z));
                    for (int x = a[0]; x <= a[2]; x += 20) sb.append(String.format("%5d", WorldShape.height(x, z)));
                    sb.append('\n');
                }
            }
            java.nio.file.Files.writeString(new File(dir, "glacier_villages_h.txt").toPath(), sb);
        } catch (Exception e) {
            Mmmo.LOGGER.warn("グラシエの村の絵を書けない: {}", e.toString());
        }
    }
}
