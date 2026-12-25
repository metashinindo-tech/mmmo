package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 花冠の妖精(ファンタジーの敵。2026-12-10)。花の冠を戴いた小さな妖精。花粉を撒いて足を鈍らせる。
 * 技: pollen・slap。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/flower_pixie.json。
 * 3 つ目の技(2026-12-24): mend = 味方を癒やす(溜めをスキルで崩す)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class FlowerPixie extends FantasyMoves.Base {

    public static final String ID = "flower_pixie";

    public FlowerPixie(EntityType<? extends FlowerPixie> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xF0A0C0;
    }

    @Override
    public double preferredMin() {
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 8.0;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.bolt("pollen", 3.0, 10.0, 0.7F, 14, 12, 50, 0xFFE680, SoundEvents.EVOKER_CAST_SPELL, MobEffects.MOVEMENT_SLOWDOWN, 40),
                FantasyMoves.swipe("slap", 2.2, 60.0, 0.8F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                com.mmmo.mob.ai.ThirdMoves.mend("mend", 8, 0.15F, 26, 14, 220, 0xFFE680, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME));
    }
}
