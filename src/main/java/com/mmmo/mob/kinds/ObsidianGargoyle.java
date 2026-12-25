package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 黒曜の石像鬼(ファンタジーの敵。2026-12-10)。黒曜石の翼を持つ石像鬼。像のふりをして急降下で襲う。
 * 技: claw・swoop。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/obsidian_gargoyle.json。
 * 3 つ目の技(2026-12-24): statue = 構え返し(手を止めるか、スキルで崩す)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class ObsidianGargoyle extends FantasyMoves.Base {

    public static final String ID = "obsidian_gargoyle";

    public ObsidianGargoyle(EntityType<? extends ObsidianGargoyle> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xBE5AFF;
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
                FantasyMoves.swipe("claw", 2.6, 60.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.charge("swoop", 3.0, 12.0, 0.65, 12, 1.4F, 18, 22, 120, 0xBE5AFF, SoundEvents.PHANTOM_SWOOP),
                com.mmmo.mob.ai.ThirdMoves.guard("statue", 50, 3.4, 1.5F, 10, 20, 210, 0xBE5AFF, com.mmmo.mob.fx.MobFx.Kind.BURST, net.minecraft.sounds.SoundEvents.DEEPSLATE_BREAK, com.mmmo.core.registry.ModEffects.STUN, 16));
    }
}
