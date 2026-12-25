package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 硝子の魔像(ファンタジーの敵。2026-12-10)。砂が焼けてできた硝子の魔像。砕けた破片で切り裂く。
 * 技: smash・shatter。時刻は tools/gen_fantasy_mobs.py の TIMES と data/mmmo/rpg/mob_moves/glass_golem.json。
 * 3 つ目の技(2026-12-24): shards = 外輪(懐へ入る)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 */
public class GlassGolem extends FantasyMoves.Base {

    public static final String ID = "glass_golem";

    public GlassGolem(EntityType<? extends GlassGolem> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xE8D8A0;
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
                FantasyMoves.swipe("smash", 3.2, 60.0, 1.5F, HitGrade.HEAVY, 16, 18, 80, SoundEvents.PLAYER_ATTACK_STRONG, null, 0),
                FantasyMoves.slam("shatter", 4.0, 1.2F, 24, 26, 160, 0xFF9632, SoundEvents.GLASS_BREAK, ModEffects.BLEED, 60),
                com.mmmo.mob.ai.ThirdMoves.nova("shards", 2.2, 6.0, 1.2F, 24, 22, 190, 0xFF9632, com.mmmo.mob.fx.MobFx.Kind.BURST, net.minecraft.sounds.SoundEvents.GLASS_BREAK, com.mmmo.core.registry.ModEffects.BLEED, 60));
    }
}
