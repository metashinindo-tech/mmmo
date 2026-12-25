package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 宝箱擬き(ファンタジーの敵。2026-12-10)。宝箱のふりをして待つ魔物。蓋の裏に牙と目が並ぶ。
 * 技: bite・lunge。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/chest_mimic.json。
 * 3 つ目の技(2026-12-24): coins = 追う印(動き続ける)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class ChestMimic extends FantasyMoves.Base {

    public static final String ID = "chest_mimic";

    public ChestMimic(EntityType<? extends ChestMimic> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0x8A3030;
    }

    @Override
    public double preferredMin() {
        return 0.0;
    }

    @Override
    public double preferredMax() {
        return 2.8;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(
                FantasyMoves.swipe("bite", 3.0, 50.0, 1.4F, HitGrade.HEAVY, 16, 18, 80, SoundEvents.PLAYER_ATTACK_STRONG, ModEffects.BLEED, 60),
                FantasyMoves.charge("lunge", 3.0, 9.0, 0.5, 12, 1.3F, 18, 22, 120, 0x8A3030, SoundEvents.RAVAGER_ROAR),
                com.mmmo.mob.ai.ThirdMoves.rain("coins", 2, 10, 4, 1.4, 0.8F, 20, 8, 22, 170, 0xF2C84B, com.mmmo.mob.fx.MobFx.Kind.STARS, net.minecraft.sounds.SoundEvents.CHAIN_BREAK, com.mmmo.core.registry.ModEffects.BLEED, 40));
    }
}
