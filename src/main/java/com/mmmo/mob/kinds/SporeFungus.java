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
 * 胞子の茸人(エルダ大森林 Lv11〜19)。茸の森を歩く小さな茸。
 * 技: 頭突き(パリィ可)/ 胞子の輪(溜めの構え。自分の周りに印。周りを毒にする)。
 * 3 つ目の技(2026-12-24): bonk = 小跳ね(最後の着地を打つ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 胞子の溜めの間にスキルを当てると崩れる。間に合わなければ印の外へ出る。毒は効かない。
 */
public class SporeFungus extends MmmoMob {

    public static final String ID = "spore_fungus";
    /** 胞子の輪の半径(ブロック)。 */
    public static final double SPORE_R = 3.5;

    /** 胞子の色。 */
    public static final int SPORE_COLOR = 0xC8D66A;

    public SporeFungus(EntityType<? extends SporeFungus> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xD8F080;
    }

    @Override
    public double preferredMax() {
        return 2.2;
    }

    @Override
    protected List<Move> buildMoves() {
        Move headbutt = Move.of("headbutt").range(0, 2.4).cooldown(40).weight(4).timing(10, 4, 10).grade(HitGrade.LIGHT);
        headbutt.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.4, 50, e -> Moves.hit(m, headbutt, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.4), 0.15));
            Moves.sound(m, SoundEvents.MOOSHROOM_SHEAR, 0.6F, 1.4F);
        });
        Move spores = Move.of("spores").range(0, 3.5).cooldown(120).weight(3).timing(18, 8, 16).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(SPORE_R).sign(SPORE_COLOR);
        spores.onFire((m, t) -> {
            Moves.quake(m, spores, m.position(), SPORE_R, Moves.atk(m, 0.8F), 0.2, 0.1, ModEffects.POISON, 100);
            Moves.fx(m, MobFx.Kind.SPORES, m.position(), SPORE_R, SPORE_COLOR);
            Moves.sound(m, SoundEvents.FUNGUS_BREAK, 1.2F, 0.7F);
        });
        return List.of(headbutt, spores,
                com.mmmo.mob.ai.ThirdMoves.hops("bonk", 2, 6, 2, 1.5, 0.8F, 10, 16, 150, SPORE_COLOR, com.mmmo.mob.fx.MobFx.Kind.SPORES, net.minecraft.sounds.SoundEvents.FUNGUS_BREAK, com.mmmo.core.registry.ModEffects.POISON, 40));
    }
}
