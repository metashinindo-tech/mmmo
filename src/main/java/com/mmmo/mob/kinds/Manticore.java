package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * マンティコア(ファンタジーの敵。2026-12-10)。獅子の体に蝙蝠の翼、蠍の尾を持つ人面の獣。
 * 技: claw・sting・spines。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/manticore.json。
 */
public class Manticore extends FantasyMoves.Base {

    public static final String ID = "manticore";

    public Manticore(EntityType<? extends Manticore> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xD04040;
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
                FantasyMoves.swipe("claw", 3.0, 70.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.swipe("sting", 3.6, 40.0, 1.4F, HitGrade.HEAVY, 16, 18, 80, SoundEvents.PLAYER_ATTACK_STRONG, ModEffects.POISON, 100),
                FantasyMoves.bolt("spines", 4.0, 12.0, 0.8F, 14, 12, 50, 0xC0A080, SoundEvents.EVOKER_CAST_SPELL, ModEffects.BLEED, 60));
    }
}
