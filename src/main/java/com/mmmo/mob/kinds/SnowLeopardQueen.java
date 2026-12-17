package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 雪豹の女王(グラシエの祭壇「雪豹の岩場」の主。Lv34。依頼者の決定 2026-11-15: 案 A)。雪豹の群れを束ねる女王。氷の鞭の尾 2 本・氷晶のたてがみ・氷の冠。
 * 捧げ物は女王の氷爪(雪豹の落とし物)。動きは雪豹を大きくしたもの(tools/gen_mobs.py の queen)。
 * 技: 噛みつき(前の扇。パリィ可)/ 爪の薙ぎ(前の広い扇。攻めの構え)/ 跳びかかり(相手の足元に印 → 跳んで押し潰す。パリィ不可)/ 尾の鞭(周りの円。凍え)/
 * 二本の尾(前へ開いた 2 本の直線を叩く。凍え)/ 吹雪の遠吠え(相手の周りに雪の塊が落ちる円)/ 連続の跳びかかり(第二形態。3 回)/ 咆哮。
 * 弱点は頭(正面) 1.2 倍、第二形態 1.3 倍。崩れ・ダウン・跳びかかりの後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class SnowLeopardQueen extends AltarBoss {

    public static final String ID = "snow_leopard_queen";
    public static final int COLOR = 0xB8E8F8, FREEZE_TICKS = 40;
    public static final double PHASE2 = 0.2;
    public static final float FRONT_MULT = 1.2F, FRONT_MULT2 = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("lunge", "rush");
    public static final double BITE_R = 3.5 * BOSS_GROW, CLAW_R = 4.5 * BOSS_GROW, CLAW_HALF = 70, LASH_R = 5 * BOSS_GROW, TWIN_LEN = 8 * BOSS_GROW,
            TWIN_HALF = 1.0 * BOSS_GROW, TWIN_SPREAD = 25, LAND_R = 2.4 * BOSS_GROW, SNOW_R = 1.8 * BOSS_GROW;
    /** 吹雪の雪の塊の数と落ちる tick、連続の跳びかかりの回数と間隔・予兆。 */
    public static final int SNOWS = 5, SNOW_FALL = 16, RUSHES = 3, RUSH_STEP = 13, RUSH_WARN = 6;

    public SnowLeopardQueen(EntityType<? extends SnowLeopardQueen> type, Level level) {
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
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 8.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.BLUE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("snow_leopard_queen_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.GUST, position(), 7.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        if (!"front".equals(directionOf(source))) return 1F;
        return phase() == 2 ? FRONT_MULT2 : FRONT_MULT;
    }

    private static SnowLeopardQueen self(MmmoMob m) {
        return (SnowLeopardQueen) m;
    }

    private void frost(Move move, LivingEntity e, float mult, Vec3 push, double lift, int freeze) {
        if (freeze > 0) Moves.hit(this, move, e, Moves.atk(this, mult), push, lift, ModEffects.FREEZE, freeze);
        else Moves.hit(this, move, e, Moves.atk(this, mult), push, lift);
    }

    private void land(Move move, Area a, float mult) {
        for (LivingEntity e : Moves.foesIn(this, a)) {
            e.invulnerableTime = 0;
            frost(move, e, mult, Moves.flat(a.origin(), e.position()).scale(0.6), 0.35, 0);
        }
        Moves.fx(this, MobFx.Kind.SHOCKWAVE, a.origin(), a.a(), COLOR);
        Moves.fx(this, MobFx.Kind.FROST_NOVA, a.origin(), 0F, a.a(), COLOR, false);   // 大技の演出: 着地で走る冷気の波
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(26).weight(4).timing(10, 4, 10).grade(HitGrade.LIGHT).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, 40), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(bite, e, 1.0F, Moves.facing(m).scale(0.3), 0.1, 0);
                    Moves.sound(m, SoundEvents.CAT_HISS, 1.2F, 0.5F);
                });
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(50).weight(4).timing(14, 5, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(claw, e, 1.3F, Moves.facing(m).scale(0.6), 0.2, 0);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.2, 0), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.6F);
                });
        // 跳びかかり: 相手の足元に印 → 跳んで、着いた所の円を押し潰す
        Move lunge = Move.of("lunge").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(90).weight(3).timing(18, 6, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lunge.onStart((m, t) -> {
            if (t != null) self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), LAND_R), self(m).windup(lunge) + 6);
            Moves.sound(m, SoundEvents.CAT_HISS, 1.4F, 0.4F);
        }).onFire((m, t) -> {
            Vec3 at = self(m).areas.get(0).origin();
            Moves.leapAt(m, at, Math.min(1.6, m.position().distanceTo(at) / 5.0), 0.5);
        }).active((m, t, k) -> {
            if (k == 5) self(m).land(lunge, self(m).areas.get(0), 1.6F);
        });
        Move lash = Move.of("tail_lash").range(0, LASH_R).cooldown(80).weight(3).timing(14, 6, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        lash.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), LASH_R), self(m).windup(lash)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        self(m).frost(lash, e, 1.2F, Moves.flat(m.position(), e.position()).scale(0.8), 0.2, FREEZE_TICKS);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), LASH_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        // 二本の尾: 体を持ち上げて 2 本の尾を前へ振り下ろす(左右へ開いた 2 本の直線)
        Move twin = Move.of("twin_lash").range(0, TWIN_LEN).cooldown(110).weight(3).timing(22, 6, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        twin.onStart((m, t) -> {
            SnowLeopardQueen q = self(m);
            q.show(Area.line(q.feet(), m.getYRot() - (float) TWIN_SPREAD, TWIN_LEN, TWIN_HALF), q.windup(twin));
            q.show(Area.line(q.feet(), m.getYRot() + (float) TWIN_SPREAD, TWIN_LEN, TWIN_HALF), q.windup(twin));
        }).onFire((m, t) -> {
            for (Area a : self(m).areas)
                for (LivingEntity e : Moves.foesIn(m, a)) self(m).frost(twin, e, 1.5F, Moves.facing(m).scale(0.4), 0.4, FREEZE_TICKS);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, self(m).ahead(TWIN_LEN * 0.6), 3.0, COLOR);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 0.5F);
        });
        // 吹雪の遠吠え: 相手の周りへ雪の塊が落ちる
        Move howl = Move.of("howl").range(0, 16 * BOSS_GROW).cooldown(200).weight(2).timing(16, 24, 8).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        howl.onStart((m, t) -> {
            SnowLeopardQueen q = self(m);
            for (Vec3 c : q.spots(t, SNOWS, 3 * BOSS_GROW, 18 * BOSS_GROW)) {
                q.show(Area.circle(c, SNOW_R), q.windup(howl) + SNOW_FALL);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, c, q.windup(howl) + SNOW_FALL, SNOW_R, 0xC8ECFF, false);   // 大技の演出: 遠吠えで落ちる氷柱
            }
            Moves.sound(m, SoundEvents.WOLF_HOWL, 1.6F, 0.8F);
        }).active((m, t, k) -> {
            if (k != SNOW_FALL - 1) return;
            SnowLeopardQueen q = self(m);
            for (Area a : q.areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    q.frost(howl, e, 1.0F, Vec3.ZERO, 0.2, FREEZE_TICKS);
                }
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), a.a(), COLOR);
            }
            Moves.sound(m, SoundEvents.SNOW_BREAK, 1.6F, 0.6F);
        });
        // 連続の跳びかかり(第二形態): 毎回、相手へ向けた短い予兆の線 → 跳んで押し潰す
        Move rush = Move.of("rush").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(240).weight(2).timing(12, RUSHES * RUSH_STEP + 1, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        rush.active((m, t, k) -> {
            SnowLeopardQueen q = self(m);
            int i = k / RUSH_STEP, j = k % RUSH_STEP;
            if (i >= RUSHES || t == null || !t.isAlive()) return;
            if (j == 0) q.show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), LAND_R), RUSH_WARN + 5);
            if (j == RUSH_WARN) {
                Vec3 at = q.areas.get(q.areas.size() - 1).origin();
                m.setYRot(Area.yawOf(Moves.flat(m.position(), at)));
                Moves.leapAt(m, at, Math.min(1.6, m.position().distanceTo(at) / 5.0), 0.45);
            }
            if (j == RUSH_WARN + 5) q.land(rush, q.areas.get(q.areas.size() - 1), 1.2F);
        });
        return List.of(bite, claw, lunge, lash, twin, howl, rush, roarMove(COLOR));
    }
}
