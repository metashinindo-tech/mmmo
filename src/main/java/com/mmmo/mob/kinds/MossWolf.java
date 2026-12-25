package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 苔狼(エルダ大森林 Lv10〜14)。群れで動く。仲間が打たれると、近くの苔狼が全部その相手へ向かう。
 * 技: 噛みつき(パリィ可)/ 跳びかかり(パリィ不可。相手の足元に印。避ける。着地の後に長い隙)。
 * 3 つ目の技(2026-12-24): cry = 呼び声(近くの同じ種類が急ぐ。溜めをスキルで崩す)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 跳びかかりは横へ避けて着地の隙に打つ。群れの外側から 1 匹ずつ引き剥がす。
 */
public class MossWolf extends MmmoMob {

    public static final String ID = "moss_wolf";
    /** 群れを呼ぶ範囲(ブロック)。 */
    public static final double PACK_RANGE = 14;

    public MossWolf(EntityType<? extends MossWolf> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xA8D080;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 5.0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !level().isClientSide && source.getEntity() instanceof LivingEntity by && by != this) {
            for (MossWolf w : level().getEntitiesOfClass(MossWolf.class, getBoundingBox().inflate(PACK_RANGE), w -> w != this && w.isAlive()))
                if (w.getTarget() == null) w.setTarget(by);
        }
        return ok;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.WOLF_GROWL, 0.8F, 1.1F);
        });
        Move lunge = Move.of("lunge").range(2.6, 5.5).cooldown(90).weight(3).timing(16, 6, 14).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4, true).sign(0x9BC46A);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.7F))
                .onFire((m, t) -> Moves.aimPounce(m, t, 0))
                .active((m, t, k) -> {
                    Moves.pounce(m, k);
                    if (Moves.touch(m, t, 0.4) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2);
                });
        return List.of(bite, lunge,
                com.mmmo.mob.ai.ThirdMoves.cry("cry", 14, 14, 10, 260, 0x8FBF6A, net.minecraft.sounds.SoundEvents.WOLF_HOWL));
    }
}
