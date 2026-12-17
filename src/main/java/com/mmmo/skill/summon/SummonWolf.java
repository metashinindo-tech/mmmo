package com.mmmo.skill.summon;

import com.mmmo.mob.GaitController;
import com.mmmo.mob.Gaits;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 召喚型デザリアの獣(願いの獣。依頼者の指示 2026-11-15: 見た目の作り直しと動きの不具合)。形と動きは tools/gen_mobs.py の summon_beast
 * (狼の骨に願いの結晶。絵は色の無い明るさで、描く時に願いの色を掛ける)。保存しない。
 * 動きは自前(前はバニラの狼の目標を借りていて、座る・迷う・届かないまま止まることがあった): 狙いがあれば駆け寄り、届けば噛みつき
 * (溜め BITE_WIND の後に当たり)、間合いが空いていれば跳びかかり。狙いが無ければ持ち主のそばへ戻る。狙いは Summons が決め、傷は Summons.strike。
 */
public class SummonWolf extends PathfinderMob implements Summoned, GeoEntity {

    public static final String KIND = "summon_beast";
    /** 噛みつきの溜め(tick。動きの表 MOVES の bite と同じ)・間隔、跳びかかりの溜め・間隔・届く距離、走る速さ、持ち主から離れて戻り始める距離。 */
    public static final int BITE_WIND = 8, BITE_EVERY = 20, LUNGE_WIND = 14, LUNGE_EVERY = 60;
    public static final double REACH = 1.6, LUNGE_MIN = 3.5, LUNGE_MAX = 7.0, RUN = 1.5, HEEL = 4.0;

    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(SummonWolf.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID owner;
    private int slot;
    private int cooldown;
    /** 溜めの残り(0 = 溜めていない)と、溜めている技。 */
    private int windup;
    private boolean lunging;
    private double gaitSpeed;
    @Nullable
    private Gaits.Gait gait;

    public SummonWolf(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(COLOR, 0xFFFFFF);
    }

    public void setup(ServerPlayer owner, int slot) {
        setup(owner, slot, 0xFFFFFF);
    }

    public void setup(ServerPlayer owner, int slot, int color) {
        this.owner = owner.getUUID();
        this.slot = slot;
        entityData.set(COLOR, color);
    }

    public int color() {
        return entityData.get(COLOR);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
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

    @Nullable
    private Player ownerPlayer() {
        return owner == null ? null : level().getPlayerByUUID(owner);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            double dx = getX() - xo, dz = getZ() - zo;
            gaitSpeed += (Math.sqrt(dx * dx + dz * dz) * 20 - gaitSpeed) * 0.3;
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown > 0) cooldown--;
        LivingEntity t = getTarget();
        if (t != null && !t.isAlive()) {
            setTarget(null);
            t = null;
        }
        if (windup > 0) {
            // 溜め: その場で相手を向く(跳びかかりは溜めの終わりに跳ぶ)
            getNavigation().stop();
            if (t != null) getLookControl().setLookAt(t, 60F, 60F);
            if (--windup == 0) release(t);
            return;
        }
        if (t != null) {
            getLookControl().setLookAt(t, 30F, 30F);
            double d = distanceTo(t) - t.getBbWidth() / 2;
            if (cooldown <= 0 && d <= REACH * getScale()) {
                start(false);
                return;
            }
            if (cooldown <= 0 && onGround() && d >= LUNGE_MIN && d <= LUNGE_MAX && random.nextInt(4) == 0) {
                start(true);
                return;
            }
            getNavigation().moveTo(t, RUN);
            return;
        }
        Player p = ownerPlayer();
        if (p != null && distanceToSqr(p) > HEEL * HEEL) getNavigation().moveTo(p, RUN * 0.9);
        else if (p != null) {
            getNavigation().stop();
            getLookControl().setLookAt(p, 20F, 20F);
        }
    }

    private void start(boolean lunge) {
        lunging = lunge;
        windup = lunge ? LUNGE_WIND : BITE_WIND;
        cooldown = lunge ? LUNGE_EVERY : BITE_EVERY;
        getNavigation().stop();
        triggerAnim("action", lunge ? "lunge" : "bite");
    }

    /** 溜めの終わり: 噛む(届いていれば当てる)か、相手へ跳ぶ(着いた時に当てる)。マナが足りなければ当てない。 */
    private void release(@Nullable LivingEntity t) {
        if (t == null || !t.isAlive()) return;
        if (lunging) {
            Vec3 d = t.position().subtract(position());
            Vec3 h = new Vec3(d.x, 0, d.z);
            if (h.lengthSqr() > 1.0E-4) setDeltaMovement(h.normalize().scale(Math.min(1.4, h.length() * 0.22)).add(0, 0.42, 0));
            hasImpulse = true;
            if (level() instanceof ServerLevel sl) com.mmmo.core.Scheduler.later(sl, 6, () -> {
                if (isAlive() && t.isAlive() && distanceTo(t) - t.getBbWidth() / 2 <= REACH * getScale() + 0.8) bite(t);
            });
            return;
        }
        if (distanceTo(t) - t.getBbWidth() / 2 <= REACH * getScale() + 0.4) bite(t);
    }

    private void bite(LivingEntity t) {
        if (!Summons.payAttack(this)) {
            cooldown = Summons.NO_MANA_WAIT;
            return;
        }
        swing(InteractionHand.MAIN_HAND);
        Summons.strike(this, t);
    }

    /** 試験用: 溜めを待たずに噛む。 */
    public boolean biteNow(LivingEntity t) {
        if (!Summons.payAttack(this)) return false;
        return Summons.strike(this, t);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl && owner != null && sl.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer p)
            Summons.lost(p, slot);
    }

    // ---- 動き(GeckoLib)

    private static RawAnimation anim(String name, boolean loop) {
        String full = "animation." + KIND + "." + name;
        return loop ? RawAnimation.begin().thenLoop(full) : RawAnimation.begin().thenPlay(full);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation idle = anim("idle", true), death = RawAnimation.begin().thenPlayAndHold("animation." + KIND + ".death");
        List<Gaits.Gait> gaits = Gaits.of(KIND);
        java.util.Map<String, RawAnimation> loops = new java.util.HashMap<>();
        // 歩容は速さで選び、再生の速さを実際の移動の速さに合わせる(MmmoMob と同じ)
        controllers.add(new GaitController<>(this, "move", 5, state -> {
            GaitController<SummonWolf> ctl = (GaitController<SummonWolf>) state.getController();
            if (isDeadOrDying()) {
                ctl.rate(1.0);
                return state.setAndContinue(death);
            }
            if (gaits.isEmpty() || gaitSpeed < Gaits.STOP_SPEED) {
                gait = null;
                ctl.rate(1.0);
                return state.setAndContinue(idle);
            }
            gait = Gaits.pick(gaits, gaitSpeed, gait);
            ctl.rate(Gaits.rate(gait, gaitSpeed));
            return state.setAndContinue(loops.computeIfAbsent(gait.anim(), n -> anim(n, true)));
        }));
        AnimationController<SummonWolf> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String n : new String[] {"bite", "lunge", "howl"}) action.triggerableAnim(n, anim(n, false));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
