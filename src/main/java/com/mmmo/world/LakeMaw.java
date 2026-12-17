package com.mmmo.world;

import com.mmmo.Mmmo;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 灰都の湖の主「灰呑み」(依頼者の指示 2026-11-19: 超大型の海洋生物の化け物が湖を泳いでいて、飲み込んで水中に引き込むから、今はアシュヴェルへ行けない)。
 * 倒せない(傷を受けない)。泳ぎ回り(CRUISE)、獲物を決めると水の底を寄って来て(HUNT)、真下から口を開けて突き上げ(LUNGE)、
 * 呑み込んで頭から水の底へ潜る(SWALLOW。KILL_AT tick で獲物は死ぬ)。いつ・誰を襲うかは AshvelLake が決める。
 * 形・絵・動きは tools/gen_mobs.py の lake_maw(描画は SCALE 倍)。保存しない(近くに人が居なくなると消え、AshvelLake がまた出す)。
 */
public class LakeMaw extends Entity implements GeoEntity {

    public static final String KIND = "lake_maw";
    /** 描画の倍率(tools/gen_mobs.py の LAKE_MAW_K と同じ)。体の長さは約 80 ブロック(6 → 9: 依頼者の指示 2026-11-22「もっとでかく」)。 */
    public static final float SCALE = 9F;
    /** 動きの長さ(tick。tools/gen_mobs.py の LAKE_MAW_LUNGE・LAKE_MAW_SWALLOW と同じ)と、呑んでから死ぬまで。 */
    public static final int LUNGE_TICKS = 25, SWALLOW_TICKS = 40, KILL_AT = 30;
    /** 寄って来るのにかける長さの上限(越えたら真下へ回り込む)。 */
    public static final int HUNT_MAX = 80;
    /** 速さ(ブロック/tick): 泳ぐ・寄って来る・潜る。向きを変える速さ(度/tick)。 */
    public static final double CRUISE_SPEED = 0.3, HUNT_SPEED = 1.4, DIVE_SPEED = 0.35;
    public static final float TURN = 4F, HUNT_TURN = 25F;
    /** 実体の高さ(水面からの差)。水面を泳ぐ時は背の町が水から出る。潜る時・寄って来る時。 */
    public static final double SURFACE_DY = -5.5, SUBMERGED_DY = -12, HUNT_DY = -15;
    /** 首の高さ(実体の位置から)と、首から口の真ん中まで(ブロック。模型の 9px・18px × SCALE / 16)、口の真ん中の下への差。 */
    public static final double NECK_UP = 9 * SCALE / 16.0, MOUTH_FWD = 18 * SCALE / 16.0, MOUTH_DOWN = 1.0;
    /** 突き上げで上がる高さ(ブロック)と、突き上げの終わりの頭の起き方(度。動きの spine0 の −70 度)。 */
    public static final double RISE = 12;
    public static final float LUNGE_PITCH = 70F;
    /** 浮く・潜るを入れ替える間(tick)。 */
    public static final int SURFACE_TICKS = 500, SUBMERGE_TICKS = 300;
    /** 呑んだ獲物の死に方。 */
    public static final ResourceKey<DamageType> SWALLOWED = ResourceKey.create(Registries.DAMAGE_TYPE, Mmmo.id("swallowed"));

    public enum State { CRUISE, HUNT, LUNGE, SWALLOW }

    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(LakeMaw.class, EntityDataSerializers.INT);
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation." + KIND + ".swim");
    private static final RawAnimation LUNGE = RawAnimation.begin().thenPlayAndHold("animation." + KIND + ".lunge");
    private static final RawAnimation SWALLOW = RawAnimation.begin().thenPlayAndHold("animation." + KIND + ".swallow");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int stateTick;
    @Nullable
    private LivingEntity prey;
    @Nullable
    private Vec3 waypoint;
    private boolean surfaced = true;
    private int surfaceTimer;
    /** 獲物を呑み終えた(この後は泳ぐだけ。もう一度襲うのは AshvelLake が決める)。 */
    private boolean fed;
    private double lungeX, lungeZ, lungeTopY;
    /** 舟のミニゲームの灰呑み(AshFerry が場所と形を決める。自分では動かず、AshvelLake も使わない。2026-11-30)。 */
    private boolean puppet;

    public LakeMaw(EntityType<? extends LakeMaw> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, State.CRUISE.ordinal());
    }

    public State state() {
        return State.values()[Mth.clamp(this.entityData.get(STATE), 0, State.values().length - 1)];
    }

    private void setState(State s) {
        this.entityData.set(STATE, s.ordinal());
        this.stateTick = 0;
    }

    @Nullable
    public LivingEntity prey() {
        return prey;
    }

    /** 襲っている最中か(寄って来る・突き上げ・呑み込み)。 */
    public boolean busy() {
        return state() != State.CRUISE;
    }

    /** 獲物を決めて襲い始める(寄って来る)。襲っている最中は何もしない。 */
    public boolean seize(LivingEntity target) {
        if (busy() || !target.isAlive()) return false;
        this.prey = target;
        this.fed = false;
        setState(State.HUNT);
        return true;
    }

    /** 襲うのをやめる(獲物が湖から出た・居なくなった)。呑み込み始めた後はやめない。 */
    public void release() {
        if (state() == State.HUNT || state() == State.LUNGE) {
            this.prey = null;
            setState(State.CRUISE);
            this.surfaced = false;
        }
    }

    /** 泳ぎ回る先(AshvelLake が湖の中の深い所を選ぶ)。 */
    public void setWaypoint(@Nullable Vec3 p) {
        this.waypoint = p;
    }

    @Nullable
    public Vec3 waypoint() {
        return waypoint;
    }

    public boolean fed() {
        return fed;
    }

    public boolean puppet() {
        return puppet;
    }

    public void setPuppet(boolean puppet) {
        this.puppet = puppet;
    }

    /** 操る時の形(動きの切替。同じ形でも始めからやり直すには、間に別の形を挟む)。 */
    public void pose(State s) {
        if (state() != s) setState(s);
    }

    /** 首を pitch 度起こした時の、実体の位置から口の真ん中まで(舟のミニゲームが口を輪の真ん中へ合わせる)。 */
    public Vec3 mouthFrom(float pitch) {
        return mouthOffset(pitch);
    }

    public int stateTick() {
        return stateTick;
    }

    // ---- 位置の計算(Java と動きの両方で同じ形)

    /** 首を pitch 度(上向きが正)起こした時の、口の真ん中(世界の座標)。 */
    public Vec3 mouth(float pitch) {
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        double a = Math.toRadians(pitch);
        return position().add(0, NECK_UP, 0).add(fwd.scale(MOUTH_FWD * Math.cos(a))).add(0, MOUTH_FWD * Math.sin(a) - MOUTH_DOWN, 0);
    }

    /** 呑み込みの間の頭の起き方(度。上向きが正。動きの swallow の spine0 の逆)。 */
    public static float swallowPitch(int tick) {
        float t = tick / 20F;
        float[][] keys = {{0, 70}, {0.35F, 60}, {1.0F, -20}, {1.6F, -55}, {SWALLOW_TICKS / 20F, -55}};
        for (int i = 0; i + 1 < keys.length; i++) {
            if (t <= keys[i + 1][0]) {
                float k = Mth.clamp((t - keys[i][0]) / (keys[i + 1][0] - keys[i][0]), 0, 1);
                k = k * k * (3 - 2 * k);
                return Mth.lerp(k, keys[i][1], keys[i + 1][1]);
            }
        }
        return keys[keys.length - 1][1];
    }

    /** 突き上げの間の頭の起き方(度。動きの lunge と同じ: 長さの 7 割で起き切る)。 */
    public static float lungePitch(int tick) {
        float k = Mth.clamp(tick / (LUNGE_TICKS * 0.7F), 0, 1);
        return LUNGE_PITCH * k * k * (3 - 2 * k);
    }

    // ---- 動き

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientFx();
            return;
        }
        stateTick++;
        if (puppet) return;
        switch (state()) {
            case CRUISE -> cruise();
            case HUNT -> hunt();
            case LUNGE -> lunge();
            case SWALLOW -> swallow();
        }
    }

    private double surfaceY() {
        return WorldShape.SEA + SURFACE_DY;
    }

    private void cruise() {
        if (++surfaceTimer > (surfaced ? SURFACE_TICKS : SUBMERGE_TICKS)) {
            surfaced = !surfaced;
            surfaceTimer = 0;
        }
        double y = WorldShape.SEA + (surfaced ? SURFACE_DY : SUBMERGED_DY);
        if (waypoint == null) {
            moveTo2(position().add(Vec3.directionFromRotation(0, getYRot()).scale(10)), y, CRUISE_SPEED, TURN);
            return;
        }
        moveTo2(waypoint, y, CRUISE_SPEED, TURN);
        if (horizontal(waypoint) < 6) waypoint = null;
    }

    private void hunt() {
        LivingEntity t = prey;
        if (t == null || !t.isAlive() || t.isRemoved() || t.level() != level()) {
            release();
            return;
        }
        // 獲物の真下(口が獲物に届くよう、首の前の分だけ手前)へ、水の底を速く寄る
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        Vec3 under = t.position().subtract(fwd.scale(MOUTH_FWD * Math.cos(Math.toRadians(LUNGE_PITCH))));
        moveTo2(under, WorldShape.SEA + HUNT_DY, HUNT_SPEED, HUNT_TURN);
        if (horizontal(under) < 2.5 || stateTick > HUNT_MAX) {
            startLunge(t);
        }
    }

    private void startLunge(LivingEntity t) {
        // 獲物の方へ向いたまま、真下から突き上げる
        Vec3 to = t.position().subtract(position());
        if (to.horizontalDistanceSqr() > 1e-4) setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        setState(State.LUNGE);
        Vec3 m = mouthOffset(LUNGE_PITCH);
        lungeTopY = t.getY() + t.getBbHeight() * 0.5 - m.y;
        lungeX = t.getX() - m.x;
        lungeZ = t.getZ() - m.z;
        setPos(lungeX, lungeTopY - RISE, lungeZ);
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 3.0F, 0.5F);
            sl.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, t.getX(), WorldShape.SEA, t.getZ(), 80, 2.5, 0.5, 2.5, 0.4);
        }
    }

    /** 首を pitch 度起こした時の、実体の位置から口の真ん中まで。 */
    private Vec3 mouthOffset(float pitch) {
        return mouth(pitch).subtract(position());
    }

    private void lunge() {
        LivingEntity t = prey;
        if (t == null || !t.isAlive() || t.isRemoved()) {
            release();
            return;
        }
        // 獲物が動いても、口が獲物の所へ来るように横を合わせる(最後の 3 割は合わせない: 逃げる間はある)
        float k = stateTick / (float) LUNGE_TICKS;
        if (k < 0.7F) {
            Vec3 m = mouthOffset(LUNGE_PITCH);
            lungeX = Mth.lerp(0.35, lungeX, t.getX() - m.x);
            lungeZ = Mth.lerp(0.35, lungeZ, t.getZ() - m.z);
            lungeTopY = t.getY() + t.getBbHeight() * 0.5 - m.y;
        }
        float e = 1 - (1 - k) * (1 - k);
        setPos(lungeX, lungeTopY - RISE * (1 - e), lungeZ);
        if (level() instanceof ServerLevel sl && stateTick % 3 == 0) {
            sl.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, lungeX, WorldShape.SEA - 1, lungeZ, 30, 3, 0.3, 3, 0.3);
            sl.sendParticles(ParticleTypes.SPLASH, t.getX(), WorldShape.SEA + 1, t.getZ(), 40, 3, 0.2, 3, 0.2);
        }
        if (stateTick >= LUNGE_TICKS) {
            // 口が届いたか(届かなければ逃げられた)
            if (t.position().add(0, t.getBbHeight() * 0.5, 0).distanceTo(mouth(LUNGE_PITCH)) <= MOUTH_FWD * 0.8) {
                setState(State.SWALLOW);
                if (t instanceof ServerPlayer p) p.stopRiding();
                if (level() instanceof ServerLevel sl) {
                    sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 3.0F, 0.4F);
                    sl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 3.0F, 0.5F);
                }
            } else {
                release();
            }
        }
    }

    private void swallow() {
        LivingEntity t = prey;
        // 頭から潜る(前へ少し進みながら下がる)
        float pitch = swallowPitch(stateTick);
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        if (stateTick > 7) setPos(getX() + fwd.x * DIVE_SPEED * 0.6, getY() - DIVE_SPEED, getZ() + fwd.z * DIVE_SPEED * 0.6);
        if (t != null && t.isAlive() && !t.isRemoved()) {
            // 獲物は口の中に入ったまま運ばれる(目の前は真っ暗)
            Vec3 m = mouth(pitch).subtract(0, t.getBbHeight() * 0.5, 0);
            if (t instanceof ServerPlayer p) {
                p.teleportTo(m.x, m.y, m.z);
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
            } else {
                t.teleportTo(m.x, m.y, m.z);
            }
            t.setDeltaMovement(Vec3.ZERO);
            t.fallDistance = 0;
            if (stateTick >= KILL_AT) {
                DamageSource src = new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SWALLOWED), this);
                t.invulnerableTime = 0;
                t.hurt(src, Float.MAX_VALUE);
                if (t.isAlive()) t.kill();   // 不死の守りなどで残っても、呑まれたら終わり
                prey = null;
                fed = true;
            }
        }
        if (stateTick >= SWALLOW_TICKS) {
            prey = null;
            surfaced = false;
            surfaceTimer = 0;
            setState(State.CRUISE);
        }
    }

    /** 水平に target へ向かい、高さは y へ寄せる。向きは turn 度/tick まで変える。 */
    private void moveTo2(Vec3 target, double y, double speed, float turn) {
        Vec3 to = target.subtract(position());
        if (to.horizontalDistanceSqr() > 1e-4) {
            float want = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            setYRot(Mth.approachDegrees(getYRot(), want, turn));
        }
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        double step = Math.min(speed, Math.sqrt(to.horizontalDistanceSqr()));
        double ny = getY() + Mth.clamp(y - getY(), -0.25 - speed * 0.3, 0.25 + speed * 0.3);
        setPos(getX() + fwd.x * step, ny, getZ() + fwd.z * step);
    }

    private double horizontal(Vec3 p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---- 見た目(背の煙突の煙と熾火。水面に出ている時だけ)

    private void clientFx() {
        if (state() != State.CRUISE || getY() < WorldShape.SEA + SURFACE_DY - 2 || tickCount % 3 != 0) return;
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
        // 煙突(胴の節 2 と 5)と鐘楼(節 1)の上
        double[][] spots = {{24, 15.5}, {57, 13}, {16, 22}};
        for (double[] s : spots) {
            Vec3 at = position().add(0, NECK_UP + s[1] * SCALE / 16.0, 0).subtract(fwd.scale(s[0] * SCALE / 16.0));
            level().addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0, 0.08, 0);
            if (random.nextInt(4) == 0) level().addParticle(ParticleTypes.LAVA, at.x, at.y, at.z, 0, 0, 0);
        }
    }

    // ---- 倒せない・保存しない・遠くから見える

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(60, 30, 60);   // 体 約 80 ブロック(SCALE 9)
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 320 * 320;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, st -> st.setAndContinue(switch (state()) {
            case LUNGE -> LUNGE;
            case SWALLOW -> SWALLOW;
            default -> SWIM;
        })));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
