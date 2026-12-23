package com.mmmo.combat.motion;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.property.AnimationProperty;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.EntityState;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * 弾を撃つ動き(杖の通常攻撃など)。Epic Fight のコンボに並べられるよう攻撃の動きとして登録するが、近接の当たり判定は持たない。
 * 動きの表の「当たりの始まり」(pre_delay)の tick に、弾(MagicBolt)を1発撃つ。命中の打撃演出は弾が出す。
 * 再生速度の固定とヒットストップは MmmoAttackAnimation と同じ。
 */
public class MmmoShotAnimation extends AttackAnimation {

    private final MotionTiming timing;

    public MmmoShotAnimation(MotionTiming m, AnimationManager.AnimationAccessor<? extends MmmoShotAnimation> accessor) {
        super(m.transition(), m.antic(), m.preDelay(), m.contact(), m.recovery(), null, Armatures.BIPED.get().toolR, accessor, Armatures.BIPED);
        this.timing = m;
        this.addProperty(AnimationProperty.AttackAnimationProperty.ATTACK_SPEED_FACTOR, 0F);
        this.addProperty(AnimationProperty.StaticAnimationProperty.PLAY_SPEED_MODIFIER,
                (animation, entitypatch, speed, prevElapsed, elapsed) -> animation.isLinkAnimation() ? speed : HitStop.playSpeed(entitypatch.getOriginal(), speed * com.mmmo.combat.weapon.AttackSpeed.play(entitypatch.getOriginal())));
    }

    public MotionTiming timing() {
        return timing;
    }

    /** 近接の当たり判定の代わりに、当たりの区間へ入った最初の tick に弾を撃つ(サーバーのみ)。 */
    @Override
    protected void hurtCollidingEntities(LivingEntityPatch<?> entitypatch, float prevElapsedTime, float elapsedTime, EntityState prevState, EntityState state, Phase phase) {
        if (prevState.attacking() || entitypatch.isLogicalClient()) return;
        // 傀儡子の奥義「傀儡化」の間は、弾の代わりに傀儡の技(斬撃か呪文。依頼者の指示 2026-12-12)
        if (entitypatch.getOriginal() instanceof net.minecraft.server.level.ServerPlayer sp && com.mmmo.skill.puppet.Puppets.selfStrike(sp, timing.grade())) return;
        // 弓: 矢の色。溜め射ち(BowCharge)は溜めた分だけ速く遠くへ飛び(速さは撃つ時に決める: MagicBolt.shoot)、引き切ったら貫く。それ以外の強い射ちは貫く
        MagicBolt.ChargeShot shot = MagicBolt.chargeShotOf(entitypatch.getOriginal());
        boolean bow = com.mmmo.combat.weapon.WeaponItem.is(entitypatch.getOriginal().getMainHandItem(), com.mmmo.combat.weapon.WeaponItem.Kind.BOW);
        MagicBolt bolt = MagicBolt.shoot(entitypatch.getOriginal(), timing.grade(), MagicBolt.chargeScaleOf(entitypatch.getOriginal()), 0F, bow && shot != null ? shot.speed() : 1F);
        if (bolt != null && entitypatch.getOriginal() instanceof net.minecraft.world.entity.player.Player) bolt.setNoHitStop();   // 通常攻撃はヒットストップなし(2026-12-23)
        if (bolt != null && com.mmmo.combat.weapon.WeaponTypes.throwing(entitypatch.getOriginal())) com.mmmo.skill.ThrownBlades.onThrow(entitypatch.getOriginal(), bolt);   // 投刃士の刃(2026-11-27)
        if (bolt != null && bow) {
            bolt.setColor(MagicBolt.ARROW_COLOR);
            if (shot != null) {
                bolt.setPierce(shot.pierce());
                bolt.setFullCharge(shot.pierce());   // 最大まで溜めた(BowCharge は満タンの時だけ貫く)
            } else {
                bolt.setPierce(timing.grade() == com.mmmo.combat.hit.HitGrade.HEAVY);
            }
        }
    }

    @Override
    protected SoundEvent getSwingSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        // 弓はバニラの弓の音(依頼者の指示 2026-11-16)
        if (com.mmmo.combat.weapon.WeaponItem.is(entitypatch.getOriginal().getMainHandItem(), com.mmmo.combat.weapon.WeaponItem.Kind.BOW)) return net.minecraft.sounds.SoundEvents.ARROW_SHOOT;
        // 投刃士の刃は投げる音(依頼者が選んだ 5 番: 2026-12-10)
        if (com.mmmo.combat.weapon.WeaponTypes.throwing(entitypatch.getOriginal())) return ModSounds.BLADE_THROW.get();
        return timing.grade() == HitGrade.LIGHT ? ModSounds.CAST_LIGHT.get() : ModSounds.CAST_HEAVY.get();
    }

    @Override
    protected SoundEvent getHitSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        return null;
    }

    @Override
    protected void spawnHitParticle(ServerLevel world, LivingEntityPatch<?> attacker, Entity hit, Phase phase) {
    }
}
