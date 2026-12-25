package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 盗賊(カルム荒野 Lv22〜28)。遺跡の鋳型と古い硬貨を掘り出して売る一団。胸に遺跡の器の欠片を埋め込み、欠片が金に光る。
 * 技: 切り付け(パリィ可)/ 目潰しの砂(パリィ不可。近い前に砂を投げる。当たると少しの間よく見えない)。
 * 3 つ目の技(2026-12-24): feint = 引いて誘う斬り込み(追わない)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 左手が下がったら下がる。切り付けはパリィで返す。
 */
public class Bandit extends MmmoMob {

    public static final String ID = "bandit";
    /** 目潰しの長さ(tick)。 */
    public static final int BLIND_TICKS = 40;
    public static final int SAND_COLOR = 0xD8BC84;

    public Bandit(EntityType<? extends Bandit> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xF0C870;
    }

    @Override
    public double preferredMax() {
        return 2.6;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, 3.0).cooldown(36).weight(4).timing(10, 4, 10).grade(HitGrade.LIGHT);
        slash.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.0, 65, e -> Moves.hit(m, slash, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.05));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.1F);
        });
        Move sand = Move.of("sand").range(0, 4.0).cooldown(160).weight(2).timing(12, 2, 12).grade(HitGrade.LIGHT)
                .unparryable().sign(SAND_COLOR);
        sand.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 4.0, 50, e -> {
                if (Moves.hit(m, sand, e, Moves.atk(m, 0.3F), Moves.facing(m).scale(0.1), 0))
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
            });
            Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(2.0)).add(0, 1.0, 0), 1.6, SAND_COLOR);
            Moves.sound(m, SoundEvents.SAND_BREAK, 1.2F, 1.2F);
        });
        return List.of(slash, sand,
                com.mmmo.mob.ai.ThirdMoves.lure("feint", 4.0, 6.5, 0.9, 1.3F, 8, 18, 140, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, com.mmmo.core.registry.ModEffects.BLEED, 60));
    }
}
