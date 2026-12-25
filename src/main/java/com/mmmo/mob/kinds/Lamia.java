package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * ラミア(ファンタジーの敵。2026-12-10)。下半身が大蛇の女。毒の三叉の槍で突く。
 * 技: thrust・constrict。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/lamia.json。
 * 3 つ目の技(2026-12-24): flurry = 三連突き(帯が出るたび横へ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class Lamia extends FantasyMoves.Base {

    public static final String ID = "lamia";

    public Lamia(EntityType<? extends Lamia> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x60B080;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 3.2;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("thrust", 3.4, 30.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, ModEffects.POISON, 40),
                FantasyMoves.charge("constrict", 2.5, 8.0, 0.5, 12, 1.2F, 18, 22, 120, 0x60B080, SoundEvents.RAVAGER_ROAR),
                com.mmmo.mob.ai.ThirdMoves.lanes("flurry", 4.6, 0.7, 3, 0.8F, 12, 10, 18, 140, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG, com.mmmo.core.registry.ModEffects.POISON, 40));
    }
}
