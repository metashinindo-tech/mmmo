package com.mmmo.mob.kinds;

import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 氷晶の精霊(ファンタジーの敵。2026-12-10)。吹雪が凝って生まれた氷の精霊。氷柱を放ち、凍てつく輪を広げる。
 * 技: icicle・frost_ring。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/rime_elemental.json。
 * 3 つ目の技(2026-12-24): icerun = 走る印(横へ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class RimeElemental extends FantasyMoves.Base {

    public static final String ID = "rime_elemental";

    public RimeElemental(EntityType<? extends RimeElemental> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xA0E0FF;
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
                FantasyMoves.bolt("icicle", 3.0, 11.0, 0.8F, 14, 12, 50, 0xA0E0FF, SoundEvents.SNOW_GOLEM_SHOOT, ModEffects.FREEZE, 40),
                FantasyMoves.slam("frost_ring", 3.8, 1.0F, 24, 26, 160, 0xA0E0FF, SoundEvents.IRON_GOLEM_ATTACK, ModEffects.FREEZE, 40),
                com.mmmo.mob.ai.ThirdMoves.line("icerun", 3, 11, 6, 1.5, 1.2, 0.9F, 18, 3, 20, 160, 0xA0E0FF, com.mmmo.mob.fx.MobFx.Kind.ICE_ERUPT, net.minecraft.sounds.SoundEvents.GLASS_BREAK, com.mmmo.core.registry.ModEffects.FREEZE, 40));
    }
}
