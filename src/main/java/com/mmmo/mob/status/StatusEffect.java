package com.mmmo.mob.status;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 状態異常(毒・燃焼・凍結・感電・出血・スタン)。継続の傷は最大体力の割合。プレイヤーは継続の傷で死なない(体力 1 で止まる)。
 * 動けなくなる効果(凍結・スタン)と、受ける傷の増加(感電)は Statuses が受け持つ。
 */
public class StatusEffect extends MobEffect {

    public enum Kind { POISON, BURN, FREEZE, SHOCK, BLEED, STUN }

    /** 継続の傷: 間隔(tick)と最大体力に対する割合。 */
    public static final int POISON_INTERVAL = 20, BURN_INTERVAL = 10, BLEED_INTERVAL = 20;
    public static final float POISON_RATIO = 0.03F, BURN_RATIO = 0.015F, BLEED_RATIO = 0.012F;
    /** 出血は動いていると倍。 */
    public static final float BLEED_MOVING_MULT = 2F;
    /** 継続の傷の倍率: ボスと精鋭は弱める(依頼者の決定 2026-11-15。最大体力の割合なので、体力の多い相手ほど効きすぎる)。プレイヤーがかけた物には掛けない(2026-11-25)。 */
    public static final float BOSS_DOT = 0.25F, ELITE_DOT = 0.5F;
    /** プレイヤーがかけた継続の傷: かけた人の攻撃力に対する 1 秒の割合 × 段(依頼者の決定 2026-11-25。前は敵の最大体力の割合で、ボスも約 27 秒で倒せた)。 */
    public static final float POISON_ATTACK = 0.15F, BURN_ATTACK = 0.15F, BLEED_ATTACK = 0.12F;

    public final Kind kind;

    public StatusEffect(Kind kind, int color) {
        super(MobEffectCategory.HARMFUL, color);
        this.kind = kind;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return switch (kind) {
            case POISON -> duration % POISON_INTERVAL == 0;
            case BURN -> duration % BURN_INTERVAL == 0;
            case BLEED -> duration % BLEED_INTERVAL == 0;
            default -> false;
        };
    }

    @Override
    public boolean applyEffectTick(LivingEntity e, int amplifier) {
        Player by = e instanceof Player ? null : kind == Kind.POISON ? Statuses.sourceOf(e, com.mmmo.core.registry.ModEffects.POISON)
                : kind == Kind.BURN ? Statuses.sourceOf(e, com.mmmo.core.registry.ModEffects.BURN) : kind == Kind.BLEED ? Statuses.sourceOf(e, com.mmmo.core.registry.ModEffects.BLEED) : null;
        if (by != null) {
            float dmg = (float) (by.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * attackShare(kind, e) * (amplifier + 1)
                    * com.mmmo.passive.Passives.statusDamageScale(e));
            if (dmg > 0) com.mmmo.combat.EnvHurt.own(e, kind == Kind.BURN ? e.damageSources().onFire() : e.damageSources().magic(), dmg);
            return true;
        }
        float ratio = switch (kind) {
            case POISON -> POISON_RATIO;
            case BURN -> BURN_RATIO;
            case BLEED -> BLEED_RATIO * (e.getDeltaMovement().horizontalDistanceSqr() > 1.0E-3 ? BLEED_MOVING_MULT : 1F);
            default -> 0F;
        };
        if (e instanceof com.mmmo.mob.MmmoMob m) ratio *= roleScale(m.def().role());
        float dmg = Math.max(1F, e.getMaxHealth() * ratio * (amplifier + 1) * com.mmmo.passive.Passives.statusDamageScale(e));   // 呪印(パッシブ)
        if (e instanceof Player && e.getHealth() <= dmg) dmg = e.getHealth() - 1F;
        if (dmg > 0) com.mmmo.combat.EnvHurt.own(e, kind == Kind.BURN ? e.damageSources().onFire() : e.damageSources().magic(), dmg);
        return true;
    }

    /** プレイヤーがかけた継続の傷の、1 回(間隔ごと)の攻撃力に対する割合(純関数。出血は動いていると倍)。 */
    public static float attackShare(Kind kind, LivingEntity e) {
        return switch (kind) {
            case POISON -> POISON_ATTACK * POISON_INTERVAL / 20F;
            case BURN -> BURN_ATTACK * BURN_INTERVAL / 20F;
            case BLEED -> BLEED_ATTACK * BLEED_INTERVAL / 20F * (e.getDeltaMovement().horizontalDistanceSqr() > 1.0E-3 ? BLEED_MOVING_MULT : 1F);
            default -> 0F;
        };
    }

    /** 役割ごとの継続の傷の倍率。 */
    public static float roleScale(com.mmmo.core.balance.MobRole role) {
        return role == com.mmmo.core.balance.MobRole.BOSS ? BOSS_DOT : role == com.mmmo.core.balance.MobRole.ELITE ? ELITE_DOT : 1F;
    }
}
