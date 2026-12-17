package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.BergholmLayout;
import com.mmmo.world.Continent;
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
 * 坑の町ベルグホルム(P4、グラシエ山脈): 段 4 つ、広場から石段で坑口の前と坑道の奥まで歩いて行け、全部の建物へ広場から行ける。
 * 製錬所の大煙突・鉱滓の丘・索道・線路・坑口。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BergholmGameTests {

    private static final int CX = BergholmLayout.CX, CZ = BergholmLayout.CZ, G = BergholmLayout.G, STEP = BergholmLayout.STEP;

    @GameTest(template = "empty", timeoutTicks = 400, batch = "bergholm")
    public static void bergholmIsBuilt(GameTestHelper helper) {
        render();
        T.check(Continent.regionAt(CX, CZ) == Continent.Region.GLACIE, "グラシエの中でない");
        T.check(WorldShape.blockAt(CX, G + 1, CZ + BergholmLayout.LODE_V).isAir(), "転移石が残る(都市以外の転移石は消す。依頼者の指示 2026-11-15)");
        BlockPos plaza = new BlockPos(CX + 2, G + 1, CZ + BergholmLayout.LODE_V);
        T.check(WorldShape.open(plaza.getX(), plaza.getY(), plaza.getZ()), "広場に立てない");
        int[] vs = {-6, 14, 32, 50};
        for (int k = 0; k < 4; k++) T.check(WorldShape.open(CX + 1, G + STEP * k + 1, CZ + vs[k]), "段 " + k + " の高さが違う");
        // 広場から坑道の奥(鉱石の手前)まで、3 つとも歩いて行ける
        for (int c : BergholmLayout.ADITS) {
            int steps = Paths.walk(plaza, CX + c, CZ + BergholmLayout.CLIFF_V + BergholmLayout.ADIT_DEPTH - 1, 0);
            T.check(steps > 60, "坑道の奥へ行けない: " + c + " " + steps);
        }
        // 街道の東西の端から広場へ
        for (int s = -1; s <= 1; s += 2) {
            int u = s * 58;
            T.check(Paths.walk(plaza, CX + u, CZ + (int) Math.round(-41 + 56.0 / 656.0 * u), 2) >= 0, "街道の端へ出られない: " + s);
        }
        int houses = 0;
        for (BergholmLayout.Building b : BergholmLayout.BUILDINGS) {
            int[] c = b.center();
            int x = CX + c[0], z = CZ + c[1], y = b.ground();
            if (b.kind() == BergholmLayout.Kind.HOUSE) houses++;
            boolean roofed = false;
            for (int i = y + b.h(); i <= y + b.h() + 20; i++) roofed |= !WorldShape.blockAt(x, i, z).isAir();
            T.check(roofed, b.id() + " に屋根が無い");
            int[] d = b.outsideDoor();
            T.check(Paths.walk(plaza, CX + d[0], CZ + d[1], 1) >= 0, b.id() + " の戸口へ行けない");
        }
        T.check(houses >= 18, "家が少ない: " + houses);
        // 製錬所の大煙突、鉱滓の丘、索道の鎖と桶、線路、教会の鐘
        BergholmLayout.Building sm = BergholmLayout.building("smelter");
        T.check(WorldShape.blockAt(CX + sm.u0() + 1, sm.ground() + BergholmLayout.CHIMNEY_TOP, CZ + sm.v1() - 2).is(Blocks.BRICKS)
                || WorldShape.blockAt(CX + sm.u0() + 1, sm.ground() + BergholmLayout.CHIMNEY_TOP, CZ + sm.v1() - 2).is(Blocks.STONE_BRICKS), "製錬所の煙突が低い");
        int slag = 0, chains = 0, buckets = 0, rails = 0, bells = 0;
        for (int dx = -62; dx <= 62; dx++) for (int dz = -62; dz <= 72; dz++) {
            net.minecraft.world.level.block.state.BlockState[] col = WorldShape.column(CX + dx, CZ + dz);
            for (int y = G - 2; y < G + 75; y++) {
                Block bk = col[y - WorldShape.MIN_Y].getBlock();
                if (bk == Blocks.BLACKSTONE || bk == Blocks.BASALT) slag++;
                if (bk == Blocks.CHAIN) chains++;
                if (bk == Blocks.CAULDRON) buckets++;
                if (bk == Blocks.RAIL) rails++;
                if (bk == Blocks.GOLD_BLOCK) bells++;
            }
        }
        T.check(slag >= 60 && chains >= 30 && buckets >= 5 && rails >= 40 && bells >= 1, "鉱滓・鎖・桶・線路・鐘: " + slag + " " + chains + " " + buckets + " " + rails + " " + bells);
        int[] detail = SilvaraGameTests.detail(CX, CZ, G, 56);
        T.check(detail[0] >= 25 && detail[1] >= 15 && detail[2] >= 2, "家具・物・地面: " + java.util.Arrays.toString(detail));
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(CX, CZ + 5, 70, G - 4, G + 60, false, 5), "png", new File(dir, "bergholm_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ + 5, 70, G - 4, G + 60, true, 5), "png", new File(dir, "bergholm_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ + 52, 30, G + 26, G + 52, false, 9), "png", new File(dir, "bergholm_mine.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("ベルグホルムの絵を書けない: {}", e.toString());
        }
    }
}
