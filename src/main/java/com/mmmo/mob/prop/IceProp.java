package com.mmmo.mob.prop;

import com.mmmo.Mmmo;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 壊せる氷の物(2026-11-25。氷晶の飛竜のレイドの大技。依頼者の選択: 氷結の檻 = 仲間が檻を壊して救出、凍てつく星 = 星を壊す)。
 * 世界のブロックではなく生き物の扱い(プレイヤーの通常攻撃・スキル・打撃演出・傷の数字がそのまま通る)。動かず、押されず、保存しない。
 * 傷はプレイヤーの側からだけ入る。壊れた時・時間切れは持ち主(mob/kinds/FrostWyvern)が決める。持ち主が居なくなると消える。
 * 見た目は立体の結晶(client/fx/IcePropRenderer)。体力が減ると結晶が欠けていき、残り時間が少ないと明滅する。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public class IceProp extends LivingEntity implements Enemy {

    public static final String ID = "ice_prop";
    /** 種類: 氷の檻・凍てつく星(氷晶の飛竜)、恨みの綱(恨みの鯨の銛の綱。氷ではないが、壊せる物として同じ仕組みを使う: 2026-11-25)。 */
    public static final byte CAGE = 0, STAR = 1, ROPE = 2;
    /** 星座の鎖の錨(星降りの大角羊。2026-11-25): 地面に刺さった星の水晶。END_B = つながれた人。壊すと鎖が切れる。 */
    public static final byte CHAIN = 3;
    /** 燃える鎖の杭(灰に沈む王の綱引き。2026-12-08): 場の縁に刺さった鉄の杭。END_B = 王(杭の頭から王へ鎖が張る)。壊すと鎖が外れる。 */
    public static final byte STAKE = 4;
    public static final int STAKE_COLOR = 0xFF7840;
    public static final int CHAIN_COLOR = 0xB4C8FF;
    public static final int ROPE_COLOR = 0xB8AE9C;
    public static final int COLOR = 0x8CE6FF;
    /** 持ち主が見つからないまま待つ長さ(tick)。残り時間がこれより少ないと明滅する。 */
    public static final int ORPHAN_TICKS = 40, WARN_TICKS = 60;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(IceProp.class, EntityDataSerializers.BYTE);
    /** 寿命(tick。出てからこの長さで時間切れ。0 = 無い)。 */
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(IceProp.class, EntityDataSerializers.INT);
    /** 綱の両端の物(主と、繋がれた人)の番号。描画が綱を張るのに使う。 */
    private static final EntityDataAccessor<Integer> END_A = SynchedEntityData.defineId(IceProp.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> END_B = SynchedEntityData.defineId(IceProp.class, EntityDataSerializers.INT);
    private static final EntityDimensions CAGE_SIZE = EntityDimensions.fixed(1.9F, 2.7F), STAR_SIZE = EntityDimensions.fixed(3.2F, 3.2F), ROPE_SIZE = EntityDimensions.fixed(1.5F, 1.5F), CHAIN_SIZE = EntityDimensions.fixed(1.3F, 3.0F),
            STAKE_SIZE = EntityDimensions.fixed(1.2F, 2.4F);

    @Nullable
    private UUID owner, held;
    private int orphan;
    @Nullable
    private ServerBossEvent bar;
    /** クライアント: 前に見えていた欠片の数(減ったら欠ける演出)。 */
    public int shownPieces = -1;

    public IceProp(EntityType<? extends IceProp> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, CAGE);
        builder.define(LIFE, 0);
        builder.define(END_A, -1);
        builder.define(END_B, -1);
    }

    public void setEnds(Entity a, Entity b) {
        entityData.set(END_A, a.getId());
        entityData.set(END_B, b.getId());
    }

    public int endA() {
        return entityData.get(END_A);
    }

    public int endB() {
        return entityData.get(END_B);
    }

    /** 出す前に決める: 種類・体力・寿命・持ち主・閉じ込める人(檻だけ)。 */
    public void setup(byte kind, float hp, int life, UUID owner, @Nullable UUID held) {
        entityData.set(KIND, kind);
        entityData.set(LIFE, life);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1F, hp));
        setHealth(getMaxHealth());
        this.owner = owner;
        this.held = held;
        refreshDimensions();
        if (kind == STAR) {
            bar = new ServerBossEvent(getName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
        }
    }

    public byte kind() {
        return entityData.get(KIND);
    }

    public int life() {
        return entityData.get(LIFE);
    }

    @Nullable
    public UUID held() {
        return held;
    }

    /** 閉じ込めた・つないだ相手そのもの(覚えておく。世界の一覧に居ないテスト用の人でも引ける)。 */
    @Nullable
    private LivingEntity heldRef;

    public void hold(LivingEntity e) {
        heldRef = e;
        held = e.getUUID();
    }

    @Nullable
    public LivingEntity heldEntity(ServerLevel sl) {
        if (heldRef != null && !heldRef.isRemoved()) return heldRef;
        return held != null && sl.getEntity(held) instanceof LivingEntity le ? le : null;
    }

    /** 残り時間が少ない(明滅する)。 */
    public boolean warning() {
        return life() > 0 && tickCount > life() - WARN_TICKS;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return kind() == STAR ? STAR_SIZE : kind() == ROPE ? ROPE_SIZE : kind() == CHAIN ? CHAIN_SIZE : kind() == STAKE ? STAKE_SIZE : CAGE_SIZE;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable(kind() == STAR ? "entity.mmmo.ice_star" : kind() == ROPE ? "entity.mmmo.grudge_rope" : kind() == CHAIN ? "entity.mmmo.star_anchor"
                : kind() == STAKE ? "entity.mmmo.ash_stake" : "entity.mmmo.ice_cage");
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) return;
        Entity o = owner == null ? null : ((ServerLevel) level()).getEntity(owner);
        if (o == null || !o.isAlive()) {
            if (++orphan > ORPHAN_TICKS) discard();
        } else orphan = 0;
        if (bar != null) bar.setProgress(getHealth() / getMaxHealth());
    }

    /** 傷はプレイヤーの側(本人・召喚した物)からだけ。敵どうしの技や環境では減らない。 */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity by = source.getEntity();
        if (level().isClientSide || by == null || by instanceof Enemy || !isAlive()) return false;
        boolean hit = super.hurt(source, amount);
        if (hit && isAlive() && level() instanceof ServerLevel sl) {
            if (kind() == STAKE) {
                // 杭を叩いた手応え: 火の粉と鉄の音
                MobFx.play(sl, MobFx.Kind.BURST, position().add(0, getBbHeight() * 0.6, 0), 0.6, STAKE_COLOR);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.8F, 1.2F + random.nextFloat() * 0.4F);
                return true;
            }
            if (kind() == ROPE) {
                // 綱を叩いた手応え: 繊維が散り、綱の軋む音
                MobFx.play(sl, MobFx.Kind.STARS, position().add(0, getBbHeight() * 0.5, 0), 0.6, ROPE_COLOR);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.HOSTILE, 1.6F, 0.6F + random.nextFloat() * 0.4F);
                return true;
            }
            // 叩いた手応え: 欠片が飛び、硝子の音
            MobFx.play(sl, MobFx.Kind.ICE_SHATTER, position().add(0, getBbHeight() * 0.5, 0), 0.35, kind() == CHAIN ? CHAIN_COLOR : COLOR);
            sl.playSound(null, getX(), getY(), getZ(), kind() == CHAIN ? SoundEvents.AMETHYST_BLOCK_HIT : SoundEvents.GLASS_HIT, SoundSource.HOSTILE, 1.2F, 0.7F + random.nextFloat() * 0.5F);
        }
        return hit;
    }

    /** 壊れた: 持ち主へ知らせて、砕けて消える(倒れる動きは無い。経験値も落とし物も無い)。 */
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel sl) {
            shatter(sl, kind() == STAR ? 1.8 : 1.2);      // 綱も 1.2
            if (owner != null && sl.getEntity(owner) instanceof Owner o) o.onPropBroken(this, source.getEntity() instanceof Player p ? p : null);
        }
        discard();
    }

    /** 砕ける演出と音。 */
    public void shatter(ServerLevel sl, double size) {
        if (kind() == STAKE) {
            MobFx.play(sl, MobFx.Kind.FIRE_BLAST, position().add(0, 1, 0), size, STAKE_COLOR);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 2.5F, 0.5F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_BREAK, SoundSource.HOSTILE, 1.5F, 0.7F);
            return;
        }
        if (kind() == ROPE) {
            MobFx.play(sl, MobFx.Kind.DUST, position(), size, ROPE_COLOR);
            MobFx.play(sl, MobFx.Kind.STARS, position().add(0, getBbHeight() * 0.5, 0), size, ROPE_COLOR);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.HOSTILE, 2.5F, 0.6F);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 2F, 0.6F);
            return;
        }
        MobFx.play(sl, MobFx.Kind.ICE_SHATTER, position().add(0, getBbHeight() * 0.5, 0), size, kind() == CHAIN ? CHAIN_COLOR : COLOR);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.5F, 0.55F);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 2F, 0.8F);
    }

    /** 持ち主(壊れた事を受け取る)。 */
    public interface Owner {
        void onPropBroken(IceProp prop, @Nullable Player by);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (bar != null) bar.removeAllPlayers();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (bar != null) bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bar != null) bar.removePlayer(player);
    }

    // ---- 閉じ込められた人

    /** その人を閉じ込めている檻(無ければ null)。 */
    @Nullable
    public static IceProp cageOf(LivingEntity e) {
        if (e.level().isClientSide) return null;
        for (IceProp p : e.level().getEntitiesOfClass(IceProp.class, e.getBoundingBox().inflate(3), q -> q.isAlive() && q.kind() == CAGE && e.getUUID().equals(q.held))) return p;
        return null;
    }

    /** 檻の中の人は、檻が守る(動けないので、他の技の傷は受けない。時間切れの傷は檻から直に入る: FrostWyvern)。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return;
        if (event.getSource().getDirectEntity() instanceof IceProp) return;
        if (cageOf(p) != null) event.setCanceled(true);
    }

    // ---- 生き物としての決まり(動かない・押されない・保存しない)

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity other) {}

    @Override
    protected void doPush(Entity other) {}

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    protected void playHurtSound(DamageSource source) {}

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

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }
}
