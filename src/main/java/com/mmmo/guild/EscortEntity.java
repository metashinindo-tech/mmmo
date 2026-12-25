package com.mmmo.guild;

import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.npc.NpcEntity;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/** ギルドの護衛の依頼人(guild/Escorts)。受けた人について歩き、敵に襲われる(プレイヤーの攻撃は受けない)。保存しない(消えたら依頼は失敗)。 */
public class EscortEntity extends NpcEntity {

    public static final String ID = "escort";
    /** ついて行く距離(これより離れると歩き出す)と、諦めて待つ距離。 */
    public static final double FOLLOW = 4, GIVE_UP = 64;
    /**
     * 歩く速さ(依頼者の指摘 2026-11-17「護衛の足遅い」。前は 1.0 で、プレイヤーの歩きより遅かった)。
     * 敵と同じく、実際の速さは (移動の速さ × 倍率)² に比例する(プレイヤーの歩き = 0.1 × 0.98、走り = その 1.3 倍)。
     * ふだんは PACE(プレイヤーの走りと同じくらい)、CATCH_UP より離れたら RUSH で追いつく。
     */
    public static final double SPEED = 0.3, PACE = 1.2, RUSH = 1.5, CATCH_UP = 12;

    /** 離れている距離での倍率(純関数)。 */
    public static double speedFor(double distance) {
        return distance > CATCH_UP ? RUSH : PACE;
    }
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.npc.idle"), WALK = RawAnimation.begin().thenLoop("animation.npc.walk");

    @Nullable
    private UUID owner;

    public EscortEntity(EntityType<? extends EscortEntity> type, Level level) {
        super(type, level);
        setInvulnerable(false);
    }

    public static EscortEntity create(Level level, ServerPlayer owner, String skin, int level0) {
        EscortEntity e = new EscortEntity(ModEntityTypes.ESCORT.get(), level);
        e.setIdentity(ID, skin);
        e.owner = owner.getUUID();
        e.setCustomName(Component.translatable("mmmo.guild.escort_name"));
        e.setCustomNameVisible(true);
        var hp = e.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(Escorts.health(level0));
        e.setHealth(e.getMaxHealth());
        return e;
    }

    /** 依頼の場面の人(quest/Scenes)。follow するまで動かない。 */
    public static EscortEntity still(Level level, String skin) {
        EscortEntity e = new EscortEntity(ModEntityTypes.ESCORT.get(), level);
        e.setIdentity(ID, skin);
        return e;
    }

    public void follow(ServerPlayer p) {
        owner = p.getUUID();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, SPEED).add(Attributes.FOLLOW_RANGE, GIVE_UP);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Follow());
        super.registerGoals();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) Escorts.talk(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** 敵の攻撃は受ける。プレイヤー(と創造の攻撃以外の味方)からは受けない。 */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.getEntity() instanceof Player;
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> state.setAndContinue(state.isMoving() ? WALK : IDLE)));
    }

    /** 受けた人について歩く。 */
    private class Follow extends Goal {
        private int again;

        Follow() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Nullable
        private Player target() {
            return owner == null ? null : level().getPlayerByUUID(owner);
        }

        @Override
        public boolean canUse() {
            Player p = target();
            return p != null && distanceTo(p) > FOLLOW && distanceTo(p) < GIVE_UP;
        }

        @Override
        public boolean canContinueToUse() {
            Player p = target();
            return p != null && distanceTo(p) > FOLLOW - 1.5 && distanceTo(p) < GIVE_UP;
        }

        @Override
        public void tick() {
            Player p = target();
            if (p == null) return;
            getLookControl().setLookAt(p, 10F, getMaxHeadXRot());
            if (--again <= 0) {
                again = 10;
                getNavigation().moveTo(p, speedFor(distanceTo(p)));
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }
}
