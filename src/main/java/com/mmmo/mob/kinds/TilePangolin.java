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
 * 瓦鱗の大穿山甲(カルムのダンジョンの中ボス。依頼者の指示 2026-11-27「その地域に一体で」。願いの祭殿の器の回廊・盗賊の砦の中庭の最後の波。
 * 双つの巨き拳を置き換えた)。祭殿の屋根の下で眠り続け、崩れた屋根の釉の瓦を食べ続けた獣。鱗が青緑と瑠璃の釉の瓦(縁に金)になった。盗賊は砦の破城の獣に飼う。
 * 技: 爪の掻き上げ(前の扇。パリィ可)/ 転がり(丸まって直線に転がる。壁で 1 度跳ね返り、2 度目の壁で目を回す)/ 瓦の逆立て(丸まって守る。触れると刺さる)/
 *     立ち上がりの叩きつけ(前の円。気絶。後は柔らかい腹を見せて隙)/ 尾の薙ぎ払い(後ろの扇)/ 瓦撒き(相手の周りに瓦が降る)/
 *     砂の掻き飛ばし(前の扇。遅くして目を眩ませる)/ 三連転がり(第二形態。狙い直して 3 度転がる)/ 咆哮。
 * 攻略の答え: 背(後ろから)は瓦が硬く 0.7 倍。立ち上がりの後・目を回した時・崩れの間は 2.0 倍。数値は私の判断の初期値。
 */
public class TilePangolin extends AltarBoss {

    public static final String ID = "tile_pangolin";
    public static final int COLOR = 0x3AA8A8;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 0.7F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("rear");
    public static final double GORE_R = 3.8 * BOSS_GROW, GORE_HALF = 45, REAR_R = 3.4 * BOSS_GROW, REAR_AHEAD = 2.4 * BOSS_GROW, TAIL_R = 4.6 * BOSS_GROW, TAIL_HALF = 70,
            DIG_R = 8.0 * BOSS_GROW, DIG_HALF = 30, SCALE_R = 1.7 * BOSS_GROW, SCALE_SPREAD = 4.0 * BOSS_GROW, SCALE_RANGE = 16 * BOSS_GROW;
    public static final double ROLL_SPEED = 0.62, ROLL_LEN = ROLL_SPEED * 28, ROLL_HALF = 1.4 * BOSS_GROW;
    /** 瓦撒き: 数・落ちるまで(tick)。三連転がり: 1 回の長さ(tick)。目を眩ませる・遅くなる長さ(tick)。 */
    public static final int SCALES = 6, SCALE_DELAY = 18, RAMPAGE_LEG = 23, BLIND_TICKS = 40, SLOW_TICKS = 60;

    /** 転がりで壁に当たった数(跳ね返りは 1 度まで)。 */
    private int bounces;

    public TilePangolin(EntityType<? extends TilePangolin> type, Level level) {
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
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.YELLOW;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("tile_pangolin_rage");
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

    private static TilePangolin self(com.mmmo.mob.MmmoMob m) {
        return (TilePangolin) m;
    }

    /** 転がる向きを相手へ合わせ、線を見せる。 */
    private void aimRoll(Move move, LivingEntity t, int ticks) {
        float yaw = t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, move.runLen(this), ROLL_HALF), ticks);
        setMoveVec(Vec3.directionFromRotation(0F, yaw));
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(30).weight(4).timing(10, 4, 12).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.5), 0.5);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, ROLL_LEN).run(ROLL_SPEED, 0, 1.0 * BOSS_GROW, ROLL_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(3).timing(16, 28, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimRoll(charge, t, self(m).windup(charge));
            Moves.sound(m, SoundEvents.ARMADILLO_ROLL, 1.2F, 0.5F);
        }).onFire((m, t) -> self(m).bounces = 0)
                .active((m, t, k) -> self(m).rollStep(charge, k, "c"));
        Move bristle = Move.of("bristle").range(0, 6 * BOSS_GROW).cooldown(240).weight(1).timing(6, 50, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.ARMADILLO_SCUTE_DROP, 1.2F, 0.5F))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 1.0) && m.markOnce("spike")) Moves.hit(m, bristle, t, Moves.atk(m, 0.7F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2);
                });
        Move rear = Move.of("rear").range(0, REAR_AHEAD + REAR_R).cooldown(90).weight(3).timing(22, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rear.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).ahead(REAR_AHEAD), REAR_R), self(m).windup(rear));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.6F, 1.3F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            Moves.quake(m, rear, a.origin(), REAR_R, Moves.atk(m, 1.4F), 0.4, 0.3, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), REAR_R, 0xB08A5A);
            Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.origin(), 0F, REAR_R, 0xB08A5A, false);   // 大技の演出: 打ち下ろしで床がめくれる
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 0.9F);
        });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(60).weight(3).timing(14, 4, 14).grade(HitGrade.HEAVY).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.5);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.5F);
                });
        Move scales = Move.of("scales").range(0, SCALE_RANGE).cooldown(160).weight(2).timing(16, 20, 12).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        scales.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SCALES, SCALE_SPREAD, SCALE_RANGE)) self(m).show(Area.circle(s, SCALE_R), SCALE_DELAY);
            Moves.sound(m, SoundEvents.ARMADILLO_SCUTE_DROP, 1.4F, 0.7F);
        }).active((m, t, k) -> {
            if (k != SCALE_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, scales, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.ICE_SHATTER, a.origin(), SCALE_R, COLOR);
            }
            Moves.sound(m, SoundEvents.DECORATED_POT_SHATTER, 1.2F, 0.8F);
        });
        Move dig = Move.of("dig").range(0, DIG_R).cooldown(120).weight(2).timing(14, 6, 14).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        dig.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), DIG_R, DIG_HALF), self(m).windup(dig)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, dig, e, Moves.atk(m, 0.6F), Moves.facing(m).scale(0.4), 0.1)) {
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1));
                            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
                        }
                    for (int i = 1; i <= 3; i++) Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(DIG_R * i / 3.0)), 1.6, 0xD8B878);
                    Moves.sound(m, SoundEvents.SAND_BREAK, 1.4F, 0.6F);
                });
        Move rampage = Move.of("rampage").range(4 * BOSS_GROW, ROLL_LEN).run(ROLL_SPEED, RAMPAGE_LEG, 1.0 * BOSS_GROW, ROLL_HALF + 0.4 * BOSS_GROW).cooldown(240).weight(3).timing(20, 70, 34).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        rampage.onStart((m, t) -> {
            self(m).aimRoll(rampage, t, self(m).windup(rampage));
            Moves.sound(m, SoundEvents.ARMADILLO_ROLL, 1.4F, 0.4F);
        }).active((m, t, k) -> {
            int leg = k / RAMPAGE_LEG;
            if (k % RAMPAGE_LEG == 0) {
                self(m).bounces = 1;   // 三連は跳ね返らない(壁で止まって次へ)
                if (leg > 0) self(m).aimRoll(rampage, t, 6);
                Moves.sound(m, SoundEvents.ARMADILLO_ROLL, 1.2F, 0.5F + 0.1F * leg);
            }
            self(m).rollStep(rampage, k, "r" + leg);
        });
        return List.of(gore, charge, bristle, rear, tail, scales, dig, rampage, roarMove(COLOR));
    }

    /** 転がりの 1 tick: 向きへ転がり、当たった相手を 1 回だけ打つ。壁で 1 度は跳ね返り、2 度目で目を回す(三連は壁で止まるだけ)。 */
    private void rollStep(Move move, int k, String tag) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), ROLL_SPEED);
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0xD8B878);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.0 * BOSS_GROW)), ROLL_HALF + 0.4 * BOSS_GROW))
            if (markOnce(tag + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.3F), moveVec().scale(1.0), 0.5);
        if (horizontalCollision && k % RAMPAGE_LEG > 2) {
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.7F);
            if (bounces == 0) {
                bounces++;
                setMoveVec(moveVec().scale(-1));
                Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.0, 0), 1.6, COLOR);
                return;
            }
            setMoveVec(Vec3.ZERO);
            if ("charge".equals(move.id)) {
                Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
                down();
            }
        }
    }
}
