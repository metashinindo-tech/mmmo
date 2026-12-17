package com.mmmo.mob.ai;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import net.minecraft.world.entity.LivingEntity;

/**
 * 敵の技ひとつ(danmati の Move を基準に移植)。流れ: 予兆(溜め)→ 発動 → 続く動き → 硬直(隙)。MoveGoal が選んで動かす。
 * 時刻はモブの技の時刻の表(MoveTimings。動きのファイルと同時に作る)から引く。ここに書く数は表に無い時の既定値。
 * 溜めの間は止まって相手を向き、予兆のエフェクト(mob/fx/MobFx)を出す(marker を決めれば足元に範囲の印も)。構え(stance)は溜めから発動の終わりまで出す。
 */
public final class Move {

    /** 発動後の毎 tick(k = 発動から何 tick 目、0 始まり)。 */
    public interface Tick {
        void tick(MmmoMob m, LivingEntity t, int k);
    }

    public final String id;
    String anim;
    int cooldown = 100, weight = 1;
    MoveTiming fallback = new MoveTiming(10, 4, 10);
    double min = 0, max = 4;
    float hpBelow = 2F;
    boolean once, lockMove = true, needSight = true, parryable = true;
    /** 溜めと発動の間、相手を目で追うか(false = 始めに相手を向いたら、その向きのまま: 予兆の範囲がずれない)。 */
    boolean aim = true;
    BiPredicate<MmmoMob, LivingEntity> when = (m, t) -> true;
    BiConsumer<MmmoMob, LivingEntity> start, fire, end;
    Tick tick;
    /** 溜めの間、体へ集まる光の色(0xRRGGBB。負なら出さない)。 */
    int signColor = -1;
    Stance stance = Stance.NONE;
    HitGrade grade = HitGrade.LIGHT;
    /** 予兆の印の半径(0 で印なし)と、印の中心が相手の足元か(false なら自分の前)。 */
    double marker;
    boolean markerOnTarget = true;
    /** 自分の前方の印の中心までの距離(負なら半径と同じ)。 */
    double markerAhead = -1;
    /** 技の最中の強靱の上乗せ(この分だけ崩しを受けても怯まない)。 */
    float armor;

    private Move(String id) {
        this.id = id;
        this.anim = id;
    }

    public static Move of(String id) {
        return new Move(id);
    }

    /** 間合い(相手との距離、ブロック)。 */
    public Move range(double min, double max) {
        this.min = min;
        this.max = max;
        return this;
    }

    public Move cooldown(int t) {
        this.cooldown = t;
        return this;
    }

    /** 表に無い時の時刻(溜め・発動の後・硬直)。 */
    public Move timing(int windup, int active, int recover) {
        this.fallback = new MoveTiming(windup, active, recover);
        return this;
    }

    public Move weight(int w) {
        this.weight = w;
        return this;
    }

    public Move hpBelow(float r) {
        this.hpBelow = r;
        return this;
    }

    public Move once() {
        this.once = true;
        return this;
    }

    /** 溜めの間も動ける(足を止めない)。 */
    public Move moving() {
        this.lockMove = false;
        return this;
    }

    public Move blind() {
        this.needSight = false;
        return this;
    }

    /** パリィできない(避けるしかない)攻撃。予兆を大きくする。 */
    public Move unparryable() {
        this.parryable = false;
        return this;
    }

    /** 始めに相手を向いたら、溜めと発動の間は向きを変えない(予兆の赤いエリアを出す技)。 */
    public Move noAim() {
        this.aim = false;
        return this;
    }

    public Move when(BiPredicate<MmmoMob, LivingEntity> c) {
        this.when = c;
        return this;
    }

    public Move onStart(BiConsumer<MmmoMob, LivingEntity> f) {
        this.start = f;
        return this;
    }

    public Move onFire(BiConsumer<MmmoMob, LivingEntity> f) {
        this.fire = f;
        return this;
    }

    public Move active(Tick tick) {
        this.tick = tick;
        return this;
    }

    public Move onEnd(BiConsumer<MmmoMob, LivingEntity> f) {
        this.end = f;
        return this;
    }

    /** 溜めの間、この色の光の粒が体へ集まる(技の性質の色: 風・毒・胞子など)。 */
    public Move sign(int color) {
        this.signColor = color;
        return this;
    }

    public Move stance(Stance s) {
        this.stance = s;
        return this;
    }

    /** 当てた時の打撃演出の段階(ヒットストップの重さ)。 */
    public Move grade(HitGrade g) {
        this.grade = g;
        return this;
    }

    /** 予兆の範囲の印。onTarget: 相手の足元(false なら自分の前方 radius の所)。 */
    public Move marker(double radius, boolean onTarget) {
        this.marker = radius;
        this.markerOnTarget = onTarget;
        return this;
    }

    /** 自分を中心にした予兆の範囲の印。 */
    public Move markerSelf(double radius) {
        marker(radius, false);
        this.markerAhead = 0;
        return this;
    }

    public Move armor(float a) {
        this.armor = a;
        return this;
    }

    /** 動きの名前(既定は技の名前)。 */
    public Move anim(String a) {
        this.anim = a;
        return this;
    }

    public boolean parryable() {
        return parryable;
    }

    public HitGrade grade() {
        return grade;
    }

    public Stance stance() {
        return stance;
    }

    /** 届く距離の上限(world/SiegeUnits が、撃つ役の動きを選ぶのに使う)。 */
    public double maxRange() {
        return max;
    }

    public String anim() {
        return anim;
    }

    /** このモブでの時刻。 */
    /** 溜めの変化を入れる前の時刻(構えの縮めは入る)。 */
    public MoveTiming baseTiming(MmmoMob m) {
        return MoveTimings.of(m.kindId(), anim, fallback);
    }

    public MoveTiming timing(MmmoMob m) {
        MoveTiming t = baseTiming(m);
        float k = m.windupScale();
        k *= m.styleWindup();   // ボスの型(BossStyle.windup)
        k *= m.traits.windupMul();   // ボスの型の持ち味(突進の勢い)
        if (k != 1F && t.windup() > 0) t = new MoveTiming(Math.max(1, Math.round(t.windup() * k)), t.active(), t.recover());   // 構え(予兆が満ちるまで)だけを縮める
        float rk = m.styleRecover();   // ボスの型(BossStyle.recover): 後隙
        if (rk != 1F) t = new MoveTiming(t.windup(), t.active(), Math.max(0, Math.round(t.recover() * rk)));
        if (m.traits.recoverAdd() > 0) t = new MoveTiming(t.windup(), t.active(), t.recover() + m.traits.recoverAdd());   // 突進の息切れ
        int hold = m.holdTicks(this);   // 溜めの変化(BossStyle.holds): 今の技の構えをその分だけ伸ばす。予兆の範囲もこの長さで出る
        return hold > 0 ? new MoveTiming(t.windup() + hold, t.active(), t.recover()) : t;
    }
}
