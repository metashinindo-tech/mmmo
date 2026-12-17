package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 平原狼(リーフェ平原 Lv2〜5)。群れで回り込む。
 * 技: 噛みつき(パリィ可、出血)/ 飛びかかり(攻めの構え。着地の後に長い隙)/ 遠吠え(周りの狼が速くなる)。
 * 攻略の答え: 飛びかかりをパリィすると崩れる。避けても着地の隙に打てる。
 */
public class PlainsWolf extends MmmoMob {

    public static final String ID = "plains_wolf";
    /** 遠吠えが届く範囲と、速くなる時間。 */
    public static final double HOWL_RANGE = 12;
    public static final int HOWL_TICKS = 100;

    public PlainsWolf(EntityType<? extends PlainsWolf> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE8D9B0;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 4.5;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1, ModEffects.BLEED, 40));
            Moves.sound(m, SoundEvents.WOLF_GROWL, 0.8F, 1.3F);
        });
        Move lunge = Move.of("lunge").range(3, 8).cooldown(100).weight(3).timing(14, 6, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.8F))
                .onFire((m, t) -> Moves.leapAt(m, t.position(), Math.min(1.1, m.distanceTo(t) / 5.0), 0.35))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.4) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2);
                });
        Move howl = Move.of("howl").range(0, 12).cooldown(400).weight(1).timing(10, 20, 4)
                .when((m, t) -> !m.level().getEntitiesOfClass(PlainsWolf.class, m.getBoundingBox().inflate(HOWL_RANGE), w -> w != m).isEmpty());
        howl.onFire((m, t) -> {
            Moves.sound(m, SoundEvents.WOLF_HOWL, 1.2F, 1.0F);
            for (PlainsWolf w : m.level().getEntitiesOfClass(PlainsWolf.class, new AABB(m.blockPosition()).inflate(HOWL_RANGE))) {
                w.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, HOWL_TICKS, 1));
                if (w.getTarget() == null) w.setTarget(t);
            }
        });
        return List.of(bite, lunge, howl);
    }
}
