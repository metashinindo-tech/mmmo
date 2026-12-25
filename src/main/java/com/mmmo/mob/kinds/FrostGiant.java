package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 霜の巨人(ファンタジーの敵。2026-12-10)。氷の髭を蓄えた巨人。氷塊の棍棒で大地を割る。
 * 技: club・quake。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/frost_giant.json。
 * 3 つ目の技(2026-12-24): avalanche = 走る印(横へ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class FrostGiant extends FantasyMoves.Base {

    public static final String ID = "frost_giant";

    public FrostGiant(EntityType<? extends FrostGiant> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x90D0F0;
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
                FantasyMoves.swipe("club", 4.0, 70.0, 1.5F, HitGrade.HEAVY, 16, 18, 80, SoundEvents.PLAYER_ATTACK_STRONG, ModEffects.FREEZE, 40),
                FantasyMoves.slam("quake", 5.0, 1.3F, 24, 26, 160, 0x90D0F0, SoundEvents.IRON_GOLEM_ATTACK, ModEffects.STUN, 30),
                com.mmmo.mob.ai.ThirdMoves.line("avalanche", 3, 13, 5, 2.2, 1.8, 1.3F, 26, 5, 26, 200, 0x90D0F0, com.mmmo.mob.fx.MobFx.Kind.ICE_ERUPT, net.minecraft.sounds.SoundEvents.GLASS_BREAK, com.mmmo.core.registry.ModEffects.FREEZE, 40));
    }
}
