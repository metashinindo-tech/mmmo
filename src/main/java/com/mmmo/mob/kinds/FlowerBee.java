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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 花蜂(リーフェの花畑と草地 Lv1〜8。依頼者の決定 2026-11-14 案 A)。腹が咲いた花になった蜂。当たり判定は地面から立つ柱で、見た目だけが浮く(迷い火と同じ)。
 * 技: 刺し(前へ突っ込む。毒。パリィ可)/ 花粉(溜めの構え。自分の周りに花粉を振りまく。毒)。
 * 3 つ目の技(2026-12-24): cry = 呼び声(近くの同じ種類が急ぐ。溜めをスキルで崩す)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 体力が少なく軽い。花粉の溜めにスキルを当てると崩れる。刺しの後に離れる前が狙い目。
 */
public class FlowerBee extends MmmoMob {

    public static final String ID = "flower_bee";
    public static final double STING_SPEED = 0.45, POLLEN_R = 3.0;
    public static final int STING_POISON = 60, POLLEN_POISON = 80;
    public static final int POLLEN_COLOR = 0xFFE05A;

    public FlowerBee(EntityType<? extends FlowerBee> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xF0B0C8;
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
    protected List<Move> buildMoves() {
        Move sting = Move.of("sting").range(1.5, 5).cooldown(50).weight(4).timing(10, 6, 10).grade(HitGrade.LIGHT);
        sting.onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), STING_SPEED);
                    for (LivingEntity e : Moves.foes(m, m.position(), 1.2))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, sting, e, Moves.atk(m, 1.0F), m.moveVec().scale(0.3), 0.05, ModEffects.POISON, STING_POISON);
                    if (k == 5) m.setMoveVec(Vec3.ZERO);
                });
        Move pollen = Move.of("pollen").range(0, 2.6).cooldown(140).weight(3).timing(16, 4, 16).grade(HitGrade.LIGHT)
                .unparryable().stance(Stance.CHARGE).markerSelf(POLLEN_R).sign(POLLEN_COLOR);
        pollen.onFire((m, t) -> {
            Moves.quake(m, pollen, m.position(), POLLEN_R, Moves.atk(m, 0.8F), 0.3, 0.1, ModEffects.POISON, POLLEN_POISON);
            Moves.fx(m, MobFx.Kind.SPORES, m.position().add(0, 1.0, 0), POLLEN_R, POLLEN_COLOR);
            Moves.sound(m, SoundEvents.BEE_STING, 1F, 0.8F);
        });
        return List.of(sting, pollen,
                com.mmmo.mob.ai.ThirdMoves.cry("cry", 10, 16, 10, 260, POLLEN_COLOR, net.minecraft.sounds.SoundEvents.BEE_LOOP_AGGRESSIVE));
    }
}
