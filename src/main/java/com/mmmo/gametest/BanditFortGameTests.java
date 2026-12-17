package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.Bandit;
import com.mmmo.mob.kinds.BanditLord;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mmmo.world.BanditFortLayout;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カルムのダンジョン 2 つ目「盗賊の砦」: 置き場所・道から坂の下・坂を上って門・全部の部屋へ歩ける・形、進行の定義。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BanditFortGameTests {

    private static final int CX = BanditFortLayout.CX, CZ = BanditFortLayout.CZ;

    /**
     * カルムの中で、拠点・狩場から離れている。一番近い転移地点から坂の下へ、坂を上って頂の前の段へ、門から全部の部屋へ歩いて行ける。
     * 台地の頂の高さ、城壁と角の塔、路地の家、中庭の盗品、首領の塔の玉座、宝の倉の金の床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void banditFortIsBuilt(GameTestHelper helper) {
        render();
        int f = BanditFortLayout.floorY(), g = BanditFortLayout.ground();
        T.check(f == g + BanditFortLayout.RISE, "頂の高さ");
        for (int[] p : new int[][] {{CX, CZ}, {CX, CZ - 66}, {CX + 40, CZ + 50}, {CX - 36, CZ}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.CALM, "カルムの外: " + p[0] + "," + p[1]);
        for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(CX, CZ) > s.radius() + 90, "拠点 " + s.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(CX - z.x(), CZ - z.z()) > z.radius() + 80, "狩場 " + z.id() + " に近い");
        int[] ap = BanditFortLayout.approach(), en = BanditFortLayout.entrance();
        TravelPoints.Point near = null;
        for (TravelPoints.Point tp : TravelPoints.PLAZAS)
            if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.CALM && (near == null || tp.dist(ap[0], ap[2]) < near.dist(ap[0], ap[2]))) near = tp;
        T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), ap[0], ap[2], 2) >= 0, near + " から坂の下へ歩いて行けない");
        T.check(WorldShape.open(ap[0], ap[1], ap[2]), "坂の下に立てない: y=" + WorldShape.standY(ap[0], ap[2]));
        T.check(WorldShape.open(en[0], en[1], en[2]), "頂の前の段に立てない");
        T.check(Paths.walk(new BlockPos(ap[0], ap[1], ap[2]), en[0], en[2], 0) >= 0, "坂を上って頂の前の段へ行けない");
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        // アスレ(火の罠の裂け目。2026-11-28)の先の塔と宝の倉は、アスレの出口の段から歩いて行ける
        int[][] rooms = {{CX, CZ + 14}, {CX - 10, CZ + 20}, {CX + 4, CZ - 12}, {CX, CZ + BanditFortLayout.TOWER_V}, {CX, CZ - 59 - BanditFortLayout.SHIFT}};
        BlockPos pkOut = new BlockPos(CX, f + 1, CZ + BanditFortLayout.PK_V - BanditFortLayout.PK_HD);
        T.check(Paths.walk(start, CX, BanditFortLayout.parkourStart().getZ(), 0) >= 0, "門からアスレの入口へ歩いて行けない");
        for (int[] p : rooms) {
            T.check(WorldShape.open(p[0], f + 1, p[1]), "部屋の床に立てない: " + (p[0] - CX) + "," + (p[1] - CZ));
            T.check(Paths.walk(p[1] < CZ + BanditFortLayout.PK_V ? pkOut : start, p[0], p[1], 0) >= 0, "門から " + (p[0] - CX) + "," + (p[1] - CZ) + " へ歩いて行けない");
        }
        T.check(!WorldShape.blockAt(CX + BanditFortLayout.WALL_U, f + 4, CZ).isAir(), "城壁が無い");
        T.check(!WorldShape.blockAt(CX + BanditFortLayout.WALL_U, f + BanditFortLayout.CORNER_H, CZ + BanditFortLayout.WALL_S).isAir(), "角の塔が無い");
        T.check(WorldShape.blockAt(CX, f + 1, CZ + BanditFortLayout.TOWER_V - 12).is(Blocks.GOLD_BLOCK), "玉座が無い");
        T.check(WorldShape.blockAt(CX, f, CZ - 59 - BanditFortLayout.SHIFT).is(Blocks.GOLD_BLOCK), "宝の倉の金の床が無い");
        T.check(!WorldShape.blockAt(CX, f + 13, CZ + BanditFortLayout.TOWER_V).isAir(), "塔の広間に天井が無い");
        // 屋根の道: 広場の外階段の下から、全部の家の屋根へ歩いて行ける。城壁と内壁の上には立てない(見えない壁)
        int[] foot = BanditFortLayout.roofStairFoot();
        T.check(WorldShape.open(foot[0], foot[1], foot[2]), "外階段の下に立てない");
        T.check(Paths.walk(start, foot[0], foot[2], 0) >= 0, "門から外階段の下へ行けない");
        for (int i = 0; i < 6; i++) for (int j = 0; j < 3; j++) {
            int k = i * 3 + j;
            if (k == 4 || k == 13) continue;
            int rx = CX + new int[] {-24, -15, -6, 5, 14, 23}[i], rz = CZ + new int[] {5, 14, 22}[j], ry = f + BanditFortLayout.roofHeight(k) + 1;
            T.check(WorldShape.open(rx, ry, rz), "屋根に立てない: " + k);
            T.check(Paths.walk(new BlockPos(foot[0], foot[1], foot[2]), rx, rz, 0) >= 0, "外階段から屋根 " + k + " へ歩いて行けない");
        }
        T.check(WorldShape.blockAt(CX + BanditFortLayout.WALL_U, f + BanditFortLayout.WALL_H + 2, CZ + 10).is(Blocks.BARRIER), "城壁の上の見えない壁が無い");
        T.check(WorldShape.blockAt(CX + 10, f + 8, CZ).is(Blocks.BARRIER), "内壁の上の見えない壁が無い");
        T.check(WorldShape.open(CX - 19, f + 1, CZ + 6) && WorldShape.open(CX - 16, f + 1, CZ + 11), "橋と外階段の下の路地を歩けない");
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル、主は盗賊の首領、一覧に入っている、中の判定。 */
    @GameTest(template = "empty")
    public static void banditFortStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.banditFort();
        T.check(def.stages().size() == 3 && def.rewardLevel() == 26, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = BanditFortLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 24 && grp.level() <= 26, grp.mob() + " のレベル");
        }
        T.check(def.stages().get(2).waves().get(0).get(0).mob().equals(Mmmo.id("bandit_lord")), "主が盗賊の首領でない");
        T.check(Dungeons.byId(BanditFortLayout.ID) == Dungeons.BANDIT_FORT && Dungeons.ALL.contains(Dungeons.BANDIT_FORT), "ダンジョンの一覧");
        int f = BanditFortLayout.floorY();
        T.check(BanditFortLayout.inside(CX, f + 1, CZ - 36) && BanditFortLayout.inside(CX, f + 1, CZ + 10) && !BanditFortLayout.inside(CX, f + 1, CZ + 36), "中の判定");
        helper.succeed();
    }

    /** 首領: 技 10 種 + 咆哮、全部の時刻が表にある。体力が半分を切ると第二形態で速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void lordPhaseChange(GameTestHelper helper) {
        BanditLord q = helper.spawnWithNoFreeWill(ModEntityTypes.BANDIT_LORD.get(), 4.5F, 2F, 4.5F);
        q.setMobLevel(26);
        q.applyStats(true);
        T.check(q.moveGoal().moves().size() == 11, "技の数: " + q.moveGoal().moves().size());
        for (Move m : q.moveGoal().moves()) T.check(MoveTimings.of(BanditLord.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        double base = q.getAttributeValue(Attributes.MOVEMENT_SPEED);
        q.setHealth(q.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(q.phase() == 2, "半分を切っても第二形態にならない");
            T.near(q.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + BanditLord.PHASE2), 1e-6, "第二形態の速さ");
            q.discard();
            helper.succeed();
        });
    }

    /** 弱点: 背 1.2 倍、第二形態は前 1.3 倍・背 1.4 倍、崩れの間 2.0 倍(崩れの倍率に乗る)。 */
    @GameTest(template = "empty")
    public static void lordWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "bandit_lord");
        BanditLord q = helper.spawnWithNoFreeWill(ModEntityTypes.BANDIT_LORD.get(), 4.5F, 2F, 4.5F);
        q.setMobLevel(60);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, q.yBodyRot);
        p.moveTo(q.getX() + fw.x * 4, q.getY(), q.getZ() + fw.z * 4);
        T.near(loss(q, src, 4F), 4F, 1e-3, "正面");
        p.moveTo(q.getX() - fw.x * 4, q.getY(), q.getZ() - fw.z * 4);
        T.near(loss(q, src, 4F), 4F * BanditLord.BACK_MULT, 1e-3, "背中");
        q.enterPhase2();
        T.near(loss(q, src, 4F), 4F * BanditLord.P2_BACK_MULT, 4e-3, "第二形態の背中");   // 1e-3 → 4e-3: ボスの体力 1.5 倍(2026-12-17)で体力の float の刻みが粗くなった
        p.moveTo(q.getX() + fw.x * 4, q.getY(), q.getZ() + fw.z * 4);
        T.near(loss(q, src, 4F), 4F * BanditLord.P2_FRONT_MULT, 1e-3, "第二形態の正面");
        q.breakStance(null);
        T.near(loss(q, src, 4F), 4F * (BanditLord.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
        q.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 背後へ消える: 相手の後ろへ跳んで当てる。手下を呼ぶ: 盗賊が 2 人(呼ばれた印・レベル −3)。 */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void lordVanishAndCall(GameTestHelper helper) {
        BanditLord q = helper.spawn(ModEntityTypes.BANDIT_LORD.get(), 4.5F, 2F, 2.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 10.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
        foe.setHealth(5000);
        q.setMobLevel(26);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(foe);
            T.check(q.moveGoal().force("vanish"), "背後へ消える技が無い");
        });
        boolean[] stage = {false};
        helper.succeedWhen(() -> {
            if (!stage[0]) {
                if (foe.getHealth() >= 5000) throw new GameTestAssertException("まだ背後から当たらない");
                T.check(q.distanceTo(foe) < 6, "相手のそばへ跳んでいない: " + q.distanceTo(foe));
                stage[0] = true;
                q.moveGoal().force("call");
                throw new GameTestAssertException("手下を待つ");
            }
            var kids = helper.getLevel().getEntitiesOfClass(Bandit.class, new AABB(q.blockPosition()).inflate(16), b -> b.summoned());
            if (kids.size() < BanditLord.CALL) throw new GameTestAssertException("まだ手下が出ない");
            for (Bandit b : kids) {
                T.check(b.mobLevel() == 26 - BanditLord.CALL_LEVEL_DROP, "手下のレベル");
                b.discard();
            }
            q.discard();
        });
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = BanditFortLayout.floorY(), g = BanditFortLayout.ground();
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 8, 62, g - 3, f + 22, false, 4), "png", new File(dir, "fort_iso_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 8, 62, g - 3, f + 22, true, 4), "png", new File(dir, "fort_iso_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 8, 62, f - 1, f + 4, false, 4), "png", new File(dir, "fort_low.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ + 15, 29, f, f + 12, false, 9), "png", new File(dir, "fort_roofs.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("砦の絵を書けない: {}", e.toString());
        }
    }
}
