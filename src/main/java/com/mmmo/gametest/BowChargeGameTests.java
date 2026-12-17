package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.combat.weapon.BowCharge;
import com.mmmo.combat.weapon.WeaponDef;
import com.mmmo.combat.weapon.WeaponDefs;
import com.mmmo.core.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 弓の溜め射ち(依頼者の指示 2026-11-17: 押している間引き絞り、最大でも勝手に放たない。離すと放ち、溜めで威力と飛ぶ距離が伸びる)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BowChargeGameTests {

    /** 引きの動き(引き絞り・保つ・離れ)があり、溜めの割合で威力と矢の速さが上がり、引き切った矢だけ貫く。 */
    @GameTest(template = "empty")
    public static void bowChargeScalesDamageAndRange(GameTestHelper helper) {
        T.check(MotionTiming.get(BowCharge.DRAW) != null && MotionTiming.get(BowCharge.DRAW).kind() == MotionTiming.Kind.ACTION, "引き絞りの動き");
        T.check(MotionTiming.get(BowCharge.HOLD) != null && MotionTiming.get(BowCharge.HOLD).kind() == MotionTiming.Kind.ACTION, "保つ動き");
        T.check(MotionTiming.get(BowCharge.LOOSE) != null && MotionTiming.get(BowCharge.LOOSE).kind() == MotionTiming.Kind.SHOT, "離れの動き");
        int full = BowCharge.fullTicks();
        T.near(BowCharge.ratio(0), 0, 1e-6, "溜めなし");
        T.near(BowCharge.ratio(full), 1, 1e-6, "引き切り");
        T.near(BowCharge.ratio(full * 10L), 1, 1e-6, "長く保っても 1 のまま");
        T.check(BowCharge.speedOf(1) > BowCharge.speedOf(0.5F) && BowCharge.speedOf(0.5F) > BowCharge.speedOf(0), "溜めるほど速い(遠くへ飛ぶ)");
        WeaponDef def = WeaponDefs.of(new ItemStack(ModItems.BOW.get()));
        T.check(def != null && def.scale(1) > def.scale(0.5F) && def.scale(0.5F) > def.scale(0), "溜めるほど威力が上がる");

        ServerPlayer p = T.fakePlayer(helper, "bowcharge");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BOW.get()));
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        double[] speeds = new double[2];
        boolean[] pierce = new boolean[2];
        float[] ratios = {0.25F, 1F};
        for (int i = 0; i < 2; i++) {
            BowCharge.loose(p, ratios[i]);
            MagicBolt.ChargeShot shot = MagicBolt.chargeShotOf(p);
            float scale = MagicBolt.chargeScaleOf(p);
            T.check(shot != null, "溜め射ちの預け");
            T.near(scale, def.scale(ratios[i]), 1e-5, "預けた威力");
            MagicBolt b = MagicBolt.shoot(p, HitGrade.HEAVY, scale);
            T.check(b != null, "矢が出ない");
            b.scaleSpeed(shot.speed());
            speeds[i] = b.getDeltaMovement().length();
            pierce[i] = shot.pierce();
            b.discard();
        }
        T.check(speeds[1] > speeds[0] * 1.5, "引き切った矢が速くない: " + speeds[0] + " → " + speeds[1]);
        T.check(!pierce[0] && pierce[1], "貫くのは引き切った矢だけ");
        T.check(MagicBolt.chargeShotOf(p) == null, "預けは 1 本で消える");
        helper.succeed();
    }

    /**
     * 依頼者の指摘 2026-11-24「遠くに矢を飛ばすとうまく飛ばない・移動から溜めに移行する時少し滑る」:
     * 溜めの速さで上狙いを見積もるので、遠い敵へ溜めの浅い矢も引き切った矢も届く。出た時から溜めの速さ。寿命は遠くへの山なりにも足りる。引き絞りは始めに勢いを止める。
     */
    @GameTest(template = "empty", batch = "bow_far")   // 別の組で走らせる(同じ組の隣の試験の敵へ、狙いの補助が向くことがある。2026-11-29)
    public static void chargedArrowReachesFarTarget(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "bowfar");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BOW.get()));
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 30, 1.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        net.minecraft.world.entity.monster.Zombie z = new net.minecraft.world.entity.monster.Zombie(helper.getLevel());
        z.setNoAi(true);
        z.setNoGravity(true);
        helper.getLevel().addFreshEntity(z);
        // 溜めの浅い矢は 15 マス、引き切った矢は 40 マス先の敵(浅い矢が 40 マスへ届かないのは決まり: 一番遠くて約 28 マス)
        float[] speeds = {BowCharge.SPEED_MIN, BowCharge.SPEED_MAX};
        double[] far = {15, 40};
        for (int i = 0; i < 2; i++) {
            float k = speeds[i];
            z.moveTo(at.x, at.y, at.z + far[i], 0F, 0F);
            net.minecraft.world.phys.Vec3 target = z.getBoundingBox().getCenter();
            MagicBolt b = MagicBolt.shoot(p, HitGrade.HEAVY, 1F, 0F, k);
            T.check(b != null, "矢が出ない");
            T.near(b.getDeltaMovement().length(), MagicBolt.SPEED * k, 1e-4, "出た時の速さ");
            // 矢の動き(MagicBolt.tick と同じ: 重力を足してから進む)で、的に一番近づく所
            net.minecraft.world.phys.Vec3 pos = b.position(), v = b.getDeltaMovement();
            double best = Double.MAX_VALUE;
            int ticks = 0;
            for (int t = 1; t <= MagicBolt.ARROW_LIFE; t++) {
                v = v.add(0, -MagicBolt.ARROW_GRAVITY, 0);
                net.minecraft.world.phys.Vec3 next = pos.add(v);
                // 1 tick の線分と的の中心の距離(当たりは線分で見る)
                net.minecraft.world.phys.Vec3 seg = next.subtract(pos);
                double u = Math.max(0, Math.min(1, target.subtract(pos).dot(seg) / seg.lengthSqr()));
                double dist = pos.add(seg.scale(u)).distanceTo(target);
                pos = next;
                if (dist < best) {
                    best = dist;
                    ticks = t;
                }
            }
            T.check(best < 0.6, "速さ " + k + " の矢が的へ届かない: 一番近くて " + best);
            T.check(ticks < MagicBolt.ARROW_LIFE, "寿命の前に届かない");
            b.discard();
        }
        // 引き切りで 45 度に撃っても、落ちるまで寿命が持つ
        double v0 = MagicBolt.SPEED * BowCharge.SPEED_MAX, vy = v0 * Math.sqrt(0.5);
        T.check(2 * vy / MagicBolt.ARROW_GRAVITY <= MagicBolt.ARROW_LIFE, "山なりの途中で寿命が尽きる");
        T.check(com.mmmo.combat.motion.Motions.STOP_ON_BEGIN.contains(BowCharge.DRAW), "引き絞りで勢いを止めない");
        var draw = com.mmmo.combat.motion.Motions.get(BowCharge.DRAW);
        T.check(draw != null && draw.get().getProperty(yesman.epicfight.api.animation.property.AnimationProperty.ActionAnimationProperty.STOP_MOVEMENT).orElse(false), "引き絞りの動きに勢いを止める設定が無い");
        z.discard();
        helper.succeed();
    }
}
