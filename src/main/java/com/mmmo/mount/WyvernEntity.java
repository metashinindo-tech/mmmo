package com.mmmo.mount;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 騎乗用のワイバーン(依頼者の指示 2026-11-21。見た目は tools/dragon/gen_mount_wyvern.py)。持ち主だけが乗れる。移動専用: 傷を受けず、乗り手が叩かれたら落ちる(Mounts.onDamaged)。
 * 飛び方は WyvernRules(乗り手のクライアントで計算する。馬と同じ)。保存しない(角笛で呼ぶたびに作る。Wyverns)。
 * 重力はいつも切っておき(サーバーが「宙に浮く乗り物」として乗り手を追い出さないように)、地上と飛んでいない時だけ自分で落とす。
 */
public class WyvernEntity extends PathfinderMob implements GeoEntity {

    public static final String ID = "mount_wyvern";
    /** 落ちる速さ(1 刻みに足す。バニラの重力と同じ)。 */
    private static final double GRAVITY = 0.08;
    /** 見た目の動きの切替(ブロック / 刻み): 歩き・走り、空での滑空・飛ぶ。 */
    private static final double MOVE_WALK = 0.02, MOVE_RUN = 0.2, AIR_FLY = 0.25, AIR_GLIDE = 0.35, GLIDE_DROP = -0.02;

    private static final RawAnimation IDLE = loop("idle"), WALK = loop("walk"), RUN = loop("run"), FLY = loop("fly"), HOVER = loop("hover"), GLIDE = loop("glide");

    private static RawAnimation loop(String name) {
        return RawAnimation.begin().thenLoop("animation." + ID + "." + name);
    }

    /** 強化の段(スタミナ・速さ。持ち主の WyvernLog から呼ぶ時に入れる。乗り手のクライアントの計算で使う)。 */
    private static final EntityDataAccessor<Integer> STAMINA_LV = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPEED_LV = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID owner;
    // 乗り手のクライアントだけで使う(WyvernRules)
    private double stamina = WyvernRules.STAMINA_MAX;
    private boolean tired, flying, upHeld, dashHeld, wasUp;

    public WyvernEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, WyvernRules.WALK_SPEED).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STAMINA_LV, 0);
        builder.define(SPEED_LV, 0);
    }

    public void setOwner(UUID id) {
        owner = id;
    }

    /** 強化の段を入れる。 */
    public void setBoost(int staminaLv, int speedLv) {
        entityData.set(STAMINA_LV, staminaLv);
        entityData.set(SPEED_LV, speedLv);
    }

    public int staminaLv() {
        return entityData.get(STAMINA_LV);
    }

    public int speedLv() {
        return entityData.get(SPEED_LV);
    }

    /** スタミナの最大(強化の段)。 */
    public double staminaMax() {
        return WyvernRules.staminaMax(staminaLv());
    }

    public boolean ownedBy(Player p) {
        return owner != null && owner.equals(p.getUUID());
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (!ownedBy(sp)) {
            sp.displayClientMessage(Component.translatable("mmmo.wyvern.not_yours"), true);
            return InteractionResult.CONSUME;
        }
        if (!isVehicle()) sp.startRiding(this);
        return InteractionResult.CONSUME;
    }

    /** 足の下(0.5 ブロック以内)に地面があるか(サーバーでも使える。降りる時の判じ。Wyverns.onDismount)。 */
    public boolean nearGround() {
        return onGround() || !level().noCollision(this, getBoundingBox().move(0, -0.5, 0));
    }

    // ---- 乗っている間(乗り手のクライアントで計算する)

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** 跳ぶキー・攻撃のキーを押しているか(乗り手のクライアントで毎刻み。client/mount/WyvernInput)。 */
    public void setControls(boolean up, boolean dash) {
        upHeld = up;
        dashHeld = dash;
    }

    public double stamina() {
        return stamina;
    }

    public boolean tired() {
        return tired;
    }

    public boolean flying() {
        return flying;
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        float f = player.zza;
        return new Vec3(player.xxa * 0.5F, 0, f <= 0 ? f * 0.25F : f);
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        setRot(player.getYRot(), 0F);
        yRotO = yBodyRot = yHeadRot = getYRot();
        if (!isControlledByLocalInstance()) return;
        boolean press = upHeld && !wasUp;
        wasUp = upHeld;
        if (!flying && WyvernRules.takesOff(press, onGround(), tired)) {
            flying = true;
            setDeltaMovement(getDeltaMovement().x, WyvernRules.TAKEOFF_VY, getDeltaMovement().z);
        }
        boolean flap = WyvernRules.flapping(upHeld, input.z, player.getXRot(), tired);
        stamina = WyvernRules.staminaStep(stamina, flying, flap, dashHeld, onGround(), staminaMax());
        tired = WyvernRules.tired(tired, stamina, staminaMax());
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        double s = getAttributeValue(Attributes.MOVEMENT_SPEED);
        return (float) (dashHeld && !tired ? s * WyvernRules.GROUND_DASH : s);
    }

    @Override
    public void travel(Vec3 input) {
        if (flying && isControlledByLocalInstance() && getControllingPassenger() instanceof Player p) {
            Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
            Vec3 v = WyvernRules.approach(getDeltaMovement(), WyvernRules.airTarget(look, input.z, upHeld, dashHeld, tired, p.getXRot(), WyvernRules.speedMul(speedLv())));
            setDeltaMovement(v);
            move(MoverType.SELF, v);
            resetFallDistance();
            calculateEntityAnimation(true);
            // 地に着いたら降りる(昇っている間は降りない)
            if (onGround() && !upHeld && v.y <= 0) flying = false;
            return;
        }
        if (getControllingPassenger() == null) flying = false;
        if (!isInWater()) setDeltaMovement(getDeltaMovement().add(0, -GRAVITY, 0));   // 地上でもいつも足す(バニラと同じ。足さないと地面に着いたかが刻みごとに揺れる)
        super.travel(input);
    }

    // ---- 見た目の動き(GeckoLib。どのクライアントでも、地面と動きから選ぶ)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> {
            double dx = getX() - xo, dz = getZ() - zo, dy = getY() - yo, v = Math.sqrt(dx * dx + dz * dz);
            if (!onGround() && !isInWater()) {
                if (v > AIR_GLIDE && dy < GLIDE_DROP) return state.setAndContinue(GLIDE);
                return state.setAndContinue(v > AIR_FLY ? FLY : HOVER);
            }
            if (v < MOVE_WALK) return state.setAndContinue(IDLE);
            return state.setAndContinue(v < MOVE_RUN ? WALK : RUN);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
