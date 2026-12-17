package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 黒角の一角獣(ファンタジーの敵。2026-12-10)。呪いに染まった一角獣。捻れた角で突き、黒い靄を撒く。
 * 技: kick・gore・curse。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/black_unicorn.json。
 */
public class BlackUnicorn extends FantasyMoves.Base {

    public static final String ID = "black_unicorn";

    public BlackUnicorn(EntityType<? extends BlackUnicorn> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC050F0;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 3.0;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("kick", 2.8, 60.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.charge("gore", 3.0, 12.0, 0.6, 12, 1.5F, 18, 22, 120, 0xC050F0, SoundEvents.HORSE_ANGRY),
                FantasyMoves.slam("curse", 4.0, 1.0F, 24, 26, 160, 0xC050F0, SoundEvents.IRON_GOLEM_ATTACK, MobEffects.WEAKNESS, 100));
    }
}
