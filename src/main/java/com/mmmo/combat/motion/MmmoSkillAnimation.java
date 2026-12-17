package com.mmmo.combat.motion;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.skill.SkillRunner;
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
 * スキルと必殺技の動き。近接の当たり判定は持たず、動きの表の「当たりの始まり」の tick に SkillRunner.release を呼ぶ(効果は SkillEffects)。
 * 再生速度の固定とヒットストップは MmmoAttackAnimation と同じ。
 */
public class MmmoSkillAnimation extends AttackAnimation {

    private final MotionTiming timing;

    public MmmoSkillAnimation(MotionTiming m, AnimationManager.AnimationAccessor<? extends MmmoSkillAnimation> accessor) {
        super(m.transition(), m.antic(), m.preDelay(), m.contact(), m.recovery(), null, Armatures.BIPED.get().toolR, accessor, Armatures.BIPED);
        this.timing = m;
        this.addProperty(AnimationProperty.AttackAnimationProperty.ATTACK_SPEED_FACTOR, 0F);
        this.addProperty(AnimationProperty.StaticAnimationProperty.PLAY_SPEED_MODIFIER,
                (animation, entitypatch, speed, prevElapsed, elapsed) -> animation.isLinkAnimation() ? speed : HitStop.playSpeed(entitypatch.getOriginal(), speed));
    }

    public MotionTiming timing() {
        return timing;
    }

    @Override
    protected void hurtCollidingEntities(LivingEntityPatch<?> entitypatch, float prevElapsedTime, float elapsedTime, EntityState prevState, EntityState state, Phase phase) {
        if (prevState.attacking() || entitypatch.isLogicalClient()) return;
        SkillRunner.release(entitypatch.getOriginal());
    }

    @Override
    protected SoundEvent getSwingSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        return timing.grade() == HitGrade.LIGHT ? ModSounds.SWING_LIGHT.get() : ModSounds.SWING_HEAVY.get();
    }

    @Override
    protected SoundEvent getHitSound(LivingEntityPatch<?> entitypatch, Phase phase) {
        return null;
    }

    @Override
    protected void spawnHitParticle(ServerLevel world, LivingEntityPatch<?> attacker, Entity hit, Phase phase) {
    }
}
