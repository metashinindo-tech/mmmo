package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.world.AshLayout;
import com.mmmo.world.AshShape;
import java.util.ArrayList;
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
 * 灰都の空守り(灰都の浮き島の連なりの一番上の島の主。docs/notes/p4-climb.md)。灰都の宮殿の屋根にいた雨樋の守り像(ガーゴイル)が、
 * 島を浮かべた力(泣く黒曜石の核)を胸に宿して動き出した。翼は鎖で繋がった屋根瓦の板、口は雨樋の喉で奥に灰の火。
 * 技: 爪の薙ぎ(前の細い扇。パリィ可)/ 石の尾(後ろの扇)/ 翼の風(前の広い扇。強く吹き飛ばす)/ 灰の火の息(前の直線。燃える)/
 *     瓦の破片(相手の周り 4 か所が遅れて落ちる)/ 竜巻(相手の所に 5 秒残り、中の相手を引き込んで削る)/ 急降下(舞い上がって相手の所へ落ち、後は隙)/
 *     床叩き(周りの円)/ 第二形態: 核の浮かせ(周りの円。浮かされて落ちる)・空からの石(相手の周り 6 か所)/ 咆哮。
 * 攻略の答え: 背の核の後ろは石が薄く 1.5 倍、急降下の後・目を回した時・崩れの間は 2.0 倍。闘技場の縁から外へ出ない。数値は私の判断の初期値。
 */
public class SkyWarden extends AltarBoss {

    public static final String ID = "sky_warden";
    public static final int COLOR = 0xB070FF;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("dive");
    public static final double CLAW_R = 4.2 * BOSS_GROW, CLAW_HALF = 30, TAIL_R = 5.5 * BOSS_GROW, TAIL_HALF = 60, GUST_R = 6.5 * BOSS_GROW, GUST_HALF = 45,
            BREATH_LEN = 13 * BOSS_GROW, BREATH_HALF = 1.0 * BOSS_GROW, SHARD_R = 1.5 * BOSS_GROW, SHARD_SPREAD = 3.5 * BOSS_GROW, SHARD_RANGE = 16 * BOSS_GROW,
            TORNADO_R = 2.2 * BOSS_GROW, DIVE_R = 3.6 * BOSS_GROW, STOMP_R = 4.4 * BOSS_GROW, LIFT_R = 5.5 * BOSS_GROW, SKY_R = 1.5 * BOSS_GROW,
            SKY_SPREAD = 5 * BOSS_GROW, GUST_PUSH = 1.9, TORNADO_PULL = 0.12;
    /** 燃える長さ(秒)・浮かせる長さ(tick)。竜巻が残る長さと打つ間。破片と石の数と落ちるまで。 */
    public static final int BURN_SECONDS = 3, LIFT_TICKS = 24, TORNADO_TICKS = 100, TORNADO_EVERY = 10, SHARDS = 4, SKYFALLS = 6, FALL_DELAY = 22;
    public static final double EDGE_PUSH = AshShape.ARENA_R - 2.0, EDGE_RETURN = AshShape.ARENA_R + 1.0;

    /** 残る竜巻: {Area, 消える tick}。 */
    private final List<Object[]> tornadoes = new ArrayList<>();

    /** 跳びの技: 発動から着くまで(tick。発動の長さより短く)と高さ。前は着く前に発動が終わり、誰にも当たらなかった(2026-12-23)。 */
    public static final int LEAP_TICKS = 13;
    public static final double LEAP_UP = 7.0;

    public SkyWarden(EntityType<? extends SkyWarden> type, Level level) {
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
        return 8.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("sky_warden_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.VORTEX, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static SkyWarden self(com.mmmo.mob.MmmoMob m) {
        return (SkyWarden) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
    }

    private static void lift(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LIFT_TICKS, 1));
    }

    @Override
    protected List<Move> buildMoves() {
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, claw, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.5), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.6F);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(3).timing(16, 4, 18).grade(HitGrade.HEAVY).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.4);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.STONE_HIT, 1.6F, 0.5F);
                });
        Move gust = Move.of("gust").range(0, GUST_R).cooldown(90).weight(3).timing(18, 6, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        gust.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.fan(self(m).feet(), yaw, GUST_R, GUST_HALF), self(m).windup(gust));
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, gust, e, Moves.atk(m, 0.6F), Moves.flat(m.position(), e.position()).scale(GUST_PUSH), 0.5);
            Moves.fx(m, MobFx.Kind.GUST, self(m).ahead(GUST_R * 0.5), GUST_R * 0.5, COLOR);
            Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.6F, 0.6F);
        });
        Move breath = Move.of("breath").range(3 * BOSS_GROW, BREATH_LEN).cooldown(140).weight(3).timing(22, 20, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        breath.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, BREATH_LEN, BREATH_HALF), self(m).windup(breath));
            Moves.fx(m, MobFx.Kind.FIRE_GATHER, self(m).ahead(2.5).add(0, 1.5 * BOSS_GROW, 0), 1.4, 0xFF8C32);
            Moves.sound(m, SoundEvents.BLAZE_SHOOT, 1.4F, 0.5F);
        }).active((m, t, k) -> {
            if (k % 2 == 0) Moves.fx(m, MobFx.Kind.FLAME_BREATH, self(m).ahead(2.0).add(0, 1.0, 0), BREATH_LEN * 0.5, 0xFF8C32);
            if (k % 5 != 0) return;
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, breath, e, Moves.atk(m, 0.5F), Moves.facing(m).scale(0.3), 0.1)) e.igniteForSeconds(BURN_SECONDS);
        });
        Move shards = Move.of("shards").range(0, SHARD_RANGE).cooldown(150).weight(3).timing(20, 30, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        shards.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SHARDS, SHARD_SPREAD, SHARD_RANGE)) {
                self(m).show(Area.circle(s, SHARD_R), FALL_DELAY);
                Moves.fx(m, MobFx.Kind.ROCKFALL, s, FALL_DELAY + 1, SHARD_R, 0x56505E, false);   // 大技の演出: 落ちてくる瓦礫と影
            }
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 2F, 0.6F);
        }).active((m, t, k) -> {
            if (k != FALL_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, shards, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), SHARD_R, 0x56505E);
            }
            Moves.sound(m, SoundEvents.STONE_BREAK, 1.6F, 0.7F);
        });
        Move tornado = Move.of("tornado").range(2 * BOSS_GROW, 14 * BOSS_GROW).cooldown(180).weight(2).timing(22, 6, 22).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        tornado.onStart((m, t) -> {
            if (t == null) return;
            self(m).setMoveVec(t.position());
            self(m).show(Area.circle(t.position(), TORNADO_R), self(m).windup(tornado));
        }).onFire((m, t) -> {
            Area a = Area.circle(self(m).moveVec(), TORNADO_R);
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, tornado, e, Moves.atk(m, 0.6F), Vec3.ZERO, 0.4);
            self(m).tornadoes.add(new Object[] {a, m.tickCount + TORNADO_TICKS});
            Moves.fx(m, MobFx.Kind.VORTEX, self(m).moveVec(), TORNADO_R, COLOR);
            Moves.sound(m, SoundEvents.BREEZE_WHIRL, 2F, 0.6F);
        });
        Move dive = Move.of("dive").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(200).weight(2).timing(26, 16, 40).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        dive.onStart((m, t) -> {
            Vec3 to = t == null ? self(m).ahead(6) : t.position();
            self(m).face(self(m).yawTo(t));
            self(m).setMoveVec(to);
            self(m).show(Area.circle(to, DIVE_R), self(m).windup(dive) + LEAP_TICKS + 1);
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 2F, 0.5F);
        }).active((m, t, k) -> {
            Moves.arc(m, self(m).moveVec(), LEAP_UP, k, LEAP_TICKS);
            if (k == LEAP_TICKS) {
                m.setDeltaMovement(Vec3.ZERO);
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, dive, e, Moves.atk(m, 1.6F), Moves.flat(m.position(), e.position()).scale(0.9), 0.4);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), DIVE_R, COLOR);
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, DIVE_R, COLOR, false);   // 大技の演出: 急降下で床がめくれる
                Moves.sound(m, SoundEvents.ANVIL_LAND, 1.4F, 0.5F);
            }
        });
        Move stomp = Move.of("stomp").range(0, STOMP_R).cooldown(70).weight(3).timing(18, 4, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        stomp.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), STOMP_R), self(m).windup(stomp)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, stomp, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.8), 0.5);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), STOMP_R, COLOR);
                    Moves.sound(m, SoundEvents.STONE_BREAK, 2F, 0.4F);
                });
        Move liftUp = Move.of("lift").range(0, LIFT_R).cooldown(220).weight(3).timing(24, 12, 24).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        liftUp.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), LIFT_R), self(m).windup(liftUp));
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, liftUp, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.3)) lift(e);
            Moves.fx(m, MobFx.Kind.BURST, m.position(), LIFT_R, COLOR);
            Moves.fx(m, MobFx.Kind.WIND_STORM, m.position(), 16F, LIFT_R, COLOR, false);   // 大技の演出: 巻き上げる紫の風
            Moves.sound(m, SoundEvents.BEACON_DEACTIVATE, 2F, 0.6F);
        });
        Move skyfall = Move.of("skyfall").range(0, SHARD_RANGE).cooldown(220).weight(3).timing(24, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        skyfall.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SKYFALLS, SKY_SPREAD, SHARD_RANGE)) {
                self(m).show(Area.circle(s, SKY_R), FALL_DELAY);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, s, FALL_DELAY, SKY_R, COLOR, false);   // 大技の演出: 空から落ちる紫の光の槍
            }
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k != FALL_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, skyfall, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.3);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), SKY_R, COLOR);
            }
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.8F);
        });
        return List.of(claw, tail, gust, breath, shards, tornado, dive, stomp, liftUp, skyfall, roarMove(COLOR));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        tickTornadoes();
        confine();
    }

    /** 残る竜巻: 中の相手を真ん中へ引き込んで削る。 */
    private void tickTornadoes() {
        if (tornadoes.isEmpty()) return;
        tornadoes.removeIf(o -> tickCount > (int) o[1]);
        for (Object[] o : tornadoes) {
            Area a = (Area) o[0];
            for (LivingEntity e : Moves.foesIn(this, a)) {
                Vec3 in = Moves.flat(e.position(), a.origin()).scale(TORNADO_PULL);
                e.push(in.x, 0.04, in.z);
                e.hurtMarked = true;
                if (tickCount % TORNADO_EVERY == 0) e.hurt(damageSources().mobAttack(this), Moves.atk(this, 0.15F));
            }
            if (tickCount % 4 == 0) Moves.fx(this, MobFx.Kind.VORTEX, a.origin(), TORNADO_R, COLOR);
        }
    }

    /** 残る竜巻の数(試験用)。 */
    public int tornadoes() {
        return tornadoes.size();
    }

    /** 浮き島の一番上の島の闘技場の上なら、縁から外へ出ない。出たら押し戻し、外へ落ちかけたら真ん中へ戻す。戻したら true。 */
    public boolean confine() {
        if (!AshLayout.covers(getBlockX(), getBlockZ())) return false;
        var room = AshLayout.plan().room("boss");
        if (room == null) return false;
        int floor = AshLayout.roomFloor("boss");
        if (getY() < floor - 20) return false;
        double dx = getX() - (room.x() + 0.5), dz = getZ() - (room.z() + 0.5);
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > EDGE_RETURN || getY() < floor - 2) {
            teleportTo(room.x() + 0.5, floor + 1, room.z() + 0.5);
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (d > EDGE_PUSH) {
            setDeltaMovement(getDeltaMovement().add(-dx / d * 0.15, 0, -dz / d * 0.15));
            hasImpulse = true;
        }
        return false;
    }
}
