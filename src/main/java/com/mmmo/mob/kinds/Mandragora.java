package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * マンドラゴラ(ファンタジーの敵。2026-12-10)。畑から這い出た根の人。叫び声を聞くと体がすくむ。
 * 技: claw・scream。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/mandragora.json。
 * 3 つ目の技(2026-12-24): dig = 消えて後ろへ出る(振り向いて離れる)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class Mandragora extends FantasyMoves.Base {

    public static final String ID = "mandragora";

    public Mandragora(EntityType<? extends Mandragora> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xC8A878;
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
                FantasyMoves.swipe("claw", 2.4, 60.0, 1.0F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.slam("scream", 3.5, 0.9F, 24, 26, 160, 0xE0D080, SoundEvents.GHAST_SCREAM, ModEffects.STUN, 20),
                com.mmmo.mob.ai.ThirdMoves.vanish("dig", 2, 8, 1.9, 1.0F, 16, 20, 150, 0xC8A868, com.mmmo.mob.fx.MobFx.Kind.ROOTS, net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK, null, 0));
    }
}
