package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 吹雪のハーピー(ファンタジーの敵。2026-12-10)。腕が翼の女の怪鳥。吹雪に紛れて急降下してくる。
 * 技: talon・dive。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/blizzard_harpy.json。
 * 3 つ目の技(2026-12-24): gale = 押し風(横か後ろへ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class BlizzardHarpy extends FantasyMoves.Base {

    public static final String ID = "blizzard_harpy";

    public BlizzardHarpy(EntityType<? extends BlizzardHarpy> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xD0E0F0;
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
                FantasyMoves.swipe("talon", 2.6, 60.0, 1.0F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.charge("dive", 3.0, 12.0, 0.65, 12, 1.3F, 18, 22, 120, 0xD0E0F0, SoundEvents.PHANTOM_SWOOP),
                com.mmmo.mob.ai.ThirdMoves.gust("gale", 7, 45, 1.3, 0.7F, 18, 18, 130, 0xD0E0F0, com.mmmo.mob.fx.MobFx.Kind.FROST_GUST, net.minecraft.sounds.SoundEvents.PHANTOM_FLAP, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40));
    }
}
