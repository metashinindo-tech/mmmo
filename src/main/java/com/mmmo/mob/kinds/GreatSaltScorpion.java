package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 塩晶の大蠍(カルム荒野の精鋭 Lv26〜30)。塩の平原の主。尾の先は塩の柱の束、背の板にも塩の結晶が生える。
 * 技: 鋏の挟み(パリィ可)/ 尾の突き(パリィ不可、毒)/ 塩の雨(溜めの構え。相手の周りに印 3 つ。少し遅れて塩が降り、遅くする)/
 *     尾の薙ぎ払い(パリィ不可。自分の周りに印)。
 * 攻略の答え: 塩の雨の溜めにスキルを当てると崩れる。尾を引いたら横、尾を振り立てたら離れる。
 */
public class GreatSaltScorpion extends MmmoMob {

    public static final String ID = "great_salt_scorpion";
    public static final double RAIN_R = 2.0 * CALM_GROW, RAIN_SPREAD = 3.0 * CALM_GROW, SWEEP_R = 3.6 * CALM_GROW;
    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;
    public static final int RAIN_DELAY = 8, RAIN_FALL = 6;
    public static final int SALT_COLOR = 0xF4F0EC;

    /** 塩の雨の落ちる所(発動の時に決める。保存しない)。 */
    private final List<Vec3> rainAt = new ArrayList<>();

    public GreatSaltScorpion(EntityType<? extends GreatSaltScorpion> type, Level level) {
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
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public int hitColor() {
        return 0xFFD8E0;
    }

    @Override
    public double preferredMin() {
        return 2.5 * G;
    }

    @Override
    public double preferredMax() {
        return 5.0 * G;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 3.4 * G).cooldown(40).weight(4).timing(12, 3, 12).grade(HitGrade.HEAVY);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4 * G, 55, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.4), 0.1));
            Moves.sound(m, SoundEvents.ARMOR_EQUIP_TURTLE.value(), 1.2F, 0.8F);
        });
        Move sting = Move.of("sting").range(0, 4.2 * G).cooldown(80).weight(3).timing(16, 4, 16).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4 * G, true).sign(SALT_COLOR);
        sting.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 4.2 * G, 25, e -> Moves.hit(m, sting, e, Moves.atk(m, 1.6F), Moves.facing(m).scale(0.4), 0.1, ModEffects.POISON, 100));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 0.6F);
        });
        Move rain = Move.of("rain").range(3 * G, 14 * G).cooldown(200).weight(2).timing(20, 10, 16).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).marker(RAIN_R, true).sign(SALT_COLOR);
        rain.onFire((m, t) -> {
            GreatSaltScorpion q = (GreatSaltScorpion) m;
            q.rainAt.clear();
            Vec3 c = t.position();
            q.rainAt.add(c);
            double a = m.getRandom().nextDouble() * Math.PI * 2;
            for (int i = 1; i <= 2; i++) q.rainAt.add(c.add(Math.cos(a + i * 2.1) * RAIN_SPREAD, 0, Math.sin(a + i * 2.1) * RAIN_SPREAD));
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_BREAK, 1F, 0.6F);
        }).active((m, t, k) -> {
            GreatSaltScorpion q = (GreatSaltScorpion) m;
            for (Vec3 at : q.rainAt) {
                if (k < RAIN_DELAY) {
                    if (k == 0) Moves.marker(m, at, RAIN_R, RAIN_DELAY);
                    if (k == Math.max(0, RAIN_DELAY - RAIN_FALL)) Moves.fx(m, MobFx.Kind.RAIN, at, RAIN_R, SALT_COLOR);
                } else if (k == RAIN_DELAY) {
                    for (LivingEntity e : Moves.foes(m, at, RAIN_R))
                        if (Moves.hit(m, rain, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.05))
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                    Moves.fx(m, MobFx.Kind.DUST, at, RAIN_R * 0.8, SALT_COLOR);
                }
            }
        });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(120).weight(2).timing(16, 5, 18).grade(HitGrade.HEAVY)
                .unparryable().markerSelf(SWEEP_R).sign(SALT_COLOR);
        sweep.onFire((m, t) -> {
            Moves.quake(m, sweep, m.position(), SWEEP_R, Moves.atk(m, 1.5F), 0.8, 0.3, null, 0);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 0.6, 0), SWEEP_R, SALT_COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
        });
        return List.of(bite, sting, rain, sweep);
    }
}
