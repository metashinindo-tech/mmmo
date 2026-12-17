package com.mmmo.mob.kinds;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 首なしの槍騎士の馬(依頼者の決定 2026-12-08: 形と動きは dark_horse。形・動き・絵は tools/gen_knight_steed.py)。
 * 2 つの使い方:
 * - 乗り手の下に描くだけの馬(クライアントだけ。世界には足さない。client/mob/LancerRenderer が乗り手の場所へ写して描く)。
 * - 冥馬の霊(灰の槍騎士の第二形態): サーバーが出し、決まった向きへ life tick の間まっすぐ駆け抜けて消える(傷は AshLancer が与える。これは見た目だけ)。
 * 動きは速さで選ぶ(止まる・常歩・速歩・襲歩)。再生の速さは、動きの合う速さ(× 大きさ)に対する今の速さ。
 */
public class KnightSteed extends Entity implements GeoEntity {

    public static final int ASH = 0, MIST = 1, SAND = 2, SPIRIT = 3;
    public static final String[] LOOKS = {"ash", "mist", "sand", "spirit"};
    /** 動きが合う速さ(ブロック/秒。大きさ 1 の時。tools/gen_mobs.py の STEED_WALK・STEED_GALLOP と同じ)と、速歩。 */
    public static final double WALK_SPEED = 2.0, TROT_SPEED = 4.5, GALLOP_SPEED = 9.0, STOP_SPEED = 0.2;

    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(KnightSteed.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(KnightSteed.class, EntityDataSerializers.FLOAT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("StandIdle"), WALK = RawAnimation.begin().thenLoop("Walk"),
            TROT = RawAnimation.begin().thenLoop("Trot"), GALLOP = RawAnimation.begin().thenLoop("Gallop");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private double speed;
    private float rear, rearO;
    private boolean proxy;
    private Vec3 run = Vec3.ZERO;
    private int life;

    public KnightSteed(EntityType<? extends KnightSteed> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LOOK, ASH);
        builder.define(SCALE, 1F);
    }

    public int look() {
        return Math.max(0, Math.min(LOOKS.length - 1, entityData.get(LOOK)));
    }

    public float steedScale() {
        return entityData.get(SCALE);
    }

    public void setLook(int look, float scale) {
        entityData.set(LOOK, look);
        entityData.set(SCALE, scale);
    }

    /** 乗り手の下に描く馬へ、乗り手の速さ(ブロック/秒)と竿立ちの度合い(0〜1)を写す(クライアント。1 tick に 1 回)。 */
    public void feed(double speed, float rear) {
        proxy = true;
        this.speed = speed;
        rearO = this.rear;
        this.rear = rear;
    }

    /** 竿立ちの度合い(0 = 四つ足、1 = 立ち上がり切る)。描画で体を起こす。 */
    public float rear(float partialTick) {
        return rearO + (rear - rearO) * partialTick;
    }

    /** 冥馬の霊として走らせる(サーバー): dir の向きへ 1 tick に speed ブロック、life tick で消える。 */
    public void run(Vec3 dir, double speed, int life) {
        this.run = dir.scale(speed);
        this.life = life;
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        setYRot(yaw);
        yRotO = yaw;
        setDeltaMovement(run);
    }

    @Override
    public void tick() {
        super.tick();
        if (proxy) return;
        if (level().isClientSide) {
            double dx = getX() - xo, dz = getZ() - zo;
            speed += (Math.sqrt(dx * dx + dz * dz) * 20 - speed) * 0.5;
            return;
        }
        setPos(getX() + run.x, getY(), getZ() + run.z);
        setDeltaMovement(run);
        if (--life <= 0) discard();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 4, state -> {
            double k = Math.max(0.1, steedScale());
            double s = speed / k;
            AnimationController<KnightSteed> c = state.getController();
            if (s < STOP_SPEED) {
                c.setAnimationSpeed(1.0);
                return state.setAndContinue(IDLE);
            }
            if (s < (WALK_SPEED + TROT_SPEED) / 2) {
                c.setAnimationSpeed(Math.max(0.4, Math.min(2.0, s / WALK_SPEED)));
                return state.setAndContinue(WALK);
            }
            if (s < (TROT_SPEED + GALLOP_SPEED) / 2) {
                c.setAnimationSpeed(Math.max(0.5, Math.min(1.8, s / TROT_SPEED)));
                return state.setAndContinue(TROT);
            }
            c.setAnimationSpeed(Math.max(0.6, Math.min(1.8, s / GALLOP_SPEED)));
            return state.setAndContinue(GALLOP);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
