package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 火の羽の禿鷲(カルム荒野 Lv23〜29)。旱魃で死んだ者から残った願いの火を啄んできた大きな禿鷲。初列風切と尾羽の先が金の火で燃え、
 * 首の襟巻きは古い硬貨の重なった襟。初めての空を飛ぶ敵。
 * 飛び方: 相手を見つけると舞い上がり、相手の上で輪を描く(高さ ALT)。空では急降下と火の羽を使う。急降下の後は地に降りて
 * しばらく(LAND_TICKS)地上で戦い、また舞い上がる。空でダウン・崩れになると落ちて地上に戻る。相手がいなくなると降りる。
 * 技: 急降下(空。パリィ不可。相手の足元に印。狙った所へ落ちて爪で打つ。着いたら地上へ)/ 啄み(地上。パリィ可)/
 *     火の羽(空。燃える羽を 3 本飛ばす。当たると燃える)。
 * 攻略の答え: 急降下の印から横へ避け、降りた後の地上の間に打つ。空にいる間は魔法や弓で落とす(ダウンで落ちる)。
 */
public class FireVulture extends MmmoMob {

    public static final String ID = "fire_vulture";
    public static final double G = CALM_GROW;
    /** 飛ぶ高さ(地面からブロック)・輪の半径・飛ぶ速さ(ブロック/tick)・急降下の速さ。 */
    public static final double ALT = 7.0, CIRCLE_R = 6.0, FLY_SPEED = 0.32, SWOOP_SPEED = 0.95;
    /** 急降下の後に地上にいる長さ・舞い上がってから急降下できるまで・相手が無い時に降りるまで(tick)。 */
    public static final int LAND_TICKS = 100, AIR_MIN_TICKS = 30, NO_TARGET_LAND = 60;
    /** 輪を回る速さ(ラジアン/tick)。 */
    public static final double CIRCLE_RATE = 0.035;
    public static final int FIRE_COLOR = 0xFFA83C;

    private static final EntityDataAccessor<Boolean> AIRBORNE = SynchedEntityData.defineId(FireVulture.class, EntityDataSerializers.BOOLEAN);

    private int groundTicks, airTicks, noTarget;
    private double circle;

    public FireVulture(EntityType<? extends FireVulture> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AIRBORNE, false);
    }

    public boolean airborne() {
        return entityData.get(AIRBORNE);
    }

    /** 空へ・地上へ(入る経路と解く経路を対で)。 */
    public void setAirborne(boolean v) {
        entityData.set(AIRBORNE, v);
        setNoGravity(v);
        airTicks = 0;
        if (!v) fallDistance = 0;
    }

    @Override
    public double fxScale() {
        return G;
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return FIRE_COLOR;
    }

    @Override
    public double preferredMax() {
        return 3.0 * G;
    }

    @Override
    @Nullable
    public String loopOverride() {
        return airborne() && !isDeadOrDying() ? "fly" : null;
    }

    @Override
    public boolean causeFallDamage(float dist, float mult, DamageSource source) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Airborne", airborne());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setAirborne(tag.getBoolean("Airborne"));
    }

    @Override
    public void down() {
        super.down();
        if (airborne()) setAirborne(false);
    }

    @Override
    public void breakStance(@Nullable Entity by) {
        super.breakStance(by);
        if (airborne()) setAirborne(false);
    }

    @Override
    public void die(DamageSource source) {
        if (airborne()) setAirborne(false);
        super.die(source);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity t = getTarget();
        boolean has = t != null && t.isAlive();
        if (!airborne()) {
            if (groundTicks > 0) groundTicks--;
            if (has && groundTicks == 0 && canAct() && moveGoal().current() == null) {
                setAirborne(true);
                setDeltaMovement(getDeltaMovement().add(0, 0.6, 0));
                Moves.sound(this, SoundEvents.PHANTOM_FLAP, 1.2F, 0.6F);
            }
            return;
        }
        airTicks++;
        noTarget = has ? 0 : noTarget + 1;
        if (noTarget > NO_TARGET_LAND || incapacitated()) {
            setAirborne(false);
            return;
        }
        // 歩きの道と横歩きを止める(空では自分で飛ぶ)
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        if (moveGoal().current() != null) return;
        Vec3 c = has ? t.position() : position();
        circle += CIRCLE_RATE;
        double x = c.x + Math.cos(circle) * CIRCLE_R, z = c.z + Math.sin(circle) * CIRCLE_R;
        double ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
        Vec3 want = new Vec3(x, Math.max(ground, c.y) + ALT, z);
        Vec3 d = want.subtract(position());
        Vec3 v = d.length() > FLY_SPEED ? d.normalize().scale(FLY_SPEED) : d;
        setDeltaMovement(getDeltaMovement().scale(0.6).add(v.scale(0.4)));
        if (v.horizontalDistanceSqr() > 1e-4) setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
        yBodyRot = getYRot();
    }

    @Override
    public void travel(Vec3 in) {
        if (!airborne() || level().isClientSide && !isControlledByLocalInstance()) {
            super.travel(in);
            return;
        }
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(true);
    }

    @Override
    protected List<Move> buildMoves() {
        Move swoop = Move.of("swoop").range(0, 24).cooldown(60).weight(5).timing(16, 18, 30).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4 * G, true).sign(FIRE_COLOR)
                .when((m, t) -> ((FireVulture) m).airborne() && ((FireVulture) m).airTicks > AIR_MIN_TICKS);
        swoop.onStart((m, t) -> {
            m.setDeltaMovement(Vec3.ZERO);
            Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.4F, 0.6F);
        }).onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    FireVulture v = (FireVulture) m;
                    if (!v.airborne()) return;
                    Vec3 d = m.moveVec().subtract(m.position());
                    m.setDeltaMovement(d.length() > SWOOP_SPEED ? d.normalize().scale(SWOOP_SPEED) : d);
                    if (d.horizontalDistanceSqr() > 1e-3) m.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.2 * G))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, swoop, e, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.3);
                    if (m.onGround() || d.length() < 0.6 || m.horizontalCollision) {
                        v.setAirborne(false);
                        v.groundTicks = LAND_TICKS;
                        m.setDeltaMovement(Vec3.ZERO);
                        Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.2, 0xD8BC84);
                        Moves.sound(m, SoundEvents.GENERIC_SMALL_FALL, 1.2F, 0.6F);
                    }
                });
        Move peck = Move.of("peck").range(0, 2.4 * G).cooldown(30).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT)
                .when((m, t) -> !((FireVulture) m).airborne());
        peck.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.4 * G, 45, e -> Moves.hit(m, peck, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.PARROT_HURT, 1F, 0.5F);
        });
        Move feather = Move.of("feather").range(3, 24).cooldown(100).weight(3).timing(14, 4, 14).grade(HitGrade.LIGHT)
                .when((m, t) -> ((FireVulture) m).airborne());
        feather.onStart((m, t) -> m.setDeltaMovement(Vec3.ZERO))
                .onFire((m, t) -> {
                    for (int i = 0; i < 3; i++) {
                        MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.7F);
                        if (b == null) continue;
                        b.setColor(FIRE_COLOR);
                        b.setDeltaMovement(b.getDeltaMovement().yRot((i - 1) * 0.18F));
                        b.setOnHit(e -> e.addEffect(new MobEffectInstance(ModEffects.BURN, 60, 0)));
                    }
                    Moves.sound(m, SoundEvents.BLAZE_SHOOT, 1F, 1.2F);
                });
        return List.of(swoop, peck, feather);
    }
}
