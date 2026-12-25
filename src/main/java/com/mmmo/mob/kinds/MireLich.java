package com.mmmo.mob.kinds;

import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 沼のリッチ(ファンタジーの敵。2026-12-10)。沼に沈んだ王国の魔術師の成れの果て。呪いの火を操る。
 * 技: curse・grave。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/mire_lich.json。
 * 3 つ目の技(2026-12-24): gravefire = 追う印(動き続ける)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class MireLich extends FantasyMoves.Base {

    public static final String ID = "mire_lich";

    public MireLich(EntityType<? extends MireLich> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFF8C3C;
    }

    @Override
    public double preferredMin() {
        return 5.0;
    }

    @Override
    public double preferredMax() {
        return 10.0;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.bolt("curse", 4.0, 12.0, 1.0F, 14, 12, 50, 0xFF8C3C, SoundEvents.EVOKER_CAST_SPELL, MobEffects.WITHER, 60),
                FantasyMoves.slam("grave", 4.0, 1.2F, 24, 26, 160, 0xFF8C3C, SoundEvents.IRON_GOLEM_ATTACK, MobEffects.MOVEMENT_SLOWDOWN, 60),
                com.mmmo.mob.ai.ThirdMoves.rain("gravefire", 3, 13, 4, 1.7, 1.0F, 22, 9, 20, 180, 0xFF8C3C, com.mmmo.mob.fx.MobFx.Kind.FLAME, net.minecraft.sounds.SoundEvents.EVOKER_CAST_SPELL, net.minecraft.world.effect.MobEffects.WITHER, 40));
    }
}
