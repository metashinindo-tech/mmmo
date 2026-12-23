package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 灰の槍騎士(灰都アシュヴェルの夜の主。Lv54。依頼者の指示 2026-11-25)。黒鉄の鎧の首なしの槍騎士。首の切り口から青い鬼火が噴き、
 * 自分の頭は槍の先の灯籠の中で燃える。冥馬(騎獣の馬の形。黒い体に青い鬼火のたてがみ)に乗る。
 * 第一形態(馬上): 突き / 払い / 突撃(パリィ不可。壁でダウン)/ 竿立ち(踏み下ろしの後、外へ火の輪。パリィ不可)/ 灯籠の光(前へ長い光線。火傷。パリィ不可)。
 * 体力が半分で咆哮し、冥馬が鬼火になって崩れる → 第二形態(徒歩。槍と盾): 突き / 払い / 盾打ち(気絶)/ 冥馬を呼ぶ(霊になった冥馬が相手を通る線を駆け抜ける。
 * 第二形態では呼ばなくても CALL_EVERY ごとに 1 頭が駆け抜ける)。
 * 攻略の答え: 馬上は突撃の後と竿立ちの後が隙。火の輪は踏んだ円の中(馬の足元)へ入るか外へ離れる。徒歩は盾打ちの届かない横から。霊の線は横へ避ける。
 * 数値は私の判断の初期値。形と動きは tools/gen_mobs.py の ash_lancer。出現は world/AshLancerNight。
 */
public class AshLancer extends AltarBoss implements Lancers.Rider {

    public static final String ID = "ash_lancer";
    public static final int COLOR = 0x6EBEFF;
    public static final double K = Lancers.RIDER_K * BOSS_GROW;
    public static final double PHASE2 = 0.2;
    /** 火の輪: 踏んだ円の外へ広がる幅と、出るまでの間(tick)。火傷の長さ。 */
    public static final double RING_W = 3.0 * K;
    public static final int RING_DELAY = 14, BURN_TICKS = 80;
    /** 灯籠の光: 線の長さと幅。 */
    public static final double BEAM_LEN = 16 * K, BEAM_HALF = 0.9 * K;
    /** 盾打ち: 前の扇の半径と開き、気絶の長さ。 */
    public static final double BASH_R = 3.0 * K, BASH_HALF = 55;
    public static final int BASH_STUN = 20;
    /** 冥馬の霊: 線の長さ(相手の手前から向こうまで)・幅・走る長さ(tick)・呼ばなくても駆ける間(tick)。 */
    public static final double SPIRIT_LEN = 22 * K, SPIRIT_HALF = 1.1 * K;
    public static final int SPIRIT_RUN = 24, SPIRIT_WARN = 22, CALL_EVERY = 240;
    /** 徒歩の時の当たりの大きさ(幅・高さ。ブロック)。 */
    public static final float FOOT_W = 0.9F * (float) K, FOOT_H = 2.4F * (float) K;

    private static final EntityDataAccessor<Boolean> DISMOUNTED = SynchedEntityData.defineId(AshLancer.class, EntityDataSerializers.BOOLEAN);

    /** 駆けている冥馬の霊(今の場所・向き・残りの tick・もう打った相手)。 */
    private static final class Run {
        Vec3 at;
        final Vec3 step;
        int left;
        @Nullable
        KnightSteed look;
        final Set<Integer> hit = new HashSet<>();

        Run(Vec3 at, Vec3 step, int left) {
            this.at = at;
            this.step = step;
            this.left = left;
        }
    }

    private final List<Run> runs = new ArrayList<>();
    private int sinceCall;
    @Nullable
    private Move callMove;

    public AshLancer(EntityType<? extends AshLancer> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DISMOUNTED, false);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public boolean mounted() {
        return !entityData.get(DISMOUNTED);
    }

    @Override
    public double preferredMin() {
        return (mounted() ? 3.0 : 1.5) * K;
    }

    @Override
    public double preferredMax() {
        return (mounted() ? 8.0 : 3.5) * K;
    }

    @Override
    public int steedLook() {
        return KnightSteed.ASH;
    }

    @Override
    public double riderScale() {
        return K;
    }

    @Override
    public List<Area> lanceAreas() {
        return areas();
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("ash_lancer_rage");
    }

    /** 徒歩の間は、歩容の代わりに立った動きを流す。 */
    @Nullable
    @Override
    public String loopOverride() {
        if (mounted()) return null;
        return gaitSpeed() > 0.4 ? "foot_walk" : "foot_idle";
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return mounted() ? super.getDefaultDimensions(pose) : EntityDimensions.scalable(FOOT_W, FOOT_H);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DISMOUNTED.equals(key)) refreshDimensions();
    }

    /** 冥馬が鬼火になって崩れ、徒歩になる(戻る経路なし。第二形態の間はずっと徒歩。読み込みの後は aiStep が付け直す)。 */
    public void dismount() {
        if (!mounted()) return;
        entityData.set(DISMOUNTED, true);
        refreshDimensions();
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.6 * K, 0), 4.0 * K, COLOR);
        Moves.fx(this, MobFx.Kind.FLAME, position(), 3.0 * K, COLOR);
        Moves.sound(this, SoundEvents.HORSE_DEATH, 1.6F, 0.5F);
        Moves.sound(this, SoundEvents.FIRECHARGE_USE, 1.6F, 0.6F);
        sinceCall = CALL_EVERY / 2;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        // 第二形態なのに馬上(読み込みの後・咆哮が途中で切れた時): 咆哮の最中でなければ降りる
        if (phase() == 2 && mounted() && !(moveGoal != null && moveGoal.current() != null && "roar".equals(moveGoal.current().id))) dismount();
        tickRuns();
        if (!mounted() && getTarget() != null && ++sinceCall >= CALL_EVERY) {
            sinceCall = 0;
            spirit(getTarget());
        }
    }

    /** 冥馬の霊を 1 頭、相手を通る線で駆けさせる: 予告の線を SPIRIT_WARN の間見せてから走る。 */
    public void spirit(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        double a = getRandom().nextDouble() * Math.PI * 2;
        Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
        Vec3 from = new Vec3(t.getX(), getY(), t.getZ()).subtract(dir.scale(SPIRIT_LEN / 2));
        Area line = Area.line(from, Area.yawOf(dir), SPIRIT_LEN / (sizeScale() * areaScale()), SPIRIT_HALF);
        Telegraphs.show(this, line, SPIRIT_WARN);
        Moves.sound(this, SoundEvents.HORSE_ANGRY, 2.0F, 0.5F);
        Scheduler.later(sl, SPIRIT_WARN, () -> {
            if (!isAlive() || level() != sl) return;
            Run run = new Run(from, dir.scale(SPIRIT_LEN / SPIRIT_RUN), SPIRIT_RUN);
            runs.add(run);
            KnightSteed s = ModEntityTypes.KNIGHT_STEED.get().create(sl);
            if (s == null) return;
            run.look = s;
            s.setPos(from.x, from.y, from.z);
            s.setLook(KnightSteed.SPIRIT, (float) (K * getScale()));
            s.run(dir, SPIRIT_LEN / SPIRIT_RUN, SPIRIT_RUN);
            sl.addFreshEntity(s);
            Moves.sound(this, SoundEvents.HORSE_GALLOP, 2.0F, 0.6F);
        });
    }

    /** 駆けている霊を 1 tick 進め、触れた相手を 1 回ずつ打つ。 */
    private void tickRuns() {
        if (runs.isEmpty()) return;
        Move as = callMove;
        for (Iterator<Run> it = runs.iterator(); it.hasNext();) {
            Run r = it.next();
            r.at = r.at.add(r.step);
            if (as != null)
                for (LivingEntity e : Moves.foes(this, r.at, SPIRIT_HALF + 0.4 * K))
                    if (r.hit.add(e.getId())) Moves.hit(this, as, e, Moves.atk(this, 1.4F), r.step.normalize().scale(1.1), 0.4, ModEffects.BURN, BURN_TICKS);
            if (--r.left <= 0) {
                if (r.look != null) r.look.discard();   // 読み込みの外へ走り出た姿は自分で消えないので、ここで消す
                it.remove();
            }
        }
    }

    /** 駆けている霊の数(テスト用)。 */
    public int spirits() {
        return runs.size();
    }

    @Override
    protected List<Move> buildMoves() {
        java.util.function.BiPredicate<MmmoMob, LivingEntity> up = (m, t) -> ((AshLancer) m).mounted(), foot = (m, t) -> !((AshLancer) m).mounted();
        Move thrust = Lancers.thrust("thrust", K, COLOR, 1.1F).when(up), sweep = Lancers.sweep("sweep", K, COLOR, 1.0F).when(up);
        Move charge = Lancers.charge("charge", K, COLOR, 1.5F, 6 * K, 18 * K).when(up);
        Move rear = Lancers.rear("rear", K, COLOR, 1.4F, (m, at) -> ((AshLancer) m).fireRing(at)).when(up);
        Move lantern = Move.of("lantern").range(4 * K, BEAM_LEN).cooldown(170).weight(3).timing(22, 10, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim().when(up);
        lantern.onStart((m, t) -> {
            AshLancer a = (AshLancer) m;
            float yaw = Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            a.show(Area.line(m.position(), yaw, BEAM_LEN, BEAM_HALF), a.windup(lantern));
            Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 1.6F, 1.4F);
        }).onFire((m, t) -> {
            Area a = ((AshLancer) m).areas().get(0);
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lantern, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.2, ModEffects.BURN, BURN_TICKS);
            for (int i = 2; i < BEAM_LEN; i += 3) Moves.fx(m, MobFx.Kind.FLAME, m.position().add(Moves.facing(m).scale(i)).add(0, 1.0, 0), 1.2 * K, COLOR);
            Moves.fx(m, MobFx.Kind.LIGHT_RAY, m.position(), m.getYRot(), BEAM_LEN, COLOR, false);   // 大技の演出: 灯籠の青い光線
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.8F, 0.7F);
        });
        Move fthrust = Lancers.thrust("foot_thrust", K, COLOR, 1.2F).when(foot), fsweep = Lancers.sweep("foot_sweep", K, COLOR, 1.1F).when(foot);
        Move bash = Move.of("bash").range(0, BASH_R).cooldown(90).weight(3).timing(12, 4, 14).grade(HitGrade.HEAVY).sign(COLOR).noAim().when(foot);
        bash.onStart((m, t) -> ((AshLancer) m).show(Area.fan(m.position(), m.getYRot(), BASH_R, BASH_HALF), ((AshLancer) m).windup(bash)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, ((AshLancer) m).areas().get(0)))
                        Moves.hit(m, bash, e, Moves.atk(m, 0.9F), Moves.facing(m).scale(1.4), 0.3, ModEffects.STUN, BASH_STUN);
                    Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1.6F, 0.6F);
                });
        Move call = Move.of("call").range(0, 20 * K).cooldown(200).weight(3).timing(20, 10, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim().when(foot);
        callMove = call;
        call.onFire((m, t) -> {
            AshLancer a = (AshLancer) m;
            a.spirit(t);
            a.sinceCall = 0;
        });
        Move roar = roarMove(COLOR);
        roar.onEnd((m, t) -> {
            if (phase2(m)) ((AshLancer) m).dismount();
        });
        return List.of(thrust, sweep, charge, rear, lantern, fthrust, fsweep, bash, call, roar);
    }

    /** 竿立ちの踏み下ろしの後: 踏んだ円の外へ火の輪(予告 → 火傷の傷)。 */
    private void fireRing(Vec3 at) {
        if (!(level() instanceof ServerLevel sl)) return;
        double inner = Lancers.STOMP_R * K, outer = inner + RING_W;
        Area ring = Area.ring(at, inner, outer);
        Telegraphs.show(this, ring, RING_DELAY);
        Move as = moveGoal == null ? null : moveGoal.current();
        Scheduler.later(sl, RING_DELAY, () -> {
            if (!isAlive() || level() != sl || as == null) return;
            for (LivingEntity e : Moves.foesIn(this, ring)) Moves.hit(this, as, e, Moves.atk(this, 1.0F), Moves.flat(at, e.position()).scale(0.5), 0.2, ModEffects.BURN, BURN_TICKS);
            Moves.fx(this, MobFx.Kind.FLAME, at, outer, COLOR);
            for (int i = 0; i < 6; i++) {   // 大技の演出: 輪に沿って噴き上がる青い火柱
                double ang = Math.PI * 2 * i / 6, rr = (inner + outer) / 2;
                Moves.fx(this, MobFx.Kind.SOUL_PILLAR, at.add(Math.cos(ang) * rr, 0, Math.sin(ang) * rr), 0F, RING_W * 0.6, COLOR, false);
            }
            Moves.sound(this, SoundEvents.FIRECHARGE_USE, 1.4F, 0.8F);
        });
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        for (Run r : runs) if (r.look != null) r.look.discard();
        runs.clear();
        if (level() instanceof ServerLevel sl && !summoned() && com.mmmo.world.ModDimensions.isWorld(sl)) com.mmmo.world.AshLancerNight.onDefeated(sl);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Dismounted", !mounted());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Dismounted")) entityData.set(DISMOUNTED, true);
    }
}
