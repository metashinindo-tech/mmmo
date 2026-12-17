package com.mmmo.skill.summon;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 巨き拳の拳 1 つ(召喚士の専用スキル。依頼者の指示 2026-11-26)。持ち主の横に浮かび、動きは GiantFists が決める。
 * 位置は持ち主の位置と向き・今の動き・始めた時刻から FistPose で出す(両側で同じ計算。描画は GiantFistRenderer)。
 * 傷を受けず、ぶつからず、保存しない(状態はメモリだけ)。
 */
public class GiantFist extends Entity {

    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> SLOT = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> START = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.INT);
    /** 飛びかかる先(世界の位置)。 */
    private static final EntityDataAccessor<Vector3f> TARGET = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.VECTOR3);
    /** 動きの向き(狙う向き。度)。動きの間はこの向きへ打ち、終わりの RETURN_TICKS で持ち主の向きへ戻る。 */
    private static final EntityDataAccessor<Float> YAW = SynchedEntityData.defineId(GiantFist.class, EntityDataSerializers.FLOAT);
    public static final double RETURN_TICKS = 5;

    /** 持ち主(サーバーで出した時に持つ。世界に居ない偽のプレイヤーでも引けるように)。 */
    @Nullable
    private Player ownerRef;

    public GiantFist(EntityType<? extends GiantFist> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, -1);
        builder.define(SLOT, (byte) 0);
        builder.define(MOVE, (byte) 0);
        builder.define(START, 0);
        builder.define(TARGET, new Vector3f());
        builder.define(YAW, 0F);
    }

    public void setup(Player owner, int slot) {
        ownerRef = owner;
        entityData.set(OWNER, owner.getId());
        entityData.set(SLOT, (byte) slot);
        setPos(worldPos(owner, 1F));
    }

    public int ownerId() {
        return entityData.get(OWNER);
    }

    @Nullable
    public Player owner() {
        if (ownerRef != null && !ownerRef.isRemoved()) return ownerRef;
        return level().getEntity(ownerId()) instanceof Player p ? p : null;
    }

    public int slot() {
        return entityData.get(SLOT);
    }

    public FistPose.Move move() {
        return FistPose.Move.of(entityData.get(MOVE));
    }

    /** 動きを始める(start = 世界の時刻)。 */
    public void play(FistPose.Move move, long start, @Nullable Vec3 target, float yaw) {
        entityData.set(YAW, yaw);
        entityData.set(MOVE, (byte) move.ordinal());
        entityData.set(START, (int) start);
        if (target != null) entityData.set(TARGET, new Vector3f((float) target.x, (float) target.y, (float) target.z));
    }

    /** 狙う先を変える(掴み投げで、掴むまで相手を追う)。 */
    public void retarget(Vec3 target) {
        entityData.set(TARGET, new Vector3f((float) target.x, (float) target.y, (float) target.z));
    }

    /** 動きを始めてからの時刻(tick)。 */
    public double moveTime(float partial) {
        return (int) level().getGameTime() - entityData.get(START) + partial;
    }

    public Vec3 target() {
        Vector3f v = entityData.get(TARGET);
        return new Vec3(v.x, v.y, v.z);
    }

    /**
     * 姿の基準の向き(度)。動きの間は狙う向き、終わりの RETURN_TICKS で持ち主の向きへなめらかに戻る、構えは持ち主の向き。
     */
    public float baseYaw(Player owner, float partial) {
        float own = Mth.rotLerp(partial, owner.yRotO, owner.getYRot());
        FistPose.Move m = move();
        double t = moveTime(partial);
        if (m == FistPose.Move.IDLE || t < 0 || t >= m.length) return own;
        double w = Mth.clamp((t - (m.length - RETURN_TICKS)) / RETURN_TICKS, 0, 1);
        w = w * w * (3 - 2 * w);
        return entityData.get(YAW) + (float) (Mth.wrapDegrees(own - entityData.get(YAW)) * w);
    }

    /** 今の姿(手元の向き)。 */
    public FistPose.Pose pose(Player owner, float partial) {
        float yaw = baseYaw(owner, partial);
        Vec3 base = owner.getPosition(partial);
        FistPose.Move m = move();
        Vec3 aim = m == FistPose.Move.LUNGE || m == FistPose.Move.GRAB ? FistPose.toLocal(target().subtract(base), yaw) : null;
        return FistPose.at(m, slot(), moveTime(partial), tickCount + partial, aim);
    }

    // ---- 描画の追従(クライアント。依頼者の指示 2026-11-26「生物の動きに」: 持ち主の動きと向きに少し遅れてばねのように付いてくる)
    /** ばねの強さと減り(1 tick ごと)。 */
    public static final double FOLLOW_PULL = 0.32, FOLLOW_KEEP = 0.58, MOVE_PULL = 0.62, MOVE_KEEP = 0.3;
    /** 速く動く時に尾を引く粒(1 tick にこれより動いたら)。 */
    public static final double TRAIL_SPEED = 0.45;
    @Nullable
    private Vec3 anchor, anchorO, anchorVel = Vec3.ZERO;
    private float anchorYaw, anchorYawO, anchorYawVel;
    @Nullable
    private Vec3 lastDrawn;

    private void follow(Player o) {
        Vec3 to = o.position();
        if (anchor == null || anchor.distanceToSqr(to) > 64) {
            anchor = anchorO = to;
            anchorYaw = anchorYawO = baseYaw(o, 1F);
            anchorVel = Vec3.ZERO;
            anchorYawVel = 0;
            return;
        }
        anchorO = anchor;
        anchorYawO = anchorYaw;
        anchorVel = anchorVel.scale(FOLLOW_KEEP).add(to.subtract(anchor).scale(FOLLOW_PULL));
        anchor = anchor.add(anchorVel);
        // 向き: 技の間は速く(狙う向きへすぐ向く)、構えはゆっくり
        boolean moving = move() != FistPose.Move.IDLE && moveTime(0) < move().length;
        double pull = moving ? MOVE_PULL : FOLLOW_PULL, keep = moving ? MOVE_KEEP : FOLLOW_KEEP;
        anchorYawVel = (float) (anchorYawVel * keep + Mth.wrapDegrees(baseYaw(o, 1F) - anchorYaw) * pull);
        anchorYaw += anchorYawVel;
    }

    /** 描画の足元(遅れて付いてくる)。 */
    public Vec3 drawBase(Player o, float partial) {
        return anchor == null ? o.getPosition(partial) : anchorO.lerp(anchor, partial);
    }

    /** 描画の向き(遅れて付いてくる)。 */
    public float drawYaw(Player o, float partial) {
        return anchor == null ? baseYaw(o, partial) : Mth.rotLerp(partial, anchorYawO, anchorYaw);
    }

    /** 描画の姿(遅れて付いてくる足元と向きから)。 */
    public FistPose.Pose drawPose(Player o, float partial) {
        Vec3 base = drawBase(o, partial);
        float yaw = drawYaw(o, partial);
        FistPose.Move m = move();
        Vec3 aim = m == FistPose.Move.LUNGE || m == FistPose.Move.GRAB ? FistPose.toLocal(target().subtract(base), yaw) : null;
        return FistPose.at(m, slot(), moveTime(partial), tickCount + partial, aim);
    }

    /** 描画の世界の位置。 */
    public Vec3 drawPos(Player o, float partial) {
        return drawBase(o, partial).add(FistPose.toWorld(drawPose(o, partial).pos(), drawYaw(o, partial)));
    }

    /** 今の世界の位置(拳の真ん中)。 */
    public Vec3 worldPos(Player owner, float partial) {
        return owner.getPosition(partial).add(FistPose.toWorld(pose(owner, partial).pos(), baseYaw(owner, partial)));
    }

    @Override
    public void tick() {
        super.tick();
        Player o = owner();
        if (o == null || !o.isAlive()) {
            if (!level().isClientSide && tickCount > 5) discard();
            return;
        }
        setPos(worldPos(o, 1F));
        if (level().isClientSide) {
            follow(o);
            // 速く動く時は灰色の煙の帯で尾を引く(手本の動画)。間に桃色の粒
            Vec3 now = drawPos(o, 1F);
            if (lastDrawn != null && now.distanceToSqr(lastDrawn) > TRAIL_SPEED * TRAIL_SPEED) {
                int n = 6;
                for (int i = 0; i < n; i++) {
                    Vec3 p = lastDrawn.lerp(now, i / (double) n);
                    boolean pink = i == n / 2;
                    level().addParticle(new net.minecraft.core.particles.DustParticleOptions(pink ? TRAIL_PINK : TRAIL_SMOKE, pink ? 1.2F : 2.6F),
                            p.x + (random.nextDouble() - 0.5) * 0.25, p.y + (random.nextDouble() - 0.5) * 0.25, p.z + (random.nextDouble() - 0.5) * 0.25, 0, 0, 0);
                }
            }
            lastDrawn = now;
        }
    }

    private static final org.joml.Vector3f TRAIL_SMOKE = new org.joml.Vector3f(0.36F, 0.34F, 0.38F), TRAIL_PINK = new org.joml.Vector3f(0.91F, 0.62F, 0.82F);

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
