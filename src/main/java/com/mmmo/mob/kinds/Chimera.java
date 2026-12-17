package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * キマイラ(ファンタジーの敵。2026-12-10)。獅子・山羊・蛇の頭を持つ合成獣。火を吐き、突進する。
 * 技: maul・fire・ram。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/chimera.json。
 */
public class Chimera extends FantasyMoves.Base {

    public static final String ID = "chimera";

    public Chimera(EntityType<? extends Chimera> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFF8228;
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
                FantasyMoves.swipe("maul", 3.4, 70.0, 1.3F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, ModEffects.BLEED, 60),
                FantasyMoves.bolt("fire", 4.0, 12.0, 1.0F, 14, 12, 50, 0xFF8228, SoundEvents.BLAZE_SHOOT, ModEffects.BURN, 80),
                FantasyMoves.charge("ram", 3.0, 12.0, 0.6, 12, 1.6F, 18, 22, 120, 0xFF8228, SoundEvents.RAVAGER_ROAR));
    }
}
