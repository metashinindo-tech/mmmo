package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 硬貨転がし(カルム荒野 Lv22〜28)。遺跡の古い硬貨を丸めた金の玉を転がす糞虫。硬貨が前翅へ食い込み、玉の継ぎ目から願いの光が漏れる。
 * 技: 頭楯の突き上げ(パリィ可)/ 玉転がし(パリィ不可。玉を前へ押して突っ込む。壁に当たると自分がダウン)/ 玉の陰(打たれた直後。守りの構え)。
 * 攻略の答え: 玉転がしは横へ避け、壁際へ誘うとダウンする。玉の陰はスキルで崩すか、後ろへ回る。
 */
public class CoinScarab extends MmmoMob {

    public static final String ID = "coin_scarab";
    /** 大きさの倍率(当たり判定・技の範囲・エフェクト)。 */
    public static final double G = CALM_GROW;
    /** 玉転がしの速さ(ブロック/tick)と、玉の中心の前への距離(ブロック)と半径。 */
    public static final double ROLL_SPEED = 0.42, BALL_AHEAD = 1.0 * CALM_GROW, BALL_R = 0.5 * CALM_GROW;
    public static final int GUARD_AFTER_HURT = 40;
    public static final int GOLD_COLOR = 0xFFC860;

    public CoinScarab(EntityType<? extends CoinScarab> type, Level level) {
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
        return GOLD_COLOR;
    }

    @Override
    public double preferredMin() {
        return 2.0 * G;
    }

    @Override
    public double preferredMax() {
        return 4.0 * G;
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, 2.6 * G).cooldown(40).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT);
        gore.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), 2.6 * G, 45, e -> Moves.hit(m, gore, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.45));
            Moves.sound(m, SoundEvents.SHULKER_HURT_CLOSED, 0.8F, 1.1F);
        });
        Move charge = Move.of("charge").range(3 * G, 12 * G).cooldown(140).weight(3).timing(14, 16, 20).grade(HitGrade.HEAVY).unparryable().sign(GOLD_COLOR);
        charge.onStart((m, t) -> Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.2F, 0.6F))
                .onFire((m, t) -> m.setMoveVec(Moves.flat(m.position(), t.position())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), ROLL_SPEED);
                    m.setYRot((float) Math.toDegrees(Math.atan2(-m.moveVec().x, m.moveVec().z)));
                    Vec3 ball = m.position().add(m.moveVec().scale(BALL_AHEAD));
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, ball, 0.5, 0xD8BC84);
                    for (LivingEntity e : Moves.foes(m, ball, BALL_R + 0.6 * G))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.9), 0.3);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 0.6, 0), 0.5);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.6F, 1.4F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move shell = Move.of("shell").range(0, 5 * G).cooldown(160).weight(2).timing(6, 40, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getLastHurtByMob() == t && m.tickCount - m.getLastHurtByMobTimestamp() < GUARD_AFTER_HURT);
        shell.onStart((m, t) -> Moves.sound(m, SoundEvents.SHULKER_CLOSE, 1.0F, 0.8F));
        return List.of(gore, charge, shell);
    }
}
