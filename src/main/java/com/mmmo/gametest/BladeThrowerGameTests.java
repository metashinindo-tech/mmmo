package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.BladeMarker;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.ThrownBlades;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 投刃士の作り直し(依頼者の指示 2026-11-27): 通常攻撃の刃・入れ替え・全回収・霧切。範囲の技が隣の試験の敵に当たらないよう、まとまりを分ける。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BladeThrowerGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        ThrownBlades.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.ASSASSIN);
        Progression.setLevel(p, 30);
        T.check(Progression.setJob(p, "blade_thrower", true) == JobDef.Problem.NONE, "投刃士に就けない");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DAGGER.get()));
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    private static com.mmmo.mob.kinds.Goblin goblin(GameTestHelper helper, double x, double z) {
        var g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), (float) x, 2F, (float) z);
        g.setMobLevel(30);
        g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(5000);
        g.setHealth(g.getMaxHealth());
        return g;
    }

    private static int markers(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(BladeMarker.class, new AABB(helper.absolutePos(new net.minecraft.core.BlockPos(0, 0, 0))).inflate(24)).size();
    }

    /** 通常攻撃は投げの型(短剣を持った投刃士だけ)。投げた刃は敵に刺さる。 */
    @GameTest(template = "empty", batch = "blade1127", timeoutTicks = 60)
    public static void normalAttackThrowsAndSticks(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_throw");
        T.check(WeaponTypes.throwing(p), "短剣を持った投刃士が投げの型にならない");
        // 投げる音と刺さる音(依頼者が選んだ 5 番と 2 番: 2026-12-10)
        T.check(com.mmmo.combat.hit.HitSounds.bladeHit(p, com.mmmo.skill.ThrownBlades.COLOR) == com.mmmo.core.registry.ModSounds.BLADE_HIT.get()
                && com.mmmo.combat.hit.HitSounds.bladeHit(p, com.mmmo.combat.hit.Crit.COLOR) == com.mmmo.core.registry.ModSounds.BLADE_HIT.get()
                && com.mmmo.combat.hit.HitSounds.bladeHit(p, 0x123456) == null, "投げた刃の刺さる音");
        var g = goblin(helper, 2.5, 7.5);
        float h0 = g.getHealth();
        MagicBolt bolt = MagicBolt.shoot(p, HitGrade.LIGHT, 1F);
        T.check(bolt != null, "刃が出ない");
        ThrownBlades.onThrow(p, bolt);
        helper.runAfterDelay(15, () -> {
            T.check(g.getHealth() < h0, "刃が当たらない");
            T.check(ThrownBlades.stuck(p) == 1, "刃が刺さらない: " + ThrownBlades.stuck(p));
            ThrownBlades.clear(p);
            helper.succeed();
        });
    }

    /** 地面に落ちた刃は残り、出しておけるのは 2 本(3 本目で古い刃が消える)。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void groundBladesLimitTwo(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_ground");
        int before = markers(helper);
        for (int i = 0; i < 3; i++) ThrownBlades.landAt(p, helper.absoluteVec(new Vec3(1.5 + i, 2, 6.5)));
        T.check(ThrownBlades.count(p) == ThrownBlades.MAX, "刃の数: " + ThrownBlades.count(p));
        T.check(markers(helper) - before == ThrownBlades.MAX, "落ちた刃の見た目の数: " + (markers(helper) - before));
        ThrownBlades.clear(p);
        T.check(markers(helper) == before, "消した刃の見た目が残る");
        helper.succeed();
    }

    /** 刃が無いと入れ替え・爆ぜ刃は使えない。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void swapNeedsBlade(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_none");
        T.check(ThrownBlades.check(p, SkillDefs.of("blade_swap")) == SkillRunner.Result.NO_TARGET, "刃が無いのに入れ替えが使える");
        T.check(ThrownBlades.check(p, SkillDefs.of("blade_burst")) == SkillRunner.Result.NO_TARGET, "刃が無いのに爆ぜ刃が使える");
        ThrownBlades.landAt(p, helper.absoluteVec(new Vec3(2.5, 2, 6.5)));
        T.check(ThrownBlades.check(p, SkillDefs.of("blade_swap")) == null, "刃があるのに入れ替えが使えない");
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 刃 1 本(刺さった敵): 自分と敵が入れ替わる。刃は敵に刺さったまま。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void swapSelfAndFoe(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_self_foe");
        var g = goblin(helper, 2.5, 8.5);
        ThrownBlades.stick(p, g);
        Vec3 me = p.position(), foe = g.position();
        T.check(SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT) == 1, "入れ替えが出ない");
        T.check(p.position().distanceTo(foe) < 0.1 && g.position().distanceTo(me) < 0.1, "入れ替わらない: " + p.position() + " / " + g.position());
        T.check(ThrownBlades.stuck(p) == 1, "刃が抜けた");
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 刃 1 本(落ちた刃): 自分が刃の所へ、刃は自分の居た所へ。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void swapSelfAndGround(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_self_ground");
        Vec3 spot = helper.absoluteVec(new Vec3(2.5, 2, 9.5));
        ThrownBlades.landAt(p, spot);
        Vec3 me = p.position();
        SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT);
        T.check(p.position().distanceTo(spot) < 0.1, "刃の所へ移らない: " + p.position());
        // もう一度使うと元の所へ戻る(刃が自分の居た所へ移っている)
        SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT);
        T.check(p.position().distanceTo(me) < 0.1, "刃が元の所へ移っていない: " + p.position());
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 刃 2 本(敵と敵): 2 体の居場所が入れ替わる。自分は動かない。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void swapTwoFoes(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_two_foes");
        var a = goblin(helper, 0.5, 7.5);
        var b = goblin(helper, 4.5, 10.5);
        ThrownBlades.stick(p, a);
        ThrownBlades.stick(p, b);
        Vec3 pa = a.position(), pb = b.position(), me = p.position();
        T.check(SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT) == 2, "入れ替えが出ない");
        T.check(a.position().distanceTo(pb) < 0.1 && b.position().distanceTo(pa) < 0.1, "敵同士が入れ替わらない");
        T.check(p.position().distanceTo(me) < 0.1, "自分が動いた");
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 刃 2 本(敵と落ちた刃): 敵が落ちた刃の所へ、落ちた刃は敵の居た所へ。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void swapFoeAndGround(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_foe_ground");
        var g = goblin(helper, 2.5, 7.5);
        Vec3 spot = helper.absoluteVec(new Vec3(0.5, 2, 11.5));
        ThrownBlades.stick(p, g);
        ThrownBlades.landAt(p, spot);
        Vec3 foe = g.position();
        SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT);
        T.check(g.position().distanceTo(spot) < 0.1, "敵が落ちた刃の所へ移らない: " + g.position());
        // 刃を 1 本にすると、自分と落ちた刃(敵の居た所)が入れ替わる
        ThrownBlades.clear(p);
        ThrownBlades.landAt(p, foe);
        SkillEffects.apply(p, SkillDefs.of("blade_swap"), HitGrade.LIGHT);
        T.check(p.position().distanceTo(foe) < 0.1, "落ちた刃の所へ移らない");
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 刺さった敵が倒れると、刃はその場に落ちる。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void bladeDropsWhenFoeDies(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_drop");
        var g = goblin(helper, 2.5, 7.5);
        ThrownBlades.stick(p, g);
        g.discard();
        ThrownBlades.check(p, SkillDefs.of("blade_swap"));   // 刃を確かめ直す
        T.check(ThrownBlades.stuck(p) == 0 && ThrownBlades.count(p) == 1, "刃が落ちない: " + ThrownBlades.stuck(p) + " / " + ThrownBlades.count(p));
        ThrownBlades.clear(p);
        helper.succeed();
    }

    /** 爆ぜ刃(2026-11-28。全回収と置き換え): 刃の所が爆ぜて周りの敵を打ち、刺さっていた敵はもっと打つ。刃は全部無くなる。 */
    @GameTest(template = "empty", batch = "blade1127")
    public static void burstHitsAroundAndStuck(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_burst");
        T.check(com.mmmo.playerclass.JobDefs.of("blade_thrower").skills().equals(java.util.List.of("blade_swap", "blade_burst", "blade_walk")), "投刃士のスキル: " + com.mmmo.playerclass.JobDefs.of("blade_thrower").skills());
        var stuck = goblin(helper, 2.5, 11.5);
        var near = goblin(helper, 6.5, 6.5);
        var far = goblin(helper, 12.5, 2.5);
        ThrownBlades.stick(p, stuck);
        ThrownBlades.landAt(p, helper.absoluteVec(new Vec3(5.5, 2, 6.5)));
        float hs = stuck.getHealth(), hn = near.getHealth(), hf = far.getHealth();
        T.check(SkillEffects.apply(p, SkillDefs.of("blade_burst"), HitGrade.HEAVY) >= 2, "爆ぜ刃が出ない");
        float ds = hs - stuck.getHealth(), dn = hn - near.getHealth();
        T.check(dn > 0, "落ちた刃の周りの敵に当たらない");
        T.check(ds > dn, "刺さっていた敵の追い打ちが無い: " + ds + " / " + dn);
        T.check(far.getHealth() == hf, "離れた敵に当たった");
        T.check(ThrownBlades.count(p) == 0, "刃が残る");
        helper.succeed();
    }

    /** 刃渡り(2026-11-28): 見ている向きに一番近い刃へ跳ぶ。刺さっていればその敵を斬る。刃は手元へ戻る(1 本減る)。落ちた刃へも跳べる。 */
    @GameTest(template = "empty", batch = "blade1127", timeoutTicks = 60)
    public static void walkToNearestInView(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_walk");
        var g = goblin(helper, 2.5, 10.5);
        ThrownBlades.stick(p, g);
        ThrownBlades.landAt(p, helper.absoluteVec(new Vec3(9.5, 2, 2.5)));
        T.check(ThrownBlades.count(p) == 2, "刃が 2 本にならない");
        float h0 = g.getHealth();
        var def = SkillDefs.of("blade_walk");
        T.check(ThrownBlades.check(p, def) == null && SkillEffects.apply(p, def, HitGrade.HEAVY) >= 1, "刃渡りが出ない");
        T.check(p.distanceTo(g) < 2.5F, "見ている刃(刺さった敵)へ跳ばない: " + p.distanceTo(g));
        T.check(g.getHealth() < h0, "刺さった敵を斬らない");
        T.check(ThrownBlades.count(p) == 1, "刃が戻らない: " + ThrownBlades.count(p));
        Vec3 ground = helper.absoluteVec(new Vec3(9.5, 2, 2.5));
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ground);
        SkillEffects.apply(p, def, HitGrade.HEAVY);
        T.check(p.position().distanceTo(ground) < 1.0, "落ちた刃へ跳ばない: " + p.position().distanceTo(ground));
        T.check(ThrownBlades.count(p) == 0 && ThrownBlades.check(p, def) == SkillRunner.Result.NO_TARGET, "刃が残る / 刃が無いのに使える");
        g.discard();
        helper.succeed();
    }

    /** 霧切: 刃を円に撒いて跳び回り、敵を斬る。最後は真ん中へ戻り、撒いた刃は消える。 */
    @GameTest(template = "empty", batch = "blade_storm", timeoutTicks = 80)
    public static void stormJumpsAndReturns(GameTestHelper helper) {
        ServerPlayer p = player(helper, "blade_storm");
        Vec3 center = p.position();
        var g = goblin(helper, 5.5, 5.5);
        float h0 = g.getHealth();
        int before = markers(helper);
        T.check(SkillEffects.apply(p, SkillDefs.of("knife_rain"), HitGrade.ULTIMATE) == ThrownBlades.STORM_JUMPS, "霧切が出ない");
        T.check(markers(helper) - before == ThrownBlades.STORM_JUMPS, "刃を撒かない: " + (markers(helper) - before));
        T.check(p.position().distanceTo(center) > 2, "跳ばない");
        helper.runAfterDelay(ThrownBlades.STORM_FINAL + 3, () -> {
            T.check(g.getHealth() < h0, "敵を斬らない");
            T.check(p.position().distanceTo(center) < 0.5, "真ん中へ戻らない: " + p.position());
            T.check(markers(helper) == before, "撒いた刃が残る");
            helper.succeed();
        });
    }
}
