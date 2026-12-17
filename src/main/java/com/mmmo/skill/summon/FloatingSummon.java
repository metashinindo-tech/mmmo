package com.mmmo.skill.summon;

import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 召喚型デザリアの、宙に浮かぶ物(刃・手・盾・結晶)。動きと攻めは Summons が決め、ここは決めた所へ滑らかに寄るだけ。
 * 保存しない(持ち主が顕現している間 Summons が出し直す)。重さも当たりも無く、壁を抜ける。
 */
public class FloatingSummon extends PathfinderMob implements Summoned {

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FloatingSummon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(FloatingSummon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(FloatingSummon.class, EntityDataSerializers.ITEM_STACK);
    /** 寄る速さ(1 tick に残りの何割)。 */
    public static final double FOLLOW = 0.25, MAX_STEP = 1.2;

    @Nullable
    private UUID owner;
    private int slot;
    @Nullable
    private Vec3 goal;
    public int cooldown;

    public FloatingSummon(EntityType<? extends FloatingSummon> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
        setInvulnerable(false);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ATTACK_DAMAGE, 1).add(Attributes.FOLLOW_RANGE, 16);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, 0);
        builder.define(COLOR, 0xFFFFFF);
        builder.define(ITEM, ItemStack.EMPTY);
    }

    public void setup(UUID owner, int slot, SummonKind kind, int color, ItemStack item) {
        this.owner = owner;
        this.slot = slot;
        entityData.set(KIND, kind.ordinal());
        entityData.set(COLOR, color);
        entityData.set(ITEM, item);
    }

    public SummonKind kind() {
        int k = entityData.get(KIND);
        return SummonKind.values()[Math.max(0, Math.min(k, SummonKind.values().length - 1))];
    }

    public int color() {
        return entityData.get(COLOR);
    }

    public ItemStack item() {
        return entityData.get(ITEM);
    }

    @Override
    @Nullable
    public UUID summonOwner() {
        return owner;
    }

    @Override
    public int slot() {
        return slot;
    }

    /** 持ち主の傷を肩代わりする(盾。Summons.onDamage)。持ち主や仲間の傷を受けない決まり(onIncoming)を通らない元で受ける。 */
    public void cover(float amount) {
        if (amount <= 0F) return;
        invulnerableTime = 0;
        hurt(damageSources().generic(), amount);
        if (level() instanceof net.minecraft.server.level.ServerLevel sl)
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, getX(), getY() + 0.4, getZ(), 6, 0.25, 0.25, 0.25, 0.1);
    }

    /** 寄る先(Summons が毎 tick 決める)。 */
    public void goal(Vec3 at) {
        goal = at;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (cooldown > 0) cooldown--;
        if (goal == null) return;
        Vec3 d = goal.subtract(position()).scale(FOLLOW);
        if (d.length() > MAX_STEP) d = d.normalize().scale(MAX_STEP);
        setDeltaMovement(Vec3.ZERO);
        setPos(position().add(d));
        LivingEntity t = getTarget();
        Vec3 look = t != null && t.isAlive() ? t.position().subtract(position()) : d;
        if (look.horizontalDistanceSqr() > 1.0E-4) {
            float yaw = (float) (Math.atan2(-look.x, look.z) * 180 / Math.PI);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity other) {}

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {}

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (level() instanceof net.minecraft.server.level.ServerLevel sl && owner != null && sl.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer p)
            Summons.lost(p, slot);
    }
}
