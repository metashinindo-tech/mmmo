package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 三つ首の沼蛇(ファンタジーの敵。2026-12-10)。三つの首を持つ沼の大蛇。毒の息を吐く。
 * 技: bite・venom・thrash。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/mire_hydra.json。
 */
public class MireHydra extends FantasyMoves.Base {

    public static final String ID = "mire_hydra";

    public MireHydra(EntityType<? extends MireHydra> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x96FF50;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 3.5;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("bite", 3.6, 70.0, 1.2F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.bolt("venom", 4.0, 12.0, 0.9F, 14, 12, 50, 0x96FF50, SoundEvents.EVOKER_CAST_SPELL, ModEffects.POISON, 100),
                FantasyMoves.slam("thrash", 4.5, 1.2F, 24, 26, 160, 0x96FF50, SoundEvents.IRON_GOLEM_ATTACK, null, 0));
    }
}
