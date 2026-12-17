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
                FantasyMoves.charge("lunge", 3.0, 9.0, 0.5, 12, 1.3F, 18, 22, 120, 0x8A3030, SoundEvents.RAVAGER_ROAR));
    }
}
