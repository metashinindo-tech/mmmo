package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 角猪の主(リーフェの東の林の祭壇の主。Lv7。依頼者の決定 2026-11-14 案 A)。背に苔と石英の小山を背負う大猪。
 * 技: 牙の突き上げ(前の扇。パリィ可)/ 牙の薙ぎ(広い扇。攻めの構え)/ 突進(相手へ向けた直線。壁でダウン)/ 小山の構え(守りの構え。触れると結晶が刺さる)/
 * 踏み鳴らし(自分の周りの円。跳べば当たらない。スタン)/ 地割れ(前へ並ぶ円 3 つに結晶が順に突き出る)/
 * 暴走(第二形態。突進 → 振り向いてもう一度。2 本目の直線は 1 本目の後に出る)/ 岩の振り落とし(第二形態。相手の周りに円 5 つが遅れて落ちる)/ 咆哮。
 * 予兆は全部赤いエリア(当たりも同じ形)。弱点は背中(小山の下の付け根): 1.3 倍、崩れ・ダウン・突進と暴走の後の隙は 2.0 倍。
 */
public class HornedBoarLord extends AltarBoss {

    public static final String ID = "horned_boar_lord";
    public static final int COLOR = 0xF0D8FF;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("charge", "rampage");
    public static final double GORE_R = 4.0 * BOSS_GROW, GORE_HALF = 40, SWEEP_R = 5.5 * BOSS_GROW, SWEEP_HALF = 85, STOMP_R = 5.0 * BOSS_GROW;
    public static final double CHARGE_SPEED = 0.6, CHARGE_LEN = CHARGE_SPEED * 24, CHARGE_HALF = 1.6 * BOSS_GROW, SPIKE_R = 2.4 * BOSS_GROW, SPIKE_STEP = 3.0 * BOSS_GROW;
    public static final double ROCK_R = 2.0 * BOSS_GROW, ROCK_SPREAD = 4.5 * BOSS_GROW, ROCK_RANGE = 18 * BOSS_GROW;
    /** 地割れの 1 本の間隔(tick)、暴走の 1 本目の長さと振り向きの予兆(tick)、岩が落ちるまで(tick)、岩の数。 */
    public static final int SPIKE_EVERY = 7, RAMPAGE_FIRST = 16, RAMPAGE_WARN = 6, ROCK_DELAY = 20, ROCKS = 5;

    public HornedBoarLord(EntityType<? extends HornedBoarLord> type, Level level) {
        super(type, level);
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
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.0;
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
        return Mmmo.id("horned_boar_lord_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        Entity a = source.getEntity();
        if (a == null || !"back".equals(directionOf(source))) return 1F;
        return exposed() ? EXPOSED_MULT : BACK_MULT;
    }

    private static HornedBoarLord self(MmmoMob m) {
        return (HornedBoarLord) m;
    }

    /** 地割れの n 番目の円の中心(溜めの始めの向きの前へ並ぶ)。 */
    public static Vec3 spikeSpot(Vec3 from, float yaw, int n) {
        return from.add(Vec3.directionFromRotation(0F, yaw).scale(SPIKE_STEP * (n + 1)));
    }

    /** 相手へ向き直って、突進の直線を見せる。 */
    private void aimCharge(Move move, LivingEntity t, int ticks) {
        float yaw = Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, move.runLen(this), CHARGE_HALF), ticks);
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(30).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.5);
                    Moves.sound(m, SoundEvents.HOGLIN_ATTACK, 1F, 0.6F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(60).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.8), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.5F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.2 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(3).timing(20, 24, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimCharge(charge, t, self(m).windup(charge));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.8F, 1.1F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> self(m).dashStep(charge, k, 1.6F, "c"));
        Move bristle = Move.of("bristle").range(0, 7 * BOSS_GROW).cooldown(220).weight(1).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 1F, 0.6F))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 1.0) && m.markOnce("spike")) Moves.hit(m, bristle, t, Moves.atk(m, 0.8F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2);
                });
        Move stomp = Move.of("stomp").range(0, STOMP_R).cooldown(110).weight(2).timing(18, 4, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        stomp.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), STOMP_R), self(m).windup(stomp)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (e.onGround()) Moves.hit(m, stomp, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.4), 0.2, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), STOMP_R, 0x8A6A48);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 0.8F);
                });
        Move uproot = Move.of("uproot").range(0, SPIKE_STEP * 3).cooldown(130).weight(3).timing(16, 22, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        uproot.onStart((m, t) -> {
            for (int n = 0; n < 3; n++) self(m).show(Area.circle(spikeSpot(self(m).feet(), m.getYRot(), n), SPIKE_R), self(m).windup(uproot) + n * SPIKE_EVERY);
        }).active((m, t, k) -> {
            if (k % SPIKE_EVERY != 0 || k / SPIKE_EVERY > 2) return;
            Area a = self(m).areas.get(k / SPIKE_EVERY);
            Moves.quake(m, uproot, a.origin(), SPIKE_R, Moves.atk(m, 1.2F), 0.2, 0.8, null, 0);
            Moves.fx(m, MobFx.Kind.BURST, a.origin(), SPIKE_R, COLOR);
            Moves.fx(m, MobFx.Kind.CRYSTAL_ERUPT, a.origin(), 0F, SPIKE_R, COLOR, false);   // 大技の演出: 地を割って突き出る石英の結晶の房
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 0.7F);
        });
        Move rampage = Move.of("rampage").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, RAMPAGE_FIRST, 1.2 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(240).weight(3).timing(16, 40, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        rampage.onStart((m, t) -> self(m).aimCharge(rampage, t, self(m).windup(rampage)))
                .onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> {
                    HornedBoarLord s = self(m);
                    if (k < RAMPAGE_FIRST) s.dashStep(rampage, k, 1.4F, "a");
                    else if (k == RAMPAGE_FIRST) {
                        m.setMoveVec(Vec3.ZERO);
                        if (t != null && t.isAlive()) s.aimCharge(rampage, t, RAMPAGE_WARN);
                    } else if (k == RAMPAGE_FIRST + RAMPAGE_WARN && s.areas.size() > 1) {
                        m.setMoveVec(Vec3.directionFromRotation(0F, s.areas.get(s.areas.size() - 1).yaw()));
                    } else if (k > RAMPAGE_FIRST + RAMPAGE_WARN) s.dashStep(rampage, k, 1.4F, "b");
                });
        Move boulders = Move.of("boulders").range(0, ROCK_RANGE).cooldown(260).weight(2).timing(20, 24, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        boulders.onFire((m, t) -> {
            for (Vec3 s : self(m).spots(t, ROCKS, ROCK_SPREAD, ROCK_RANGE)) {
                self(m).show(Area.circle(s, ROCK_R), ROCK_DELAY);
                Moves.fx(m, MobFx.Kind.ROCKFALL, s, ROCK_DELAY + 1, ROCK_R, 0x807870, false);   // 大技の演出: 空から落ちる大岩と濃くなる影
            }
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k != ROCK_DELAY) return;
            for (Area a : self(m).areas) {
                Moves.quake(m, boulders, a.origin(), ROCK_R, Moves.atk(m, 1.2F), 0.3, 0.3, ModEffects.STUN, 10);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), ROCK_R, 0x807870);
            }
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.2F);
        });
        return List.of(gore, sweep, charge, bristle, stomp, uproot, rampage, boulders, roarMove(COLOR));
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。壁に当たるとダウン。 */
    private void dashStep(Move move, int k, float mult, String key) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), CHARGE_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.4, 0x8A6A48);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), CHARGE_HALF + 0.4 * BOSS_GROW))
            if (markOnce(key + e.getId())) Moves.hit(this, move, e, Moves.atk(this, mult), moveVec().scale(1.1), 0.4);
        if (horizontalCollision && k > 2) {
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            down();
        }
    }
}
