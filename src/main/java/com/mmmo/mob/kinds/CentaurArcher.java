package com.mmmo.mob.kinds;

import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 森の弓騎(ファンタジーの敵。2026-12-10)。森を駆ける半人半馬の射手。遠くから射り、近づけば蹴散らす。
 * 技: arrow・trample。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/centaur_archer.json。
 * 3 つ目の技(2026-12-24): volley = 追う印(動き続ける)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class CentaurArcher extends FantasyMoves.Base {

    public static final String ID = "centaur_archer";

    public CentaurArcher(EntityType<? extends CentaurArcher> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xA8D080;
    }

    @Override
    public double preferredMin() {
        return 6.0;
    }

    @Override
    public double preferredMax() {
        return 12.0;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.bolt("arrow", 4.0, 14.0, 0.6F, 14, 12, 50, 0xE0E0C0, SoundEvents.ARROW_SHOOT, null, 0),
                FantasyMoves.charge("trample", 3.0, 10.0, 0.55, 12, 1.3F, 18, 22, 120, 0xA8D080, SoundEvents.HORSE_ANGRY),
                com.mmmo.mob.ai.ThirdMoves.rain("volley", 4, 15, 3, 1.5, 0.9F, 18, 10, 16, 150, 0xE0E0C0, com.mmmo.mob.fx.MobFx.Kind.DUST, net.minecraft.sounds.SoundEvents.ARROW_SHOOT, null, 0));
    }
}
