package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.BeetleQueen;
import com.mmmo.mob.kinds.HornBeetle;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.EldaLandmarks;
import com.mmmo.world.Paths;
import com.mmmo.world.TempleLayout;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 森に呑まれた神殿(P4。エルダのダンジョン 2 つ目)と、主の大角の甲虫の女王。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TempleGameTests {

    private static final int CX = TempleLayout.CX, CZ = TempleLayout.CZ;

    /**
     * エルダの中で、拠点・狩場・洞窟・名所・祭壇から離れている。一番近い転移地点から石段の下へ、石段から前庭へ、前庭から全部の部屋へ歩いて行ける。
     * 中庭の大樹・壁の上の見えない壁、水路の間の水、主の間の天井の穴と見えない蓋、宝の間の金の床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void templeIsBuilt(GameTestHelper helper) {
        render();
        int f = TempleLayout.floorY(), g = TempleLayout.ground();
        T.check(f == g + TempleLayout.PLINTH, "床の高さ");
        for (int[] p : new int[][] {{CX + 60, CZ}, {CX - 34, CZ - 70}, {CX - 56, CZ}, {CX + 30, CZ + 17}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.ELDA, "エルダの外: " + p[0] + "," + p[1]);
        int r = 100;
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(CX, CZ - 25) > s.radius() + s.blend() + r - 10, "拠点 " + s.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(CX - z.x(), CZ - 25 - z.z()) > z.radius() + r - 10, "狩場 " + z.id() + " に近い");
        for (EldaCaves.Cave c : EldaCaves.ALL)
            T.check(TempleLayout.X1 < c.x0() || c.x1() < TempleLayout.X0 || TempleLayout.Z1 < c.z0() || c.z1() < TempleLayout.Z0, "洞窟 " + c.id() + " に重なる");
        for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) T.check(Math.hypot(CX - l.x(), CZ - 25 - l.z()) > r + l.r(), "名所 " + l.id() + " に近い");
        for (EldaAltars.Altar a : EldaAltars.ALL) T.check(Math.hypot(CX - a.x(), CZ - 25 - a.z()) > r + a.r(), "祭壇 " + a.id() + " に近い");
        // 歩いて行ける
        int[] ap = TempleLayout.approach(), en = TempleLayout.entrance();
        TravelPoints.Point near = null;
        for (TravelPoints.Point tp : TravelPoints.PLAZAS)
            if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.ELDA && (near == null || tp.dist(ap[0], ap[2]) < near.dist(ap[0], ap[2]))) near = tp;
        T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), ap[0], ap[2], 2) >= 0, near + " から石段の下へ歩いて行けない");
        T.check(WorldShape.open(ap[0], ap[1], ap[2]), "石段の下に立てない: y=" + WorldShape.standY(ap[0], ap[2]));
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        T.check(WorldShape.open(en[0], en[1], en[2]), "前庭に立てない");
        T.check(Paths.walk(new BlockPos(ap[0], ap[1], ap[2]), en[0], en[2], 0) >= 0, "石段を上って前庭へ行けない");
        int[][] rooms = {{CX + 32, CZ}, {CX - 2, CZ + 10}, {CX - 34, CZ}, {CX - 34, CZ + TempleLayout.SHADOW_V}, {CX - 34, CZ + TempleLayout.BOSS_V}, {CX - 34, CZ + TempleLayout.REWARD_V}};
        for (int[] p : rooms) {
            T.check(WorldShape.open(p[0], f + 1, p[1]), "部屋の床に立てない: " + (p[0] - CX) + "," + (p[1] - CZ));
            // アスレ(明滅する足場。2026-11-27)の先の部屋は、アスレの出口の段から歩いて行ける
            BlockPos pkOut = new BlockPos(CX - 34, f + TempleLayout.PK_EXIT_DY + 1, CZ + TempleLayout.PK_V + TempleLayout.PK_HD - TempleLayout.PK_EXIT_A);
            T.check(Paths.walk(p[1] < CZ + TempleLayout.PK_V ? pkOut : start, p[0], p[1], 0) >= 0, "前庭から " + (p[0] - CX) + "," + (p[1] - CZ) + " へ歩いて行けない");
        }
        // 形
        T.check(WorldShape.blockAt(CX + TempleLayout.TREE_U, f + 5, CZ + TempleLayout.TREE_V).is(Blocks.DARK_OAK_LOG), "中庭の大樹が無い");
        T.check(WorldShape.blockAt(CX - 2, f + TempleLayout.COURT_WALL + 3, CZ - 15).is(Blocks.BARRIER), "中庭の壁の上に見えない壁が無い");
        T.check(WorldShape.blockAt(CX - 30, f, CZ + TempleLayout.CHANNEL_IN).is(Blocks.WATER), "水路の間の水路が無い");
        T.check(WorldShape.solid(WorldShape.blockAt(CX - 34, f, CZ - TempleLayout.CHANNEL_IN)), "飛び石が無い");
        T.check(WorldShape.blockAt(CX - 34, f + 18, CZ + TempleLayout.BOSS_V).isAir(), "主の間の天井の穴が無い");
        boolean lid = false;
        for (int y = f + 10; y <= f + 40; y++) if (WorldShape.blockAt(CX - 34, y, CZ + TempleLayout.BOSS_V).is(Blocks.BARRIER)) lid = true;
        T.check(lid, "天井の穴に見えない蓋が無い");
        T.check(WorldShape.blockAt(CX - 34, f, CZ + TempleLayout.REWARD_V).is(Blocks.GOLD_BLOCK), "宝の間の金の床が無い");
        T.check(!WorldShape.blockAt(CX - 34, f + 8, CZ).isAir(), "水路の間に天井が無い");
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル、主は甲虫の女王、一覧に入っている。 */
    @GameTest(template = "empty")
    public static void templeStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.overgrownTemple();
        T.check(def.stages().size() == 5 && def.rewardLevel() == 15, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = TempleLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 13 && grp.level() <= (st.room().equals("shadow") ? 17 : 15), grp.mob() + " のレベル");
        }
        T.check(def.stages().get(4).waves().get(0).get(0).mob().equals(Mmmo.id(BeetleQueen.ID)), "主が甲虫の女王でない");
        T.check(def.stages().get(3).waves().get(0).get(0).mob().equals(Mmmo.id("shadow_puppet")), "影の間が影絵でない");
        T.check(Dungeons.byId(TempleLayout.ID) == Dungeons.OVERGROWN_TEMPLE && Dungeons.ALL.contains(Dungeons.OVERGROWN_TEMPLE), "ダンジョンの一覧");
        T.check(TempleLayout.inside(CX - 34, TempleLayout.floorY() + 1, CZ + TempleLayout.BOSS_V) && !TempleLayout.inside(CX + 58, TempleLayout.floorY() + 1, CZ), "中の判定");
        helper.succeed();
    }

    /** 女王: 技 9 種 + 咆哮、全部の時刻が表にある。体力が半分を切ると第二形態で速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void queenPhaseChange(GameTestHelper helper) {
        BeetleQueen q = helper.spawnWithNoFreeWill(ModEntityTypes.BEETLE_QUEEN.get(), 3.5F, 2F, 3.5F);
        q.setMobLevel(15);
        q.applyStats(true);
        T.check(q.moveGoal().moves().size() == 10, "技の数: " + q.moveGoal().moves().size());
        for (Move m : q.moveGoal().moves()) T.check(MoveTimings.of(BeetleQueen.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        double base = q.getAttributeValue(Attributes.MOVEMENT_SPEED);
        q.setHealth(q.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(q.phase() == 2, "半分を切っても第二形態にならない");
            T.near(q.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + BeetleQueen.PHASE2), 1e-6, "第二形態の速さ");
            q.discard();
            helper.succeed();
        });
    }

    /** 弱点は腹(背後): 1.2 倍、第二形態 1.5 倍、崩れの間 2.0 倍(崩れの倍率に乗る)。正面は 1 倍。 */
    @GameTest(template = "empty")
    public static void queenBackWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "beetle_queen");
        BeetleQueen q = helper.spawnWithNoFreeWill(ModEntityTypes.BEETLE_QUEEN.get(), 4.5F, 2F, 4.5F);
        q.setMobLevel(40);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, q.yBodyRot);
        p.moveTo(q.getX() + fw.x * 4, q.getY(), q.getZ() + fw.z * 4);
        T.near(loss(q, src, 4F), 4F, 1e-3, "正面");
        p.moveTo(q.getX() - fw.x * 4, q.getY(), q.getZ() - fw.z * 4);
        T.near(loss(q, src, 4F), 4F * BeetleQueen.BACK_MULT, 1e-3, "背中");
        q.enterPhase2();
        T.near(loss(q, src, 4F), 4F * BeetleQueen.OPEN_MULT, 1e-3, "第二形態の背中");
        q.breakStance(null);
        T.near(loss(q, src, 4F), 4F * (BeetleQueen.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "むき出しの背中");
        q.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 子を呼ぶ: 大角の甲虫が 2 匹(呼ばれた印・レベル −3)。酸の噴射: 前の扇の中の相手に毒。 */
    // 自分の組(2026-11-28): 同じ組の隣のテストの金貨の大蛇が、的のアイアンゴーレムを倒してしまう(並びが変わると起きる)
    @GameTest(template = "empty", timeoutTicks = 300, batch = "temple_queen")
    public static void queenBroodAndSpray(GameTestHelper helper) {
        BeetleQueen q = helper.spawn(ModEntityTypes.BEETLE_QUEEN.get(), 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.5F);
        q.setMobLevel(15);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(foe);
            T.check(q.moveGoal().force("brood"), "子を呼ぶ技が無い");
        });
        boolean[] stage = {false};
        helper.succeedWhen(() -> {
            if (!stage[0]) {
                var kids = helper.getLevel().getEntitiesOfClass(HornBeetle.class, new AABB(q.blockPosition()).inflate(12), b -> b.summoned());
                if (kids.size() < BeetleQueen.BROOD) throw new GameTestAssertException("まだ子が出ない");
                for (HornBeetle b : kids) {
                    T.check(b.mobLevel() == 15 - BeetleQueen.BROOD_LEVEL_DROP, "子のレベル");
                    b.discard();
                }
                stage[0] = true;
                q.moveGoal().force("spray");
                throw new GameTestAssertException("酸の噴射を待つ");
            }
            if (!foe.hasEffect(ModEffects.POISON)) throw new GameTestAssertException("まだ酸が当たらない");
            q.discard();
        });
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = TempleLayout.floorY();
            ImageIO.write(SilvaraGameTests.iso(CX + 4, CZ - 26, 72, f - 6, f + 34, false, 4), "png", new File(dir, "temple_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX + 4, CZ - 26, 72, f - 6, f + 34, true, 4), "png", new File(dir, "temple_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX + 4, CZ - 26, 72, f - 2, f + 7, false, 4), "png", new File(dir, "temple_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("神殿の絵を書けない: {}", e.toString());
        }
    }
}
