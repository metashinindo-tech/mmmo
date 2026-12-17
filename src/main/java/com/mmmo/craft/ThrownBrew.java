package com.mmmo.craft;

import com.mmmo.core.registry.ModEntityTypes;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * 投げた薬(依頼者の指示 2026-11-17「ポーションはダンまちの MOD と同じ方式」: reference の danmati の回復薬と同じ)。
 * 何かに当たると割れ、投げた本人だけに効く(周りの者や魔物には効かない)。
 */
public class ThrownBrew extends ThrowableItemProjectile {

    /** 落ちる速さ(danmati と同じ)。 */
    public static final double GRAVITY = 0.05;

    public ThrownBrew(EntityType<? extends ThrownBrew> type, Level level) {
        super(type, level);
    }

    public ThrownBrew(Level level, LivingEntity owner, ItemStack brew) {
        super(ModEntityTypes.THROWN_BREW.get(), owner, level);
        setItem(brew.copyWithCount(1));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.POTION;
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    protected void onHit(HitResult r) {
        super.onHit(r);
        if (level().isClientSide) return;
        breakOn();
    }

    /** 割れる: 投げた本人に効かせる(GameTest からも呼ぶ)。 */
    public void breakOn() {
        ItemStack s = getItem();
        if (s.getItem() instanceof BrewItem brew && getOwner() instanceof ServerPlayer p && p.isAlive() && p.level() == level())
            Brews.apply(p, brew.kind(), BrewItem.data(s));
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, s), getX(), getY(), getZ(), 12, 0.2, 0.2, 0.2, 0.08);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 6, 0.3, 0.3, 0.3, 0);
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.8F, 1.2F);
        discard();
    }
}
