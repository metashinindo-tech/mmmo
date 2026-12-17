package com.mmmo.combat.motion;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.core.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.property.AnimationProperty;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * 自作の攻撃の動き(Epic Fight の人型)。時刻は動きの表(MotionTiming)から引く。
 * - 再生速度は固定(攻撃速度で伸び縮みさせない)。表の時刻と当たりの時刻を一致させるため。
 * - ヒットストップ中は再生を止める(HitStop)。表の windup_speed があれば、当たりの始まりまでをその倍率で流す。
 * - 命中の音と粒子は Epic Fight の物を出さず、共通の打撃演出(HitFeel)だけにする。命中の合図は MotionHits が拾う。
 * 当たり判定の形は持っている武器の物を使う(collider = null)。
 * 表に source がある時は、動きのファイル(骨のキーと補助ファイル)だけを source から読む(Epic Fight の動きをそのまま使う)。
 */
public class MmmoAttackAnimation extends AttackAnimation {

    private final MotionTiming timing;

    public MmmoAttackAnimation(MotionTiming m, AnimationManager.AnimationAccessor<? extends MmmoAttackAnimation> accessor) {
        super(m.transition(), accessor, Armatures.BIPED, phase(m));
        this.timing = m;
        if (m.source() != null) {
            ResourceLocation src = ResourceLocation.tryParse(m.source());
            if (src != null) this.setResourceLocation(src.getNamespace(), src.getPath());
            else Mmmo.LOGGER.error("動きの表: {} の source {} は名前として読めない。自作の場所を読む", m.name(), m.source());
        }
        this.addProperty(AnimationProperty.AttackAnimationProperty.ATTACK_SPEED_FACTOR, 0F);
        // 繋ぎの間(link)は止めない: 速度 0 を返すと Epic Fight が繋ぎの長さを 0 で割る
        this.addProperty(AnimationProperty.StaticAnimationProperty.PLAY_SPEED_MODIFIER,
                (animation, entitypatch, speed, prevElapsed, elapsed) -> animation.isLinkAnimation() ? speed : HitStop.playSpeed(entitypatch.getOriginal(), speed * m.speedAt(elapsed) * com.mmmo.combat.weapon.AttackSpeed.play(entitypatch.getOriginal())));
    }

    /** 当たりの区切り。二刀流の動きは左手・両手の武器で当てる(動きの表の hand)。 */
    private static Phase phase(MotionTiming m) {
        var biped = Armatures.BIPED.get();
        // 当たりの形は持っている武器の形(依頼者の指示 2026-11-24「二刀流の攻撃範囲戻して」: 同じ日に大きくした二刀流だけの形を外した)
        yesman.epicfight.api.collider.Collider shape = null;
        return switch (MotionTiming.hand(m.name())) {
            case "left" -> new Phase(0F, m.antic(), m.preDelay(), m.contact(), m.recovery(), Float.MAX_VALUE, net.minecraft.world.InteractionHand.OFF_HAND, biped.toolL, shape);
            case "both" -> new Phase(0F, m.antic(), m.preDelay(), m.contact(), m.recovery(), Float.MAX_VALUE, net.minecraft.world.InteractionHand.MAIN_HAND,
                    JointColliderPair.of(biped.toolR, shape), JointColliderPair.of(biped.toolL, shape));
            default -> new Phase(0F, m.antic(), m.preDelay(), m.contact(), m.recovery(), Float.MAX_VALUE, net.minecraft.world.InteractionHand.MAIN_HAND, biped.toolR, shape);
        };
    }

    /** 当たりの区間に入った最初の tick(サーバー): 魔剣解放の間の魔剣士は衝撃波を飛ばす(skill/JobSkills.onSwing。2026-11-25)。 */
    @Override
    protected void hurtCollidingEntities(LivingEntityPatch<?> entitypatch, float prevElapsedTime, float elapsedTime, yesman.epicfight.api.animation.types.EntityState prevState,
                                         yesman.epicfight.api.animation.types.EntityState state, Phase phase) {
        super.hurtCollidingEntities(entitypatch, prevElapsedTime, elapsedTime, prevState, state, phase);
        if (!prevState.attacking() && state.attacking() && !entitypatch.isLogicalClient() && entitypatch.getOriginal() instanceof net.minecraft.server.level.ServerPlayer p) {
            com.mmmo.skill.JobSkills.onSwing(p, timing.grade());
            missTrail(p, phase.effectiveHand(entitypatch), timing.grade());
            com.mmmo.mob.status.Drowse.onSwing(p);   // 眠っている仲間を起こす(2026-11-26)
        }
    }

    /** 攻撃した人 → 最後に当てた時刻(spawnHitParticle が当たりごとに呼ばれる)。 */
    private static final java.util.Map<Entity, Long> LAST_HIT = new java.util.WeakHashMap<>();

    /** 空振りの軌跡(依頼者の指示 2026-11-26): 当たりの区間の最初の tick に何にも当たっていなければ、武器の軌跡の合図を送る(当たった時は当たりの演出が出る)。 */
    public static void missTrail(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.InteractionHand hand, HitGrade grade) {
        Long hit = LAST_HIT.get(p);
        if (hit != null && hit == p.level().getGameTime()) return;
        if (!(p.getItemInHand(hand).getItem() instanceof com.mmmo.combat.weapon.WeaponItem w)) return;
        boolean spear = w.kind() == com.mmmo.combat.weapon.WeaponItem.Kind.SPEAR;
        com.mmmo.skill.fx.SkillFx.send(p.serverLevel(), com.mmmo.skill.fx.SkillFx.Kind.MIX, p.position(), p.getYRot(), hand == net.minecraft.world.InteractionHand.OFF_HAND ? -1F : 1F,
                spear ? com.mmmo.skill.fx.SkillFx.Kind.MIX_THRUST : com.mmmo.skill.fx.SkillFx.Kind.MIX_SWING, 0xFFFFFF, grade != HitGrade.LIGHT, p);
    }

    /** 動きの始まり。デザリアの決まり破り「逆因果」(武器)は、ここで先に傷を入れる。 */
    @Override
    public void begin(LivingEntityPatch<?> entitypatch) {
        super.begin(entitypatch);
        if (!entitypatch.isLogicalClient() && entitypatch.getOriginal() instanceof net.minecraft.server.level.ServerPlayer p) com.mmmo.desaria.Breaks.onSwing(p, timing.grade());
    }

    public MotionTiming timing() {
        return timing;
    }

    @Override
    protected SoundEvent getSwingSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        // 剣・短剣・槍の通常攻撃の振りは手本の動画に似せた音(依頼者の決定 2026-11-26)。振る手の武器で決める(二刀流の左手も)
        SoundEvent normal = com.mmmo.combat.hit.HitSounds.normalSwing(entitypatch.getOriginal().getItemInHand(phase.effectiveHand(entitypatch)));
        if (normal != null) return normal;
        return timing.grade() == HitGrade.LIGHT ? ModSounds.SWING_LIGHT.get() : ModSounds.SWING_HEAVY.get();
    }

    @Override
    protected SoundEvent getHitSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        return null;
    }

    @Override
    protected void spawnHitParticle(ServerLevel world, LivingEntityPatch<?> attacker, Entity hit, Phase phase) {
        markHit(attacker.getOriginal());
    }

    /** 当てた事の記録(空振りの見分け)。 */
    public static void markHit(Entity attacker) {
        LAST_HIT.put(attacker, attacker.level().getGameTime());
    }
}
