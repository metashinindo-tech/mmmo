package com.mmmo.npc;

import com.mmmo.core.registry.ModEntityTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * NPC(GeckoLib)。動かず、傷を受けず、プレイヤーの方を見る。話しかけると会話(DialogueRunner)。会話中は話す動き。
 * どの NPC か(名前)は同期する(名前の表示と絵の切り替え)。置くのと見張るのは NpcKeeper。
 */
public class NpcEntity extends PathfinderMob implements GeoEntity {

    private static final EntityDataAccessor<String> NPC = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> TALKING = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.npc.idle"), TALK = RawAnimation.begin().thenLoop("animation.npc.talk");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public NpcEntity(EntityType<? extends NpcEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setInvulnerable(true);
    }

    public static NpcEntity create(Level level, String npc, NpcDef def) {
        NpcEntity e = new NpcEntity(ModEntityTypes.NPC.get(), level);
        e.entityData.set(NPC, npc);
        e.entityData.set(SKIN, def.skin());
        e.setCustomName(Component.translatable(NpcDef.nameKey(npc)));
        e.setCustomNameVisible(true);
        return e;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    /** 名前と見た目を決める(会話の NPC でない者: ギルドの護衛の依頼人など)。 */
    protected void setIdentity(String npc, String skin) {
        entityData.set(NPC, npc);
        entityData.set(SKIN, skin);
    }

    public String npcId() {
        return entityData.get(NPC);
    }

    public String skin() {
        return entityData.get(SKIN);
    }

    public void setTalking(boolean t) {
        entityData.set(TALKING, t);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(NPC, "");
        builder.define(SKIN, "rina");
        builder.define(TALKING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8F, 1F));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        // しゃがんで品を持って話しかけると贈り物(親交。1 日 1 回)
        if (player instanceof ServerPlayer sp && sp.isShiftKeyDown() && !sp.getMainHandItem().isEmpty()) Affinity.gift(sp, npcId());
        else if (player instanceof ServerPlayer sp) DialogueRunner.start(sp, npcId(), this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.isCreativePlayer() || super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity e) {
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    /** 定義の場所から STRAY 以上離れた NPC は消す(NpcKeeper が場所に出し直す)。町を作り直して立つ所が動いた時、前の場所に残った者を片付ける。 */
    public static final double STRAY = 24;

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || getClass() != NpcEntity.class || (tickCount + getId()) % NpcKeeper.INTERVAL != 0) return;
        NpcDef d = NpcDefs.LOADER.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.mmmo.Mmmo.MOD_ID, npcId()));
        if (d != null && distanceToSqr(d.x() + 0.5, d.y(), d.z() + 0.5) > STRAY * STRAY) discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("MmmoNpc", npcId());
        tag.putString("MmmoSkin", skin());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(NPC, tag.getString("MmmoNpc"));
        if (tag.contains("MmmoSkin")) entityData.set(SKIN, tag.getString("MmmoSkin"));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 6, state -> state.setAndContinue(entityData.get(TALKING) ? TALK : IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
