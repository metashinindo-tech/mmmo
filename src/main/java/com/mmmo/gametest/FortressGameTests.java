package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.FortressLayout;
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

/**
 * 氷の砦(グラシエのダンジョン 1 つ目): 僧院の棚 4 から登攀路を歩いて門の中の前庭へ、前庭から石段で地下の全部の部屋と封印の間へ歩ける。
 * 中庭は空へ抜け、縁と城壁の上は見えない壁。報酬の金の床。段と間取りが合う。見た目の確認用の絵を書く。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FortressGameTests {

    private static final int CX = FortressLayout.CX, CZ = FortressLayout.CZ, G = FortressLayout.G, F = FortressLayout.F;

    @GameTest(template = "empty", timeoutTicks = 600, batch = "fortress")
    public static void fortressIsBuilt(GameTestHelper helper) {
        render();
        int[] s = FortressLayout.climbStart(), e = FortressLayout.entrance();
        BlockPos start = new BlockPos(s[0], s[1], s[2]), yard = new BlockPos(e[0], e[1], e[2]);
        T.check(WorldShape.open(s[0], s[1], s[2]), "僧院の棚 4 に立てない");
        T.check(Paths.walk(start, e[0], e[2], 1) > 60, "登攀路を登って前庭へ行けない");
        T.check(WorldShape.open(e[0], e[1], e[2]), "前庭に立てない");
        // アスレ(滑る氷。2026-11-28)の先の部屋は、アスレの出口から歩く
        BlockPos pkIn = FortressLayout.parkourStart(), pkOut = new BlockPos(pkIn.getX(), F + 1, CZ + FortressLayout.PK_V - FortressLayout.PK_HD);
        T.check(Paths.walk(yard, pkIn.getX(), pkIn.getZ(), 2) >= 0, "アスレの入口へ行けない");
        T.check(WorldShape.open(pkOut.getX(), pkOut.getY(), pkOut.getZ()), "アスレの出口に立てない");
        boolean past = false;
        for (DungeonLayout.Room r : FortressLayout.PLAN.rooms()) {
            if (r.kind() == DungeonLayout.Kind.ENTRY) continue;
            if (r.kind() == DungeonLayout.Kind.PARKOUR) {
                past = true;
                continue;
            }
            T.check(Paths.walk(past ? pkOut : yard, r.x(), r.z() + (r.kind() == DungeonLayout.Kind.REWARD ? 1 : 0), 2) >= 0, r.id() + " へ行けない");
        }
        DungeonLayout.Room reward = FortressLayout.PLAN.room("reward");
        T.check(WorldShape.blockAt(reward.x(), F, reward.z()).is(Blocks.GOLD_BLOCK), "封印の間の金の床が無い");
        T.check(WorldShape.blockAt(CX, G + 20, CZ - 14).isAir() && WorldShape.blockAt(CX, F + 3, CZ - 20).isAir(), "中庭が空へ抜けていない");
        T.check(WorldShape.blockAt(CX - 12, G + 10, CZ - 14).is(Blocks.BARRIER), "中庭の縁の見えない壁が無い");
        T.check(WorldShape.blockAt(CX + FortressLayout.WU1, G + 20, CZ - 20).is(Blocks.BARRIER), "城壁の上の見えない壁が無い");
        T.check(WorldShape.blockAt(CX - 11, G + 20, CZ + 20).is(Blocks.BARRIER), "前庭の壁の上の見えない壁が無い");
        T.check(WorldShape.blockAt(CX + FortressLayout.SPIRE_U, G + FortressLayout.SPIRE_H + 4, CZ + FortressLayout.SPIRE_V).is(Blocks.BLUE_ICE), "天守の尖塔が無い");
        T.check(WorldShape.blockAt(699, G + 1, -3673).is(Blocks.CHAIN) || WorldShape.blockAt(699, G + 1, -3673).is(Blocks.SPRUCE_FENCE), "吊り橋の手すりが無い");
        T.check(WorldShape.blockAt(701, G - 10, -3672).isAir() && WorldShape.blockAt(695, G - 10, -3672).isAir(), "裂け目が無い");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "fortress")
    public static void fortressStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.iceFortress();
        T.check(def.rewardLevel() == 40 && def.stages().size() == 4, "段の数・報酬のレベル");
        for (DungeonDef.Stage st : def.stages()) {
            T.check(FortressLayout.PLAN.room(st.room()) != null, st.room() + " が間取りに無い");
            T.check(FortressLayout.PLAN.corridor(st.enter()) != null && FortressLayout.PLAN.corridor(st.exit()) != null, st.room() + " の通路が無い");
        }
        T.check(Dungeons.byId(FortressLayout.ID) == Dungeons.ICE_FORTRESS, "ダンジョンの一覧");
        T.check(FortressLayout.inside(CX - 30, F + 1, CZ - 42) && !FortressLayout.inside(CX, G + 1, CZ + 24), "中の判定");
        helper.succeed();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(CX - 8, CZ - 15, 70, F - 4, G + 60, false, 4), "png", new File(dir, "fortress_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 8, CZ - 15, 70, F - 4, G + 60, true, 4), "png", new File(dir, "fortress_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX - 8, CZ - 25, 55, F - 2, F + 5, false, 5), "png", new File(dir, "fortress_low.png"));
            ImageIO.write(SilvaraGameTests.iso(706, -3662, 36, 150, 245, false, 5), "png", new File(dir, "fortress_climb.png"));
        } catch (Exception ex) {
            Mmmo.LOGGER.warn("氷の砦の絵を書けない: {}", ex.toString());
        }
    }
}
