package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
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
 * 草原スライムの主(リーフェの南西の池の祭壇の主。Lv4。依頼者の決定 2026-11-14 案 A)。陽の結晶の大きな核と花の冠の大スライム。
 * 技: 体当たり(前の扇。パリィ可)/ 押し潰し(自分の周りの円。跳べば当たらない)/ 跳ねのしかかり(相手の足元の円)/ 分裂(草原スライム 3 匹。溜めの構え)/
 * 粘液吐き(相手の周りに円 3 つが遅れて落ちる。毒)/ 転がり(直線。壁でダウン)/ 連続の跳ね(第二形態。相手へ並ぶ円 3 つを順に)/
 * 陽の閃光(第二形態。自分の周りの大きな円。溜めの構え。スキルで崩れる。スタン)/ 咆哮。予兆は全部赤いエリア(当たりも同じ形)。
 * 弱点は核: 崩れ・ダウン・跳ね・転がり・閃光の後の隙に、どの向きからも 1.8 倍。
 */
public class MeadowSlimeLord extends AltarBoss {

    public static final String ID = "meadow_slime_lord";
    public static final int COLOR = 0xFFD860, GEL = 0x88CC66;
    public static final double PHASE2 = 0.2;
    public static final float EXPOSED_MULT = 1.8F;
    public static final Set<String> EXPOSING = Set.of("bounce", "roll", "flash");
    public static final double TACKLE_R = 4.5 * BOSS_GROW, TACKLE_HALF = 40, SLAM_R = 4.5 * BOSS_GROW, BOUNCE_R = 3.5 * BOSS_GROW;
    public static final double SPIT_R = 2.2 * BOSS_GROW, SPIT_SPREAD = 4.0 * BOSS_GROW, SPIT_RANGE = 16 * BOSS_GROW;
    public static final double ROLL_SPEED = 0.55, ROLL_LEN = ROLL_SPEED * 22, ROLL_HALF = 1.8 * BOSS_GROW, HOP_R = 3.0 * BOSS_GROW, FLASH_R = 9 * BOSS_GROW;
    /** 粘液が落ちるまで(tick)、粘液の数、呼ぶ数・上限・レベルの下げ幅、連続の跳ね 1 回の長さ(tick)。 */
    public static final int SPIT_DELAY = 18, SPITS = 3, SPLIT = 3, SPLIT_MAX = 4, SPLIT_LEVEL_DROP = 1, HOP_EVERY = 10;

    public MeadowSlimeLord(EntityType<? extends MeadowSlimeLord> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return GEL;
    }

    @Override
    public double preferredMin() {
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.YELLOW;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("meadow_slime_lord_rage");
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
        return source.getEntity() != null && exposed() ? EXPOSED_MULT : 1F;
    }

    public int kidsNearby() {
        return level().getEntitiesOfClass(MeadowSlime.class, new AABB(blockPosition()).inflate(24), s -> s.isAlive() && s.summoned()).size();
    }

    private void split(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < SPLIT; i++) {
            MeadowSlime s = ModEntityTypes.MEADOW_SLIME.get().create(sl);
            if (s == null) continue;
            Vec3 off = Moves.facing(this).yRot((float) (Math.PI * 2 * i / SPLIT)).scale(3.0);
            s.moveTo(getX() + off.x, getY(), getZ() + off.z, getYRot(), 0F);
            s.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            s.setMobLevel(Math.max(1, mobLevel() - SPLIT_LEVEL_DROP));
            s.setPartySize(partySize());
            s.setSummoned(true);
            if (t != null && t.isAlive()) s.setTarget(t);
            sl.addFreshEntity(s);
            Moves.fx(this, MobFx.Kind.SLIME, s.position(), 1.2, GEL);
        }
    }

    private static MeadowSlimeLord self(MmmoMob m) {
        return (MeadowSlimeLord) m;
    }

    /** 連続の跳ねの n 番目の円(相手へ向かって並ぶ。最後は相手の足元)。 */
    public static Vec3 hopSpot(Vec3 from, Vec3 to, int n) {
        return from.add(Moves.flat(from, to).scale(Math.max(3.0, from.distanceTo(new Vec3(to.x, from.y, to.z))) * (n + 1) / 3.0));
    }

    @Override
    protected List<Move> buildMoves() {
        Move tackle = Move.of("tackle").range(0, TACKLE_R).cooldown(30).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim();
        tackle.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), TACKLE_R, TACKLE_HALF), self(m).windup(tackle)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tackle, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.8), 0.3);
                    Moves.sound(m, SoundEvents.SLIME_ATTACK, 1.2F, 0.5F);
                });
        Move slam = Move.of("slam").range(0, SLAM_R).cooldown(90).weight(3).timing(18, 4, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        slam.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SLAM_R), self(m).windup(slam)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (e.onGround()) Moves.hit(m, slam, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.5), 0.3);
                    Moves.fx(m, MobFx.Kind.SLIME, m.position(), SLAM_R, GEL);
                    Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.5F, 0.5F);
                });
        Move bounce = Move.of("bounce").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(100).weight(3).timing(18, 8, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        bounce.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), BOUNCE_R), self(m).windup(bounce) + 6))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 1.1, 0.7);
                    Moves.sound(m, SoundEvents.SLIME_JUMP, 1.5F, 0.5F);
                })
                .active((m, t, k) -> {
                    if (k != 6) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, bounce, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.SLIME, a.origin(), BOUNCE_R, GEL);
                });
        Move split = Move.of("split").range(0, 16 * BOSS_GROW).cooldown(400).weight(2).timing(16, 20, 10).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).kidsNearby() < SPLIT_MAX);
        split.onStart((m, t) -> Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.6F, 0.6F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).split(t);
                });
        Move spit = Move.of("spit").range(4 * BOSS_GROW, SPIT_RANGE).cooldown(110).weight(2).timing(14, 22, 12).grade(HitGrade.HEAVY).unparryable();
        spit.onFire((m, t) -> {
            for (Vec3 s : self(m).spots(t, SPITS, SPIT_SPREAD, SPIT_RANGE)) self(m).show(Area.circle(s, SPIT_R), SPIT_DELAY);
            Moves.sound(m, SoundEvents.SLIME_JUMP_SMALL, 1.4F, 0.5F);
        }).active((m, t, k) -> {
            if (k != SPIT_DELAY) return;
            for (Area a : self(m).areas) {
                Moves.quake(m, spit, a.origin(), SPIT_R, Moves.atk(m, 0.9F), 0.1, 0.1, ModEffects.POISON, 80);
                Moves.fx(m, MobFx.Kind.SLIME, a.origin(), SPIT_R, GEL);
            }
            Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.2F, 0.8F);
        });
        Move roll = Move.of("roll").range(5 * BOSS_GROW, ROLL_LEN).run(ROLL_SPEED, 0, 1.2 * BOSS_GROW, ROLL_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(16, 22, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        roll.onStart((m, t) -> {
            float yaw = Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            self(m).show(Area.line(self(m).feet(), yaw, roll.runLen(m), ROLL_HALF), self(m).windup(roll));
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), ROLL_SPEED);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(1.2 * BOSS_GROW)), ROLL_HALF + 0.4 * BOSS_GROW))
                        if (m.markOnce("r" + e.getId())) Moves.hit(m, roll, e, Moves.atk(m, 1.4F), m.moveVec().scale(1.0), 0.4);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move hops = Move.of("hops").range(3 * BOSS_GROW, 12 * BOSS_GROW).cooldown(200).weight(3).timing(14, 30, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        hops.onStart((m, t) -> {
            for (int n = 0; n < 3; n++) self(m).show(Area.circle(hopSpot(self(m).feet(), t.position(), n), HOP_R), self(m).windup(hops) + n * HOP_EVERY + HOP_EVERY - 2);
        }).active((m, t, k) -> {
            int n = k / HOP_EVERY, in = k % HOP_EVERY;
            if (n > 2) return;
            Area a = self(m).areas.get(n);
            if (in == 0) Moves.leapAt(m, a.origin(), 0.8, 0.5);
            if (in == HOP_EVERY - 2) {
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("h" + n + e.getId())) Moves.hit(m, hops, e, Moves.atk(m, 1.1F), Moves.flat(a.origin(), e.position()).scale(0.5), 0.3);
                Moves.fx(m, MobFx.Kind.SLIME, a.origin(), HOP_R, GEL);
                Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.3F, 0.6F);
            }
        });
        Move flash = Move.of("flash").range(0, FLASH_R).cooldown(300).weight(2).timing(34, 6, 28).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> phase2(m));
        flash.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), FLASH_R), self(m).windup(flash));
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 1.4F, 0.8F);
        }).onFire((m, t) -> {
            Moves.quake(m, flash, m.position(), FLASH_R, Moves.atk(m, 1.6F), 0.8, 0.4, ModEffects.STUN, 30);
            Moves.fx(m, MobFx.Kind.BURST, m.position(), FLASH_R, COLOR);
            Moves.fx(m, MobFx.Kind.RADIANT_BURST, m.position(), 0F, FLASH_R, COLOR, false);   // 大技の演出: 陽の結晶の閃光と、花の冠の花びら
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 1.4F);
        });
        return List.of(tackle, slam, bounce, split, spit, roll, hops, flash, roarMove(COLOR));
    }
}
