package com.mmmo.mob.kinds;

import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 樹の乙女(ファンタジーの敵。2026-12-10)。森の古木に宿る乙女。棘を飛ばし、根で足を絡める。
 * 技: thorn・roots。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/dryad.json。
 * 3 つ目の技(2026-12-24): bramble = しばらく残る溜まり(離れて戦う)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class Dryad extends FantasyMoves.Base {

    public static final String ID = "dryad";

    public Dryad(EntityType<? extends Dryad> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x80C060;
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
                FantasyMoves.bolt("thorn", 3.0, 11.0, 0.8F, 14, 12, 50, 0x80C060, SoundEvents.EVOKER_CAST_SPELL, ModEffects.POISON, 60),
                FantasyMoves.slam("roots", 3.5, 1.0F, 24, 26, 160, 0x80C060, SoundEvents.IRON_GOLEM_ATTACK, MobEffects.MOVEMENT_SLOWDOWN, 60),
                com.mmmo.mob.ai.ThirdMoves.puddle("bramble", 3, 10, 2.4, 80, 0.25F, 18, 14, 150, 0x80C060, net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS, com.mmmo.mob.fx.MobFx.Kind.ROOTS, net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK, com.mmmo.core.registry.ModEffects.BLEED, 30));
    }
}
