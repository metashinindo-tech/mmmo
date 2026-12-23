package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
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
 * 氷河担ぎの古象(グラシエのダンジョンの中ボス。依頼者の指示 2026-11-27「その地域に一体で」。氷の砦の大広間・坑の町の奥の廃坑の大空洞の最後の波。
 * 双つの巨き拳を置き換えた)。山脈の氷河の底で眠っていた古い象。硬貨の買い手が坑を掘って氷ごと掘り起こし、鍵狩りが砦の番に鎖で繋ぐ。
 * 背に氷河の塊(中に鉱脈と封印の古い鍵)が凍りついたまま残り、牙は青い氷の結晶になった。
 * 技: 牙の薙ぎ払い(前の広い扇。パリィ可)/ 突進(直線)/ 氷の守り(守り。触れると凍える)/ 立ち上がりの踏み下ろし(前の円。気絶。後は隙)/
 *     鼻の打ち下ろし(前の細い線)/ 揺すり落とし(背の氷が相手の周りに落ちる)/ 冷気の息(前の扇。凍らせる)/ 雪崩(第二形態。2 度踏み鳴らし、外へ広がる氷の輪)/ 咆哮。
 * 攻略の答え: 脇腹(横から)は毛の下が柔らかく 1.3 倍。前(牙と氷)は 0.8 倍。踏み下ろしと雪崩の後・崩れの間は 2.0 倍。数値は私の判断の初期値。
 */
public class GlacierMammoth extends AltarBoss {

    public static final String ID = "glacier_mammoth";
    public static final int COLOR = 0xA8DCF8;
    public static final double PHASE2 = 0.15;
    public static final float SIDE_MULT = 1.3F, FRONT_MULT = 0.8F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("rear", "avalanche");
    public static final double GORE_R = 4.8 * BOSS_GROW, GORE_HALF = 70, REAR_R = 3.8 * BOSS_GROW, REAR_AHEAD = 2.6 * BOSS_GROW, TRUNK_LEN = 6.5 * BOSS_GROW,
            TRUNK_HALF = 0.9 * BOSS_GROW, BREATH_R = 7.0 * BOSS_GROW, BREATH_HALF = 30, ICE_R = 1.8 * BOSS_GROW, ICE_SPREAD = 4.0 * BOSS_GROW, ICE_RANGE = 16 * BOSS_GROW,
            AVA_STEP = 3.0 * BOSS_GROW, AVA_WIDTH = 2.2 * BOSS_GROW;
    public static final double CHARGE_SPEED = 0.6, CHARGE_LEN = CHARGE_SPEED * 24, CHARGE_HALF = 1.6 * BOSS_GROW;
    /** 揺すり落としの数・落ちるまで(tick)。冷気の息で打つ間(tick)。雪崩の輪が 1 つ広がる間(tick)と輪の数。凍える長さ(tick)。 */
    public static final int ICES = 6, ICE_DELAY = 18, BREATH_EVERY = 5, AVA_EVERY = 6, AVA_RINGS = 5, CHILL_TICKS = 60, FREEZE_TICKS = 30;

    public GlacierMammoth(EntityType<? extends GlacierMammoth> type, Level level) {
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
        return 3.5;
    }

    @Override
    public double preferredMax() {
        return 7.5;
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
        return Mmmo.id("glacier_mammoth_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.ICE_ERUPT, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return switch (directionOf(source)) {
            case "left", "right" -> SIDE_MULT;
            case "front" -> FRONT_MULT;
            default -> 1F;
        };
    }

    private static GlacierMammoth self(com.mmmo.mob.MmmoMob m) {
        return (GlacierMammoth) m;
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
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.8), 0.4);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), GORE_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.4 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(3).timing(18, 24, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimLine(t, charge.runLen(m), CHARGE_HALF, self(m).windup(charge));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1F, 0.6F);
        }).active((m, t, k) -> {
            if (self(m).moveVec() == Vec3.ZERO) return;
            Moves.dash(m, self(m).moveVec(), CHARGE_SPEED);
            if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.4, 0xF0F4F8);
            for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(self(m).moveVec().scale(1.4 * BOSS_GROW)), CHARGE_HALF + 0.4 * BOSS_GROW))
                if (m.markOnce("c" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.3F), self(m).moveVec().scale(1.2), 0.5);
            if (m.horizontalCollision && k > 2) {
                self(m).setMoveVec(Vec3.ZERO);
                Moves.fx(m, MobFx.Kind.ICE_SHATTER, m.position().add(0, 1.0, 0), 2.0, COLOR);
                Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.5F);
            }
        });
        Move bristle = Move.of("bristle").range(0, 6 * BOSS_GROW).cooldown(240).weight(1).timing(6, 50, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.GLASS_PLACE, 1.4F, 0.5F))
                .active((m, t, k) -> {
                    if (k % 8 == 0) Moves.fx(m, MobFx.Kind.FROST_NOVA, m.position(), 1.6, COLOR);
                    if (Moves.touch(m, t, 1.0) && m.markOnce("chill") && Moves.hit(m, bristle, t, Moves.atk(m, 0.6F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2))
                        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 1));
                });
        Move rear = Move.of("rear").range(0, REAR_AHEAD + REAR_R).cooldown(90).weight(3).timing(22, 4, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rear.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).ahead(REAR_AHEAD), REAR_R), self(m).windup(rear));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.8F, 0.8F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            Moves.quake(m, rear, a.origin(), REAR_R, Moves.atk(m, 1.5F), 0.4, 0.3, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), REAR_R, COLOR);
            Moves.fx(m, MobFx.Kind.ICE_SHATTER, a.origin(), REAR_R * 0.6, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 0.8F);
        });
        Move trunk = Move.of("trunk").range(0, TRUNK_LEN).cooldown(50).weight(3).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim();
        trunk.onStart((m, t) -> {
            float yaw = t == null ? m.getYRot() : Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            self(m).show(Area.line(self(m).feet(), yaw, TRUNK_LEN, TRUNK_HALF), self(m).windup(trunk));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, trunk, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.1, ModEffects.STUN, 10);
            Moves.fx(m, MobFx.Kind.DUST, self(m).ahead(TRUNK_LEN * 0.7), 1.4, 0xF0F4F8);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.4F);
        });
        Move shake = Move.of("shake").range(0, ICE_RANGE).cooldown(160).weight(2).timing(16, 20, 14).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        shake.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, ICES, ICE_SPREAD, ICE_RANGE)) self(m).show(Area.circle(s, ICE_R), ICE_DELAY);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k != ICE_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, shake, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.ICE_SHATTER, a.origin(), ICE_R, COLOR);
            }
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.8F);
        });
        Move breath = Move.of("breath").range(0, BREATH_R).cooldown(140).weight(2).timing(16, 20, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        breath.onStart((m, t) -> {
            float yaw = t == null ? m.getYRot() : Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            self(m).show(Area.fan(self(m).feet(), yaw, BREATH_R, BREATH_HALF), self(m).windup(breath));
        }).onFire((m, t) -> Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 2F, 0.5F))
                .active((m, t, k) -> {
                    if (k % BREATH_EVERY != 0) return;
                    Moves.fx(m, MobFx.Kind.FROST_BREATH, self(m).ahead(1.5 * BOSS_GROW).add(0, 1.2 * BOSS_GROW, 0), BREATH_R, COLOR);
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (m.markOnce("b" + k + "_" + e.getId()) && Moves.hit(m, breath, e, Moves.atk(m, 0.4F), Moves.facing(m).scale(0.2), 0.0)) {
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 1));
                            if (k >= 15) e.addEffect(new MobEffectInstance(ModEffects.FREEZE, FREEZE_TICKS, 0));
                        }
                });
        Move avalanche = Move.of("avalanche").range(0, AVA_STEP * AVA_RINGS).cooldown(260).weight(3).timing(24, 40, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        avalanche.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), AVA_STEP), self(m).windup(avalanche));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.2F, 0.5F);
        }).active((m, t, k) -> {
            if (k % AVA_EVERY != 0) return;
            int ring = k / AVA_EVERY;
            if (ring >= AVA_RINGS) return;
            double inner = ring * AVA_STEP, outer = inner + AVA_WIDTH;
            Vec3 c = self(m).feet();
            if (ring + 1 < AVA_RINGS) self(m).show(Area.ring(c, inner + AVA_STEP, inner + AVA_STEP + AVA_WIDTH), AVA_EVERY);
            for (LivingEntity e : Moves.foes(m, c, outer)) {
                double d = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
                if (d >= inner && m.markOnce("a" + ring + "_" + e.getId())) Moves.hit(m, avalanche, e, Moves.atk(m, 1.0F), Moves.flat(c, e.position()).scale(0.8), 0.4);
            }
            Moves.fx(m, MobFx.Kind.ICE_ERUPT, c, outer, COLOR);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.5F + 0.1F * ring);
        });
        return List.of(gore, charge, bristle, rear, trunk, shake, breath, avalanche, roarMove(COLOR));
    }
}
