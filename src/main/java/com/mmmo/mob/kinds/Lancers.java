package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 首なしの槍騎士 3 体(灰の槍騎士・霧の葬送騎士・荒野の遍歴騎士)の馬上の共通の技(依頼者の指示 2026-11-25)。
 * 突き(前の線)・払い(前の扇)・突撃(予告の線をまっすぐ駆け抜ける。パリィ不可。壁に当たるとダウン)・竿立ち(馬が立ち上がって前を踏む)。
 * 大きさは倍 k(模型の倍。精鋭 1、主 RIDER_K × BOSS_GROW)で伸ばす。数値は私の判断の初期値。形と動きは tools/gen_mobs.py。
 */
public final class Lancers {

    /** 主 2 体の模型の倍(tools/gen_mobs.py の RIDER_K)。 */
    public static final double RIDER_K = 1.15;
    public static final double THRUST_LEN = 5.2, THRUST_HALF = 0.7, SWEEP_R = 4.4, SWEEP_HALF = 70, CHARGE_HALF = 1.1, CHARGE_REACH = 1.4, STOMP_AHEAD = 2.6, STOMP_R = 3.2;
    /** 突撃の速さ(ブロック/tick)と走る長さ(tick)。 */
    public static final double CHARGE_SPEED = 0.62;
    public static final int CHARGE_TICKS = 30;

    /** 馬に乗る者。 */
    public interface Rider {
        /** 馬の絵(KnightSteed.ASH など)。 */
        int steedLook();

        /** 模型の倍。 */
        double riderScale();

        /** 今、馬に乗っているか(クライアントで馬を描くか)。 */
        default boolean mounted() {
            return true;
        }

        /** 予告と当たりに使う範囲(技の始まりに空にする)。 */
        List<Area> lanceAreas();
    }

    private Lancers() {}

    private static Rider rider(MmmoMob m) {
        return (Rider) m;
    }

    private static Area show(MmmoMob m, Area a, int ticks) {
        rider(m).lanceAreas().add(a);
        Telegraphs.show(m, a, ticks);
        return a;
    }

    private static int windup(MmmoMob m, Move move) {
        return move.timing(m).windup();
    }

    /** 突き: 前の線。パリィできる。 */
    public static Move thrust(String id, double k, int color, float mult) {
        Move thrust = Move.of(id).range(0, THRUST_LEN * k).cooldown(44).weight(4).timing(14, 4, 14).grade(HitGrade.LIGHT).sign(color).noAim();
        thrust.onStart((m, t) -> {
            rider(m).lanceAreas().clear();
            show(m, Area.line(m.position(), m.getYRot(), THRUST_LEN * k, THRUST_HALF * k), windup(m, thrust));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, rider(m).lanceAreas().get(0))) Moves.hit(m, thrust, e, Moves.atk(m, mult), Moves.facing(m).scale(0.7), 0.1);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.7F);
        });
        return thrust;
    }

    /** 払い: 前の広い扇。 */
    public static Move sweep(String id, double k, int color, float mult) {
        Move sweep = Move.of(id).range(0, SWEEP_R * k).cooldown(70).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).sign(color).noAim();
        sweep.onStart((m, t) -> {
            rider(m).lanceAreas().clear();
            show(m, Area.fan(m.position(), m.getYRot(), SWEEP_R * k, SWEEP_HALF), windup(m, sweep));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, rider(m).lanceAreas().get(0))) Moves.hit(m, sweep, e, Moves.atk(m, mult), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.6 * k, 0), SWEEP_R * k, color);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.6F);
        });
        return sweep;
    }

    /**
     * 突撃: 溜めの間に相手へ向き、予告の線を出す。発動でまっすぐ駆け抜け、槍の先と馬の体に触れた相手を 1 回ずつ打つ。壁に当たるとダウン。
     * near〜far の間合いから使う(far が長いほど遠くから突っ込む)。
     */
    public static Move charge(String id, double k, int color, float mult, double near, double far) {
        return charge(id, k, color, mult, near, far, null);
    }

    /** each: 走っている間、毎 tick 続ける事(霧の葬送騎士が霧を残す)。 */
    public static Move charge(String id, double k, int color, float mult, double near, double far, @javax.annotation.Nullable Move.Tick each) {
        Move charge = Move.of(id).range(near, far).run(CHARGE_SPEED, 0, CHARGE_REACH * k, (CHARGE_HALF + 0.4) * k).cooldown(150).weight(4).timing(24, CHARGE_TICKS, 20).grade(HitGrade.HEAVY).unparryable().sign(color).noAim();
        charge.onStart((m, t) -> {
            rider(m).lanceAreas().clear();
            float yaw = Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            show(m, Area.line(m.position(), yaw, charge.runLen(m), CHARGE_HALF * k), windup(m, charge));
            Moves.sound(m, SoundEvents.HORSE_ANGRY, 1.6F, 0.6F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, rider(m).lanceAreas().get(0).yaw())))
                .active((m, t, i) -> {
                    Vec3 dir = m.moveVec();
                    if (dir == Vec3.ZERO) return;
                    Moves.dash(m, dir, CHARGE_SPEED);
                    m.setYRot(Area.yawOf(dir));
                    if (each != null) each.tick(m, t, i);
                    if (i % 3 == 0) {
                        Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.2 * k, color);
                        Moves.sound(m, SoundEvents.HORSE_GALLOP, 1.2F, 0.8F);
                    }
                    for (LivingEntity e : Moves.lane(m, rider(m).lanceAreas(), m.position().add(dir.scale(CHARGE_REACH * k)), (CHARGE_HALF + 0.4) * k))
                        if (m.markOnce("c" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, mult), dir.scale(1.2), 0.45);
                    if (m.horizontalCollision && i > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 2.4 * k, 0), 1.2);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                }).onEnd((m, t) -> m.setMoveVec(Vec3.ZERO));
        return charge;
    }

    /** 竿立ち: 馬が立ち上がり、前の円を踏み下ろす(パリィ不可)。 */
    public static Move rear(String id, double k, int color, float mult) {
        return rear(id, k, color, mult, null);
    }

    /** after: 踏み下ろした後に続ける事(踏んだ所を渡す。灰の槍騎士の火の輪)。 */
    public static Move rear(String id, double k, int color, float mult, @javax.annotation.Nullable java.util.function.BiConsumer<MmmoMob, Vec3> after) {
        Move rear = Move.of(id).range(0, (STOMP_AHEAD + STOMP_R) * k * 0.8).cooldown(110).weight(3).timing(20, 6, 20).grade(HitGrade.HEAVY).unparryable().sign(color).noAim();
        rear.onStart((m, t) -> {
            rider(m).lanceAreas().clear();
            show(m, Area.circle(m.position().add(Moves.facing(m).scale(STOMP_AHEAD * k)), STOMP_R * k), windup(m, rear));
            Moves.sound(m, SoundEvents.HORSE_ANGRY, 1.4F, 0.8F);
        }).onFire((m, t) -> {
            Vec3 at = m.position().add(Moves.facing(m).scale(STOMP_AHEAD * k));
            Moves.quake(m, rear, at, STOMP_R * k, Moves.atk(m, mult), 0.6, 0.45, null, 0);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, at, (STOMP_R + 0.5) * k, color);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 0.7F);
            if (after != null) after.accept(m, at);
        });
        return rear;
    }

    /** 竿立ちの度合い(0〜1。クライアントで馬の体を起こす): 技 rear の溜めで立ち上がり、発動で下ろす。 */
    public static float rearAmount(String action, int tick, int windup, int active) {
        if (!"rear".equals(action) || tick < 0) return 0F;
        if (tick < windup) return Math.min(1F, tick / (windup * 0.7F));
        return Math.max(0F, 1F - (tick - windup) / Math.max(1F, active * 0.6F));
    }

    public static List<Area> newAreas() {
        return new ArrayList<>();
    }
}
