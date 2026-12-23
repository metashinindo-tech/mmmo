package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 大角の甲虫の女王(森に呑まれた神殿の主。Lv15)。朽ちた神殿に巣くう大きな甲虫。硬い殻と大きな角、第二形態で翅を広げて飛ぶ。
 * 技: 角の突き上げ(前の扇。パリィ可)/ 角の薙ぎ(広い扇。攻めの構え)/ 突進(直線。パリィ不可。壁でダウン)/ 殻にこもる(守りの構え)/
 * 子を呼ぶ(大角の甲虫 2 匹。溜めの構え)/ 酸の噴射(前の細い扇を 3 回。パリィ不可。毒)/ 叩きつけ(体の周りの円。パリィ不可。跳べば当たらない。スタン)/
 * 滑空(第二形態。翅を広げて長い直線を低く飛ぶ)/ 急降下(第二形態。飛び上がって相手の足元の円へ落ちる)/ 咆哮(翅を震わせる威嚇)。
 * 弱点は腹(背後): 1.2 倍、第二形態(前翅が開いている)は 1.5 倍、崩れ・ダウン・突進と急降下の後の隙は 2.0 倍。
 */
public class BeetleQueen extends AltarBoss {

    public static final String ID = "beetle_queen";
    public static final int COLOR = 0xD89040, ACID = 0xA8E040;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.2F, OPEN_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("charge", "dive");
    public static final double GORE_R = 5.0 * BOSS_GROW, GORE_HALF = 35, SWEEP_R = 6.0 * BOSS_GROW, SWEEP_HALF = 80, CHARGE_LEN = 14 * BOSS_GROW, CHARGE_HALF = 1.8 * BOSS_GROW, CHARGE_SPEED = 0.6;
    public static final double SPRAY_R = 7.5 * BOSS_GROW, SPRAY_HALF = 28, SLAM_R = 5.5 * BOSS_GROW, GLIDE_LEN = 16 * BOSS_GROW, GLIDE_HALF = 2.0 * BOSS_GROW, GLIDE_SPEED = 0.7, DIVE_R = 4.0 * BOSS_GROW;
    /** 呼ぶ数・呼べる上限(近くの子)・子のレベルの下げ幅。酸の噴射の脈の間隔と回数。急降下の着地の tick(発動から)。 */
    public static final int BROOD = 2, BROOD_MAX = 3, BROOD_LEVEL_DROP = 3, SPRAY_STEP = 4, SPRAY_PULSES = 3, DIVE_LAND = 8;

    public BeetleQueen(EntityType<? extends BeetleQueen> type, Level level) {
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
        return Mmmo.id("beetle_queen_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.GUST, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null || !"back".equals(directionOf(source))) return 1F;
        if (exposed()) return EXPOSED_MULT;
        return phase() == 2 ? OPEN_MULT : BACK_MULT;
    }

    /** 近くの呼ばれた甲虫の数。 */
    public int broodNearby() {
        return level().getEntitiesOfClass(HornBeetle.class, new AABB(blockPosition()).inflate(24), b -> b.isAlive() && b.summoned()).size();
    }

    private void callBrood(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < BROOD; i++) {
            HornBeetle b = ModEntityTypes.HORN_BEETLE.get().create(sl);
            if (b == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 2.5 : -2.5);
            b.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            b.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            b.setMobLevel(Math.max(1, mobLevel() - BROOD_LEVEL_DROP));
            b.setPartySize(partySize());
            b.setSummoned(true);
            if (t != null && t.isAlive()) b.setTarget(t);
            sl.addFreshEntity(b);
            Moves.fx(this, MobFx.Kind.APPEAR, b.position(), 1.0, COLOR);
        }
    }

    private static BeetleQueen self(MmmoMob m) {
        return (BeetleQueen) m;
    }

    /** 直線に走る 1 tick: 前の相手を 1 回だけ打つ。壁に当たると止まる(down = true ならダウン)。 */
    private void runStep(Move move, int k, double speed, double half, float mult, boolean downOnWall) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), speed);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.4, 0x7A6A50);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.3 * BOSS_GROW)), half + 0.3 * BOSS_GROW))
            if (markOnce("r" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, mult), moveVec().scale(1.0), 0.4);
        if (horizontalCollision && k > 2) {
            setMoveVec(Vec3.ZERO);
            if (downOnWall) {
                Moves.fx(this, MobFx.Kind.STARS, position().add(0, 1.6 * BOSS_GROW, 0), 1.0);
                Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
                down();
            }
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(30).weight(4).timing(14, 4, 14).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.3), 0.6);
                    Moves.sound(m, SoundEvents.SHULKER_HURT_CLOSED, 1.2F, 0.6F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.3 * BOSS_GROW, CHARGE_HALF + 0.3 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 28).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), charge.runLen(m), CHARGE_HALF), self(m).windup(charge)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> self(m).runStep(charge, k, CHARGE_SPEED, CHARGE_HALF, 1.5F, true));
        Move shell = Move.of("shell").range(0, 8 * BOSS_GROW).cooldown(260).weight(1).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        shell.onStart((m, t) -> Moves.sound(m, SoundEvents.SHULKER_CLOSE, 1.2F, 0.6F));
        Move brood = Move.of("brood").range(0, 16 * BOSS_GROW).cooldown(420).weight(2).timing(16, 20, 10).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).broodNearby() < BROOD_MAX);
        brood.onStart((m, t) -> Moves.sound(m, SoundEvents.BEEHIVE_WORK, 2F, 0.5F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).callBrood(t);
                });
        Move spray = Move.of("spray").range(0, SPRAY_R).cooldown(110).weight(3).timing(16, 12, 12).grade(HitGrade.LIGHT).unparryable().sign(ACID).noAim();
        spray.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SPRAY_R, SPRAY_HALF), self(m).windup(spray)))
                .active((m, t, k) -> {
                    if (k % SPRAY_STEP != 0 || k / SPRAY_STEP >= SPRAY_PULSES) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, spray, e, Moves.atk(m, 0.5F), Vec3.ZERO, 0.05, ModEffects.POISON, 60);
                    }
                    Moves.fx(m, MobFx.Kind.SPORES, m.position().add(Moves.facing(m).scale(SPRAY_R * 0.5)), SPRAY_R * 0.4, ACID);
                    Moves.sound(m, SoundEvents.FIRE_EXTINGUISH, 0.8F, 1.4F);
                });
        Move slam = Move.of("slam").range(0, SLAM_R - 1).cooldown(140).weight(2).timing(22, 4, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        slam.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SLAM_R), self(m).windup(slam)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (e.onGround()) Moves.hit(m, slam, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), SLAM_R, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.6F);
                });
        Move glide = Move.of("glide").range(4 * BOSS_GROW, GLIDE_LEN).run(GLIDE_SPEED, 0, 1.3 * BOSS_GROW, GLIDE_HALF + 0.3 * BOSS_GROW).cooldown(220).weight(2).timing(16, 30, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        glide.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), glide.runLen(m), GLIDE_HALF), self(m).windup(glide));
            Moves.sound(m, SoundEvents.BEEHIVE_WORK, 2F, 0.8F);
        }).onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (k * GLIDE_SPEED > GLIDE_LEN) m.setMoveVec(Vec3.ZERO);
                    self(m).runStep(glide, k, GLIDE_SPEED, GLIDE_HALF, 1.4F, false);
                });
        Move dive = Move.of("dive").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(260).weight(2).timing(24, 12, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> phase2(m));
        dive.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), DIVE_R), self(m).windup(dive) + DIVE_LAND);
            Moves.sound(m, SoundEvents.BEEHIVE_WORK, 2.4F, 1.0F);
        }).onFire((m, t) -> Moves.leapAt(m, self(m).areas.get(0).origin(), 0.8, 0.9))
                .active((m, t, k) -> {
                    if (k != DIVE_LAND - 1) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, dive, e, Moves.atk(m, 1.9F), Moves.flat(a.origin(), e.position()).scale(0.8), 0.5);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), DIVE_R, COLOR);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), DIVE_R, 0x7A6A50);
                    Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.origin(), 0F, DIVE_R, COLOR, false);   // 大技の演出: 急降下で地面がめくれる
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.7F);
                });
        return List.of(gore, sweep, charge, shell, brood, spray, slam, glide, dive, roarMove(COLOR));
    }
}
