package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.BossStyle;
import com.mmmo.mob.ai.BossTraits;
import com.mmmo.mob.ai.BossTraits.Trait;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.TelegraphPayload;
import com.mmmo.mob.fx.Telegraphs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボスの型の持ち味(2026-11-30。mob/ai/BossTraits)。今の組の並びを変えないよう別の組で走らせる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossTraitGameTests {

    private static <M extends MmmoMob> M boss(GameTestHelper helper, EntityType<M> type) {
        M m = helper.spawn(type, 8.5F, 2F, 8.5F);
        m.setNoAi(true);
        m.setYRot(0F);
        m.yBodyRot = 0F;
        return m;
    }

    /** 試験の的(宙に浮かせる。場は 14 マス四方で、ボスは 8.5 に居るので、的は - の向きへ置く: + へ置くと場の縁の壁に埋まる)。 */
    private static IronGolem golem(GameTestHelper helper, Vec3 at) {
        IronGolem g = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 1.5F, 2F, 1.5F);
        g.setNoGravity(true);
        g.moveTo(at.x, at.y, at.z);
        return g;
    }

    private static boolean hurt(IronGolem g) {
        return g.getHealth() < g.getMaxHealth();
    }

    /** 全部の型に持ち味がある。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "boss_trait")
    public static void bossTraitsCoverEveryStyle(GameTestHelper helper) {
        for (ResourceLocation id : BossStyle.LOADER.all().keySet())
            T.check(BossTraits.of(BossStyle.LOADER.get(id).style()) != null, id + ": 型に持ち味が無い " + BossStyle.LOADER.get(id).style());
        helper.succeed();
    }

    /** 重撃の余震: 技の範囲の外の輪に、遅れて当たる。内側には当たらない。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "boss_trait")
    public static void heavyAftershockHitsOutside(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.GOBLIN_CHIEF.get());
        IronGolem[] g = new IronGolem[2];
        helper.runAfterDelay(2, () -> {
            double s = m.sizeScale() * m.areaScale();
            BossTraits.remember(m, Area.circle(m.position(), 2.5), false);
            g[0] = golem(helper, m.position().add(0.8 * s, 0, 0));
            g[1] = golem(helper, m.position().add((2.5 + BossTraits.AFTER_WIDTH / 2) * s, 0, 0));
            BossTraits.run(m, Trait.AFTERSHOCK, g[1]);
        });
        helper.runAfterDelay(2 + BossTraits.AFTER_DELAY - 3, () -> T.check(!hurt(g[1]), "余震が早い"));
        helper.runAfterDelay(2 + BossTraits.AFTER_DELAY + 3, () -> {
            T.check(hurt(g[1]), "外の輪に当たらない");
            T.check(!hurt(g[0]), "内側に当たった " + g[0].getLastDamageSource() + " " + g[0].getHealth());
            helper.succeed();
        });
    }

    /** 術の残響: 同じ範囲が遅れてもう一度。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "boss_trait")
    public static void casterEchoRepeatsArea(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.WALKING_ANCIENT.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            Vec3 c = m.position().add(3 * m.sizeScale(), 0, 0);
            BossTraits.remember(m, Area.circle(c, 1.5), false);
            g[0] = golem(helper, c);
            BossTraits.run(m, Trait.ECHO, g[0]);
        });
        helper.runAfterDelay(2 + BossTraits.ECHO_DELAY - 3, () -> T.check(!hurt(g[0]), "残響が早い " + g[0].getLastDamageSource() + " " + g[0].getHealth()));
        helper.runAfterDelay(2 + BossTraits.ECHO_DELAY + 3, () -> {
            T.check(hurt(g[0]), "残響が当たらない");
            helper.succeed();
        });
    }

    /** 突進の勢い: 段ごとに構えが縮み、上限の技は後隙が伸びる。試験の force と崩しで消える。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "boss_trait")
    public static void chargerMomentumSpeedsThenTires(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.HORNED_BOAR_LORD.get());
        helper.runAfterDelay(2, () -> {
            m.setStyleOn(true);
            Move mv = null;
            for (Move x : m.moveGoal().moves()) {
                int w = x.baseTiming(m).windup();
                if (w >= 10 && w <= BossTraits.MAX_WINDUP) {
                    mv = x;
                    break;
                }
            }
            T.check(mv != null, "構えのある技が無い");
            BossTraits.beforeStart(m, mv, false);
            MoveTiming base = mv.timing(m);
            m.traits.setMomentum(2);
            BossTraits.beforeStart(m, mv, false);
            T.check(Math.abs(m.traits.windupMul() - (1F - 2 * BossTraits.MOM_STEP)) < 1e-4, "勢いで構えが縮まない");
            T.check(mv.timing(m).windup() < base.windup(), "構えが短くならない");
            m.traits.setMomentum(BossTraits.MOM_MAX);
            BossTraits.beforeStart(m, mv, false);
            T.check(mv.timing(m).recover() == base.recover() + BossTraits.EXHAUST, "息切れの後隙が無い: " + mv.timing(m).recover());
            BossTraits.beforeStart(m, mv, true);
            T.check(m.traits.windupMul() == 1F && m.traits.recoverAdd() == 0, "試験の force に勢いが入った");
            BossTraits.onEnd(m, mv, null, true);
            T.check(m.traits.momentum() == 0, "崩されても勢いが残る");
            helper.succeed();
        });
    }

    /** 狩人の飛びかかり: 相手の足元に短い予兆で当たる。その間は次の技を選ばない。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_trait")
    public static void hunterPounceStrikesTarget(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.BANDIT_LORD.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            g[0] = golem(helper, m.position().add(0, 0, -5));
            BossTraits.run(m, Trait.POUNCE, g[0]);
            T.check(BossTraits.busy(m), "飛びかかりの間に次の技を選ぶ");
        });
        helper.runAfterDelay(2 + BossTraits.POUNCE_T - 3, () -> T.check(!hurt(g[0]), "飛びかかりが早い " + g[0].getLastDamageSource() + " " + g[0].getHealth()));
        helper.runAfterDelay(2 + BossTraits.POUNCE_T + 3, () -> {
            T.check(hurt(g[0]), "飛びかかりが当たらない");
            helper.succeed();
        });
    }

    /** 空中の降り注ぐ: 最初の円は相手の足元。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "boss_trait")
    public static void aerialRainFallsOnTarget(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.BRONZE_VULTURE.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            m.setNoGravity(true);
            g[0] = golem(helper, m.position().add(0, 0, -5));
            BossTraits.run(m, Trait.RAIN, g[0]);
        });
        helper.runAfterDelay(2 + BossTraits.RAIN_FIRST - 3, () -> T.check(!hurt(g[0]), "降るのが早い " + g[0].getLastDamageSource() + " " + g[0].getHealth()));
        helper.runAfterDelay(2 + BossTraits.RAIN_FIRST + 3, () -> {
            T.check(hurt(g[0]), "降って当たらない");
            helper.succeed();
        });
    }

    /** 地中の地走り: 相手へ向けた帯が遅れて裂ける。 */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "boss_trait")
    public static void burrowerLineReachesTarget(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.CRYSTAL_MOLE.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            g[0] = golem(helper, m.position().add(-6, 0, 0));
            BossTraits.run(m, Trait.BURROW, g[0]);
        });
        helper.runAfterDelay(2 + BossTraits.BURROW_DELAY - 3, () -> T.check(!hurt(g[0]), "地走りが早い " + g[0].getLastDamageSource() + " " + g[0].getHealth()));
        helper.runAfterDelay(2 + BossTraits.BURROW_DELAY + 3, () -> {
            T.check(hurt(g[0]), "地走りが届かない");
            helper.succeed();
        });
    }

    /** 搦め手の置き罠: 足元に足が鈍る場(傷は無い)。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_trait")
    public static void trickerSnareSlows(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.CANOPY_WEAVER.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            g[0] = golem(helper, m.position().add(0, 0, -5));
            BossTraits.run(m, Trait.SNARE, g[0]);
        });
        helper.runAfterDelay(2 + BossTraits.SNARE_DELAY + 3, () -> {
            T.check(g[0].hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "足が鈍らない");
            T.check(!hurt(g[0]), "置き罠で傷を負った " + g[0].getLastDamageSource() + " " + g[0].getHealth());
            helper.succeed();
        });
    }

    /** 守りの正面の守り: 正面の傷は減り、背中の傷は増える。型の性質が入っていない時(試験の force)は変わらない。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "boss_trait")
    public static void guardianFrontGuard(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.BELL_HERMIT.get());
        helper.runAfterDelay(2, () -> {
            IronGolem g = golem(helper, m.position().add(0, 0, 3));
            var src = m.damageSources().mobAttack(g);
            m.setStyleOn(false);
            T.check(BossTraits.hurtMult(m, src) == 1F, "型の性質が無いのに守る");
            m.setStyleOn(true);
            T.check(BossTraits.hurtMult(m, src) == BossTraits.GUARD_FRONT, "正面の傷が減らない");
            g.moveTo(m.getX(), m.getY(), m.getZ() - 3);
            T.check(BossTraits.hurtMult(m, src) == BossTraits.GUARD_BACK, "背中の傷が増えない");
            helper.succeed();
        });
    }

    /** 行進の地響きの列: 前の揺れが順に進む。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_trait")
    public static void marcherTrampleGoesForward(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.ENDLESS_PROCESSION.get());
        IronGolem[] g = new IronGolem[1];
        helper.runAfterDelay(2, () -> {
            m.setYRot(180F);   // 前 = -z(場の中へ)
            g[0] = golem(helper, m.position().add(0, 0, -BossTraits.TRAMPLE_AT[0] * m.sizeScale()));
            BossTraits.run(m, Trait.TRAMPLE, g[0]);
        });
        helper.runAfterDelay(2 + BossTraits.TRAMPLE_FIRST - 3, () -> T.check(!hurt(g[0]), "揺れが早い " + g[0].getLastDamageSource() + " " + g[0].getHealth()));
        helper.runAfterDelay(2 + BossTraits.TRAMPLE_FIRST + 3, () -> {
            T.check(hurt(g[0]), "前の揺れが当たらない");
            helper.succeed();
        });
    }

    /** 跳ね回りの跳ね: 相手の横に着地の予兆。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "boss_trait")
    public static void bouncerHopsBeside(GameTestHelper helper) {
        MmmoMob m = boss(helper, ModEntityTypes.MEADOW_SLIME_LORD.get());
        helper.runAfterDelay(2, () -> {
            IronGolem g = golem(helper, m.position().add(0, 0, -5));
            BossTraits.run(m, Trait.BOUNCE, g);
            T.check(BossTraits.busy(m), "跳ねの間に次の技を選ぶ");
            TelegraphPayload p = Telegraphs.lastOf(m.getId());
            T.check(p != null && p.area().shape() == Area.Shape.CIRCLE, "着地の予兆が無い");
            double d = Math.hypot(p.area().x() - g.getX(), p.area().z() - g.getZ());
            T.check(Math.abs(d - BossTraits.BOUNCE_SIDE * m.sizeScale()) < 0.2, "着地が相手の横でない: " + d);
            helper.succeed();
        });
    }
}
