package com.mmmo.world;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 星の水晶(依頼者の指示 2026-11-20: 星降りの大角羊が踏み鳴らして落とした星が地面に刺さった物)。世界のブロックではなく物(世界の破壊・設置は禁止のため)。
 * 傷を受けない。弾ける時刻・突進が当たった時の割れは持ち主(mob/kinds/StarRam)が決める。持ち主が居なくなると消える。保存しない。
 * 見た目は自作の水晶の柱(tools/gen_mobs.py の star_pillar。GeckoLib)。出た時に空から落ちてくる(client/fx/StarCrystalRenderer)。
 */
public class StarCrystal extends Entity implements GeoEntity {

    public static final String ID = "star_crystal";
    /** 持ち主が見つからないまま待つ長さ(tick)。 */
    public static final int ORPHAN_TICKS = 40;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation." + ID + ".idle");

    @Nullable
    private UUID owner;
    private int orphan;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public StarCrystal(EntityType<? extends StarCrystal> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {}

    public void setOwner(UUID id) {
        owner = id;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (tickCount % 4 == 0) {
                double a = random.nextDouble() * Math.PI * 2;
                level().addParticle(ParticleTypes.END_ROD, getX() + Math.cos(a) * 0.4, getY() + 0.6 + random.nextDouble() * 1.2, getZ() + Math.sin(a) * 0.4, 0, 0.02, 0);
            }
            return;
        }
        Entity o = owner == null ? null : ((ServerLevel) level()).getEntity(owner);
        if (o == null || !o.isAlive()) {
            if (++orphan > ORPHAN_TICKS) discard();
        } else orphan = 0;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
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
