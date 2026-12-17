package com.mmmo.mob.prop;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 大隕石(火口の竜のレイドの技)。依頼者の MOD「Modular Staves」のレーヴァテインのメテオ(entity/MeteorEntity)を移した物
 * (依頼者の指示 2026-11-26「レーヴァテインのメテオをそのまま使用して威力は調節」)。描画は client/fx/MeteorRenderer、絵は tools/gen_meteor.py。
 * 元のまま: 落ち方(速さ 0.9 + 0.09 × tick、上限 3.2 ブロック/tick)・見た目の直径 14・当たりの半径 22・軌跡と着弾の粒・落ちる間と着弾の音・
 * 落ちる途中で相手や地形に当たるとその場で爆発する。
 * 変えた所: 傷は持ち主(敵)の技として与える(Owner.onMeteorImpact。式は持ち主の側)。地形を壊さない・火を置かない・バニラの爆発を使わない
 * (世界の破壊・設置は禁止)。途中で当たる相手は持ち主が決める(Owner.meteorHits)。元の専用の粒(Vfx)と効果音(laevateinn_impact)は移していない。保存しない。
 */
public class Meteor extends Entity {

    public static final float RADIUS = 22F;
    /** 見た目の大きさ(ブロック単位の直径)。 */
    public static final float VISUAL_SIZE = 14F;
    /** 落ちる速さ(ブロック/tick): 始め・1 tick ごとの増え・上限。 */
    public static final double SPEED0 = 0.9, ACCEL = 0.09, SPEED_MAX = 3.2;

    /** 持ち主: 着弾した時と、落ちる途中で当たる相手か。 */
    public interface Owner {
        void onMeteorImpact(Meteor meteor, ServerLevel level, Vec3 at);

        boolean meteorHits(LivingEntity e);
    }

    private Vec3 impact = Vec3.ZERO;
    @Nullable private UUID ownerId;
    @Nullable private Entity cachedOwner;
    private boolean exploded;

    public Meteor(EntityType<? extends Meteor> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public Vec3 impactPoint() {
        return impact;
    }

    /** 着弾点の真上(dropHeight。建てられる高さの上限まで)に置く。 */
    public void setup(Vec3 impact, @Nullable Entity owner, double dropHeight) {
        this.impact = impact;
        this.cachedOwner = owner;
        this.ownerId = owner == null ? null : owner.getUUID();
        setPos(impact.x, startY(level(), impact, dropHeight), impact.z);
    }

    public static double startY(Level level, Vec3 impact, double dropHeight) {
        double top = Math.min(impact.y + dropHeight, level.getMaxBuildHeight() - 2);
        return Math.max(top, impact.y + 1);
    }

    /** その高さを落ち切るまでの tick(tick と同じ計算。着弾 = 着弾点の 0.5 上まで来た時)。 */
    public static int fallTicks(double height) {
        double y = height;
        for (int t = 1; t < 2000; t++) {
            y -= Math.min(SPEED_MAX, SPEED0 + t * ACCEL);
            if (y <= 0.5) return t;
        }
        return 2000;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true; // 遠くからも見える巨大な隕石
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || exploded) return;
        ServerLevel level = (ServerLevel) level();
        double speed = Math.min(SPEED_MAX, SPEED0 + tickCount * ACCEL);
        setPos(getX(), getY() - speed, getZ());
        trail(level);
        if (tickCount % 6 == 0) {
            level.playSound(null, BlockPos.containing(position()), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 6.0F, 0.5F);
        }
        if (getY() <= impact.y + 0.5) {
            setPos(impact.x, impact.y, impact.z);
            impact(level);
            return;
        }
        // 落下の途中で相手や地形に当たったら、その場で爆発する
        Owner owner = getOwner(level) instanceof Owner o ? o : null;
        double s = VISUAL_SIZE * 0.8;
        AABB body = AABB.ofSize(position().add(0, VISUAL_SIZE * 0.5, 0), s, s, s);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body, x -> x.isAlive() && owner != null && owner.meteorHits(x))) {
            impact = e.position();
            setPos(impact.x, impact.y, impact.z);
            impact(level);
            return;
        }
        BlockPos below = BlockPos.containing(getX(), getY(), getZ());
        if (getY() > impact.y + 2 && level.isLoaded(below) && !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && !level.getBlockState(below).is(Blocks.BARRIER)) {
            impact = new Vec3(getX(), getY() + 1, getZ());
            impact(level);
        }
    }

    private void trail(ServerLevel level) {
        double r = VISUAL_SIZE / 2;
        for (net.minecraft.server.level.ServerPlayer p : level.players()) {
            level.sendParticles(p, ParticleTypes.FLAME, true, getX(), getY() + 2.5, getZ(), 40, r * 0.5, 2.5, r * 0.5, 0.05);
            level.sendParticles(p, ParticleTypes.LARGE_SMOKE, true, getX(), getY() + 4.5, getZ(), 14, r * 0.4, 3.0, r * 0.4, 0.04);
            level.sendParticles(p, ParticleTypes.LAVA, true, getX(), getY() + 1.0, getZ(), 4, r * 0.5, 1.0, r * 0.5, 0.0);
            level.sendParticles(p, ParticleTypes.SMALL_FLAME, true, getX(), getY() + 6.0, getZ(), 20, r * 0.3, 4.0, r * 0.3, 0.02);
        }
    }

    private void impact(ServerLevel level) {
        exploded = true;
        // 範囲の傷・燃焼・吹き飛ばしは持ち主の技として与える
        if (getOwner(level) instanceof Owner o) o.onMeteorImpact(this, level, impact);
        impactParticles(level);
        level.playSound(null, BlockPos.containing(impact), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 8.0F, 0.5F);
        level.playSound(null, BlockPos.containing(impact), SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 8.0F, 0.6F);
        discard();
    }

    private void impactParticles(ServerLevel level) {
        double r = RADIUS;
        for (int i = 0; i < 6; i++) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impact.x + (random.nextDouble() - 0.5) * r * 0.5, impact.y + 1 + random.nextDouble() * 5,
                    impact.z + (random.nextDouble() - 0.5) * r * 0.5, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.FLAME, impact.x, impact.y + 1, impact.z, 900, r * 0.45, 2.5, r * 0.45, 0.3);
        level.sendParticles(ParticleTypes.LAVA, impact.x, impact.y + 1, impact.z, 200, r * 0.4, 1.5, r * 0.4, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, impact.y + 2, impact.z, 400, r * 0.5, 4.0, r * 0.5, 0.15);
        // 火柱: 着弾点から真上へ炎と煙の柱
        for (int i = 0; i < 28; i++) {
            double y = impact.y + 1 + i * 1.6;
            level.sendParticles(ParticleTypes.FLAME, impact.x, y, impact.z, 26, 2.2, 0.8, 2.2, 0.04);
            if (i % 2 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, y, impact.z, 6, 2.6, 0.8, 2.6, 0.02);
        }
        // 外へ広がる衝撃波(炎と煙の二重の環)
        int ring = 160;
        for (int i = 0; i < ring; i++) {
            double a = Math.PI * 2 * i / ring;
            level.sendParticles(ParticleTypes.FLAME, impact.x, impact.y + 0.6, impact.z, 0, Math.cos(a), 0.05, Math.sin(a), 1.8);
            if (i % 2 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, impact.x, impact.y + 0.8, impact.z, 0, Math.cos(a), 0.02, Math.sin(a), 1.1);
        }
    }

    @Nullable
    private Entity getOwner(ServerLevel level) {
        if (cachedOwner != null && !cachedOwner.isRemoved()) return cachedOwner;
        return ownerId == null ? null : level.getEntity(ownerId);
    }
}
