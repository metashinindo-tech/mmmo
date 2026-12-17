package com.mmmo.mob;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.skill.SkillEffects;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.world.damagesource.DamageSource;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;

/** 受けた傷の段階(崩しの量を決める)。本作の攻撃は動きの表・弾・スキルから、他は軽い攻撃とみなす。 */
public final class HitGrades {

    /** 段階ごとの崩しの量(強靱を削る量)。強攻撃は大きく削る(指示書「強靱を大きく削る」)。 */
    public static final float POISE_LIGHT = 1F, POISE_HEAVY = 4F, POISE_ULTIMATE = 12F;

    private HitGrades() {}

    public static HitGrade of(DamageSource source) {
        if (SkillEffects.applying()) return SkillEffects.currentGrade();
        if (source.getDirectEntity() instanceof MagicBolt b) return b.grade();
        if (source instanceof SpellDamageSource) return HitGrade.HEAVY;
        if (source instanceof EpicFightDamageSource ef && ef.getAnimation() != null) {
            MotionTiming m = Motions.timingOf(ef.getAnimation().registryName());
            if (m != null) return m.grade();
        }
        return HitGrade.LIGHT;
    }

    /** 強攻撃(スキル・呪文ではない重い一撃)か。守りの構えを崩す。 */
    public static boolean isHeavyAttack(DamageSource source) {
        return !SkillEffects.applying() && !(source instanceof SpellDamageSource) && of(source) == HitGrade.HEAVY;
    }

    /** スキル(呪文を含む)の傷か。溜めの構えを崩す。 */
    public static boolean isSkill(DamageSource source) {
        return SkillEffects.applying() || source instanceof SpellDamageSource;
    }

    public static float poiseDamage(HitGrade g) {
        return switch (g) {
            case LIGHT -> POISE_LIGHT;
            case HEAVY -> POISE_HEAVY;
            default -> POISE_ULTIMATE;
        };
    }
}
