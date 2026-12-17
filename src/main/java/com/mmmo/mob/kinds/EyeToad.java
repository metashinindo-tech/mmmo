package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.status.Statuses;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 蓮の目玉蛙(ノクト湿地 Lv44〜47)。蓮の葉に腹這い、背に無数の目玉を持つ大蛙。願い「探究」の裏返し = 覗く。
 * 技: 舌(長く伸びて当たった相手を引き寄せる。パリィ可)/ 跳ねつぶし(相手の足元に印。跳んで落ちる)/ 覗き込み(溜めの構え。視線の届く範囲の相手の動きが鈍る)。
 * 攻略の答え: 舌はパリィで返す。跳ねつぶしは印の外へ。覗き込みは溜めの間にスキルで崩すか、範囲の外へ出る。
 */
public class EyeToad extends MmmoMob {

    public static final String ID = "eye_toad";
    /** 舌の届く距離、跳ねつぶしの半径、覗き込みの半径、技の色。 */
    public static final double TONGUE_R = 8.0, STOMP_R = 2.8, GAZE_R = 6.0;
    public static final int GAZE_COLOR = 0xC8E060;

    public EyeToad(EntityType<? extends EyeToad> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.SLIME;
    }

    @Override
    public int hitColor() {
        return 0xC8E060;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move tongue = Move.of("tongue").range(3, TONGUE_R).cooldown(60).weight(4).timing(12, 3, 12).grade(HitGrade.LIGHT);
        tongue.onFire((m, t) -> {
            if (Moves.flat(m.position(), t.position()).length() > 0 && m.position().distanceTo(t.position()) <= TONGUE_R) {
                if (Moves.hit(m, tongue, t, Moves.atk(m, 1.0F), Vec3.ZERO, 0)) {
                    Vec3 pull = Moves.flat(t.position(), m.position()).scale(0.9);
                    t.setDeltaMovement(pull.x, 0.2, pull.z);
                    t.hurtMarked = true;
                }
            }
            Moves.sound(m, SoundEvents.FROG_TONGUE, 1.2F, 0.8F);
        });
        Move stomp = Move.of("stomp").range(3, 10).cooldown(120).weight(3).timing(20, 10, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(STOMP_R, true).sign(GAZE_COLOR);
        stomp.onStart((m, t) -> Moves.sound(m, SoundEvents.FROG_LONG_JUMP, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(t.position()))
                .active((m, t, k) -> {
                    Vec3 at = m.moveVec();
                    if (k < 6) {
                        if (k == 0) Moves.marker(m, at, STOMP_R, 6);
                    } else if (k == 6) {
                        Moves.quake(m, stomp, at, STOMP_R, Moves.atk(m, 1.5F), 0.3, 0.5, null, 0);
                        Moves.fx(m, MobFx.Kind.SHOCKWAVE, at, STOMP_R, GAZE_COLOR);
                        Moves.sound(m, SoundEvents.FROG_STEP, 1.4F, 0.7F);
                    }
                });
        Move gaze = Move.of("gaze").range(0, GAZE_R).cooldown(150).weight(3).timing(24, 10, 20).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(GAZE_R).sign(GAZE_COLOR);
        gaze.onFire((m, t) -> {
            for (LivingEntity e : Moves.foes(m, m.position(), GAZE_R)) {
                Moves.hit(m, gaze, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
            }
            Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 1.2, 0), GAZE_R, GAZE_COLOR);
            Moves.sound(m, SoundEvents.FROG_AMBIENT, 1.4F, 0.5F);
        });
        return List.of(tongue, stomp, gaze);
    }
}
