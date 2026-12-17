package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * ランプの魔人(ファンタジーの敵。2026-12-10)。古いランプから立ちのぼる魔人。熱い風を放つ。
 * 技: heat・punch。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/lamp_djinn.json。
 */
public class LampDjinn extends FantasyMoves.Base {

    public static final String ID = "lamp_djinn";

    public LampDjinn(EntityType<? extends LampDjinn> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x70B8F0;
    }

    @Override
    public double preferredMin() {
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.bolt("heat", 3.0, 11.0, 0.9F, 14, 12, 50, 0xFFB060, SoundEvents.BLAZE_SHOOT, ModEffects.BURN, 60),
                FantasyMoves.swipe("punch", 2.8, 60.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0));
    }
}
