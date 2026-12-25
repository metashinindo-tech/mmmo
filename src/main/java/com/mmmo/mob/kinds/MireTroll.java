package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 沼のトロール(ファンタジーの敵。2026-12-10)。泥と苔にまみれた大きなトロール。長い腕で叩き潰す。
 * 技: smash・pound。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/mire_troll.json。
 * 3 つ目の技(2026-12-24): mud = しばらく残る溜まり(離れて戦う)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class MireTroll extends FantasyMoves.Base {

    public static final String ID = "mire_troll";

    public MireTroll(EntityType<? extends MireTroll> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x7A8A60;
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
                FantasyMoves.swipe("smash", 3.4, 60.0, 1.4F, HitGrade.HEAVY, 16, 18, 80, SoundEvents.PLAYER_ATTACK_STRONG, null, 0),
                FantasyMoves.slam("pound", 4.0, 1.2F, 24, 26, 160, 0x7A8A60, SoundEvents.IRON_GOLEM_ATTACK, ModEffects.STUN, 20),
                com.mmmo.mob.ai.ThirdMoves.puddle("mud", 3, 11, 2.8, 100, 0.3F, 20, 20, 170, 0x7A8A60, net.minecraft.world.level.block.Blocks.MUD, com.mmmo.mob.fx.MobFx.Kind.SLIME, net.minecraft.sounds.SoundEvents.SLIME_BLOCK_BREAK, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30));
    }
}
