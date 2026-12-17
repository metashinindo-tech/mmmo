package com.mmmo.world;

import com.mmmo.mob.MmmoMob;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 攻城戦のユニットの歩き(world/SiegeUnits)。狙う相手が居ない間だけ動く。
 * - 攻める側: 道しるべ(砦の外を回る角 → 入口の外 → 入口の内 → 本丸 → 地下の旗)を順にたどる。入口は門か、城壁の穴・梯子・坑道(SiegeUnits.route が決める)。
 *   門が閉じていて進めない間は門の前で待つ(防衛戦の敵と違い、飛び越えない)。砦の外を回る角は、STUCK tick 近づけなければ次へ進む。
 *   城壁を越える所(cross): CLIMB = 壁へ押し当てて登り、向こうへ降りる(梯子)。TUNNEL = 外の点で DIG tick 掘ってから内の点へ出る(坑道)。
 * - 守る側と、撃つ役: 持ち場から離れていたら戻る。
 */
public final class SiegeUnitGoal extends Goal {

    /** 着いたとみなす横の距離・高さの差、道を引き直す間(tick)、歩く速さの倍率、持ち場へ戻り始める距離。 */
    public static final double REACH = 1.8, REACH_DY = 2.0, SPEED = 1.0, POST_SLACK = 2.5;
    public static final int REPATH = 20, STUCK = 100;
    public static final double OUT_SLACK = 5.0;
    /** 動けない時の跳び越え(飾りや段差に引っ掛かった時): 動かないまま LEAP_AFTER tick で、道しるべへ向けて跳ぶ(上と前の速さ)。門・城壁は越えられない高さ。 */
    public static final int LEAP_AFTER = 40, LEAP_TICKS = 16, LEAP_MAX = 4;
    public static final double LEAP_UP = 0.65, LEAP_FWD = 0.3, STILL = 0.3;
    /** 登る速さ・空中で前へ進む速さ(ブロック/tick)、坑道を掘る時間(tick)、城壁を越えられないと諦めるまで(tick)。 */
    public static final double CLIMB_V = 0.25, CLIMB_FWD = 0.18;
    /** 梯子の板の厚み(バニラの梯子)。 */
    public static final double LADDER_T = 0.1875;
    public static final int DIG = 60, CROSS_GIVE_UP = 300;

    /** 城壁の越え方。 */
    public enum Cross { NONE, CLIMB, TUNNEL }

    private final MmmoMob mob;
    private List<Vec3> path;
    @Nullable
    private Vec3 post;
    private int outer, enterAt = -1;
    private Cross cross = Cross.NONE;
    private int at, repath, since, crossTicks, still, leap, leaps;
    private double leapFrom = Double.MAX_VALUE;
    private double best = Double.MAX_VALUE;
    private Vec3 last = Vec3.ZERO;
    /** 梯子で登る所(梯子の列の真ん中・地面の高さ)と越える高さ、登りの段(0 = 寄る、1 = 上がる、2 = 越える、3 = 降りる)、登る前の重さ。 */
    @Nullable
    private Vec3 climbBase;
    private double climbTop;
    private int climbPhase;
    private boolean gravityWas, inside;
    /** SiegeUnits が使う覚え書き: 見た入口の版、次に撃てるまで(tick)、梯子を掛けたか、城壁を越えるのを諦めたか。 */
    int seen = -1, reload, seenStill;
    boolean laddered, gaveUp;
    /** 狙う相手が居る間に動いていないかを見る、前の見直しの位置(SiegeUnits.step)。 */
    Vec3 seenAt = Vec3.ZERO;
    /** 槌が叩く・梯子を掛ける城壁の面の点(無ければ null)。 */
    @Nullable
    SiegeUnits.Face face;

    /** path = 攻める側の道しるべ(守る側は空)、outer = 先頭の「砦の外を回る角」の数、post = 守る側の持ち場(攻める側は null)。 */
    public SiegeUnitGoal(MmmoMob mob, List<Vec3> path, int outer, @Nullable Vec3 post) {
        this.mob = mob;
        this.path = List.copyOf(path);
        this.outer = outer;
        this.post = post;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /**
     * 道しるべを引き直す。enterAt = 城壁の内へ入った最初の点の番号(門の内・穴の内。その 1 つ前が外の点。無ければ -1)、
     * cross = その 1 歩の越え方。
     */
    public void route(List<Vec3> path, int outer, int enterAt, Cross cross) {
        this.path = List.copyOf(path);
        this.outer = outer;
        this.enterAt = enterAt;
        this.cross = cross;
        dropClimb();
        climbBase = null;
        leaps = 0;
        leapFrom = Double.MAX_VALUE;
        at = 0;
        repath = 0;
        since = 0;
        crossTicks = 0;
        best = Double.MAX_VALUE;
    }

    /** 梯子で登る所(梯子の列の真ん中・地面の高さ)と、越える高さ(城壁の上の一番高い所の上)を決める。route の後に呼ぶ。 */
    public void climbAt(Vec3 base, double top) {
        this.climbBase = base;
        this.climbTop = top;
    }

    /** 持ち場を決める(撃つ役の撃つ場所)。 */
    public void post(@Nullable Vec3 post) {
        this.post = post;
    }

    @Nullable
    public Vec3 post() {
        return post;
    }

    /** 今向かっている道しるべの番号(全部たどったら path の数)。 */
    public int at() {
        return at;
    }

    public List<Vec3> path() {
        return path;
    }

    /** 道しるべを全部たどったか(城壁の前で叩く槌は、外の点で終わる)。 */
    public boolean arrived() {
        return post == null && at >= path.size();
    }

    /** 城壁の内へ入ったか。 */
    public boolean entered() {
        return inside || (enterAt >= 0 && at > enterAt);
    }

    /** もう城壁の内に居る者の道(本丸 → 地下の旗)。 */
    public void routeInside(List<Vec3> path) {
        route(path, 0, -1, Cross.NONE);
        inside = true;
    }

    /** 今、城壁を越えている最中か(外の点に着いて、内の点へ向かっている)。 */
    public boolean crossing() {
        return post == null && cross != Cross.NONE && at == enterAt && at < path.size();
    }

    public Cross cross() {
        return cross;
    }

    /** 道しるべを全部たどった後、最後の点に留まるか(城壁を叩く槌。うろついて離れない)。 */
    private boolean holding() {
        return post == null && !inside && enterAt < 0 && !path.isEmpty() && at >= path.size();
    }

    @Nullable
    private Vec3 goal() {
        Vec3 stay = post != null ? post : holding() ? path.get(path.size() - 1) : null;
        if (stay != null) return mob.position().distanceToSqr(stay) > POST_SLACK * POST_SLACK ? stay : null;
        return at < path.size() ? path.get(at) : null;
    }

    @Override
    public boolean canUse() {
        if (crossing()) return true;   // 越えている最中は、狙う相手が居ても越え切る
        LivingEntity t = mob.getTarget();
        return (t == null || !t.isAlive()) && goal() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        dropClimb();
    }

    private void next() {
        dropClimb();
        leaps = 0;
        leapFrom = Double.MAX_VALUE;
        at++;
        repath = 0;
        since = 0;
        crossTicks = 0;
        best = Double.MAX_VALUE;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Vec3 p = goal();
        if (p == null) return;
        double dx = mob.getX() - p.x, dz = mob.getZ() - p.z, dy = mob.getY() - p.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (post == null && !holding()) {
            if (flat <= REACH && Math.abs(dy) <= REACH_DY) {
                next();
                return;
            }
            if (crossing()) {
                if (++crossTicks > CROSS_GIVE_UP) {   // 越えられない(飾りや地形): 諦めて門へ回る(SiegeUnits.step が道を引き直す)
                    if (climbPhase == 3) {   // もう城壁の内に居る: 内の点は飛ばして先へ
                        next();
                        return;
                    }
                    gaveUp = true;
                    seen = -1;
                    cross = Cross.NONE;
                    dropClimb();
                    return;
                }
                if (cross == Cross.CLIMB) climb(p, flat, dx, dz);
                else dig(p);
                return;
            }
            // 砦の外を回る角は、地形で近づけない時は次へ。入口の外の点(と、槌が叩く城壁の前)は、OUT_SLACK まで寄れていれば着いた事にする
            boolean out = at == enterAt - 1 || (enterAt < 0 && at == path.size() - 1);
            if (at < outer || out) {
                if (flat < best - 0.5) {
                    best = flat;
                    since = 0;
                } else if (++since >= STUCK && (at < outer || flat <= OUT_SLACK)) {
                    next();
                    return;
                }
            }
        }
        // 引っ掛かって動けない時は跳び越える(入口の内へ向かう 1 歩は除く: 閉じた門の前で跳ねない)。跳んでいる間は前へ進め続ける(ぶつかると横の速さが消えるため)
        if (leap > 0) {
            leap--;
            if (flat > 0.01 && (!mob.onGround() || leap >= LEAP_TICKS - 3)) mob.setDeltaMovement(-dx / flat * LEAP_FWD, mob.getDeltaMovement().y, -dz / flat * LEAP_FWD);
            else if (mob.onGround()) leap = 0;
            mob.fallDistance = 0;
            return;
        }
        if (mob.position().distanceToSqr(last) > STILL * STILL) {
            last = mob.position();
            still = 0;
        } else if (++still >= SiegeUnits.DIG_AFTER && still % SiegeUnits.DIG_EVERY == 0 && post == null && !(at == enterAt) && SiegeUnits.dig(mob, p) > 0) {
            return;   // 城壁の内で詰まった: 前を壊して進む(2026-12-09)。壊せた間は跳ばない
        } else if (still >= LEAP_AFTER && mob.onGround() && flat > REACH && !(post == null && !holding() && at == enterAt)) {
            still = 0;
            if (flat < leapFrom - 1.0) {   // 前の跳び越えから近づけている: 数え直す
                leapFrom = flat;
                leaps = 0;
            }
            if (++leaps > LEAP_MAX) return;   // 跳んでも近づけない所(高い壁の前など)では跳ね続けない
            mob.getNavigation().stop();
            mob.setDeltaMovement(-dx / flat * LEAP_FWD, LEAP_UP, -dz / flat * LEAP_FWD);
            mob.hasImpulse = true;
            leap = LEAP_TICKS;
            repath = 0;
            return;
        }
        if (--repath <= 0) {
            mob.getNavigation().moveTo(p.x, p.y, p.z, SPEED);
            repath = REPATH;
        }
    }

    /**
     * 梯子: 梯子の列へ寄り(0)、城壁の外の面に沿って越える高さまで上がり(1)、城壁の上を内へ進み(2)、向こうへ降りて内の点へ歩く(3)。
     * 上がる・越える間は位置を直に動かす(体の幅や胸壁・梯子の板の当たりに左右されないように)。落ちても傷を受けない。
     */
    private void climb(Vec3 p, double flat, double dx, double dz) {
        mob.getNavigation().stop();
        mob.fallDistance = 0;
        if (climbBase == null) {   // 登る所が決まっていない: 押し当てて登る
            mob.getMoveControl().setWantedPosition(p.x, Math.max(mob.getY(), p.y), p.z, SPEED);
            Vec3 v = mob.getDeltaMovement();
            if (mob.horizontalCollision) mob.setDeltaMovement(v.x, CLIMB_V, v.z);
            else if (!mob.onGround() && flat > 0.01) mob.setDeltaMovement(-dx / flat * CLIMB_FWD, v.y, -dz / flat * CLIMB_FWD);
            return;
        }
        double ix = p.x - climbBase.x, iz = p.z - climbBase.z, il = Math.sqrt(ix * ix + iz * iz);
        if (il < 0.01) return;
        ix /= il;
        iz /= il;
        double half = mob.getBbWidth() / 2;
        double off = 0.5 - LADDER_T - half - 0.03;   // 梯子の板の外側に体を置く(列の真ん中から内向きに)
        double hx = climbBase.x + ix * off, hz = climbBase.z + iz * off;
        float yaw = (float) (Math.atan2(iz, ix) * 180.0 / Math.PI) - 90F;
        double passed = (mob.getX() - climbBase.x) * ix + (mob.getZ() - climbBase.z) * iz;   // 梯子の列の真ん中から内向きに進んだ距離
        if (climbPhase == 0 && passed >= 0.5 + FortLayout.WALL_T) climbPhase = 3;   // もう城壁の内に居る(越えた後に戦って戻ってきた時)
        switch (climbPhase) {
            case 0 -> {
                double d = Math.hypot(mob.getX() - hx, mob.getZ() - hz);
                if (d <= 0.9 || (mob.horizontalCollision && d <= 2.0)) {
                    climbPhase = 1;
                    gravityWas = mob.isNoGravity();
                    mob.setNoGravity(true);
                    mob.setDeltaMovement(Vec3.ZERO);
                    mob.setPos(hx, mob.getY(), hz);
                } else {
                    mob.getMoveControl().setWantedPosition(hx, mob.getY(), hz, SPEED);
                }
            }
            case 1 -> {
                double y = Math.min(climbTop, mob.getY() + CLIMB_V);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.setPos(hx, y, hz);
                mob.setYRot(yaw);
                mob.yBodyRot = yaw;
                if (y >= climbTop) climbPhase = 2;
            }
            case 2 -> {
                double nx = mob.getX() + ix * CLIMB_FWD, nz = mob.getZ() + iz * CLIMB_FWD;
                mob.setDeltaMovement(Vec3.ZERO);
                mob.setPos(nx, climbTop, nz);
                mob.setYRot(yaw);
                mob.yBodyRot = yaw;
                double gone = (nx - climbBase.x) * ix + (nz - climbBase.z) * iz;   // 梯子の列の真ん中から内向きに進んだ距離
                if (gone >= 0.5 + FortLayout.WALL_T + half + 0.4) {
                    climbPhase = 3;
                    mob.setNoGravity(gravityWas);
                }
            }
            default -> {
                mob.getMoveControl().setWantedPosition(p.x, p.y, p.z, SPEED);
                Vec3 v = mob.getDeltaMovement();
                if (!mob.onGround() && flat > 0.01) mob.setDeltaMovement(-dx / flat * CLIMB_FWD, v.y, -dz / flat * CLIMB_FWD);
            }
        }
    }

    /** 登っている途中でやめる時に、重さを戻す。 */
    private void dropClimb() {
        if (climbPhase == 1 || climbPhase == 2) mob.setNoGravity(gravityWas);
        climbPhase = 0;
    }

    /** 坑道: その場で掘り(土の粒)、DIG tick で内の点へ出る。 */
    private void dig(Vec3 p) {
        mob.getNavigation().stop();
        if (!(mob.level() instanceof ServerLevel level)) return;
        BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState());
        if (crossTicks % 5 == 0) {
            level.sendParticles(dirt, mob.getX(), mob.getY() + 0.2, mob.getZ(), 8, mob.getBbWidth() * 0.5, 0.2, mob.getBbWidth() * 0.5, 0.05);
            level.playSound(null, mob.blockPosition(), SoundEvents.GRAVEL_BREAK, SoundSource.HOSTILE, 0.7F, 0.8F);
        }
        if (crossTicks < DIG) return;
        mob.teleportTo(p.x, p.y, p.z);
        mob.fallDistance = 0;
        level.sendParticles(dirt, p.x, p.y + 0.3, p.z, 30, 0.6, 0.4, 0.6, 0.1);
        level.playSound(null, mob.blockPosition(), SoundEvents.GRAVEL_BREAK, SoundSource.HOSTILE, 1.0F, 0.6F);
        next();
    }
}
