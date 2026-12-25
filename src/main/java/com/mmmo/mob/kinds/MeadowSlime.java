package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 草原スライム(リーフェ平原 Lv1〜3)。最初の相手。
 * 技: 体当たり(パリィ可)/ 押し潰し(溜めの構え。足元の赤い印へ跳んで落ちる。避ける)。
 * 3 つ目の技(2026-12-24): hops = 小跳ね(最後の着地を打つ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 押し潰しの溜めの間にスキルを当てると崩れる。毒は効かない。
 */
public class MeadowSlime extends MmmoMob {

    public static final String ID = "meadow_slime";

    /** 粘液の色。 */
    public static final int SLIME_COLOR = 0x7CD66B;

    public MeadowSlime(EntityType<? extends MeadowSlime> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public com.mmmo.combat.hit.HitMaterial hitMaterial() {
        return com.mmmo.combat.hit.HitMaterial.SLIME;
    }

    @Override
    public int hitColor() {
        return 0x8FE36A;
    }

    @Override
    public double preferredMax() {
        return 2.5;
    }

    @Override
    protected List<Move> buildMoves() {
        Move tackle = Move.of("tackle").range(0, 3.2).cooldown(40).weight(3).timing(12, 4, 10).grade(HitGrade.LIGHT);
        tackle.onFire((m, t) -> {
            Moves.leapAt(m, t.position(), 0.55, 0.25);
            Moves.sound(m, SoundEvents.SLIME_JUMP, 0.8F, 1.2F);
        }).active((m, t, k) -> {
            if (Moves.touch(m, t, 0.3) && m.markOnce("hit")) Moves.hit(m, tackle, t, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.4), 0.15);
        });
        // 印の所へ跳んで落ちる(2026-12-23。前は構えの初めの場所へ跳び、届く前の空中で潰しの判定が出た)
        Move slam = Move.of("slam").range(1.5, 5).cooldown(120).weight(2).timing(16, 6, 18).grade(HitGrade.HEAVY)
                .stance(Stance.CHARGE).marker(2.5, true).unparryable().sign(SLIME_COLOR);
        slam.onFire((m, t) -> {
                    m.setMoveVec(t.position());
                    Moves.sound(m, SoundEvents.SLIME_JUMP, 1F, 0.7F);
                })
                .active((m, t, k) -> {
                    Moves.arc(m, m.moveVec(), 2.0, k, Moves.POUNCE_TICKS);
                    if (k == Moves.POUNCE_TICKS) {
                        m.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                        Moves.quake(m, slam, m.moveVec(), 2.5, Moves.atk(m, 1.6F), 0.6, 0.3, ModEffects.POISON, 60);
                        Moves.fx(m, MobFx.Kind.SLIME, m.moveVec(), 2.5, SLIME_COLOR);
                        Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.2F, 0.6F);
                    }
                });
        return List.of(tackle, slam,
                com.mmmo.mob.ai.ThirdMoves.hops("hops", 2, 8, 3, 1.3, 0.55F, 12, 18, 160, SLIME_COLOR, com.mmmo.mob.fx.MobFx.Kind.SLIME, net.minecraft.sounds.SoundEvents.SLIME_JUMP, null, 0));
    }
}
