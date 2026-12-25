package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 塩晶蠍(カルム荒野 Lv22〜28)。塩の平原の蠍。尾の節が塩の結晶に置き換わり、毒針は光る結晶。
 * 技: 鋏の挟み(パリィ可)/ 尾の突き(パリィ不可、毒。前の細い範囲)。
 * 3 つ目の技(2026-12-24): burrow = 消えて後ろへ出る(振り向いて離れる)。型は ai/ThirdMoves、動きは tools/gen_third_moves.py。
 * 攻略の答え: 尾を引いたら横へ。挟みはパリィで返す。
 */
public class SaltScorpion extends MmmoMob {

    public static final String ID = "salt_scorpion";
    /** 塩の色。 */
    public static final int SALT_COLOR = 0xF4F0EC;

    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;

    public SaltScorpion(EntityType<? extends SaltScorpion> type, Level level) {
        super(type, level);
    }

    @Override
    public double fxScale() {
        return G;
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
        return 0xFFD8E0;
    }

    @Override
    public double preferredMin() {
        return 1.8 * G;
    }

    @Override
    public double preferredMax() {
        return 3.2 * G;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6 * G).cooldown(30).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6 * G, 55, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.2), 0.05));
            Moves.sound(m, SoundEvents.ARMOR_EQUIP_TURTLE.value(), 1F, 1.4F);
        });
        Move sting = Move.of("sting").range(0, 3.4 * G).cooldown(80).weight(3).timing(14, 4, 14).grade(HitGrade.HEAVY)
                .unparryable().marker(1.2 * G, true).sign(SALT_COLOR);
        sting.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 3.4 * G, 25, e -> Moves.hit(m, sting, e, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.3), 0.1, ModEffects.POISON, 80));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_HIT, 1.2F, 0.8F);
        });
        return List.of(bite, sting,
                com.mmmo.mob.ai.ThirdMoves.vanish("burrow", 3, 11, 2.2, 1.2F, 16, 20, 170, SALT_COLOR, com.mmmo.mob.fx.MobFx.Kind.DUST, net.minecraft.sounds.SoundEvents.SAND_BREAK, com.mmmo.core.registry.ModEffects.POISON, 60));
    }
}
