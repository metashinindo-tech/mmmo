package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.PuppetQueen;
import com.mmmo.world.Continent;
import com.mmmo.world.DeadCityLayout;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Paths;
import com.mmmo.world.PuppetManorLayout;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 人形師の館(P4。ノクトのダンジョン 2 つ目。配置 A 劇場になった館)と、主の糸繰りの女王。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PuppetManorGameTests {

    private static final int CX = PuppetManorLayout.CX, CZ = PuppetManorLayout.CZ;

    /**
     * ノクトの中で、拠点・狩場・洞窟・死者の都から離れている。街道の終わりの転移地点(ナリカネ)から道の終わりへ、道の終わりから門の前へ、
     * 門の前から全部の部屋へ歩いて行ける。前庭は空が見え、館の中は天井がある。劇場に舞台と幕、宝の間に金の床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000, batch = "puppet_manor")
    public static void puppetManorIsBuilt(GameTestHelper helper) {
        render();
        int f = PuppetManorLayout.floorY();
        for (int[] p : new int[][] {{PuppetManorLayout.X0, PuppetManorLayout.Z0}, {PuppetManorLayout.X1, PuppetManorLayout.Z0}, {PuppetManorLayout.X0, PuppetManorLayout.Z1}, {PuppetManorLayout.X1, PuppetManorLayout.Z1}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.NOCTE, "ノクトの外: " + p[0] + "," + p[1]);
        for (WorldLayout.Site s : WorldLayout.SITES)
            for (int[] p : new int[][] {{CX + PuppetManorLayout.P_U0, CZ}, {CX + PuppetManorLayout.P_U1, CZ}, {CX, CZ - PuppetManorLayout.P_V}, {CX, CZ + PuppetManorLayout.P_V}})
                T.check(s.dist(p[0], p[1]) > s.radius() + s.blend() + PuppetManorLayout.BLEND, "拠点 " + s.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) {
            double qx = Math.max(PuppetManorLayout.X0, Math.min(z.x(), PuppetManorLayout.X1)), qz = Math.max(PuppetManorLayout.Z0, Math.min(z.z(), PuppetManorLayout.Z1));
            T.check(Math.hypot(qx - z.x(), qz - z.z()) > z.radius() + 8, "狩場 " + z.id() + " に重なる");
        }
        for (EldaCaves.Cave c : EldaCaves.EVERY)
            T.check(c.x1() < PuppetManorLayout.X0 - 8 || c.x0() > PuppetManorLayout.X1 + 8 || c.z1() < PuppetManorLayout.Z0 - 8 || c.z0() > PuppetManorLayout.Z1 + 8, "洞窟 " + c.id() + " に重なる");
        T.check(PuppetManorLayout.Z1 < DeadCityLayout.Z0 - 20, "死者の都に近い");
        int[] ap = PuppetManorLayout.approach(), en = PuppetManorLayout.entrance();
        TravelPoints.Point near = null;
        for (TravelPoints.Point tp : TravelPoints.PLAZAS)
            if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.NOCTE && (near == null || tp.dist(ap[0], ap[2]) < near.dist(ap[0], ap[2]))) near = tp;
        T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), ap[0], ap[2], 2) >= 0, near + " から道の終わりへ歩いて行けない");
        T.check(WorldShape.open(ap[0], ap[1], ap[2]), "道の終わりに立てない");
        T.check(WorldShape.open(en[0], en[1], en[2]), "門の前に立てない");
        T.check(Paths.walk(new BlockPos(ap[0], ap[1], ap[2]), en[0], en[2], 1) >= 0, "道の終わりから門の前へ行けない");
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        for (DungeonLayout.Room r : PuppetManorLayout.PLAN.rooms()) {
            int x = r.x() + (r.kind() == DungeonLayout.Kind.BOSS ? -r.hw() / 2 : 0), z = r.z() + (r.id().equals("garden") || r.id().equals("hall") ? 3 : 0);
            T.check(WorldShape.open(x, f + 1, z), r.id() + " の床に立てない");
            T.check(Paths.walk(start, x, z, 0) >= 0, "門の前から " + r.id() + " へ歩いて行けない");
        }
        // 形
        T.check(WorldShape.blockAt(CX - 38, f + 20, CZ + 3).isAir(), "前庭の空が塞がっている");
        T.check(!WorldShape.blockAt(CX - 12, f + 8, CZ + 3).isAir() && WorldShape.blockAt(CX - 12, f + 6, CZ + 3).isAir(), "大広間の天井");
        T.check(WorldShape.blockAt(CX + PuppetManorLayout.BOSS_U + PuppetManorLayout.STAGE_U + 2, f + 1, CZ).is(Blocks.DARK_OAK_SLAB), "舞台が無い");
        T.check(WorldShape.blockAt(CX + PuppetManorLayout.BOSS_U + PuppetManorLayout.STAGE_U, f + 5, CZ + PuppetManorLayout.STAGE_HALF + 2).is(Blocks.RED_WOOL), "幕が無い");
        T.check(WorldShape.blockAt(CX + PuppetManorLayout.BOSS_U, f + 12, CZ).isAir() && !WorldShape.blockAt(CX + PuppetManorLayout.BOSS_U, f + 15, CZ).isAir(), "劇場の天井");
        T.check(WorldShape.blockAt(CX + PuppetManorLayout.REWARD_U, f, CZ).is(Blocks.GOLD_BLOCK), "宝の間の金の床が無い");
        T.check(!WorldShape.blockAt(CX + 40, PuppetManorLayout.floorY() + PuppetManorLayout.EAVE_THEATER + 1, CZ + PuppetManorLayout.SH_V - 2).isAir(), "劇場の屋根が無い");
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル、一覧に入っている、中の判定。 */
    @GameTest(template = "empty", batch = "puppet_manor")
    public static void puppetManorStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.puppetManor();
        T.check(def.stages().size() == 4 && def.rewardLevel() == 45, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = PuppetManorLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 43 && grp.level() <= 45, grp.mob() + " のレベル");
        }
        T.check(def.stages().get(3).waves().get(0).get(0).mob().equals(Mmmo.id(PuppetQueen.ID)), "主が糸繰りの女王でない");
        T.check(Dungeons.byId(PuppetManorLayout.ID) == Dungeons.PUPPET_MANOR, "ダンジョンの一覧");
        int f = PuppetManorLayout.floorY();
        T.check(PuppetManorLayout.inside(CX + 42, f + 1, CZ) && PuppetManorLayout.inside(CX - 38, f + 1, CZ) && !PuppetManorLayout.inside(CX - 60, f + 1, CZ), "中の判定");
        helper.succeed();
    }

    /** 糸繰りの女王: 技 9 種 + 咆哮、全部の時刻が表にある。半分を切ると第二形態で速くなる。第二形態は背中(腹の劇場)が 1.5 倍、崩れは 2.0 倍。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "puppet_manor")
    public static void queenPhaseAndBack(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "puppet_queen");
        PuppetQueen s = helper.spawnWithNoFreeWill(ModEntityTypes.PUPPET_QUEEN.get(), 4.5F, 2F, 4.5F);
        s.setMobLevel(45);
        s.applyStats(true);
        T.check(s.moveGoal().moves().size() == 10, "技の数: " + s.moveGoal().moves().size());
        for (Move m : s.moveGoal().moves()) T.check(MoveTimings.of(PuppetQueen.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, s.yBodyRot);
        p.moveTo(s.getX() - fw.x * 4, s.getY(), s.getZ() - fw.z * 4);
        T.near(loss(s, src, 4F), 4F, 1e-3, "第一形態の背中");
        double base = s.getAttributeValue(Attributes.MOVEMENT_SPEED);
        s.setHealth(s.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(s.phase() == 2, "半分を切っても第二形態にならない");
            T.near(s.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + PuppetQueen.PHASE2), 1e-6, "第二形態の速さ");
            T.near(loss(s, src, 4F), 4F * PuppetQueen.BACK_MULT, 1e-3, "第二形態の背中(腹の劇場)");
            p.moveTo(s.getX() + fw.x * 4, s.getY(), s.getZ() + fw.z * 4);
            T.near(loss(s, src, 4F), 4F, 1e-3, "第二形態の正面");
            s.breakStance(null);
            T.near(loss(s, src, 4F), 4F * (PuppetQueen.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
            s.discard();
            helper.succeed();
        });
    }

    /** 操り: 相手の周りに印が出て、遅れて印の中の相手がスタンする。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "puppet_manor")
    public static void queenPuppetStuns(GameTestHelper helper) {
        PuppetQueen s = helper.spawn(ModEntityTypes.PUPPET_QUEEN.get(), 3.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 9.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100000);
        foe.setHealth(100000F);
        s.setMobLevel(45);
        helper.runAfterDelay(2, () -> {
            // 2026-11-28: 前の組のテストが残したゴーレムが届く所にあると、印がそちらへ散って的に置かれない(テストの並びで起きる)。的のほかは片付ける
            for (IronGolem g : helper.getLevel().getEntitiesOfClass(IronGolem.class, s.getBoundingBox().inflate(32), g -> g != foe)) g.discard();
            s.forceTarget(foe);
            T.check(s.moveGoal().force("puppet"), "操りの技が無い");
        });
        helper.succeedWhen(() -> {
            if (!foe.hasEffect(ModEffects.STUN)) throw new GameTestAssertException("まだ操りでスタンしない");
            s.discard();
        });
    }

    private static float loss(MmmoMob m, DamageSource src, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(src, amount);
        return before - m.getHealth();
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = PuppetManorLayout.floorY();
            ImageIO.write(SilvaraGameTests.iso(CX + 3, CZ, 92, f - 4, f + 32, false, 3), "png", new File(dir, "puppet_manor_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX + 3, CZ, 92, f - 4, f + 32, true, 3), "png", new File(dir, "puppet_manor_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX + 3, CZ, 92, f - 2, f + 8, false, 3), "png", new File(dir, "puppet_manor_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("人形師の館の絵を書けない: {}", e.toString());
        }
    }
}
