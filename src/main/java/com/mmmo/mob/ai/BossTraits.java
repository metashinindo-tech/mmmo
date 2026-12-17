package com.mmmo.mob.ai;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * ボスの型の持ち味(2026-11-30。依頼者の指示「今の技を踏襲しつつも型ごとに個性が出て楽しめるように」)。
 * 今の技はそのまま。技の後に型ごとの「おまけ」が付く(余震・残響・勢い・飛びかかり など)。
 * 全部、赤い予兆の範囲で見せてから当てる(読めれば避けられる)。型の性質と同じく、試験の force で出した技には付けない。
 * <ul>
 * <li>重撃 = 余震: 技の範囲の外側に、少し遅れて輪の揺れ(離れて避けた相手に届く。離れすぎない・内へ戻る)。</li>
 * <li>術 = 残響: 同じ範囲がもう一度、遅れて発動する(避けた場所へすぐ戻ると当たる)。</li>
 * <li>突進 = 勢い: 技を出すたびに構えが速くなり(最大 3 段)、3 段目の技の後は息切れして長い隙。崩されると勢いが消える。</li>
 * <li>狩人 = 飛びかかり: 技の後、相手の足元へ素早く飛びかかる(小さな円。短い予兆)。</li>
 * <li>空中 = 降り注ぐ: 技の後、相手の周りに小さな円が順に降る(動き続ければ避けられる)。</li>
 * <li>地中 = 地走り: 技の後、相手へ向けて地面が帯で裂ける。</li>
 * <li>搦め手 = 置き罠: 相手の足元に、しばらく足が鈍る場を残す(傷は無い)。</li>
 * <li>守り = 正面の守り: 正面からの傷を減らし、背中からの傷を増やす(回り込む得)。</li>
 * <li>騎士 = 返し: 後隙に正面から打たれると、すぐ前へ切り返す(パリィできる)。</li>
 * <li>行進 = 地響きの列: 技の後、前へ向けて揺れが順に進む。</li>
 * <li>跳ね回り = 跳ね: 技の後、相手の横へ跳んで着地で揺らす。</li>
 * <li>指揮 = 合奏: 技に合わせて、一つ前の技の範囲がもう一度鳴る。</li>
 * </ul>
 * 確率・待ち時間・強さ・形は全部私の判断。
 */
public final class BossTraits {

    public enum Trait { AFTERSHOCK, ECHO, MOMENTUM, POUNCE, RAIN, BURROW, SNARE, FRONT_GUARD, RIPOSTE, TRAMPLE, BOUNCE, ENSEMBLE }

    /** おまけを付ける技の構えの上限(表の構え。これより長い大技・形態の技はそのまま)。 */
    public static final int MAX_WINDUP = 50;
    /** 覚える範囲の数。 */
    public static final int MAX_AREAS = 4;

    // 余震
    public static final float AFTER_CHANCE = 0.5F;
    public static final int AFTER_CD = 100, AFTER_DELAY = 14;
    public static final double AFTER_WIDTH = 3.0;
    public static final float AFTER_DMG = 0.5F;
    // 残響
    public static final float ECHO_CHANCE = 0.4F;
    public static final int ECHO_CD = 120, ECHO_DELAY = 26;
    public static final float ECHO_DMG = 0.6F;
    // 勢い
    public static final int MOM_MAX = 3, EXHAUST = 30;
    public static final float MOM_STEP = 0.08F;
    // 飛びかかり
    public static final float POUNCE_CHANCE = 0.35F;
    public static final int POUNCE_CD = 120, POUNCE_LEAP = 5, POUNCE_T = 12;
    public static final double POUNCE_R = 2.2, POUNCE_MIN = 3, POUNCE_MAX = 14;
    public static final float POUNCE_DMG = 0.7F;
    // 降り注ぐ
    public static final float RAIN_CHANCE = 0.4F;
    public static final int RAIN_CD = 120, RAIN_N = 4, RAIN_FIRST = 16, RAIN_STEP = 4;
    public static final double RAIN_R = 1.6, RAIN_SPREAD = 4.5;
    public static final float RAIN_DMG = 0.4F;
    // 地走り
    public static final float BURROW_CHANCE = 0.4F;
    public static final int BURROW_CD = 120, BURROW_DELAY = 18;
    public static final double BURROW_HALF = 1.3, BURROW_OVER = 3, BURROW_MAX = 24;
    public static final float BURROW_DMG = 0.6F;
    // 置き罠
    public static final float SNARE_CHANCE = 0.45F;
    public static final int SNARE_CD = 140, SNARE_DELAY = 6, SNARE_T = 80, SNARE_PULSE = 10, SNARE_SLOW = 25;
    public static final double SNARE_R = 2.6;
    // 正面の守り
    public static final float GUARD_FRONT = 0.6F, GUARD_BACK = 1.25F;
    public static final double BACK_DOT = -0.3;
    // 返し
    public static final float RIPOSTE_CHANCE = 0.4F;
    public static final int RIPOSTE_CD = 160, RIPOSTE_T = 8;
    public static final double RIPOSTE_R = 4.5, RIPOSTE_HALF = 70;
    public static final float RIPOSTE_DMG = 0.8F;
    // 地響きの列
    public static final float TRAMPLE_CHANCE = 0.5F;
    public static final int TRAMPLE_CD = 100, TRAMPLE_FIRST = 10, TRAMPLE_STEP = 5;
    public static final double TRAMPLE_R = 2.2;
    public static final double[] TRAMPLE_AT = {4, 7, 10};
    public static final float TRAMPLE_DMG = 0.5F;
    // 跳ね
    public static final float BOUNCE_CHANCE = 0.5F;
    public static final int BOUNCE_CD = 80, BOUNCE_LEAP = 2, BOUNCE_T = 14;
    public static final double BOUNCE_R = 3.0, BOUNCE_SIDE = 5.0;
    public static final float BOUNCE_DMG = 0.5F;
    // 合奏
    public static final float ENSEMBLE_CHANCE = 0.4F;
    public static final int ENSEMBLE_CD = 120, ENSEMBLE_DELAY = 12;
    public static final float ENSEMBLE_DMG = 0.5F;

    /** 当てる時の技(パリィの可否と段階だけを見る)。 */
    private static final Move AREA_HIT = Move.of("trait_area").grade(HitGrade.HEAVY).unparryable();
    private static final Move QUICK_HIT = Move.of("trait_quick").grade(HitGrade.HEAVY);

    /** モブごとの持ち味の状態(サーバーのメモリだけ。保存しない)。 */
    public static final class State {
        /** 今の技が出した範囲(大きさの倍を掛ける前)。 */
        final List<Area> areas = new ArrayList<>();
        /** 一つ前の技の範囲(合奏)。 */
        final List<Area> prev = new ArrayList<>();
        boolean recording;
        int momentum;
        float windupMul = 1F;
        int recoverAdd;
        long next, busyUntil, pendingUntil;

        public float windupMul() {
            return windupMul;
        }

        public int recoverAdd() {
            return recoverAdd;
        }

        public int momentum() {
            return momentum;
        }

        /** 試験用。 */
        public void setMomentum(int n) {
            momentum = n;
        }

        public List<Area> areas() {
            return areas;
        }
    }

    private BossTraits() {}

    /** 型の名前 → 持ち味(知らない型は null)。 */
    @Nullable
    public static Trait of(String style) {
        return switch (style) {
            case "重撃" -> Trait.AFTERSHOCK;
            case "術" -> Trait.ECHO;
            case "突進" -> Trait.MOMENTUM;
            case "狩人" -> Trait.POUNCE;
            case "空中" -> Trait.RAIN;
            case "地中" -> Trait.BURROW;
            case "搦め手" -> Trait.SNARE;
            case "守り" -> Trait.FRONT_GUARD;
            case "騎士" -> Trait.RIPOSTE;
            case "行進" -> Trait.TRAMPLE;
            case "跳ね回り" -> Trait.BOUNCE;
            case "指揮" -> Trait.ENSEMBLE;
            default -> null;
        };
    }

    /** そのモブの持ち味(型の無いモブ・レイドのボスは null)。 */
    @Nullable
    public static Trait of(MmmoMob m) {
        BossStyle s = BossStyle.of(m.kindId());
        return s == null || !m.grandFx() ? null : of(s.style());
    }

    /** 今、持ち味を使うか(型の性質が入っている = 自分で選んだ技)。 */
    private static boolean on(MmmoMob m) {
        return m.styleOn() && m.level() instanceof ServerLevel;
    }

    private static long now(MmmoMob m) {
        return m.level().getGameTime();
    }

    /** 持ち味の動きの最中(次の技を選ばない)。 */
    public static boolean busy(MmmoMob m) {
        return m.traits.busyUntil > now(m);
    }

    /** 持ち味の予兆が残っている(技の終わりに予兆を消さない)。 */
    public static boolean pending(MmmoMob m) {
        return m.traits.pendingUntil > now(m);
    }

    /** Telegraphs.show から: 今の技の範囲を覚える。 */
    public static void record(MmmoMob m, Area area) {
        State s = m.traits;
        if (s.recording && s.areas.size() < MAX_AREAS) s.areas.add(area);
    }

    /** MoveGoal.start から(構えの長さを決める前)。 */
    public static void beforeStart(MmmoMob m, Move cur, boolean byForce) {
        State s = m.traits;
        s.areas.clear();
        s.recording = true;
        s.windupMul = 1F;
        s.recoverAdd = 0;
        if (byForce || !on(m) || of(m) != Trait.MOMENTUM || cur.baseTiming(m).windup() > MAX_WINDUP) return;
        s.windupMul = 1F - MOM_STEP * s.momentum;
        if (s.momentum >= MOM_MAX) s.recoverAdd = EXHAUST;
        if (s.momentum > 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.0 + s.momentum * 0.6, m.hitColor());
    }

    /** MoveGoal.fire から(技が出た後)。 */
    public static void onFire(MmmoMob m, Move cur, @Nullable LivingEntity t) {
        State s = m.traits;
        Trait tr = of(m);
        if (tr == null || !on(m) || cur.baseTiming(m).windup() > MAX_WINDUP || s.areas.isEmpty()) return;
        if (tr == Trait.MOMENTUM) {
            if (s.momentum >= MOM_MAX) {
                s.momentum = 0;
                exhaust(m);
            } else {
                s.momentum++;
            }
            return;
        }
        if (s.next > now(m)) return;
        float chance = switch (tr) {
            case AFTERSHOCK -> AFTER_CHANCE;
            case ECHO -> ECHO_CHANCE;
            case RAIN -> RAIN_CHANCE;
            case SNARE -> SNARE_CHANCE;
            case TRAMPLE -> TRAMPLE_CHANCE;
            case ENSEMBLE -> s.prev.isEmpty() ? 0F : ENSEMBLE_CHANCE;
            default -> 0F;
        };
        if (m.getRandom().nextFloat() < chance) run(m, tr, t);
    }

    /** MoveGoal.stop から(技の終わり)。 */
    public static void onEnd(MmmoMob m, Move cur, @Nullable LivingEntity t, boolean interrupted) {
        State s = m.traits;
        s.recording = false;
        s.windupMul = 1F;
        s.recoverAdd = 0;
        Trait tr = of(m);
        if (tr == Trait.MOMENTUM && interrupted) s.momentum = 0;   // 崩されると勢いが消える
        if (!s.areas.isEmpty()) {
            s.prev.clear();
            s.prev.addAll(s.areas);
        }
        if (tr == null || interrupted || !on(m) || cur.baseTiming(m).windup() > MAX_WINDUP || s.areas.isEmpty() || s.next > now(m)) return;
        if (t == null || !t.isAlive()) return;
        double d = m.distanceTo(t);
        float chance = switch (tr) {
            case POUNCE -> d >= POUNCE_MIN && d <= POUNCE_MAX * m.sizeScale() ? POUNCE_CHANCE : 0F;
            case BURROW -> d <= BURROW_MAX * m.sizeScale() ? BURROW_CHANCE : 0F;
            case BOUNCE -> BOUNCE_CHANCE;
            default -> 0F;
        };
        if (m.getRandom().nextFloat() < chance) run(m, tr, t);
    }

    /**
     * 持ち味をすぐ出す(確率と待ち時間は見ない。試験からも呼ぶ)。範囲を使う物(余震・残響・合奏)は今の技・一つ前の技の範囲を使う。
     * 勢い・正面の守りは技と傷の中で効く物なので、ここでは何もしない。返しは t がプレイヤーの時だけ。
     */
    public static void run(MmmoMob m, Trait tr, @Nullable LivingEntity t) {
        State s = m.traits;
        boolean alive = t != null && t.isAlive();
        switch (tr) {
            case AFTERSHOCK -> {
                if (!s.areas.isEmpty()) aftershock(m, List.copyOf(s.areas));
            }
            case ECHO -> {
                if (!s.areas.isEmpty()) echo(m, List.copyOf(s.areas), ECHO_DELAY, ECHO_DMG, ECHO_CD);
            }
            case ENSEMBLE -> {
                if (!s.prev.isEmpty()) echo(m, List.copyOf(s.prev), ENSEMBLE_DELAY, ENSEMBLE_DMG, ENSEMBLE_CD);
            }
            case RAIN -> {
                if (alive) rain(m, t);
            }
            case SNARE -> {
                if (alive) snare(m, t.position());
            }
            case TRAMPLE -> trample(m);
            case POUNCE -> {
                if (alive) pounce(m, t);
            }
            case BURROW -> {
                if (alive) burrow(m, t);
            }
            case BOUNCE -> {
                if (alive) bounce(m, t);
            }
            case RIPOSTE -> {
                if (t instanceof Player p) riposte(m, p);
            }
            default -> {}
        }
    }

    /** 試験用: 今の技の範囲として覚えさせる。 */
    public static void remember(MmmoMob m, Area a, boolean prev) {
        (prev ? m.traits.prev : m.traits.areas).add(a);
    }

    /** MmmoMob.hurt から: 傷の倍(正面の守り)。崩れ・ダウンの間は呼ばない。 */
    public static float hurtMult(MmmoMob m, DamageSource src) {
        Entity a = src.getEntity();
        if (a == null || !on(m) || of(m) != Trait.FRONT_GUARD) return 1F;
        if (m.fromFront(a.position())) {
            Moves.fx(m, MobFx.Kind.SIGN, m.position().add(Moves.flat(m.position(), a.position()).scale(m.getBbWidth() * 0.6)).add(0, m.getBbHeight() * 0.5, 0), 0.8, 0xE8E8FF);
            return GUARD_FRONT;
        }
        Vec3 f = Vec3.directionFromRotation(0F, m.yBodyRot);
        Vec3 to = new Vec3(a.getX() - m.getX(), 0, a.getZ() - m.getZ());
        return to.lengthSqr() > 1.0E-6 && f.dot(to.normalize()) <= BACK_DOT ? GUARD_BACK : 1F;
    }

    /** MmmoMob.hurt から(傷が入った後): 返し。 */
    public static void afterHurt(MmmoMob m, DamageSource src) {
        if (!(src.getEntity() instanceof Player p) || !on(m) || of(m) != Trait.RIPOSTE || !m.isAlive() || !m.canAct()) return;
        State s = m.traits;
        if (s.next > now(m) || busy(m) || !m.moveGoal().inRecover() || !m.fromFront(p.position())) return;
        if (m.getRandom().nextFloat() >= RIPOSTE_CHANCE) return;
        riposte(m, p);
    }

    // ---- それぞれの持ち味

    private static void later(MmmoMob m, int ticks, Runnable r) {
        if (!(m.level() instanceof ServerLevel sl)) return;
        Scheduler.later(sl, ticks, () -> {
            if (m.isAlive() && !m.isRemoved()) r.run();
        });
    }

    private static void show(MmmoMob m, Area a, int ticks) {
        Telegraphs.show(m, a, ticks, false);
        State s = m.traits;
        s.pendingUntil = Math.max(s.pendingUntil, now(m) + ticks + 2);
    }

    private static void strike(MmmoMob m, Move mv, Area a, float mult, double knock, double up) {
        Vec3 c = a.center();
        for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, mv, e, Moves.atk(m, mult), Moves.flat(c, e.position()).scale(knock), up);
    }

    private static double scale(MmmoMob m) {
        return m.sizeScale() * m.areaScale();
    }

    private static void cool(MmmoMob m, int cd) {
        m.traits.next = now(m) + cd;
    }

    private static void aftershock(MmmoMob m, List<Area> src) {
        cool(m, AFTER_CD);
        List<Area> rings = new ArrayList<>();
        for (Area a : src) {
            double r = a.shape() == Area.Shape.LINE ? Math.max(1.5, a.b()) : a.a();
            rings.add(Area.ring(a.shape() == Area.Shape.LINE ? a.center() : a.origin(), r, r + AFTER_WIDTH));
        }
        for (Area a : rings) show(m, a, AFTER_DELAY);
        later(m, AFTER_DELAY, () -> {
            for (Area a : rings) {
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), a.a() * m.areaScale(), m.hitColor());
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.origin(), 0F, a.a() * scale(m), m.hitColor(), false);
                strike(m, AREA_HIT, a, AFTER_DMG, 0.6, 0.35);
            }
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        });
    }

    private static void echo(MmmoMob m, List<Area> src, int delay, float dmg, int cd) {
        cool(m, cd);
        for (Area a : src) {
            show(m, a, delay);
            Moves.fx(m, MobFx.Kind.MAGIC_CIRCLE, a.center(), (float) delay, Math.max(1.5, a.reach() * scale(m) * 0.6), m.hitColor(), false);
        }
        Moves.sound(m, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1F, 1.2F);
        later(m, delay, () -> {
            for (Area a : src) {
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.center(), Math.max(1.0, a.reach() * m.areaScale() * 0.6), m.hitColor());
                strike(m, AREA_HIT, a, dmg, 0.5, 0.3);
            }
            Moves.sound(m, SoundEvents.EVOKER_CAST_SPELL, 1.2F, 0.8F);
        });
    }

    private static void exhaust(MmmoMob m) {
        Moves.fx(m, MobFx.Kind.DUST, m.position(), 2.4, 0xB0A898);
        Moves.sound(m, SoundEvents.RAVAGER_STUNNED, 1F, 1.1F);
    }

    private static void pounce(MmmoMob m, LivingEntity t) {
        cool(m, POUNCE_CD);
        m.traits.busyUntil = now(m) + POUNCE_T + 4;
        Vec3 c = t.position();
        Area a = Area.circle(c, POUNCE_R);
        show(m, a, POUNCE_T);
        Moves.fx(m, MobFx.Kind.SIGN, m.position().add(0, m.getBbHeight() * 0.7, 0), Math.max(0.6, m.getBbWidth() * 0.5), m.hitColor());
        later(m, POUNCE_LEAP, () -> {
            double d = Math.max(0, m.position().distanceTo(c) - m.getBbWidth() * 0.4);
            Moves.leapAt(m, c, Math.min(1.6, d / ((POUNCE_T - POUNCE_LEAP) * 0.8)), 0.42);
            Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.4, m.hitColor());
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.7F);
        });
        later(m, POUNCE_T, () -> {
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, c, POUNCE_R * m.areaScale(), m.hitColor());
            strike(m, QUICK_HIT, a, POUNCE_DMG, 0.5, 0.25);
        });
    }

    private static void rain(MmmoMob m, LivingEntity t) {
        cool(m, RAIN_CD);
        Vec3 base = t.position();
        for (int i = 0; i < RAIN_N; i++) {
            double ang = m.getRandom().nextDouble() * Math.PI * 2, d = i == 0 ? 0 : RAIN_SPREAD * (0.4 + 0.6 * m.getRandom().nextDouble());
            Vec3 c = base.add(Math.cos(ang) * d, 0, Math.sin(ang) * d);
            int delay = RAIN_FIRST + RAIN_STEP * i;
            Area a = Area.circle(c, RAIN_R);
            show(m, a, delay);
            Moves.fx(m, MobFx.Kind.ROCKFALL, c, (float) delay, RAIN_R * scale(m), m.hitColor(), false);
            later(m, delay, () -> strike(m, AREA_HIT, a, RAIN_DMG, 0.3, 0.2));
        }
    }

    private static void burrow(MmmoMob m, LivingEntity t) {
        cool(m, BURROW_CD);
        Vec3 from = m.position(), dir = Moves.flat(from, t.position());
        if (dir == Vec3.ZERO) return;
        float yaw = Area.yawOf(dir);
        double world = from.distanceTo(t.position()) + BURROW_OVER;   // 相手の先まで(実際の長さ)
        Area a = Area.line(from, yaw, world / scale(m), BURROW_HALF);   // 予兆と当たりは大きさの倍を掛けるので、その分を割っておく
        show(m, a, BURROW_DELAY);
        for (int i = 1; i <= 4; i++) Moves.fx(m, MobFx.Kind.DUST, from.add(dir.scale(world * i / 4.0)), 1.2, m.hitColor());
        later(m, BURROW_DELAY, () -> {
            for (double d = 2; d <= world; d += 3) Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, from.add(dir.scale(d)), 0F, 2.0, m.hitColor(), false);
            strike(m, AREA_HIT, a, BURROW_DMG, 0.2, 0.55);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.8F);
        });
    }

    private static void snare(MmmoMob m, Vec3 c) {
        cool(m, SNARE_CD);
        double r = SNARE_R * m.areaScale();
        for (int k = SNARE_DELAY; k < SNARE_DELAY + SNARE_T; k += SNARE_PULSE) {
            final int at = k;
            later(m, k, () -> {
                if ((at - SNARE_DELAY) % (SNARE_PULSE * 2) == 0) Moves.fx(m, MobFx.Kind.WEB, c, r, m.hitColor());
                for (LivingEntity e : Moves.foes(m, c, SNARE_R * m.areaScale()))
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SNARE_SLOW, 1));
            });
        }
    }

    private static void riposte(MmmoMob m, Player p) {
        cool(m, RIPOSTE_CD);
        m.traits.busyUntil = now(m) + RIPOSTE_T + 6;
        m.moveGoal().interrupt();
        Vec3 dir = Moves.flat(m.position(), p.position());
        float yaw = dir == Vec3.ZERO ? m.getYRot() : Area.yawOf(dir);
        m.setYRot(yaw);
        m.yBodyRot = yaw;
        m.yHeadRot = yaw;
        Area a = Area.fan(m.position(), yaw, RIPOSTE_R, RIPOSTE_HALF);
        show(m, a, RIPOSTE_T);
        Moves.fx(m, MobFx.Kind.SIGN, m.position().add(0, m.getBbHeight() * 0.6, 0), Math.max(0.8, m.getBbWidth() * 0.6), 0xFFFFFF);
        Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1F, 0.8F);
        later(m, RIPOSTE_T, () -> {
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), yaw, RIPOSTE_R * scale(m), m.hitColor(), false);
            strike(m, QUICK_HIT, a, RIPOSTE_DMG, 0.7, 0.2);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.6F);
        });
    }

    private static void trample(MmmoMob m) {
        cool(m, TRAMPLE_CD);
        Vec3 dir = Moves.facing(m), from = m.position();
        for (int i = 0; i < TRAMPLE_AT.length; i++) {
            Vec3 c = from.add(dir.scale(TRAMPLE_AT[i] * m.sizeScale()));
            int delay = TRAMPLE_FIRST + TRAMPLE_STEP * i;
            Area a = Area.circle(c, TRAMPLE_R);
            show(m, a, delay);
            later(m, delay, () -> {
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, c, TRAMPLE_R * m.areaScale(), m.hitColor());
                Moves.fx(m, MobFx.Kind.DUST, c, 1.5, m.hitColor());
                strike(m, AREA_HIT, a, TRAMPLE_DMG, 0.5, 0.3);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.2F);
            });
        }
    }

    private static void bounce(MmmoMob m, LivingEntity t) {
        cool(m, BOUNCE_CD);
        m.traits.busyUntil = now(m) + BOUNCE_T + 2;
        Vec3 dir = Moves.flat(m.position(), t.position());
        if (dir == Vec3.ZERO) dir = Moves.facing(m);
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(m.getRandom().nextBoolean() ? 1 : -1);
        Vec3 c = t.position().add(side.scale(BOUNCE_SIDE * m.sizeScale()));
        Area a = Area.circle(c, BOUNCE_R);
        show(m, a, BOUNCE_T);
        later(m, BOUNCE_LEAP, () -> {
            double d = m.position().distanceTo(c);
            Moves.leapAt(m, c, Math.min(1.4, d / ((BOUNCE_T - BOUNCE_LEAP) * 0.8)), 0.6);
            Moves.sound(m, SoundEvents.SLIME_JUMP, 1.2F, 0.6F);
        });
        later(m, BOUNCE_T, () -> {
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, c, BOUNCE_R * m.areaScale(), m.hitColor());
            strike(m, AREA_HIT, a, BOUNCE_DMG, 0.6, 0.4);
            Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.4F, 0.5F);
        });
    }
}
