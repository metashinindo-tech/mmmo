package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 灯骸の大鰐(ノクトのダンジョンの中ボス。依頼者の指示 2026-11-27「その地域に一体で」。死者の都の前室・操り人形の館の回廊の最後の波。
 * 双つの巨き拳を置き換えた)。沈んだ都の堀に棲んでいた主。死んでも館の操り師の糸に繋がれ、後ろ半分の朽ちた肋骨の籠に都の魂を溜めて動き続ける。
 * 技: 噛みつき(前の細い扇。パリィ可)/ 腹滑り(直線に滑る。壁に当たると目を回す)/ 魂の守り(籠の魂を膨らませて守る。触れると冷える)/
 *     死の回転(その場で 2 回りして周りを何度も打つ。後は籠を見せて隙)/ 尾の薙ぎ払い(後ろの扇)/ 魂の球(口から直線に飛ぶ)/
 *     泣き声(周りの円。弱らせる)/ 魂放ち(第二形態。相手の周りに魂が落ちる)/ 咆哮。
 * 攻略の答え: 後ろ(肋骨の籠)は 1.5 倍。死の回転の後・目を回した時・崩れの間は 2.0 倍。数値は私の判断の初期値。
 */
public class SoulCrocodile extends AltarBoss {

    public static final String ID = "soul_crocodile";
    public static final int COLOR = 0x78E8F0;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("roll");
    public static final double BITE_R = 4.4 * BOSS_GROW, BITE_HALF = 25, ROLL_R = 3.6 * BOSS_GROW, TAIL_R = 5.0 * BOSS_GROW, TAIL_HALF = 70,
            WAIL_R = 6.5 * BOSS_GROW, SPIT_LEN = 14 * BOSS_GROW, SPIT_HALF = 0.9 * BOSS_GROW, SOUL_R = 1.8 * BOSS_GROW, SOUL_SPREAD = 4.0 * BOSS_GROW,
            SOUL_RANGE = 16 * BOSS_GROW;
    public static final double SLIDE_SPEED = 0.7, SLIDE_LEN = SLIDE_SPEED * 22, SLIDE_HALF = 1.4 * BOSS_GROW;
    /** 死の回転で打つ間(tick)。魂放ちの数・落ちるまで(tick)。弱らせる・冷える長さ(tick)。 */
    public static final int ROLL_EVERY = 8, SOULS = 6, SOUL_DELAY = 20, WEAK_TICKS = 100, CHILL_TICKS = 60;

    public SoulCrocodile(EntityType<? extends SoulCrocodile> type, Level level) {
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
        return HitMaterial.FLESH;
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
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("soul_crocodile_rage");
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
        if (exposed()) return EXPOSED_MULT;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static SoulCrocodile self(com.mmmo.mob.MmmoMob m) {
        return (SoulCrocodile) m;
    }

    /** 向きを相手へ合わせ、直線を見せる。 */
    private void aimLine(LivingEntity t, double len, double half, int ticks) {
        float yaw = t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, len, half), ticks);
        setMoveVec(Vec3.directionFromRotation(0F, yaw));
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, BITE_R).cooldown(30).weight(4).timing(10, 4, 12).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(-0.3), 0.3);
                    Moves.sound(m, SoundEvents.EVOKER_FANGS_ATTACK, 1.2F, 0.6F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, SLIDE_LEN).run(SLIDE_SPEED, 0, 1.2 * BOSS_GROW, SLIDE_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(3).timing(18, 22, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimLine(t, charge.runLen(m), SLIDE_HALF, self(m).windup(charge));
            Moves.sound(m, SoundEvents.HOGLIN_ANGRY, 1.2F, 0.5F);
        }).active((m, t, k) -> self(m).slideStep(charge, k));
        Move bristle = Move.of("bristle").range(0, 6 * BOSS_GROW).cooldown(240).weight(1).timing(6, 50, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.6F))
                .active((m, t, k) -> {
                    if (k % 6 == 0) Moves.fx(m, MobFx.Kind.SPORES, m.position().add(0, 1.5 * BOSS_GROW, 0), 1.6, COLOR);
                    if (Moves.touch(m, t, 1.0) && m.markOnce("chill") && Moves.hit(m, bristle, t, Moves.atk(m, 0.6F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2))
                        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 1));
                });
        Move roll = Move.of("roll").range(0, ROLL_R).cooldown(120).weight(3).timing(14, 24, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        roll.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), ROLL_R), self(m).windup(roll));
            Moves.sound(m, SoundEvents.HOGLIN_ANGRY, 1F, 0.4F);
        }).active((m, t, k) -> {
            if (k % ROLL_EVERY != 0) return;
            for (LivingEntity e : Moves.foes(m, m.position(), ROLL_R)) Moves.hit(m, roll, e, Moves.atk(m, 0.7F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), ROLL_R, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.5F + 0.1F * (k / ROLL_EVERY));
        });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(60).weight(3).timing(14, 4, 14).grade(HitGrade.HEAVY).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.5);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.5F);
                });
        Move spit = Move.of("spit").range(4 * BOSS_GROW, SPIT_LEN).run(SPIT_LEN / 14.0, 15, 0, SPIT_HALF + 0.4).cooldown(100).weight(2).timing(16, 14, 14).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        spit.onStart((m, t) -> {
            self(m).aimLine(t, spit.runLen(m), SPIT_HALF, self(m).windup(spit));
            Moves.fx(m, MobFx.Kind.GATHER, self(m).ahead(2.0 * BOSS_GROW).add(0, 1.2 * BOSS_GROW, 0), 1.2, COLOR);
        }).onFire((m, t) -> Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 1.2F))
                .active((m, t, k) -> {
                    Vec3 at = self(m).feet().add(self(m).moveVec().scale(SPIT_LEN * (k + 1) / 14.0)).add(0, 1.0, 0);
                    if (k % 2 == 0) Moves.fx(m, MobFx.Kind.SPORES, at, 0.8, COLOR);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, at, SPIT_HALF + 0.4))
                        if (m.markOnce("spit" + e.getId())) Moves.hit(m, spit, e, Moves.atk(m, 1.0F), self(m).moveVec().scale(0.6), 0.2);
                });
        Move wail = Move.of("wail").range(0, WAIL_R).cooldown(160).weight(2).timing(24, 4, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        wail.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), WAIL_R), self(m).windup(wail));
            Moves.sound(m, SoundEvents.GHAST_WARN, 0.8F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, wail, e, Moves.atk(m, 0.6F), Moves.flat(m.position(), e.position()).scale(0.5), 0.1))
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAK_TICKS, 0));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), WAIL_R, COLOR);
            Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, WAIL_R, COLOR, false);   // 大技の演出: 慟哭の響き
            Moves.sound(m, SoundEvents.GHAST_SCREAM, 1F, 0.5F);
        });
        Move souls = Move.of("souls").range(0, SOUL_RANGE).cooldown(200).weight(3).timing(22, 26, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        souls.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SOULS, SOUL_SPREAD, SOUL_RANGE)) self(m).show(Area.circle(s, SOUL_R), SOUL_DELAY);
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k != SOUL_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, souls, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), SOUL_R, COLOR);
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, a.origin(), 0F, SOUL_R, COLOR, false);   // 大技の演出: 魂の火柱
            }
            Moves.sound(m, SoundEvents.WITHER_SHOOT, 0.8F, 1.2F);
        });
        return List.of(gore, charge, bristle, roll, tail, spit, wail, souls, roarMove(COLOR));
    }

    /** 腹滑りの 1 tick: 向きへ滑り、当たった相手を 1 回だけ打つ。壁に当たると止まって目を回す。 */
    private void slideStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), SLIDE_SPEED);
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0x5A6A5A);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), SLIDE_HALF + 0.4 * BOSS_GROW))
            if (markOnce("c" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.3F), moveVec().scale(1.0), 0.5);
        if (horizontalCollision && k > 2) {
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
            down();
        }
    }
}
