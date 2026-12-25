package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.status.Statuses;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 霜の精(グラシエ山脈 Lv31〜36。依頼者の決定 2026-11-14: 案 A「氷と封印」)。凍った願いの欠片が花の形に固まった精。骨と動きは迷い火と同じ。
 * 技: 氷の礫(遠くから撃つ弾。当たると凍え)/ 霜の花開き(溜めの構え。体の周りの円が凍る。パリィ不可)。
 * 3 つ目の技(2026-12-24): petals = 外輪(懐へ入る)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 溜めの間にスキルを当てて崩すか、円の外へ。弾は横へ動けば当たらない。
 */
public class FrostSprite extends MmmoMob {

    public static final String ID = "frost_sprite";
    public static final double BURST_R = 3.2;
    public static final int COLOR = 0x8CE6FF, FREEZE_TICKS = 50;

    public FrostSprite(EntityType<? extends FrostSprite> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public double preferredMin() {
        return 5.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bolt = Move.of("bolt").range(3, 12).cooldown(50).weight(4).timing(12, 2, 10).grade(HitGrade.LIGHT);
        bolt.onFire((m, t) -> {
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 1.0F);
            if (b != null) b.setOnHit(e -> Statuses.apply(e, ModEffects.FREEZE, FREEZE_TICKS));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1.4F);
        });
        Move burst = Move.of("burst").range(0, 2.8).cooldown(160).weight(3).timing(22, 4, 24).grade(HitGrade.HEAVY)
                .unparryable().stance(Stance.CHARGE).markerSelf(BURST_R).sign(COLOR);
        burst.onFire((m, t) -> {
            Moves.quake(m, burst, m.position(), BURST_R, Moves.atk(m, 1.6F), 0.7, 0.3, ModEffects.FREEZE, FREEZE_TICKS * 2);
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1.1, 0), BURST_R, COLOR);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.8F);
        });
        return List.of(bolt, burst,
                com.mmmo.mob.ai.ThirdMoves.nova("petals", 2.0, 5.0, 1.0F, 22, 20, 170, COLOR, com.mmmo.mob.fx.MobFx.Kind.ICE_SHATTER, net.minecraft.sounds.SoundEvents.GLASS_BREAK, com.mmmo.core.registry.ModEffects.FREEZE, FREEZE_TICKS));
    }
}
