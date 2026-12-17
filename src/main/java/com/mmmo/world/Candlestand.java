package com.mmmo.world;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 影の間の燭台(依頼者の指示 2026-11-19: 影絵の中ボスの光の源)。世界のブロックではなく物(世界の破壊・設置は禁止のため)。
 * 右クリックで灯す。影絵が吹き消す(extinguish)。灯っている間は炎の粒を出す(見た目の光だけ。周りの明るさは変えない)。
 * 持ち主(影絵)が居なくなると消える。保存しない(影絵が出る時に置き直す)。
 */
public class Candlestand extends Entity {

    public static final String ID = "candlestand";
    /** 持ち主が見つからないまま待つ長さ(tick)。 */
    public static final int ORPHAN_TICKS = 40;

    private static final EntityDataAccessor<Boolean> LIT = SynchedEntityData.defineId(Candlestand.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID owner;
    private int orphan;

    public Candlestand(EntityType<? extends Candlestand> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LIT, true);
    }

    public boolean lit() {
        return entityData.get(LIT);
    }

    public void setOwner(UUID id) {
        owner = id;
    }

    /** 灯す。灯ったら true。 */
    public boolean light() {
        if (lit()) return false;
        entityData.set(LIT, true);
        level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    /** 吹き消す。消えたら true。 */
    public boolean extinguish() {
        if (!lit()) return false;
        entityData.set(LIT, false);
        level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.4F, 0.8F);
        if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.4, getZ(), 12, 0.15, 0.1, 0.15, 0.02);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (lit() && tickCount % 3 == 0) {
                double a = random.nextDouble() * Math.PI * 2;
                level().addParticle(ParticleTypes.SMALL_FLAME, getX() + Math.cos(a) * 0.18, getY() + 1.45, getZ() + Math.sin(a) * 0.18, 0, 0.01, 0);
            }
            return;
        }
        Entity o = owner == null ? null : ((ServerLevel) level()).getEntity(owner);
        if (o == null || !o.isAlive()) {
            if (++orphan > ORPHAN_TICKS) discard();
        } else orphan = 0;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        return light() ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    @Override
    public boolean isPickable() {
        return true;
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
