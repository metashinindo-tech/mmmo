package com.mmmo.mob.prop;

import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.kinds.SunkenAshKing;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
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
 * 灰の王の手(依頼者の指示 2026-12-08「HP半分まではエリアを使ったギミック戦で攻撃は一で当てよう」)。
 * 王が場の外に居る間(SunkenAshKing.outside)、叩きつけ・床崩し・火柱・呼び出し・掴み上げの後に、場の床の灰から突き出た手が少しの間残る。
 * 手に入れた傷はそのまま王へ回り(手首の弱点の倍率。SunkenAshKing.hurtFromHand)、手そのものは減らない・倒れない。
 * 世界のブロックではなく生き物の扱い(通常攻撃・スキル・矢・打撃演出がそのまま通る。IceProp と同じ)。動かず、押されず、保存しない。
 * 見た目は王の前腕と手(tools/gen_king_hand.py。描画は王と同じ 2.5 倍: client/fx/KingHandRenderer)。動き: 突き出る → 灰を掻く → 沈む。
 * 打たれた傷が王の最大体力の BREAK を超えると、手は打ち崩されて沈む(王の灰の竜巻が 1 本消える。2026-12-08「10」)。
 * 影の手(SHADOW。2026-12-08「14」): 床下を這う影として一人を追う。影の上で止まると掴まれる。追われていない人が影を打つと浮き上がり、打てる手になる。
 */
public class KingHand extends LivingEntity implements Enemy, GeoEntity {

    public static final String ID = "ash_king_hand";
    /** 突き出る動きと沈む動きの長さ(tick。tools/gen_king_hand.py の EMERGE・SINK と同じ)。 */
    public static final int EMERGE_TICKS = 10, SINK_TICKS = 15;
    /** 当たりの箱(ブロック)。 */
    public static final float WIDTH = 3.0F, HEIGHT = 2.6F;
    /** 持ち主が見つからないまま待つ長さ(tick)。 */
    public static final int ORPHAN_TICKS = 40;
    /** 打ち崩される傷(王の最大体力に対して)。 */
    public static final float BREAK = 0.02F;
    /** 影の手: 追う速さ(ブロック/tick。歩きより遅い)・掴む半径・止まっていて掴まれるまで(tick)・影の当たりの箱の高さ。 */
    public static final double SHADOW_SPEED = 0.16, SHADOW_R = 1.4;
    public static final int SHADOW_HOLD = 10;
    public static final float SHADOW_HEIGHT = 0.7F;
    public static final byte HAND = 0, SHADOW = 1;
    /** 寿命(この tick で消える。最後の SINK_TICKS は沈む)。 */
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(KingHand.class, EntityDataSerializers.INT);
    /** 手か影か。 */
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(KingHand.class, EntityDataSerializers.BYTE);
    /** 今の姿になった tick(突き出る動きの始まり)。 */
    private static final EntityDataAccessor<Integer> BORN = SynchedEntityData.defineId(KingHand.class, EntityDataSerializers.INT);

    @Nullable
    private UUID owner;
    @Nullable
    private SunkenAshKing ownerRef;
    private int orphan, still;
    private float taken;
    @Nullable
    private LivingEntity chased;
    private Vec3 chasedLast = Vec3.ZERO;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public KingHand(EntityType<? extends KingHand> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LIFE, 100);
        builder.define(MODE, HAND);
        builder.define(BORN, 0);
    }

    /** 出す前に決める: 持ち主と寿命(tick)。 */
    public void setup(SunkenAshKing king, int life) {
        ownerRef = king;
        owner = king.getUUID();
        entityData.set(LIFE, Math.max(EMERGE_TICKS + SINK_TICKS, life));
        setGlowingTag(true);   // 打てる物は縁を光らせる(初見の案内。2026-12-08)
    }

    /** 影の手として出す: 追う相手と寿命(tick)。 */
    public void setupShadow(SunkenAshKing king, LivingEntity target, int life) {
        setup(king, life);
        entityData.set(MODE, SHADOW);
        setGlowingTag(false);
        chased = target;
        chasedLast = target.position();
        refreshDimensions();
    }

    public byte mode() {
        return entityData.get(MODE);
    }

    public boolean shadow() {
        return mode() == SHADOW;
    }

    @Nullable
    public LivingEntity chased() {
        return chased;
    }

    /** 今の姿になってからの tick。 */
    public int age() {
        return tickCount - entityData.get(BORN);
    }

    /** 影が浮き上がって打てる手になる(残る長さ stay)。 */
    public void surface(int stay) {
        if (!shadow()) return;
        entityData.set(MODE, HAND);
        setGlowingTag(true);
        entityData.set(BORN, tickCount);
        entityData.set(LIFE, tickCount + stay);
        chased = null;
        refreshDimensions();
        if (level() instanceof ServerLevel sl) {
            MobFx.play(sl, MobFx.Kind.BURST, position().add(0, 1, 0), 1.6, SunkenAshKing.COLOR);
            MobFx.play(sl, MobFx.Kind.GROUND_RUPTURE, position(), 0F, 2.5, SunkenAshKing.ASH);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.SKELETON_HURT, SoundSource.HOSTILE, 2F, 0.4F);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MODE.equals(key)) refreshDimensions();
    }

    public int life() {
        return entityData.get(LIFE);
    }

    /** 灰へ沈み始めている(残りが SINK_TICKS 以下)。 */
    public boolean sinking() {
        return tickCount >= life() - SINK_TICKS;
    }

    /** 沈み始めさせる(王が場の真ん中へ出てきた時など)。 */
    public void sinkNow() {
        if (!sinking()) entityData.set(LIFE, tickCount + SINK_TICKS);
    }

    @Nullable
    public SunkenAshKing owner() {
        if (ownerRef != null && !ownerRef.isRemoved()) return ownerRef;
        if (owner != null && level() instanceof ServerLevel sl && sl.getEntity(owner) instanceof SunkenAshKing k) return ownerRef = k;
        return null;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return shadow() ? EntityDimensions.fixed(WIDTH, SHADOW_HEIGHT) : EntityDimensions.fixed(WIDTH, HEIGHT);
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) return;
        SunkenAshKing k = owner();
        if (k == null || !k.isAlive()) {
            if (++orphan > ORPHAN_TICKS) discard();
        } else orphan = 0;
        if (tickCount >= life()) discard();
        else if (shadow() && k != null) chase(k);
    }

    /** 影の手: 相手を追い、影の上で止まっている相手を王が掴む。 */
    private void chase(SunkenAshKing k) {
        LivingEntity t = chased;
        if (t == null || !t.isAlive() || t.level() != level()) {
            entityData.set(LIFE, Math.min(life(), tickCount + SINK_TICKS));
            return;
        }
        Vec3 to = new Vec3(t.getX() - getX(), 0, t.getZ() - getZ());
        double d = to.length();
        if (d > 1.0E-3) {
            Vec3 step = to.scale(Math.min(SHADOW_SPEED, d) / d);
            Vec3 p = k.onStageOf(position().add(step));
            setPos(p.x, p.y, p.z);
            setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            setYBodyRot(getYRot());
        }
        boolean moving = t.position().distanceTo(chasedLast) > 0.06;
        chasedLast = t.position();
        still = d <= SHADOW_R && !moving ? still + 1 : 0;
        if (level() instanceof ServerLevel sl) {
            if (tickCount % 2 == 0) {
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.1, getZ(), 3, 0.6, 0.02, 0.6, 0.005);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ASH, getX(), getY() + 0.2, getZ(), 6, 0.8, 0.1, 0.8, 0.01);
            }
            if (tickCount % 10 == 0) com.mmmo.mob.fx.Telegraphs.show(k, com.mmmo.mob.fx.Area.circle(position(), SHADOW_R), 10);
        }
        if (still >= SHADOW_HOLD && k.grabbed() == null) {
            k.shadowGrab(this, t);
            discard();
        }
    }

    /** 傷はプレイヤーの側からだけ。そのまま王へ回す(手そのものは減らない)。沈んでいる手には当たらない。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity by = source.getEntity();
        if (level().isClientSide || by == null || by instanceof Enemy || sinking() || isInvulnerableTo(source)) return false;
        SunkenAshKing k = owner();
        if (k == null) return false;
        if (shadow()) {   // 影: 追われていない人に打たれると浮き上がる(傷は王へ回さない)
            if (by == chased) return false;
            surface(SunkenAshKing.HAND_STAY);
            return true;
        }
        if (!k.hurtFromHand(this, source, amount)) return false;
        taken += amount;
        if (taken >= k.getMaxHealth() * BREAK) {   // 打ち崩された: 沈み、王の灰の竜巻が 1 本消える
            sinkNow();
            k.onHandBroken(this);
        }
        if (level() instanceof ServerLevel sl) {
            level().broadcastDamageEvent(this, source);
            MobFx.play(sl, MobFx.Kind.BURST, position().add(0, HEIGHT * 0.6, 0), 0.8, SunkenAshKing.COLOR);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.SKELETON_HURT, SoundSource.HOSTILE, 1.4F, 0.5F + random.nextFloat() * 0.2F);
        }
        return true;
    }

    @Override
    public void die(DamageSource source) {
        discard();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean isPickable() {
        return !sinking();
    }

    /** 影は床の上の影(押されない・ぶつからない)。 */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    // ---- 動き(突き出る → 灰を掻く → 沈む)

    private static final RawAnimation EMERGE = RawAnimation.begin().thenPlayAndHold("animation." + ID + ".emerge"),
            IDLE = RawAnimation.begin().thenLoop("animation." + ID + ".idle"), CRAWL = RawAnimation.begin().thenLoop("animation." + ID + ".shadow"), SINK = RawAnimation.begin().thenPlayAndHold("animation." + ID + ".sink");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> {
            if (sinking()) return state.setAndContinue(SINK);
            if (shadow()) return state.setAndContinue(CRAWL);
            if (age() < EMERGE_TICKS) return state.setAndContinue(EMERGE);
            return state.setAndContinue(IDLE);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** 動きの状態(試験用): 0 = 突き出る、1 = 残る、2 = 沈む、3 = 影。 */
    public int stage() {
        return sinking() ? 2 : shadow() ? 3 : age() < EMERGE_TICKS ? 0 : 1;
    }
}
