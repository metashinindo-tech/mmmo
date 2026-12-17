package com.mmmo.skill.puppet;

import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.GaitController;
import com.mmmo.mob.Gaits;
import com.mmmo.mob.Taunt;
import com.mmmo.skill.fx.SkillFx;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 傀儡子の傀儡(依頼者の指示 2026-11-17)。盾の傀儡(puppet_guard)と術の傀儡(puppet_mage)。形と動きは tools/gen_mobs.py の _puppet(ゴブリンの骨)。保存しない。
 * 動きは自前(召喚型デザリアの獣 SummonWolf と同じ作り): 狙いは Puppets.pickTarget、溜め(動きの表 MOVES の windup)の後に当てる。
 * 攻撃モード: 盾 = 近づいて斬る、術 = 離れて弾を撃つ。
 * 補助モード: 盾 = 挑発が主(斬るのは間隔を空ける)、術 = 回復 → 補助(高揚)→ することが無ければ弾。
 * LIFE tick で消える。持ち主が居なくなった・倒れた時も消える。
 */
public class Puppet extends PathfinderMob implements GeoEntity {

    public static final String GUARD = "puppet_guard", MAGE = "puppet_mage";
    /** 消えるまで(1 分)。 */
    public static final int LIFE = 1200;
    /** 溜め(tick。tools/gen_mobs.py の MOVES と同じ): 斬る・弾・挑発と詠唱。 */
    public static final int SLASH_WIND = 10, BOLT_WIND = 10, CHANT_WIND = 6;
    /** 間隔(tick): 斬る(攻撃 / 補助)、弾(攻撃 / 補助)、挑発、回復、補助。 */
    public static final int SLASH_EVERY = 30, SLASH_EVERY_SUPPORT = 80, BOLT_EVERY = 40, BOLT_EVERY_SUPPORT = 60, TAUNT_EVERY = 160, HEAL_EVERY = 100, BUFF_EVERY = 300;
    /** 挑発: 届く距離・続く tick・傀儡の受ける傷の軽減。 */
    public static final double TAUNT_RANGE = 8.0;
    public static final int TAUNT_TICKS = 100;
    public static final float TAUNT_GUARD = 0.3F;
    /** 回復: 体力がこの割合を切った味方を、最大体力のこの割合だけ戻す。届く距離。 */
    public static final double HEAL_BELOW = 0.8, HEAL = 0.06, SUPPORT_RANGE = 12.0;
    /** 補助(高揚 1 段 = 攻撃力と呪文の強さ +10%)の続く tick。 */
    public static final int BUFF_TICKS = 200;
    /** 斬りの届く距離、術の傀儡が止まる距離・撃てる距離、走る速さ、持ち主から離れて戻り始める距離・呼び戻す距離。 */
    /** 術の傀儡は敵からこれより近いと下がる(依頼者の指示 2026-11-17: 適度に距離を取る)。 */
    public static final double MAGE_KEEP = 5.0, MAGE_BACK = 4.0;
    public static final double REACH = 1.8, MAGE_STAND = 8.0, BOLT_RANGE = 14.0, RUN = 1.3, HEEL = 4.0, LEASH = 24.0;
    public static final int GUARD_COLOR = 0x6ED6FF, MAGE_COLOR = 0xBE78FF;

    private enum Act { SLASH, BOLT, TAUNT, HEAL, BUFF }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID owner;
    /** 持ち主(クライアントへも送る: 傀儡子の画面に自分の傀儡の体力を出す。依頼者の指示 2026-12-10「傀儡子には傀儡のHP見える様にして」)。 */
    private static final net.minecraft.network.syncher.EntityDataAccessor<java.util.Optional<UUID>> OWNER_ID =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Puppet.class, net.minecraft.network.syncher.EntityDataSerializers.OPTIONAL_UUID);
    private int life = LIFE;
    private int attackWait, tauntWait, healWait, buffWait;
    private int windup;
    @Nullable
    private Act act;
    @Nullable
    private LivingEntity actOn;
    private double gaitSpeed;
    @Nullable
    private Gaits.Gait gait;

    public Puppet(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ATTACK_DAMAGE, 1).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 24);
    }

    /** 術の傀儡か(実体の種類で決まる)。 */
    public boolean mage() {
        return getType() == ModEntityTypes.PUPPET_MAGE.get();
    }

    public String kind() {
        return mage() ? MAGE : GUARD;
    }

    public int color() {
        return mage() ? MAGE_COLOR : GUARD_COLOR;
    }

    public void setup(ServerPlayer owner) {
        this.owner = owner.getUUID();
        entityData.set(OWNER_ID, java.util.Optional.of(owner.getUUID()));
    }

    @Nullable
    public UUID owner() {
        return owner != null ? owner : entityData.get(OWNER_ID).orElse(null);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_ID, java.util.Optional.empty());
    }

    public int lifeLeft() {
        return life;
    }

    /** 試験用: 残りの tick を決める。 */
    public void setLife(int ticks) {
        life = ticks;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
    }

    /** 持ち主・仲間・呼んだ物は味方(スキルの範囲に入っても当たらない)。 */
    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof Player || other instanceof Puppet || super.isAlliedTo(other);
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
        if (!(level() instanceof ServerLevel level)) return;
        ServerPlayer p = Puppets.ownerOf(this);
        if (--life <= 0 || p == null || !p.isAlive() || p.level() != level) {
            Puppets.vanish(this);
            return;
        }
        if (attackWait > 0) attackWait--;
        if (tauntWait > 0) tauntWait--;
        if (healWait > 0) healWait--;
        if (buffWait > 0) buffWait--;
        if (distanceToSqr(p) > LEASH * LEASH) {
            teleportTo(p.getX(), p.getY(), p.getZ());
            getNavigation().stop();
        }
        if (tickCount % Puppets.TICK == 0) setTarget(Puppets.pickTarget(p, this));
        LivingEntity t = getTarget();
        if (t != null && !t.isAlive()) {
            setTarget(null);
            t = null;
        }
        if (windup > 0) {
            getNavigation().stop();
            LivingEntity face = actOn != null ? actOn : t;
            if (face != null && face != this) getLookControl().setLookAt(face, 60F, 60F);
            if (--windup == 0) release(level, p);
            return;
        }
        boolean support = Puppets.mode(p) == Puppets.Mode.SUPPORT;
        if (mage() ? stepMage(level, p, t, support) : stepGuard(level, p, t, support)) return;
        if (t != null) {
            getLookControl().setLookAt(t, 30F, 30F);
            double d = distanceTo(t) - t.getBbWidth() / 2;
            if (mage() && d < MAGE_KEEP) {
                // 近すぎる: 敵から離れる向きへ下がる(持ち主の方へ寄せる)
                net.minecraft.world.phys.Vec3 away = position().subtract(t.position()).multiply(1, 0, 1);
                net.minecraft.world.phys.Vec3 toOwner = p.position().subtract(position()).multiply(1, 0, 1);
                if (away.lengthSqr() < 1e-4) away = toOwner;
                net.minecraft.world.phys.Vec3 dir = away.normalize().add(toOwner.lengthSqr() > 1e-4 ? toOwner.normalize().scale(0.3) : net.minecraft.world.phys.Vec3.ZERO).normalize();
                net.minecraft.world.phys.Vec3 to = position().add(dir.scale(MAGE_BACK));
                getNavigation().moveTo(to.x, getY(), to.z, RUN);
            } else if (!mage() || d > MAGE_STAND || !hasLineOfSight(t)) getNavigation().moveTo(t, RUN);
            else getNavigation().stop();
            return;
        }
        if (distanceToSqr(p) > HEEL * HEEL) getNavigation().moveTo(p, RUN);
        else {
            getNavigation().stop();
            getLookControl().setLookAt(p, 20F, 20F);
        }
    }

    /** 盾の傀儡の行い。始めたら true。 */
    private boolean stepGuard(ServerLevel level, ServerPlayer p, @Nullable LivingEntity t, boolean support) {
        if (support && tauntWait <= 0 && Puppets.foeNear(this, TAUNT_RANGE)) {
            tauntWait = TAUNT_EVERY;
            return begin(Act.TAUNT, null, CHANT_WIND, "guard");
        }
        if (t != null && attackWait <= 0 && distanceTo(t) - t.getBbWidth() / 2 <= REACH) {
            attackWait = support ? SLASH_EVERY_SUPPORT : SLASH_EVERY;
            return begin(Act.SLASH, t, SLASH_WIND, "slash");
        }
        return false;
    }

    /** 術の傀儡の行い。補助モードは 回復 → 補助 → 弾 の順に、できる物をする。 */
    private boolean stepMage(ServerLevel level, ServerPlayer p, @Nullable LivingEntity t, boolean support) {
        if (support) {
            if (healWait <= 0) {
                LivingEntity hurt = Puppets.mostHurt(p, this, SUPPORT_RANGE, HEAL_BELOW);
                if (hurt != null) {
                    healWait = HEAL_EVERY;
                    return begin(Act.HEAL, hurt, CHANT_WIND, "guard");
                }
            }
            if (buffWait <= 0 && (t != null || Puppets.foeNear(p, SUPPORT_RANGE))) {
                buffWait = BUFF_EVERY;
                return begin(Act.BUFF, null, CHANT_WIND, "guard");
            }
        }
        if (t != null && attackWait <= 0 && distanceTo(t) <= BOLT_RANGE && hasLineOfSight(t)) {
            attackWait = support ? BOLT_EVERY_SUPPORT : BOLT_EVERY;
            return begin(Act.BOLT, t, BOLT_WIND, "throw");
        }
        return false;
    }

    private boolean begin(Act a, @Nullable LivingEntity on, int wind, String anim) {
        act = a;
        actOn = on;
        windup = wind;
        getNavigation().stop();
        triggerAnim("action", anim);
        return true;
    }

    /** 溜めの終わり。 */
    private void release(ServerLevel level, ServerPlayer p) {
        Act a = act;
        LivingEntity on = actOn;
        act = null;
        actOn = null;
        if (a == null) return;
        switch (a) {
            case SLASH -> {
                if (on != null && on.isAlive() && distanceTo(on) - on.getBbWidth() / 2 <= REACH + 0.6) strike(level, p, on);
            }
            case BOLT -> {
                if (on != null && on.isAlive() && !cast(level, p, on)) shoot(p, on);
            }
            case TAUNT -> taunt(level);
            case HEAL -> {
                if (on != null && on.isAlive()) heal(level, on);
            }
            case BUFF -> buff(level, p);
        }
    }

    /** 斬る。倒した時の経験値と依頼は持ち主の物(先に持ち主の印を付ける)。 */
    public boolean strike(ServerLevel level, ServerPlayer p, LivingEntity t) {
        if (!Puppets.foe(t)) return false;
        swing(InteractionHand.MAIN_HAND);
        t.setLastHurtByPlayer(p);
        HitFeel.play(level, this, t, HitFeel.hitPos(this, t), HitGrade.LIGHT, color());
        t.invulnerableTime = 0;
        return t.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    /**
     * 術の傀儡は Iron's Spells の呪文を唱える(依頼者の指示 2026-11-23)。呪文は spells() から順に。傷は 1 回ごとにこの傀儡の攻撃力に揃える(Puppets.onSpellHit)。
     * 唱えられなければ false(弾を撃つ)。
     */
    public boolean cast(ServerLevel level, ServerPlayer p, LivingEntity t) {
        if (!Puppets.foe(t)) return false;
        setTarget(t);
        t.setLastHurtByPlayer(p);
        // 呪文は向いている先へ飛ぶので、狙いへ向ける
        net.minecraft.world.phys.Vec3 d = t.getEyePosition().subtract(getEyePosition());
        float yaw = (float) (Math.toDegrees(Math.atan2(-d.x, d.z)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
        setYRot(yaw);
        setYHeadRot(yaw);
        yBodyRot = yaw;
        setXRot(pitch);
        java.util.List<String> spells = spells();
        if (spells.isEmpty()) return false;
        String id = spells.get(spellTurn++ % spells.size());
        var spell = io.redspace.ironsspellbooks.api.registry.SpellRegistry.getSpell(net.minecraft.resources.ResourceLocation.parse(id));
        if (spell == null || spell == io.redspace.ironsspellbooks.api.registry.SpellRegistry.none()) return false;
        var magic = new io.redspace.ironsspellbooks.api.magic.MagicData(true);
        try {
            if (!spell.checkPreCastConditions(level, SPELL_LEVEL, this, magic)) return false;
            spell.onCast(level, SPELL_LEVEL, this, io.redspace.ironsspellbooks.api.spells.CastSource.MOB, magic);
        } catch (RuntimeException e) {
            com.mmmo.Mmmo.LOGGER.warn("傀儡の呪文 {} を唱えられない: {}", id, e.toString());
            return false;
        }
        swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /**
     * 術の傀儡の呪文: 魔導士の呪文のスキル(基本と専用のうち Iron's Spells の呪文の物。15 種)を順に(依頼者の指示 2026-11-27。前は 5 種)。
     * 隕石・魔力の盾のような自作の技は入らない。定義から毎回作る(データの読み込みの後で変わるので static に持たない)。
     */
    public static java.util.List<String> spells() {
        com.mmmo.playerclass.ClassDef mage = com.mmmo.playerclass.ClassDefs.of(com.mmmo.playerclass.ClassDefs.MAGE);
        java.util.List<String> out = new java.util.ArrayList<>();
        java.util.List<String> all = new java.util.ArrayList<>(mage.skills());
        all.addAll(mage.exclusive());
        for (String sid : all) {
            com.mmmo.skill.SkillDef d = com.mmmo.skill.SkillDefs.of(sid);
            if (d != null && com.mmmo.skill.SkillDef.SPELL.equals(d.effect()) && d.spell().contains(":") && !out.contains(d.spell())) out.add(d.spell());
        }
        return out;
    }
    public static final int SPELL_LEVEL = 1;
    private int spellTurn;

    /** 弾を撃つ(威力 = この傀儡の攻撃力)。 */
    @Nullable
    public MagicBolt shoot(ServerPlayer p, LivingEntity t) {
        if (!Puppets.foe(t)) return null;
        setTarget(t);
        t.setLastHurtByPlayer(p);
        MagicBolt b = MagicBolt.shoot(this, HitGrade.LIGHT, 1F);
        if (b == null) return null;
        b.setColor(color());
        b.setOnHit(hit -> hit.setLastHurtByPlayer(p));
        return b;
    }

    /** 挑発: 周りの敵の狙いを自分へ向け、その間は受ける傷を減らす。引きつけた数。 */
    public int taunt(ServerLevel level) {
        SkillFx.send(level, SkillFx.Kind.TAUNT, position(), getYRot(), (float) TAUNT_RANGE, 0, color(), false);
        return Taunt.apply(level, this, TAUNT_RANGE, TAUNT_TICKS, TAUNT_GUARD);
    }

    /** 回復。 */
    public void heal(ServerLevel level, LivingEntity on) {
        on.heal((float) (on.getMaxHealth() * HEAL));
        SkillFx.send(level, SkillFx.Kind.HEAL, on.position(), on.getYRot(), 1.2F, 0, color(), false);
    }

    /** 補助: 近くの持ち主・仲間・傀儡に高揚。掛けた数。 */
    public int buff(ServerLevel level, ServerPlayer p) {
        List<LivingEntity> allies = Puppets.allies(p, this, SUPPORT_RANGE);
        for (LivingEntity a : allies) a.addEffect(new MobEffectInstance(ModEffects.FERVOR, BUFF_TICKS, 0, false, true, true));
        SkillFx.send(level, SkillFx.Kind.AURA, position(), getYRot(), 1.5F, 0, color(), false);
        return allies.size();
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

    // ---- 動き(GeckoLib)

    private RawAnimation anim(String name, boolean loop) {
        String full = "animation." + kind() + "." + name;
        return loop ? RawAnimation.begin().thenLoop(full) : RawAnimation.begin().thenPlay(full);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation idle = anim("idle", true), death = RawAnimation.begin().thenPlayAndHold("animation." + kind() + ".death");
        List<Gaits.Gait> gaits = Gaits.of(kind());
        java.util.Map<String, RawAnimation> loops = new java.util.HashMap<>();
        // 歩容は速さで選び、再生の速さを実際の移動の速さに合わせる(MmmoMob・SummonWolf と同じ)
        controllers.add(new GaitController<>(this, "move", 5, state -> {
            GaitController<Puppet> ctl = (GaitController<Puppet>) state.getController();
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
        AnimationController<Puppet> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String n : new String[] {"slash", "throw", "guard"}) action.triggerableAnim(n, anim(n, false));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
