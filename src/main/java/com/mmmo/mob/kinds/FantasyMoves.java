package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * ファンタジーの敵 22 体(2026-12-10。tools/gen_fantasy_mobs.py が絵と動きを書く)が共有する技の型。
 * 型は 4 つ: 前の扇を打つ(swipe)、地面への衝撃(slam)、弾(bolt)、突進(charge)。数値は各敵のクラスの定数。
 */
public final class FantasyMoves {

    private FantasyMoves() {
    }

    /** 前の扇を打つ。パリィできる。 */
    public static Move swipe(String name, double range, double half, float mult, HitGrade grade, int windup, int recover, int cooldown, SoundEvent sound,
                             @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, range).cooldown(cooldown).weight(4).timing(windup, 4, recover).grade(grade);
        mv.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), range, half, e -> Moves.hit(m, mv, e, Moves.atk(m, mult), Moves.facing(m).scale(0.3), 0.05, status, statusTicks));
            Moves.sound(m, sound, 0.8F, 0.9F);
        });
        return mv;
    }

    /** 自分の周りへの衝撃。パリィできない(避ける)。 */
    public static Move slam(String name, double radius, float mult, int windup, int recover, int cooldown, int color, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, radius).cooldown(cooldown).weight(3).timing(windup, 4, recover).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(radius).sign(color);
        mv.onFire((m, t) -> {
            Moves.quake(m, mv, m.position(), radius, Moves.atk(m, mult), 0.6, 0.25, status, statusTicks);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), radius, color);
            Moves.sound(m, sound, 1.0F, 0.8F);
        });
        return mv;
    }

    /** 弾を撃つ。当たると状態(無ければ無し)。 */
    public static Move bolt(String name, double min, double max, float scale, int windup, int recover, int cooldown, int color, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(4).timing(windup, 2, recover).grade(HitGrade.LIGHT);
        mv.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, scale);
            if (b != null) {
                b.setColor(color);
                if (status != null) b.setOnHit(e -> e.addEffect(new net.minecraft.world.effect.MobEffectInstance(status, statusTicks)));
            }
            Moves.sound(m, sound, 1.0F, 1.2F);
        });
        return mv;
    }

    /** 相手へ向けて突進し、触れた相手を打つ。パリィできない(横へ避ける)。 */
    public static Move charge(String name, double min, double max, double speed, int dashTicks, float mult, int windup, int recover, int cooldown, int color,
                              SoundEvent sound) {
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, dashTicks, recover).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.ATTACK).sign(color);
        mv.onStart((m, t) -> Moves.sound(m, sound, 1.0F, 0.8F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), speed);
                    for (LivingEntity e : Moves.foes(m, m.position(), m.getBbWidth() / 2 + 1.0))
                        if (m.markOnce("hit")) Moves.hit(m, mv, e, Moves.atk(m, mult), m.moveVec().scale(0.8), 0.3);
                });
        return mv;
    }

    /** ファンタジーの敵の共通の親。種類の ID・色・距離は各クラスが定数で返す(親のコンストラクタの中でも呼ばれるので、フィールドに持たない)。 */
    abstract static class Base extends MmmoMob {
        Base(net.minecraft.world.entity.EntityType<? extends MmmoMob> type, net.minecraft.world.level.Level level) {
            super(type, level);
        }
    }
}
