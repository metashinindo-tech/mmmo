package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 泣き女の霊(ファンタジーの敵。2026-12-10)。沼を彷徨う泣き女の霊。叫びは力を奪う。
 * 技: claw・wail。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/banshee.json。
 */
public class Banshee extends FantasyMoves.Base {

    public static final String ID = "banshee";

    public Banshee(EntityType<? extends Banshee> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xB0FFE0;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 2.8;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("claw", 2.8, 60.0, 1.0F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.slam("wail", 4.5, 1.0F, 24, 26, 160, 0xB0FFE0, SoundEvents.GHAST_SCREAM, MobEffects.WEAKNESS, 100));
    }
}
