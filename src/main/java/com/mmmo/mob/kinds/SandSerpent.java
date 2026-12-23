package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 砂の大蛇(干上がった井戸の窪地の主。Lv24。依頼者の決定 2026-11-14)。井戸の水を吸い尽くした大きな蛇。背から砂のガラスの刃が体を突き破って生える。
 * 技: 噛みつき(前の扇。パリィ可)/ 尾の打ち据え(後ろの扇。背後の相手)/ 砂吐き(3 発。当たると見えなくなる)/
 * 潜り(砂に潜って姿を消し、相手の足元の円から跳び出す。パリィ不可。潜っている間に打たれると砂から出てダウン)/
 * 砂泳ぎ(前の直線を背の刃で切り進む。パリィ不可)/ 締め付け(体の周りの円。遅くなる)/ ガラスの雨(相手の周りに円が順に 5 つ。出血)/
 * 叩きつけ(伸び上がって前の円へ倒れ込む。攻めの構え。パリィ不可)/ 流砂(第二形態。相手の足元に沈む砂の円。中は遅く、傷が続き、真ん中へ引かれる)/
 * 刃の破裂(第二形態。体の近くだけ安全な輪。出血)/ 咆哮。
 * 第二形態(体力 5 割): 背の刃が割れて伸びる(層 phase2)。
 * 弱点: 背の刃(胴の後ろの部位。2026-11-19 に向きから部位へ)1.3 倍、第二形態は 1.6 倍、崩れ・ダウン・潜り・叩きつけ・刃の破裂の後の隙 2.0 倍。数値は私の判断の初期値。
 */
public class SandSerpent extends AltarBoss {

    public static final String ID = "sand_serpent";
    public static final int COLOR = 0xFFA040, GLASS = 0xAEE0D8, SAND = 0xD8BC84;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.3F, P2_BACK_MULT = 1.6F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("dive", "quake", "burst");
    public static final double BITE_R = 4.5 * BOSS_GROW, BITE_HALF = 40, TAIL_R = 6.5 * BOSS_GROW, TAIL_HALF = 70, ERUPT_R = 3.0 * BOSS_GROW;
    public static final double SWIM_LEN = 14 * BOSS_GROW, SWIM_HALF = 1.6 * BOSS_GROW, SWIM_SPEED = 0.8, COIL_R = 5.0 * BOSS_GROW;
    public static final double GLASS_R = 1.6 * BOSS_GROW, GLASS_SPREAD = 4.0 * BOSS_GROW, QUAKE_AHEAD = 4.0 * BOSS_GROW, QUAKE_R = 3.4 * BOSS_GROW;
    public static final double SINK_R = 4.0 * BOSS_GROW, BURST_IN = 3.0 * BOSS_GROW, BURST_OUT = 11 * BOSS_GROW;
    /** 砂吐きの数と間(tick)・開き(ラジアン)。潜り: 円を見せる時(発動から)と跳び出す時。ガラスの雨: 数・間・落ちるまで。流砂: 傷の間・続く長さ。 */
    public static final int SPITS = 3, SPIT_STEP = 4, BLIND_TICKS = 50, DIVE_SHOW = 16, DIVE_OUT = 26, GLASS_N = 5, GLASS_STEP = 3, GLASS_FALL = 10,
            SINK_STEP = 8, SLOW_TICKS = 60;
    public static final float SPIT_SPREAD = 0.25F;

    private final List<Vec3> pending = new ArrayList<>();
    /** 潜っているか(姿を消している)。入るのは潜りの発動、出るのは跳び出し・打たれた時・技が終わった時。 */
    private boolean burrowed;

    public SandSerpent(EntityType<? extends SandSerpent> type, Level level) {
        super(type, level);
        initParts();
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
    public double preferredMin() {
        return 3.0 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 7.0 * BOSS_GROW;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("sand_serpent_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.5, 0), 3.0, GLASS);
    }

    public boolean burrowed() {
        return burrowed;
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        // 部位の当たり判定(2026-11-19): 弱点は向きでなく胴の後ろの部位(背の刃)。assets/mmmo/parts/sand_serpent.json
        if ("back".equals(hitPartId())) return phase() == 2 ? P2_BACK_MULT : BACK_MULT;
        return 1F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation fins = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "fins", 10, state -> phase() == 2 ? state.setAndContinue(fins) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    /** 潜る(姿を消す)。 */
    private void burrow() {
        burrowed = true;
        setInvisible(true);
        Moves.fx(this, MobFx.Kind.DUST, position(), 3.0, SAND);
        Moves.sound(this, SoundEvents.SAND_BREAK, 2F, 0.5F);
    }

    /** 砂から出る(姿を戻す)。 */
    private void surface() {
        if (!burrowed) return;
        burrowed = false;
        setInvisible(false);
        Moves.fx(this, MobFx.Kind.DUST, position(), 3.0, SAND);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !burrowed) return;
        Move cur = moveGoal() == null ? null : moveGoal().current();
        if (cur == null || !"dive".equals(cur.id)) surface();     // 技が終わった・止められた
        else if (!isInvisible()) setInvisible(true);              // 状態異常の付け外しで姿が戻った時は、潜っている間は消し直す
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        // 潜っている間に打たれると、砂から出て倒れる
        if (ok && burrowed && !level().isClientSide && source.getEntity() instanceof LivingEntity) {
            surface();
            if (moveGoal() != null) moveGoal().interrupt();
            down();
        }
        return ok;
    }

    private static SandSerpent self(MmmoMob m) {
        return (SandSerpent) m;
    }

    private static boolean behind(MmmoMob m, LivingEntity t) {
        return Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.4;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1);
                    Moves.sound(m, SoundEvents.EVOKER_FANGS_ATTACK, 1F, 0.6F);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim().when(SandSerpent::behind);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, SAND);
                });
        Move spit = Move.of("spit").range(3, 16 * BOSS_GROW).cooldown(80).weight(3).timing(14, 10, 14).grade(HitGrade.LIGHT);
        spit.active((m, t, k) -> {
            if (k % SPIT_STEP != 0 || k / SPIT_STEP >= SPITS) return;
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 1.2F);
            if (b == null) return;
            b.setColor(SAND);
            b.setDeltaMovement(b.getDeltaMovement().yRot((k / SPIT_STEP - 1) * SPIT_SPREAD));
            b.setOnHit(e -> e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0)));
            Moves.sound(m, SoundEvents.SAND_BREAK, 1.4F, 0.7F);
        });
        Move dive = Move.of("dive").range(4, 18 * BOSS_GROW).cooldown(240).weight(3).timing(16, 30, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        dive.onFire((m, t) -> self(m).burrow())
                .active((m, t, k) -> {
                    SandSerpent q = self(m);
                    if (!q.burrowed) return;
                    if (k < DIVE_SHOW && t != null) Moves.dash(m, Moves.flat(m.position(), t.position()), 0.5);
                    if (k == DIVE_SHOW && t != null) q.show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), ERUPT_R), DIVE_OUT - DIVE_SHOW);
                    if (k == DIVE_OUT && q.areas.isEmpty()) q.surface();     // 相手を見失った時は、その場で出る
                    if (k == DIVE_OUT && !q.areas.isEmpty()) {
                        Area a = q.areas.get(0);
                        m.teleportTo(a.origin().x, m.getY(), a.origin().z);
                        q.surface();
                        for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, dive, e, Moves.atk(m, 1.6F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.6);
                        Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), ERUPT_R, SAND);
                        Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.8F);
                    }
                });
        Move swim = Move.of("swim").range(4 * BOSS_GROW, SWIM_LEN).run(SWIM_SPEED, 0, 1.2 * BOSS_GROW, SWIM_HALF + 0.4).cooldown(140).weight(3).timing(16, 20, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        swim.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), swim.runLen(m), SWIM_HALF), self(m).windup(swim)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    if (k * SWIM_SPEED > SWIM_LEN) {
                        m.setMoveVec(Vec3.ZERO);
                        return;
                    }
                    Moves.dash(m, m.moveVec(), SWIM_SPEED);
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.4, SAND);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(1.2 * BOSS_GROW)), SWIM_HALF + 0.4))
                        if (m.markOnce("s" + e.getId())) Moves.hit(m, swim, e, Moves.atk(m, 1.3F), m.moveVec().scale(0.8), 0.3, ModEffects.BLEED, 60);
                    if (m.horizontalCollision && k > 2) m.setMoveVec(Vec3.ZERO);
                });
        Move coil = Move.of("coil").range(0, COIL_R).cooldown(120).weight(3).timing(16, 6, 18).grade(HitGrade.HEAVY).noAim();
        coil.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), COIL_R), self(m).windup(coil)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, coil, e, Moves.atk(m, 1.2F), Moves.flat(e.position(), m.position()).scale(0.3), 0)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 2));
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), COIL_R, SAND);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
                });
        Move glass = Move.of("glass").range(0, 14 * BOSS_GROW).cooldown(180).weight(2).timing(18, 16, 16).grade(HitGrade.LIGHT).unparryable().sign(GLASS).noAim();
        glass.onStart((m, t) -> {
            SandSerpent q = self(m);
            q.pending.clear();
            q.pending.addAll(q.spots(t, GLASS_N, GLASS_SPREAD * 0.5, 14 * BOSS_GROW));
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.4F, 0.8F);
        }).active((m, t, k) -> self(m).rain(glass, k, GLASS_R, 0.9F));
        Move quake = Move.of("quake").range(0, QUAKE_AHEAD + QUAKE_R).cooldown(120).weight(3).timing(20, 4, 22).grade(HitGrade.HEAVY).unparryable().stance(Stance.ATTACK).sign(COLOR).noAim();
        quake.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(QUAKE_AHEAD), QUAKE_R), self(m).windup(quake)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, quake, e, Moves.atk(m, 1.7F), Moves.flat(a.origin(), e.position()).scale(0.8), 0.5, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), QUAKE_R, SAND);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.7F);
                });
        Move quicksand = Move.of("quicksand").range(0, 14 * BOSS_GROW).cooldown(260).weight(2).timing(24, 40, 18).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(SAND).noAim()
                .when((m, t) -> phase2(m));
        quicksand.onStart((m, t) -> {
                    self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), SINK_R), self(m).windup(quicksand) + 40);
                    Moves.fx(m, MobFx.Kind.SAND_VORTEX, new Vec3(t.getX(), m.getY(), t.getZ()), self(m).windup(quicksand) + 40, SINK_R, SAND, false);   // 大技の演出: 沈む流砂の渦
                })
                .active((m, t, k) -> {
                    if (k % SINK_STEP != 0 || self(m).areas.isEmpty()) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        if (Moves.hit(m, quicksand, e, Moves.atk(m, 0.35F), Moves.flat(e.position(), a.origin()).scale(0.25), 0))
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SINK_STEP + 10, 3));
                    }
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), SINK_R, SAND);
                });
        Move burst = Move.of("burst").range(0, BURST_OUT).cooldown(300).weight(2).timing(30, 6, 24).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(GLASS).noAim()
                .when((m, t) -> phase2(m));
        burst.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), BURST_IN, BURST_OUT), self(m).windup(burst));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, burst, e, Moves.atk(m, 1.8F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4, ModEffects.BLEED, 100);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), BURST_OUT, GLASS);
            for (int i = 0; i < 8; i++) {   // 大技の演出: 輪の帯から砂が焼けたガラスの結晶が突き出る
                double ang = Math.PI * 2 * i / 8 + m.getRandom().nextDouble() * 0.4, r = (BURST_IN + BURST_OUT) / 2;
                Moves.fx(m, MobFx.Kind.CRYSTAL_ERUPT, m.position().add(Math.cos(ang) * r, 0, Math.sin(ang) * r), 0F, 1.6, GLASS, false);
            }
            Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, BURST_OUT * 0.6, SAND, false);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 2F, 0.6F);
        });
        return List.of(bite, tail, spit, dive, swim, coil, glass, quake, quicksand, burst, roarMove(COLOR));
    }

    /** 順に落ちる円(ガラスの雨)。 */
    private void rain(Move move, int k, double r, float mult) {
        int i = k / GLASS_STEP;
        if (k % GLASS_STEP == 0 && i < pending.size()) {
            show(Area.circle(pending.get(i), r), GLASS_FALL);
            Moves.fx(this, MobFx.Kind.SWORD_RAIN, pending.get(i), GLASS_FALL, r, GLASS, false);   // 大技の演出: 降って突き刺さるガラスの欠片
        }
        int land = k - GLASS_FALL;
        if (land >= 0 && land % GLASS_STEP == 0 && land / GLASS_STEP < areas.size()) {
            Area a = areas.get(land / GLASS_STEP);
            for (LivingEntity e : Moves.foesIn(this, a)) {
                e.invulnerableTime = 0;
                Moves.hit(this, move, e, Moves.atk(this, mult), Vec3.ZERO, 0.1, ModEffects.BLEED, 60);
            }
            Moves.fx(this, MobFx.Kind.SHOCKWAVE, a.origin(), r, GLASS);
            Moves.sound(this, SoundEvents.GLASS_BREAK, 1F, 1.2F);
        }
    }
}
