package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 灰の魔人(ファンタジーの敵。2026-12-10)。溶岩の脈が走る灰の魔人。燃える拳と火柱。
 * 技: punch・pillar。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/ash_ifrit.json。
 * 3 つ目の技(2026-12-24): firerun = 走る印(横へ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class AshIfrit extends FantasyMoves.Base {

    public static final String ID = "ash_ifrit";

    public AshIfrit(EntityType<? extends AshIfrit> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFF7820;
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
                FantasyMoves.swipe("punch", 3.0, 60.0, 1.2F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, ModEffects.BURN, 40),
                FantasyMoves.slam("pillar", 4.0, 1.3F, 24, 26, 160, 0xFF7820, SoundEvents.BLAZE_SHOOT, ModEffects.BURN, 60),
                com.mmmo.mob.ai.ThirdMoves.line("firerun", 3, 11, 5, 1.7, 1.3, 1.0F, 20, 3, 20, 160, 0xFF7820, com.mmmo.mob.fx.MobFx.Kind.FIRE_ERUPT, net.minecraft.sounds.SoundEvents.BLAZE_SHOOT, com.mmmo.core.registry.ModEffects.BURN, 40));
    }
}
