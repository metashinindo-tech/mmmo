package com.mmmo.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 渡し守の舟(灰の湖を渡るミニゲーム。world/AshFerry が場所を決めて動かす。乗る人は動かさない)。保存しない。
 * HUD(client/ui/hud/AshFerryHud)が読む値を、実体の同期の値で持つ: 進み・灯の油・灯・状態・危険の種類と度合い・追跡の距離・傾き。
 */
public class FerryBoat extends Entity {

    /** 状態: 進む・呑まれた・着いた。 */
    public static final int RUN = 0, FAIL = 1, WIN = 2;
    /** 危険の種類(HUD の知らせ): 無し・赤い輪・真下・後ろ・最後の追い込み。 */
    public static final int CALM = 0, RING = 1, UNDER = 2, BEHIND = 3, FINAL = 4;

    private static final EntityDataAccessor<Float> PROGRESS = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> OIL = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LANTERN = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ALERT = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DANGER = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CHASE = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(FerryBoat.class, EntityDataSerializers.FLOAT);

    /** 画面の側の滑らかな動き(サーバーの位置へ数 tick で寄せる)。 */
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot;
    /** 状態が変わった時刻(画面の側。暗転・白い光の数え始め)。 */
    public int phaseTick;
    private int lastPhase;

    public FerryBoat(EntityType<? extends FerryBoat> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(PROGRESS, 0F).define(OIL, 1F).define(LANTERN, false).define(PHASE, RUN).define(ALERT, CALM).define(DANGER, 0F).define(CHASE, -1F).define(ROLL, 0F);
    }

    public void sync(FerryRun r, int alert) {
        entityData.set(PROGRESS, (float) r.progress());
        entityData.set(OIL, (float) r.oil);
        entityData.set(LANTERN, r.lit());
        entityData.set(DANGER, (float) r.danger());
        entityData.set(CHASE, (float) r.chaseDist);
        entityData.set(ROLL, (float) r.roll);
        entityData.set(ALERT, alert);
    }

    public void setPhase(int p) {
        entityData.set(PHASE, p);
    }

    public float progress() {
        return entityData.get(PROGRESS);
    }

    public float oil() {
        return entityData.get(OIL);
    }

    public boolean lantern() {
        return entityData.get(LANTERN);
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    public int alert() {
        return entityData.get(ALERT);
    }

    public float danger() {
        return entityData.get(DANGER);
    }

    public float chase() {
        return entityData.get(CHASE);
    }

    public float roll() {
        return entityData.get(ROLL);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (phase() != lastPhase) {
                lastPhase = phase();
                phaseTick = 0;
            } else phaseTick++;
            if (lerpSteps > 0) {
                double k = 1.0 / lerpSteps;
                setPos(getX() + (lerpX - getX()) * k, getY() + (lerpY - getY()) * k, getZ() + (lerpZ - getZ()) * k);
                setYRot(getYRot() + (float) Mth.wrapDegrees(lerpYRot - getYRot()) * (float) k);
                lerpSteps--;
            }
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpSteps = 2;
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        return new Vec3(0, 0.1, 0);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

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
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256 * 256;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
