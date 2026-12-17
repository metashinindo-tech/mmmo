package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * グリフォン(ファンタジーの敵。2026-12-10)。鷲の頭と翼、獅子の体を持つ山の王者。翼で風を起こす。
 * 技: rake・pounce・gale。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/griffon.json。
 */
public class Griffon extends FantasyMoves.Base {

    public static final String ID = "griffon";

    public Griffon(EntityType<? extends Griffon> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE0B060;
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
                FantasyMoves.swipe("rake", 3.0, 70.0, 1.1F, HitGrade.LIGHT, 12, 14, 40, SoundEvents.PLAYER_ATTACK_SWEEP, null, 0),
                FantasyMoves.charge("pounce", 3.0, 12.0, 0.65, 12, 1.5F, 18, 22, 120, 0xE0B060, SoundEvents.PHANTOM_SWOOP),
                FantasyMoves.slam("gale", 4.5, 1.0F, 24, 26, 160, 0xE0E0E0, SoundEvents.IRON_GOLEM_ATTACK, null, 0));
    }
}
