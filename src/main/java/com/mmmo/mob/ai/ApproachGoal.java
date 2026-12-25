package com.mmmo.mob.ai;

import com.mmmo.mob.MmmoMob;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * 間合い取りと回り込み(KNOWHOW §9.2)。好む間合いより遠ければ詰め、近ければ下がり、間は横へ回る。技の最中・反応の最中は動かない。
 */
public class ApproachGoal extends Goal {

    /** 道を引き直す間隔と、回る向きを変える間隔(tick)。 */
    private static final int REPATH = 10, STRAFE_MIN = 40, STRAFE_MAX = 90;
    private static final float STRAFE_SPEED = 0.45F, BACK_SPEED = -0.5F;

    /** 立ちたい所(MmmoMob.holdSpot)に着いたとみなす距離。 */
    private static final double HOLD_NEAR = 1.4;

    private final MmmoMob mob;
    /** 群れの形の立ち位置(少し緩く取る。きっちり並ぶと機械に見える)と、決め直すまで。 */
    private static final double PLACE_NEAR = 2.2;
    private net.minecraft.world.phys.Vec3 place;
    private int formation;
    private int repath, strafeLeft;
    private float strafeDir = 1F;

    public ApproachGoal(MmmoMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && !mob.incapacitated() && mob.moveGoal().current() == null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        mob.getMoveControl().strafe(0F, 0F);
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null) return;
        mob.getLookControl().setLookAt(t, 30F, 30F);
        net.minecraft.world.phys.Vec3 spot = mob.holdSpot();
        if (spot == null && --formation <= 0) {   // 決まった役が無い時は、群れの形(Pack)
            formation = REPATH;
            place = Pack.spot(mob);
        }
        if (spot == null) spot = place;
        if (spot != null && mob.position().distanceTo(spot) > (place == spot ? PLACE_NEAR : HOLD_NEAR)) {   // 群れの中の役の立ち位置(2026-12-24)
            if (--repath <= 0) {
                repath = REPATH;
                mob.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.1);
            }
            return;
        }
        double d = mob.distanceTo(t);
        if (d > mob.preferredMax()) {
            if (--repath <= 0) {
                repath = REPATH;
                mob.getNavigation().moveTo(t, 1.0);
            }
            return;
        }
        mob.getNavigation().stop();
        if (--strafeLeft <= 0) {
            strafeLeft = STRAFE_MIN + mob.getRandom().nextInt(STRAFE_MAX - STRAFE_MIN);
            strafeDir = mob.getRandom().nextBoolean() ? 1F : -1F;
        }
        mob.getMoveControl().strafe(d < mob.preferredMin() ? BACK_SPEED : 0F, STRAFE_SPEED * strafeDir);
        mob.setYRot(mob.yHeadRot);
    }
}
