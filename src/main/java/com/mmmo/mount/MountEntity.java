package com.mmmo.mount;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 自分の馬(依頼者の決定 2026-11-15)。見た目と動きは SWEM の馬(tools/gen_mount.py)。保存しない(笛で呼ぶたびに笛の記録 MountRecord から作る。Mounts)。
 * 移動専用: 傷を受けない(乗り手が叩かれたら落ちる。Mounts)。持ち主だけが乗れて、餌と毛並みの世話ができる。
 * 乗っている間の動き(スタミナ・崖登り・滑空)は、動かしている側(乗り手のクライアント)で計算する。滑空の姿(翼)は、サーバーが位置の変わり方から判じて配る。
 */
public class MountEntity extends AbstractHorse implements GeoEntity {

    private static final EntityDataAccessor<String> COAT = SynchedEntityData.defineId(MountEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(MountEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(MountEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> STAR = SynchedEntityData.defineId(MountEntity.class, EntityDataSerializers.INT);
    /** 乗った距離を笛の記録へまとめて送る間(刻み)。 */
    private static final int FLUSH = 20;
    /** 1 刻みにこれより大きく動いた分は乗った距離に数えない(転移など)。 */
    private static final double MAX_STEP = 4;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("StandIdle"), WALK = RawAnimation.begin().thenLoop("Walk"),
            BACK = RawAnimation.begin().thenLoop("WalkingBackwards"), TROT = RawAnimation.begin().thenLoop("Trot"), CANTER = RawAnimation.begin().thenLoop("Canter"),
            GALLOP = RawAnimation.begin().thenLoop("Gallop"), SWIM = RawAnimation.begin().thenLoop("Swim"),
            JUMP1 = RawAnimation.begin().thenLoop("JumpLvl1"), JUMP2 = RawAnimation.begin().thenLoop("JumpLvl2"), JUMP3 = RawAnimation.begin().thenLoop("JumpLvl3"),
            JUMP4 = RawAnimation.begin().thenLoop("JumpLvl4"), JUMP5 = RawAnimation.begin().thenLoop("JumpLvl5");
    /** 跳ぶ動きの段(レベル 1〜30 を 5 段に。SWEM の JumpLvl1〜5)。 */
    private static final RawAnimation[] JUMPS = {JUMP1, JUMP2, JUMP3, JUMP4, JUMP5};
    /** 動きを切り替える速さ(ブロック/刻み): 歩く・速歩・駈歩・襲歩。 */
    private static final double MOVE_WALK = 0.02, MOVE_TROT = 0.12, MOVE_CANTER = 0.2, MOVE_GALLOP = 0.28;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** 乗り手のクライアントで数えるスタミナ・疲れ・加速の割合・ダッシュ(攻撃ボタンを押している間。client/mount/MountInput)。 */
    private double stamina = -1;
    private boolean tired, dashHeld, dashing;
    private double ramp;
    /** サーバー: 笛の記録の印、送っていない乗った距離。 */
    private UUID mountId = new UUID(0, 0);
    private double pendingMeters;
    /** サーバー: 前の刻みの位置(乗った距離)。 */
    @Nullable
    private Vec3 lastPos;

    public MountEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level);
        setTamed(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return createBaseHorseAttributes().add(Attributes.MOVEMENT_SPEED, MountRules.speed(1)).add(Attributes.JUMP_STRENGTH, MountRules.jump(1))
                .add(Attributes.STEP_HEIGHT, MountRules.STEP_HEIGHT);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(COAT, MountRules.COATS.get(0));
        b.define(LEVEL, 1);
        b.define(NAME, "");
        b.define(STAR, 1);
    }

    /** 逃げた馬(トビンの頼み。RunawayHorse): ついていく人。持ち主は居ない。 */
    @Nullable
    private UUID leader;

    /** 逃げた馬にする(サーバー)。 */
    public void runaway(ServerPlayer p, String coat) {
        leader = p.getUUID();
        entityData.set(COAT, coat);
        applyLevel(1);
    }

    @Nullable
    public UUID leader() {
        return leader;
    }

    /** 逃げた馬は保存しない(入り直すと持ち主の無い馬が草原に残り、新しく出た馬と紛れていた。2026-11-16)。 */
    @Override
    public boolean shouldBeSaved() {
        return leader == null && super.shouldBeSaved();
    }

    /** 逃げた馬は草を食んで立ち止まらない(ついてこない不具合。依頼者の報告 2026-11-16)。 */
    @Override
    public boolean isImmobile() {
        return leader != null ? isDeadOrDying() : super.isImmobile();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new FollowLeaderGoal());
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    /** 逃げた馬: ついていく人のそばへ歩く(離れていれば)。 */
    private final class FollowLeaderGoal extends net.minecraft.world.entity.ai.goal.Goal {
        /** 歩く人に遅れない速さ(1.4 では草を食む間に引き離された。2026-11-16)。 */
        private static final double START = 4, STOP = 2.5, SPEED = 2.0;

        FollowLeaderGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Nullable
        private Player target() {
            return leader == null ? null : level().getPlayerByUUID(leader);
        }

        @Override
        public boolean canUse() {
            Player t = target();
            return t != null && !isVehicle() && distanceTo(t) > START;
        }

        @Override
        public boolean canContinueToUse() {
            Player t = target();
            return t != null && !isVehicle() && distanceTo(t) > STOP;
        }

        @Override
        public void tick() {
            Player t = target();
            if (t == null) return;
            getLookControl().setLookAt(t, 10F, getMaxHeadXRot());
            if (tickCount % 10 == 0) getNavigation().moveTo(t, SPEED);
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---- 持ち主・育ち

    /** 見本の毛色にする(クライアントだけの飾り。カジノの景品交換所の一覧で見せる馬)。 */
    public void showCoat(String coat) {
        entityData.set(COAT, MountRules.knownCoat(coat) ? coat : MountRules.COATS.get(0));
    }

    /** 笛の記録を写す(サーバー。呼んだ時と、記録が変わった時)。 */
    public void setup(ServerPlayer owner, MountRecord r) {
        setOwnerUUID(owner.getUUID());
        mountId = r.id();
        entityData.set(COAT, MountRules.knownCoat(r.coat()) ? r.coat() : MountRules.COATS.get(0));
        entityData.set(NAME, r.name());
        entityData.set(STAR, MountRules.clampStar(r.star()));
        applyLevel(r.level());
    }

    public UUID mountId() {
        return mountId;
    }

    /** 名前(空なら毛色の名前を出す)。 */
    public String mountName() {
        return entityData.get(NAME);
    }

    public int star() {
        return entityData.get(STAR);
    }

    /** レベルを写す(速さ・跳ぶ力)。 */
    public void applyLevel(int level) {
        entityData.set(LEVEL, level);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(MountRules.speed(level));
        getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(MountRules.jump(level));
    }

    public String coat() {
        return entityData.get(COAT);
    }

    public int mountLevel() {
        return entityData.get(LEVEL);
    }

    public boolean ownedBy(Player p) {
        UUID o = getOwnerUUID();
        return o != null && o.equals(p.getUUID());
    }

    /** 乗り手のクライアントのスタミナ(HUD)。 */
    public double stamina() {
        return stamina < 0 ? staminaMax() : stamina;
    }

    public int staminaMax() {
        return MountRules.staminaMax(mountLevel());
    }

    public boolean tired() {
        return tired;
    }

    // ---- 移動専用: 傷を受けない・持ち物を開かない・繁殖しない

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean isSaddled() {
        return true;
    }

    /** 乗っている間にインベントリのキーで、馬の画面(名前・鞍袋・餌・能力)を開く。 */
    @Override
    public void openCustomInventoryScreen(Player player) {
        if (player instanceof ServerPlayer sp && ownedBy(sp)) MountMenu.open(sp, this);
    }

    @Override
    public boolean canMate(net.minecraft.world.entity.animal.Animal other) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        return Mounts.interact(sp, this, player.getItemInHand(hand)) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** 乗せる(Mounts から。持ち主だけ)。 */
    public void ride(Player player) {
        doPlayerRide(player);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.HORSE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HORSE_DEATH;
    }

    // ---- 乗っている間の動き(動かしている側で)

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        if (!isControlledByLocalInstance()) return;
        int max = staminaMax();
        if (stamina < 0) stamina = max;
        dashing = MountRules.dashes(dashHeld, input.z, tired, stamina);
        stamina = MountRules.staminaStep(stamina, max, dashing);
        if (stamina <= 0) tired = true;
        else if (tired && stamina >= max * MountRules.TIRED_RECOVER) tired = false;
        ramp = MountRules.ramp(ramp, mountLevel(), input.z > 0);
    }

    /** 速さ: 最高速 × 加速の割合 × 疲れ × ダッシュ。 */
    @Override
    protected float getRiddenSpeed(Player player) {
        double s = super.getRiddenSpeed(player) * MountRules.rampFactor(ramp);
        if (tired) s *= MountRules.TIRED_SPEED;
        if (dashing) s *= MountRules.DASH_SPEED;
        return (float) s;
    }

    /** 攻撃ボタンを押しているか(乗り手のクライアントで毎刻み。client/mount/MountInput)。 */
    public void setDashHeld(boolean held) {
        dashHeld = held;
    }

    public boolean dashing() {
        return dashing;
    }

    // ---- サーバー: 乗った距離

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        Vec3 now = position();
        if (lastPos != null && getControllingPassenger() instanceof ServerPlayer p && ownedBy(p)) {
            double dx = now.x - lastPos.x, dz = now.z - lastPos.z, step = Math.sqrt(dx * dx + dz * dz);
            // 1 刻みに大きく飛んだ分(転移など)は数えない
            if (step < MAX_STEP) pendingMeters += step;
            if (tickCount % FLUSH == 0 && pendingMeters > 0) {
                Mounts.ridden(p, mountId, pendingMeters);
                pendingMeters = 0;
            }
        }
        lastPos = now;
    }

    // ---- 見た目の動き(GeckoLib)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 4, state -> {
            if (isInWater()) return state.setAndContinue(SWIM);
            double dx = getX() - xo, dz = getZ() - zo, v = Math.sqrt(dx * dx + dz * dz);
            if (!onGround() && isVehicle() && getDeltaMovement().y > 0.05) return state.setAndContinue(JUMPS[MountRules.jumpStage(mountLevel()) - 1]);
            if (v < MOVE_WALK) return state.setAndContinue(IDLE);
            float yaw = getYRot() * ((float) Math.PI / 180F);
            if (-Math.sin(yaw) * dx + Math.cos(yaw) * dz < 0) return state.setAndContinue(BACK);
            if (v < MOVE_TROT) return state.setAndContinue(WALK);
            if (v < MOVE_CANTER) return state.setAndContinue(TROT);
            return state.setAndContinue(v < MOVE_GALLOP ? CANTER : GALLOP);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
