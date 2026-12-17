package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 硬貨豺(カルム荒野 Lv20〜26)。砂色の細い豺。背に古いヴェル硬貨が鱗のように生える(遺跡の硬貨を埋めて集めるうちに体へ食い込んだ)。
 * 群れ: 仲間が打たれると、近くの硬貨豺が全部向かう。
 * 技: 噛みつき(パリィ可)/ 回り込んで跳びかかり(パリィ不可。相手の足元に印)。
 * 攻略の答え: 囲まれる前に下がって一匹ずつ。跳びかかりは横へ避けて着地の隙に打つ。
 */
public class CoinJackal extends MmmoMob {

    public static final String ID = "coin_jackal";
    /** 群れを呼ぶ範囲(ブロック)。 */
    public static final double PACK_RANGE = 14;

    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;

    public CoinJackal(EntityType<? extends CoinJackal> type, Level level) {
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
    public int hitColor() {
        return 0xF0D080;
    }

    @Override
    public double preferredMin() {
        return 2.5 * G;
    }

    @Override
    public double preferredMax() {
        return 5.5 * G;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !level().isClientSide && source.getEntity() instanceof LivingEntity by && by != this) {
            for (CoinJackal w : level().getEntitiesOfClass(CoinJackal.class, getBoundingBox().inflate(PACK_RANGE), w -> w != this && w.isAlive()))
                if (w.getTarget() == null) w.setTarget(by);
        }
        return ok;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6 * G).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6 * G, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.WOLF_GROWL, 0.8F, 1.4F);
        });
        Move lunge = Move.of("lunge").range(3 * G, 8 * G).cooldown(90).weight(3).timing(14, 6, 14).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4 * G, true).sign(0xE8C060);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.FOX_AGGRO, 1F, 0.8F))
                .onFire((m, t) -> {
                    // 横へ回り込んでから跳ぶ(相手の向きの横へずらした所を狙う)
                    var side = Moves.flat(m.position(), t.position()).yRot((float) Math.PI / 2).scale(m.getRandom().nextBoolean() ? 1.2 * G : -1.2 * G);
                    Moves.leapAt(m, t.position().add(side), Math.min(1.1, m.distanceTo(t) / (5.0 * G)), 0.35);
                })
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 0.5 * G) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.5F), Moves.facing(m).scale(0.6), 0.2);
                });
        return List.of(bite, lunge);
    }
}
