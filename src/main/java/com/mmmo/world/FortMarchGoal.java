package com.mmmo.world;

import com.mmmo.mob.MmmoMob;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 砦の防衛戦の敵: 狙う相手が居ない間、道しるべ(門の外 → 門の内 → 本丸の戸口 → 大広間 → 地下への段 → 旗)を順にたどる(world/FortDefense)。
 * 道が見つからず STUCK tick 近づけない時は、次の道しるべへ移す(段や扉で詰まって防衛戦が終わらないのを防ぐ)。
 */
public final class FortMarchGoal extends Goal {

    /** 着いたとみなす横の距離・高さの差、詰まったとみなす tick、道を引き直す間、歩く速さの倍率。 */
    public static final double REACH = 1.6, REACH_DY = 2.0, SPEED = 1.0;
    public static final int STUCK = 200, REPATH = 20;

    private final MmmoMob mob;
    private final List<Vec3> path;
    private int at, since, repath;
    private double best = Double.MAX_VALUE;

    public FortMarchGoal(MmmoMob mob, List<Vec3> path) {
        this.mob = mob;
        this.path = List.copyOf(path);
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** 今向かっている道しるべの番号(全部たどったら path の数)。 */
    public int at() {
        return at;
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return at < path.size() && (t == null || !t.isAlive());
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
        best = Double.MAX_VALUE;
        since = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (at >= path.size()) return;
        Vec3 p = path.get(at);
        double dx = mob.getX() - p.x, dz = mob.getZ() - p.z, dy = mob.getY() - p.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat <= REACH && Math.abs(dy) <= REACH_DY) {
            at++;
            best = Double.MAX_VALUE;
            since = 0;
            repath = 0;
            return;
        }
        double d = flat + Math.abs(dy);
        if (d < best - 0.5) {
            best = d;
            since = 0;
        } else if (++since >= STUCK) {
            mob.teleportTo(p.x, p.y, p.z);
            mob.getNavigation().stop();
            since = 0;
            best = Double.MAX_VALUE;
            return;
        }
        if (--repath <= 0) {
            mob.getNavigation().moveTo(p.x, p.y, p.z, SPEED);
            repath = REPATH;
        }
    }
}
