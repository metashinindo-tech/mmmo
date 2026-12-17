package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 砂泳ぎ(カルム荒野 Lv20〜26)。砂を泳ぐ魚と蜥蜴の間の獣。背びれは雷で溶けた砂のガラスの刃。
 * 技: 噛みつき(パリィ可)/ 潜り(パリィ不可。砂に潜って相手の足元まで泳ぎ、跳び出して打ち上げる。相手の足元に印)/ 砂吐き(弾。当たると少し遅くなる)。
 * 攻略の答え: 潜りは印が出たら横へ避け、跳び出した後の隙に打つ。噛みつきはパリィで返す。
 */
public class SandSwimmer extends MmmoMob {

    public static final String ID = "sand_swimmer";
    /** 潜りの速さ(ブロック/tick)。 */
    public static final double DIVE_SPEED = 0.42;
    /** 砂の色。 */
    public static final int SAND_COLOR = 0xD8BC84;

    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;

    public SandSwimmer(EntityType<? extends SandSwimmer> type, Level level) {
        super(type, level);
    }

    @Override
    public double fxScale() {
        return G;
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE8C890;
    }

    @Override
    public double preferredMin() {
        return 2.5 * G;
    }

    @Override
    public double preferredMax() {
        return 7.0 * G;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6 * G).cooldown(30).weight(4).timing(8, 3, 8).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6 * G, 45, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.SALMON_FLOP, 1F, 0.6F);
        });
        Move dive = Move.of("dive").range(4, 12).cooldown(140).weight(3).timing(16, 16, 20).grade(HitGrade.HEAVY)
                .unparryable().marker(1.6 * G, true).sign(SAND_COLOR);
        dive.onStart((m, t) -> Moves.sound(m, SoundEvents.SAND_BREAK, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), DIVE_SPEED);
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 0.8, SAND_COLOR);
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.3 * G))
                        if (m.markOnce("hit" + e.getId())) {
                            Moves.hit(m, dive, e, Moves.atk(m, 1.5F), Vec3.ZERO, 0.7);
                            Moves.fx(m, MobFx.Kind.SHOCKWAVE, e.position(), 1.4, SAND_COLOR);
                            m.setMoveVec(Vec3.ZERO);
                        }
                });
        Move spit = Move.of("spit").range(4, 12).cooldown(70).weight(3).timing(12, 2, 12).grade(HitGrade.LIGHT);
        spit.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.8F);
            if (b != null) {
                b.setColor(SAND_COLOR);
                b.setOnHit(e -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1)));
            }
            Moves.sound(m, SoundEvents.SAND_HIT, 1F, 0.5F);
        });
        return List.of(bite, dive, spit);
    }
}
