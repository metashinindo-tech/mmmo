package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 転がり岩精(ファンタジーの敵。2026-12-10)。苔むした岩に一つ目の宿った精。丸まって転がってくる。
 * 技: punch・roll。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/rolling_stone.json。
 * 3 つ目の技(2026-12-24): bounce = 小跳ね(最後の着地を打つ)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class RollingStone extends FantasyMoves.Base {

    public static final String ID = "rolling_stone";

    public RollingStone(EntityType<? extends RollingStone> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x9A988C;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 2.4;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("punch", 2.6, 60.0, 1.0F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.charge("roll", 3.0, 10.0, 0.45, 12, 1.3F, 18, 22, 120, 0x9A988C, SoundEvents.STONE_BREAK),
                com.mmmo.mob.ai.ThirdMoves.hops("bounce", 2.5, 9, 2, 1.8, 0.9F, 14, 22, 160, 0x9A988C, com.mmmo.mob.fx.MobFx.Kind.DUST, net.minecraft.sounds.SoundEvents.STONE_BREAK, null, 0));
    }
}
