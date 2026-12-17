package com.mmmo.combat.hit;

import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * ヒットストップ。実体ごとに「この時刻まで動きを止める」を持つ。止めるのは Epic Fight の動きの再生だけ(サーバー全体は止めない)。
 * サーバーとクライアントの両方で使う(実体が別なので混ざらない)。当たり判定の時刻がずれないよう、サーバー側でも同じ長さだけ止める。
 * 入る経路は start、解く経路は「時刻が来る」か clear。消えた実体は自動で忘れる(WeakHashMap)。
 */
public final class HitStop {

    /** 1回で止められる上限(tick)。定義の書き間違いで固まり続けないための安全弁。 */
    public static final int MAX_TICKS = 10;
    /** 通常攻撃(プレイヤーのコンボ・ダッシュ・空中)のヒットストップの間の再生の速さ(依頼者の指示 2026-11-13: 通常攻撃は短く)。0.5 = 止まる長さが半分。 */
    public static final float COMBO_SPEED = 0.5F;

    /** 止まる時刻と、その間の再生の速さ(0 = 止める)。 */
    private record Stop(long until, float speed) {}

    private static final Map<Entity, Stop> UNTIL = Collections.synchronizedMap(new WeakHashMap<>());

    private HitStop() {}

    /** entity の動きを、次の tick から ticks の間止める。重ねて呼んだ時は長い方が残る。 */
    public static void start(Entity entity, int ticks) {
        start(entity, ticks, 0F);
    }

    /** entity の動きを、次の tick から ticks の間、speed の速さに落とす(0 = 止める)。重ねて呼んだ時は長い方が残り、速さは遅い方。 */
    public static void start(Entity entity, int ticks, float speed) {
        if (entity == null || ticks <= 0) return;
        long until = entity.level().getGameTime() + Math.min(ticks, MAX_TICKS) + 1;
        Stop next = new Stop(until, Math.max(0F, Math.min(1F, speed)));
        UNTIL.merge(entity, next, (a, b) -> new Stop(Math.max(a.until, b.until), Math.min(a.speed, b.speed)));
    }

    /** 今、止まっている(遅くなっている)か。時刻を過ぎていたら解く。 */
    public static boolean isStopped(Entity entity) {
        Stop st = UNTIL.get(entity);
        if (st == null) return false;
        if (entity.level().getGameTime() >= st.until) {
            UNTIL.remove(entity);
            return false;
        }
        return true;
    }

    /** すぐに解く(死亡・転移などで止めたままにしない時)。 */
    public static void clear(Entity entity) {
        UNTIL.remove(entity);
    }

    /** 動きの再生速度に掛ける。止まっている間は 0(通常攻撃は COMBO_SPEED)。 */
    public static float playSpeed(Entity entity, float speed) {
        if (!isStopped(entity)) return speed;
        Stop st = UNTIL.get(entity);
        return st == null ? speed : speed * st.speed;
    }
}
