package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.BergholmLayout;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.Dungeons;
import com.mmmo.world.OldMineLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 坑の町の奥の廃坑(P4。グラシエのダンジョン 2 つ目)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class OldMineGameTests {

    private static final int F = OldMineLayout.FLOOR_Y;

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(396, -3210, 66, F - 6, F + 6, false, 6), "png", new File(dir, "old_mine_iso.png"));
            ImageIO.write(SilvaraGameTests.iso(OldMineLayout.SHAFT_X, OldMineLayout.SHAFT_Z, 10, F - 2, OldMineLayout.MOUTH_Y + 10, false, 8), "png", new File(dir, "old_mine_shaft.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("廃坑の絵を書けない: {}", e.toString());
        }
    }

    /** 間取り(純関数): 町の転移地点 → 4 段目の坑口 → 竪坑の階段 → 底 → 全部の部屋へ歩ける。部屋は地下で天井がある。坑口は塞がらない。 */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void oldMineIsBuilt(GameTestHelper helper) {
        render();
        DungeonLayout.Plan plan = OldMineLayout.PLAN;
        int sx = OldMineLayout.SHAFT_X, sz = OldMineLayout.SHAFT_Z;
        for (DungeonLayout.Room r : plan.rooms()) T.check(Continent.regionAt(r.x(), r.z()) == Continent.Region.GLACIE, r.id() + " がグラシエの外");
        // 町の転移地点 → 4 段目の坑口の前(帰る所)
        TravelPoints.Point tp = null;
        for (TravelPoints.Point p : TravelPoints.PLAZAS) if (p.id().equals("bergholm")) tp = p;
        T.check(tp != null, "坑の町の転移地点が無い");
        BlockPos back = Dungeons.OLD_MINE.returnPos();
        T.check(WorldShape.open(back.getX(), back.getY(), back.getZ()), "坑口の前(帰る所)に立てない: " + back);
        T.check(Paths.walk(new BlockPos(tp.x(), tp.y(), tp.z() + 1), back.getX(), back.getZ(), 1) >= 0, "転移地点から坑口の前へ歩けない");
        // 坑口の中(町の坑道)は空いたまま、奥で竪坑の踊り場につながる
        for (int z = sz - 12; z <= sz - 7; z++) T.check(WorldShape.open(sx + 1, OldMineLayout.MOUTH_Y + 1, z), "坑道が塞がっている: z=" + z);   // 真ん中の列は線路
        BlockPos landing = new BlockPos(sx, OldMineLayout.MOUTH_Y + 1, sz - 6);
        T.check(WorldShape.open(landing.getX(), landing.getY(), landing.getZ()), "竪坑の踊り場に立てない");
        T.check(Paths.walk(back, landing.getX(), landing.getZ(), 0) >= 0, "坑口から竪坑の踊り場へ歩けない");
        // 竪坑の階段 → 底(底の通路の真ん中)→ 各部屋
        DungeonLayout.Corridor link = plan.corridor("shaft_link");
        T.check(Paths.walk(landing, link.middle()[0], link.middle()[1], 0) >= 0, "竪坑の階段で底へ下りられない");
        BlockPos bottom = new BlockPos(link.middle()[0], F + 1, link.middle()[1]);
        T.check(WorldShape.open(bottom.getX(), bottom.getY(), bottom.getZ()), "竪坑の底の通路に立てない");
        T.check(Paths.walk(bottom, landing.getX(), landing.getZ(), 0) >= 0, "竪坑の底から坑口へ戻れない");
        // アスレ(落石。2026-11-28)の先の部屋は、アスレの出口から歩く
        BlockPos pkIn = OldMineLayout.parkourStart(), pkOut = new BlockPos(pkIn.getX(), F + 1, OldMineLayout.PK_Z + OldMineLayout.PK_HD);
        T.check(Paths.walk(bottom, pkIn.getX(), pkIn.getZ(), 0) >= 0, "竪坑の底からアスレの入口へ歩けない");
        T.check(WorldShape.open(pkOut.getX(), pkOut.getY(), pkOut.getZ()), "アスレの出口に立てない");
        boolean past = false;
        for (DungeonLayout.Room r : plan.rooms()) {
            if (r.kind() == DungeonLayout.Kind.PARKOUR) {
                past = true;
                T.check(WorldShape.height(r.x(), r.z()) > F + r.air() + 4, "アスレの上の地面が薄い");
                continue;
            }
            T.check(WorldShape.open(r.x(), F + 1, r.z()), r.id() + " の真ん中に立てない");
            T.check(Paths.walk(past ? pkOut : bottom, r.x(), r.z(), 0) >= 0, (past ? "アスレの出口から " : "竪坑の底から ") + r.id() + " へ歩けない");
            int ground = WorldShape.height(r.x(), r.z());
            T.check(ground > F + r.air() + 4, r.id() + " の上の地面が薄い: " + ground);
            boolean roof = false;
            for (int y = F + 2; y <= F + 40; y++) if (!WorldShape.blockAt(r.x() + 3, y, r.z() + 3).isAir()) roof = true;
            T.check(roof, r.id() + " に天井が無い");
        }
        // 通路の封印の所は幅 3・高さ 4 が空いている
        for (DungeonLayout.Corridor c : plan.corridors())
            for (BlockPos b : DungeonRun.sealBlocks(Dungeons.OLD_MINE, c.id())) T.check(WorldShape.blockAt(b.getX(), b.getY(), b.getZ()).isAir(), c.id() + " の封印の所が空いていない: " + b);
        // 主の間: 殻の外は平らで、床の上 3 段が空いている
        DungeonLayout.Room boss = plan.room("boss");
        for (int dx = -17; dx <= 17; dx++) for (int dz = -17; dz <= 17; dz++) {
            double d = Math.hypot(dx, dz);
            if (d > 17 || Math.abs(d - OldMineLayout.SHELL_R) < 1.2) continue;
            T.check(WorldShape.open(boss.x() + dx, F + 1, boss.z() + dz) && WorldShape.blockAt(boss.x() + dx, F + 3, boss.z() + dz).isAir(), "主の間が平らでない: " + dx + ", " + dz);
        }
        // 宝の間: 真ん中の 3×3 が金の床
        DungeonLayout.Room reward = plan.room("reward");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            T.check(WorldShape.blockAt(reward.x() + dx, F, reward.z() + dz).is(Blocks.GOLD_BLOCK), "報酬の床が無い");
        // 町の地面は変わらない(4 段目の広場)
        T.check(!WorldShape.blockAt(sx + 10, BergholmLayout.G + 3 * BergholmLayout.STEP, sz - 20).isAir(), "4 段目の広場の床が抜けた");
        helper.succeed();
    }

    /** 定義: 段の部屋と通路が間取りにある。レベルは 33〜36。 */
    @GameTest(template = "empty")
    public static void oldMineDefined(GameTestHelper helper) {
        DungeonDef def = DungeonDef.oldMine();
        T.check(def.rewardLevel() == 35 && def.stages().size() == 3, "定義: " + def);
        for (DungeonDef.Stage st : def.stages()) {
            T.check(OldMineLayout.PLAN.room(st.room()) != null && OldMineLayout.PLAN.corridor(st.enter()) != null && OldMineLayout.PLAN.corridor(st.exit()) != null,
                    st.room() + " の部屋か通路が間取りに無い");
            for (List<DungeonDef.Group> wave : st.waves()) for (DungeonDef.Group grp : wave) {
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(grp.mob()), grp.mob() + " が登録に無い");
                T.check(grp.level() >= 33 && grp.level() <= 36, grp.mob() + " のレベル: " + grp.level());
            }
        }
        T.check(Dungeons.byId(OldMineLayout.ID) == Dungeons.OLD_MINE, "ダンジョンの一覧");
        helper.succeed();
    }
}
