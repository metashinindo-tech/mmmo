package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.AshibeLayout;
import com.mmmo.world.CanopiaLayout;
import com.mmmo.world.NollLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.SumikaLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 村 4 つの作り込み(依頼者の決定 2026-11-13: 全部入り)。家具・暮らしの物・足した家・カノピアの縄梯子と見張り台・アシベの小舟。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class VillageDetailGameTests {

    private static int count(int cx, int cz, int r, int y0, int y1, Block... blocks) {
        int n = 0;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r) continue;
            BlockState[] col = WorldShape.column(cx + dx, cz + dz);
            for (int y = y0; y <= y1; y++) for (Block b : blocks) if (col[y - WorldShape.MIN_Y].is(b)) n++;
        }
        return n;
    }

    /** 家具(Handcrafted)と暮らしの物が村ごとにあり、地面がまだら。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void villagesAreFurnished(GameTestHelper helper) {
        render();
        int[][] v = {{CanopiaLayout.CX, CanopiaLayout.CZ, CanopiaLayout.G}, {NollLayout.CX, NollLayout.CZ, NollLayout.G},
                {AshibeLayout.CX, AshibeLayout.CZ, AshibeLayout.G}, {SumikaLayout.CX, SumikaLayout.CZ, SumikaLayout.G}};
        String[] names = {"canopia", "noll", "ashibe", "sumika"};
        for (int k = 0; k < v.length; k++) {
            int[] d = SilvaraGameTests.detail(v[k][0], v[k][1], v[k][2], 44);
            T.check(d[0] >= 12, names[k] + ": 家具の列が少ない: " + d[0]);
            T.check(d[1] >= 15, names[k] + ": 物の列が少ない: " + d[1]);
        }
        T.check(count(NollLayout.CX, NollLayout.CZ, 44, NollLayout.G, NollLayout.G + 6, Blocks.CARVED_PUMPKIN) >= 4, "ノルの案山子");
        T.check(count(AshibeLayout.CX, AshibeLayout.CZ, 44, AshibeLayout.G, AshibeLayout.G + 4, Blocks.COBWEB, Blocks.DRIED_KELP_BLOCK) >= 2, "アシベの網と干し棚");
        T.check(count(AshibeLayout.CX, AshibeLayout.CZ, 44, AshibeLayout.G, AshibeLayout.G + 5, Blocks.STONE_BRICK_WALL) >= 3, "アシベの灯籠");
        T.check(count(SumikaLayout.CX, SumikaLayout.CZ, 44, SumikaLayout.G, SumikaLayout.G + 3, Blocks.BLACK_WOOL, Blocks.COAL_BLOCK) >= 6, "スミカの炭の袋");
        T.check(count(SumikaLayout.CX, SumikaLayout.CZ, 44, SumikaLayout.G, SumikaLayout.G + 3, Blocks.CAMPFIRE) >= 2, "スミカの見張りの焚き火");
        helper.succeed();
    }

    /** 足した家へ広場から歩いて行け、中に立てる。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void addedHousesReachable(GameTestHelper helper) {
        // カノピア: 輪の外の家 2 軒
        BlockPos cp = new BlockPos(CanopiaLayout.CX, CanopiaLayout.G + 1, CanopiaLayout.CZ + 1);
        int outer = 0;
        for (CanopiaLayout.Building b : CanopiaLayout.BUILDINGS) {
            int[] s = b.doorstep();
            T.check(Paths.walk(cp, CanopiaLayout.CX + s[0], CanopiaLayout.CZ + s[1], 0) >= 0, "カノピア " + b.id() + " へ行けない");
            T.check(Paths.walk(cp, CanopiaLayout.CX + b.cu(), CanopiaLayout.CZ + b.cv(), 1) >= 0, "カノピア " + b.id() + " の中へ入れない");
            if (Math.hypot(b.cu(), b.cv()) > CanopiaLayout.RING) outer++;
        }
        T.check(outer == 2, "カノピアの輪の外の家: " + outer);
        // ノル: 草屋根の丸い家 2 軒
        BlockPos np = new BlockPos(NollLayout.CX, NollLayout.G + 1, NollLayout.CZ + NollLayout.LODE_V + 1);
        for (NollLayout.Cottage c : NollLayout.COTTAGES) {
            T.check(WorldShape.blockAt(NollLayout.CX + c.cu() + c.dx() * NollLayout.COTTAGE_WALL, NollLayout.G + 1, NollLayout.CZ + c.cv() + c.dz() * NollLayout.COTTAGE_WALL)
                    .getBlock() instanceof net.minecraft.world.level.block.DoorBlock, "ノル " + c.id() + " の扉");
            T.check(Paths.walk(np, NollLayout.CX + c.cu(), NollLayout.CZ + c.cv(), 1) >= 0, "ノル " + c.id() + " の中へ入れない");
            T.check(WorldShape.blockAt(NollLayout.CX + c.cu(), NollLayout.G + 4, NollLayout.CZ + c.cv()).isSolid(), "ノル " + c.id() + " の天井");
        }
        // アシベ: 家 10 軒、全部へ広場から
        T.check(AshibeLayout.BUILDINGS.stream().filter(AshibeLayout.Building::stilt).count() == 10, "アシベの高床の家の数");
        BlockPos ap = new BlockPos(AshibeLayout.CX + AshibeLayout.PLAZA_U, AshibeLayout.G + 1, AshibeLayout.CZ + 1);
        for (AshibeLayout.Building b : AshibeLayout.BUILDINGS) {
            int[] c = b.center();
            T.check(Paths.walk(ap, AshibeLayout.CX + c[0], AshibeLayout.CZ + c[1], 1) >= 0, "アシベ " + b.id() + " の中へ入れない");
        }
        // スミカ: 小屋 8
        T.check(SumikaLayout.HUTS.size() == 8, "スミカの小屋の数");
        BlockPos sp = new BlockPos(SumikaLayout.CX, SumikaLayout.G + 1, SumikaLayout.CZ + SumikaLayout.LODE_V + 1);
        for (SumikaLayout.Hut h : SumikaLayout.HUTS) {
            int[] s = h.doorstep();
            T.check(Paths.walk(sp, SumikaLayout.CX + s[0], SumikaLayout.CZ + s[1], 0) >= 0, "スミカの小屋 " + h.u() + "," + h.v() + " へ行けない");
        }
        helper.succeed();
    }

    /** カノピアの縄梯子(幹に付き、地上から足場まで続く)と、樹冠の上の見張り台。アシベの小舟は水の上。 */
    @GameTest(template = "empty")
    public static void laddersWatchAndBoats(GameTestHelper helper) {
        int g = CanopiaLayout.G, plat = g + CanopiaLayout.PLAT;
        for (int k : CanopiaLayout.LADDER_TREES) {
            int[] l = CanopiaLayout.ladder(k);
            int x = CanopiaLayout.CX + l[0], z = CanopiaLayout.CZ + l[1];
            Direction f = Direction.values()[l[2]];
            int top = k == CanopiaLayout.WATCH_TREE ? plat + CanopiaLayout.WATCH_Y : plat;
            for (int y = g + 1; y <= top; y++) {
                BlockState s = WorldShape.blockAt(x, y, z);
                T.check(s.is(Blocks.LADDER) && s.getValue(LadderBlock.FACING) == f, "木 " + k + " の梯子が途切れる: y=" + (y - g));
                T.check(WorldShape.solid(WorldShape.blockAt(x - f.getStepX(), y, z - f.getStepZ())), "木 " + k + " の梯子の後ろが空: y=" + (y - g));
            }
            T.check(WorldShape.blockAt(x, top + 1, z).isAir() || k == CanopiaLayout.WATCH_TREE, "木 " + k + " の梯子の上が塞がる");
        }
        int[] t = CanopiaLayout.TREES[CanopiaLayout.WATCH_TREE];
        int wy = plat + CanopiaLayout.WATCH_Y;
        int floor = 0;
        for (int du = -4; du <= 4; du++) for (int dv = -4; dv <= 4; dv++) {
            if (WorldShape.solid(WorldShape.blockAt(CanopiaLayout.CX + t[0] + du, wy, CanopiaLayout.CZ + t[1] + dv))
                    && WorldShape.blockAt(CanopiaLayout.CX + t[0] + du, wy + 2, CanopiaLayout.CZ + t[1] + dv).isAir()) floor++;
        }
        T.check(floor >= 30, "見張り台の床: " + floor);
        T.check(AshibeLayout.BOATS.length == 3, "小舟の数: " + AshibeLayout.BOATS.length);
        for (int[] b : AshibeLayout.BOATS) {
            BlockState s = WorldShape.blockAt(AshibeLayout.CX + b[0], AshibeLayout.G - 1, AshibeLayout.CZ + b[1]);
            T.check(s.is(Blocks.SPRUCE_SLAB) || s.is(Blocks.COMPOSTER), "小舟 " + b[0] + "," + b[1] + ": " + s);
            T.check(WorldShape.blockAt(AshibeLayout.CX + b[0] + 2, AshibeLayout.G - 1, AshibeLayout.CZ + b[1]).is(Blocks.WATER), "小舟の横が水でない");
        }
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(CanopiaLayout.CX, CanopiaLayout.CZ, 46, CanopiaLayout.G - 2, CanopiaLayout.G + 45, false, 7), "png", new File(dir, "village_canopia.png"));
            ImageIO.write(SilvaraGameTests.iso(CanopiaLayout.CX, CanopiaLayout.CZ, 46, CanopiaLayout.G - 1, CanopiaLayout.G + 3, false, 7), "png", new File(dir, "village_canopia_low.png"));
            ImageIO.write(SilvaraGameTests.iso(NollLayout.CX, NollLayout.CZ, 46, NollLayout.G - 2, NollLayout.G + 16, false, 7), "png", new File(dir, "village_noll.png"));
            ImageIO.write(SilvaraGameTests.iso(NollLayout.CX, NollLayout.CZ, 46, NollLayout.G - 1, NollLayout.G + 3, false, 7), "png", new File(dir, "village_noll_low.png"));
            ImageIO.write(SilvaraGameTests.iso(AshibeLayout.CX, AshibeLayout.CZ, 46, AshibeLayout.G - 4, AshibeLayout.G + 10, false, 7), "png", new File(dir, "village_ashibe.png"));
            ImageIO.write(SilvaraGameTests.iso(AshibeLayout.CX, AshibeLayout.CZ, 46, AshibeLayout.G - 4, AshibeLayout.G + 3, false, 7), "png", new File(dir, "village_ashibe_low.png"));
            ImageIO.write(SilvaraGameTests.iso(SumikaLayout.CX, SumikaLayout.CZ, 46, SumikaLayout.G - 2, SumikaLayout.G + 12, false, 7), "png", new File(dir, "village_sumika.png"));
            ImageIO.write(SilvaraGameTests.iso(SumikaLayout.CX, SumikaLayout.CZ, 46, SumikaLayout.G - 1, SumikaLayout.G + 3, false, 7), "png", new File(dir, "village_sumika_low.png"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
