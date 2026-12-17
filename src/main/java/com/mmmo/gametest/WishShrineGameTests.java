package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.UrnGuard;
import com.mmmo.mob.kinds.VesselColossus;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Dungeons;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WishShrineLayout;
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

/** カルムのダンジョン 1 つ目「願いの大祭殿」: 置き場所・セルカから門・階段井戸を下りて全部の部屋へ歩ける・形、進行の定義。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WishShrineGameTests {

    private static final int CX = WishShrineLayout.CX, CZ = WishShrineLayout.CZ;

    /**
     * カルムの中で、狩場と他の拠点から離れている。セルカの転移地点から掘り場の門の前へ、門から前庭・階段井戸を下りて底へ、底から全部の部屋へ歩いて行ける。
     * 輪の床の高さ、折り返しの階段、多柱室の柱と光の穴の鉄格子、主の間の井戸の紋、宝の間の金の床がある。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void wishShrineIsBuilt(GameTestHelper helper) {
        render();
        int f = WishShrineLayout.FLOOR;
        for (int[] p : new int[][] {{CX, CZ}, {CX, CZ - 140}, {CX - 30, CZ}, {CX + 30, CZ}})
            T.check(Continent.regionAt(p[0], p[1]) == Continent.Region.CALM, "カルムの外: " + p[0] + "," + p[1]);
        for (WorldLayout.Site s : WorldLayout.SITES)
            if (!s.id().equals("selka")) T.check(s.dist(CX, CZ - 60) > s.radius() + 100, "拠点 " + s.id() + " に近い");
        for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(CX - z.x(), CZ - z.z()) > z.radius() + 40, "狩場 " + z.id() + " に近い");
        // 歩いて行ける(セルカ → 門の前 → 前庭 → 井戸の底 → 部屋)
        int[] en = WishShrineLayout.entrance();
        TravelPoints.Point selka = null;
        for (TravelPoints.Point tp : TravelPoints.PLAZAS) if (tp.id().equals("selka")) selka = tp;
        T.check(selka != null, "セルカの転移地点が無い");
        T.check(WorldShape.open(en[0], en[1], en[2]), "門の前に立てない");
        T.check(Paths.walk(new BlockPos(selka.x(), selka.y(), selka.z() + 1), en[0], en[2], 0) >= 0, "セルカから門の前へ歩いて行けない");
        BlockPos start = new BlockPos(en[0], en[1], en[2]);
        T.check(Paths.walk(start, CX, CZ + 35, 0) >= 0, "門を抜けて前庭へ行けない");
        T.check(WorldShape.open(CX, f + 1, CZ + 5), "井戸の底に立てない");
        T.check(Paths.walk(start, CX, CZ + 5, 0) >= 0, "階段井戸を下りて底へ行けない");
        // アスレ(沈む砂の柱。2026-11-28)の先の部屋は、アスレの出口の段から歩いて行ける
        int[][] rooms = {{CX, CZ - 30}, {CX, CZ + WishShrineLayout.GALLERY_V}, {CX, CZ + WishShrineLayout.BOSS_V + 5}, {CX, CZ + WishShrineLayout.REWARD_V}};
        BlockPos pkOut = new BlockPos(CX, f + 1, CZ + WishShrineLayout.PK_V - WishShrineLayout.PK_HD);
        T.check(Paths.walk(start, CX, WishShrineLayout.parkourStart().getZ(), 0) >= 0, "門からアスレの入口へ歩いて行けない");
        for (int[] p : rooms) {
            T.check(WorldShape.open(p[0], f + 1, p[1]), "部屋の床に立てない: " + (p[0] - CX) + "," + (p[1] - CZ));
            T.check(Paths.walk(p[1] < CZ + WishShrineLayout.PK_V ? pkOut : start, p[0], p[1], 0) >= 0, "門から " + (p[0] - CX) + "," + (p[1] - CZ) + " へ歩いて行けない");
        }
        // 形
        for (int t = 0; t <= WishShrineLayout.TIERS; t++) {
            int c = t == WishShrineLayout.TIERS ? 5 : WishShrineLayout.RIM - WishShrineLayout.RING * t - 1;
            int y = WishShrineLayout.tierFloor(t);
            T.check(WorldShape.solid(WorldShape.blockAt(CX - 1, y, CZ - c)) && WorldShape.open(CX - 1, y + 1, CZ - c), "輪 " + t + " の床が " + y + " に無い");
        }
        T.check(WishShrineLayout.flight(WishShrineLayout.RIM - 4, -2) == WishShrineLayout.tierFloor(0) - 1, "輪 0 から下りる階段の上の段");
        T.check(WishShrineLayout.flight(WishShrineLayout.RIM - 4, 2) == WishShrineLayout.tierFloor(1), "輪 0 から下りる階段の下の段");
        T.check(WorldShape.blockAt(CX - 12, f + 5, CZ - 21).is(Blocks.QUARTZ_PILLAR), "多柱室の柱が無い");
        int[] sh = WishShrineLayout.SHAFTS[0];
        T.check(WorldShape.blockAt(CX + sh[0], WorldShape.height(CX + sh[0], CZ + sh[1]), CZ + sh[1]).is(Blocks.IRON_BARS)
                || WorldShape.blockAt(CX + sh[0], WishShrineLayout.TOP, CZ + sh[1]).is(Blocks.IRON_BARS), "光の穴の上に鉄格子が無い");
        T.check(WorldShape.blockAt(CX, f, CZ + WishShrineLayout.BOSS_V).is(Blocks.POLISHED_BLACKSTONE), "主の間の井戸の紋が無い");
        T.check(WorldShape.blockAt(CX, f, CZ + WishShrineLayout.REWARD_V).is(Blocks.GOLD_BLOCK), "宝の間の金の床が無い");
        T.check(!WorldShape.blockAt(CX, f + 22, CZ + WishShrineLayout.BOSS_V).isAir(), "主の間に天井が無い");
        // 地下の部屋の上と周りに水が無い(天井が抜けても水が入らない)
        for (DungeonLayout.Room r : WishShrineLayout.PLAN.rooms()) {
            if (r.kind() == DungeonLayout.Kind.ENTRY) continue;
            for (int dx = -r.hw() - 3; dx <= r.hw() + 3; dx += 2) for (int dz = -r.hd() - 3; dz <= r.hd() + 3; dz += 2)
                for (int y = f - 1; y <= f + 26; y++)
                    if (r.kind() != DungeonLayout.Kind.BOSS || Math.hypot(dx, dz) <= r.hw() + 3)
                    T.check(!WorldShape.blockAt(r.x() + dx, y, r.z() + dz).is(Blocks.WATER), r.id() + " の近くに水: " + dx + "," + y + "," + dz);
        }
        helper.succeed();
    }

    /** 進行の定義: 段の部屋と通路が間取りにある、レベル、主は願いの大器の巨像、一覧に入っている、中の判定。 */
    @GameTest(template = "empty")
    public static void wishShrineStagesMatchPlan(GameTestHelper helper) {
        DungeonDef def = DungeonDef.wishShrine();
        T.check(def.stages().size() == 3 && def.rewardLevel() == 30, "段の数と報酬のレベル");
        DungeonLayout.Plan plan = WishShrineLayout.PLAN;
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            T.check(plan.room(st.room()) != null && plan.corridor(st.enter()) != null && plan.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            if (i > 0) T.check(st.enter().equals(def.stages().get(i - 1).exit()), "段のつながり: " + st.room());
            for (var wave : st.waves()) for (DungeonDef.Group grp : wave) T.check(grp.level() >= 28 && grp.level() <= 30, grp.mob() + " のレベル");
        }
        T.check(def.stages().get(2).waves().get(0).get(0).mob().equals(Mmmo.id("gold_lion")), "主が金の獅子でない");   // 2026-11-22: 巨像はレイドのボス
        T.check(Dungeons.byId(WishShrineLayout.ID) == Dungeons.WISH_SHRINE && Dungeons.ALL.contains(Dungeons.WISH_SHRINE), "ダンジョンの一覧");
        T.check(WishShrineLayout.inside(CX, WishShrineLayout.FLOOR + 1, CZ + WishShrineLayout.BOSS_V) && WishShrineLayout.inside(CX, 50, CZ)
                && !WishShrineLayout.inside(CX, WishShrineLayout.COURT_FLOOR + 1, CZ + 35), "中の判定");
        helper.succeed();
    }

    /** 巨像: 技 10 種 + 咆哮、全部の時刻が表にある。体力が半分を切ると第二形態で速くなり、王の言葉が進む。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void colossusPhaseChange(GameTestHelper helper) {
        VesselColossus q = helper.spawnWithNoFreeWill(ModEntityTypes.VESSEL_COLOSSUS.get(), 6.5F, 2F, 6.5F);
        q.setMobLevel(30);
        q.applyStats(true);
        T.check(q.moveGoal().moves().size() == 11, "技の数: " + q.moveGoal().moves().size());
        for (Move m : q.moveGoal().moves()) T.check(MoveTimings.of(VesselColossus.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        double base = q.getAttributeValue(Attributes.MOVEMENT_SPEED);
        T.check(q.nextLine() == 1, "最初の王の言葉");
        q.setHealth(q.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(q.phase() == 2, "半分を切っても第二形態にならない");
            T.near(q.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + VesselColossus.PHASE2), 1e-6, "第二形態の速さ");
            q.speak();
            T.check(q.nextLine() == 2 || q.nextLine() == 3, "王の言葉が進まない: " + q.nextLine());
            q.discard();
            helper.succeed();
        });
    }

    /** 弱点: 背 1.2 倍、第二形態は背 1.5 倍・前 1.2 倍、崩れの間 2.0 倍(崩れの倍率に乗る)。 */
    @GameTest(template = "empty")
    public static void colossusWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "vessel_colossus");
        VesselColossus q = helper.spawnWithNoFreeWill(ModEntityTypes.VESSEL_COLOSSUS.get(), 6.5F, 2F, 6.5F);
        q.setMobLevel(60);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        Vec3 fw = Vec3.directionFromRotation(0F, q.yBodyRot);
        p.moveTo(q.getX() + fw.x * 6, q.getY(), q.getZ() + fw.z * 6);
        T.near(loss(q, src, 4F), 4F, 1e-3, "正面");
        p.moveTo(q.getX() - fw.x * 6, q.getY(), q.getZ() - fw.z * 6);
        T.near(loss(q, src, 4F), 4F * VesselColossus.BACK_MULT, 1e-3, "背中");
        q.enterPhase2();
        T.near(loss(q, src, 4F), 4F * VesselColossus.P2_BACK_MULT, 1e-3, "第二形態の背中");
        p.moveTo(q.getX() + fw.x * 6, q.getY(), q.getZ() + fw.z * 6);
        T.near(loss(q, src, 4F), 4F * VesselColossus.P2_FRONT_MULT, 1e-3, "第二形態の正面");
        q.breakStance(null);
        T.near(loss(q, src, 4F), 4F * (VesselColossus.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "崩れ");
        q.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 器の光: 相手の足元に落ちて燃やす。番人を呼ぶ: 器の番人が 2 体(呼ばれた印・レベル −3)。 */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void colossusCallAndBeam(GameTestHelper helper) {
        VesselColossus q = helper.spawn(ModEntityTypes.VESSEL_COLOSSUS.get(), 6.5F, 2F, 3.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 6.5F, 2F, 12.5F);
        foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
        foe.setHealth(5000);
        q.setMobLevel(30);
        helper.runAfterDelay(2, () -> {
            q.forceTarget(foe);
            T.check(q.moveGoal().force("beam"), "器の光が無い");
        });
        boolean[] stage = {false};
        helper.succeedWhen(() -> {
            if (!stage[0]) {
                if (!foe.hasEffect(ModEffects.BURN)) throw new GameTestAssertException("まだ器の光が当たらない(技: " + (q.moveGoal().current() == null ? "-" : q.moveGoal().current().id)
                        + " 相手 " + q.getTarget() + " 動ける " + q.canAct() + " 距離 " + q.distanceTo(foe) + " 範囲 " + q.areas().size() + " 体力 " + foe.getHealth() + ")");
                stage[0] = true;
                q.moveGoal().force("call");
                throw new GameTestAssertException("番人を待つ");
            }
            var kids = helper.getLevel().getEntitiesOfClass(UrnGuard.class, new AABB(q.blockPosition()).inflate(16), b -> b.summoned());
            if (kids.size() < VesselColossus.CALL) throw new GameTestAssertException("まだ番人が出ない");
            for (UrnGuard b : kids) {
                T.check(b.mobLevel() == 30 - VesselColossus.CALL_LEVEL_DROP, "番人のレベル");
                b.discard();
            }
            q.discard();
        });
    }

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            int f = WishShrineLayout.FLOOR;
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 34, f - 3, WishShrineLayout.TOP + 9, false, 5), "png", new File(dir, "shrine_well_se.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ, 34, f - 3, WishShrineLayout.TOP + 9, true, 5), "png", new File(dir, "shrine_well_sw.png"));
            ImageIO.write(SilvaraGameTests.iso(CX, CZ - 75, 72, f - 1, f + 6, false, 4), "png", new File(dir, "shrine_low.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("大祭殿の絵を書けない: {}", e.toString());
        }
    }
}
