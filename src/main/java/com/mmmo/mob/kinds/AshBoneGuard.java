package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 灰骨の衛兵(灰都の雑魚 Lv54〜58。2026-11-29)。焼けた宮殿の近衛兵の骨。左の前腕は溶けた宮殿の鉄の門と一つになり、門がそのまま盾。
 * 肋の中で願いの火が燃える。
 * 技: 斬り(2 連の袈裟。パリィ可)/ 盾打ち(門を前へ押し出して踏み込む。パリィ不可、押し返す)。
 * 攻略の答え: 前からの傷は門が受けて FRONT_MULT 倍、横と後ろは 1 倍。倒れると肋の火が弾けて、すぐ周りが燃える(DEATH_R)。数値は私の判断の初期値。
 */
public class AshBoneGuard extends MmmoMob {

    public static final String ID = "ash_bone_guard";
    /** 大きさの倍率(tools/gen_mobs.py の ASH_GUARD_K と同じ)。 */
    public static final double K = 1.15;
    public static final float FRONT_MULT = 0.6F;
    public static final double COMBO_R = 3.0 * K, BASH_R = 3.2 * K, DEATH_R = 2.5;
    /** 斬りの当たりの tick(発動の始めから。動きの 1 太刀目・2 太刀目)。 */
    public static final int CUT1 = 2, CUT2 = 8;
    public static final int BURN_SECONDS = 2;

    public AshBoneGuard(EntityType<? extends AshBoneGuard> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFF8A3C;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 1.5;
    }

    @Override
    public double preferredMax() {
        return 3.0;
    }

    @Override
    public float weakness(DamageSource source) {
        return "front".equals(directionOf(source)) ? FRONT_MULT : 1F;
    }

    @Override
    protected List<Move> buildMoves() {
        Move combo = Move.of("combo").range(0, COMBO_R).cooldown(40).weight(4).timing(12, 14, 14).grade(HitGrade.LIGHT);
        combo.active((m, t, k) -> {
            if (k != CUT1 && k != CUT2) return;
            Moves.cone(m, Moves.facing(m), COMBO_R, 70, e -> Moves.hit(m, combo, e, Moves.atk(m, 0.8F), Moves.facing(m).scale(0.3), 0.1));
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), COMBO_R, 0xFF8A3C);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 0.7F);
        });
        Move bash = Move.of("bash").range(0, BASH_R).cooldown(80).weight(3).timing(14, 6, 16).grade(HitGrade.HEAVY).unparryable().sign(0xFF6A30);
        bash.onFire((m, t) -> {
            Moves.dash(m, Moves.facing(m), 0.6);
            Moves.cone(m, Moves.facing(m), BASH_R, 50, e -> Moves.hit(m, bash, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(1.1), 0.3));
            Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(1.5)), 1.5);
            Moves.sound(m, SoundEvents.IRON_DOOR_CLOSE, 1.2F, 0.6F);
        });
        return List.of(combo, bash);
    }

    /** 倒れた時: 肋の願いの火が弾けて、すぐ周りの相手を焼く。 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide || summoned()) return;
        Moves.fx(this, MobFx.Kind.FIRE_BLAST, position().add(0, 1.2, 0), DEATH_R, 0xFF8A3C);
        Moves.sound(this, SoundEvents.BLAZE_SHOOT, 1F, 0.6F);
        for (LivingEntity e : Moves.foes(this, position(), DEATH_R)) {
            e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.4F));
            e.igniteForSeconds(BURN_SECONDS);
        }
    }
}
