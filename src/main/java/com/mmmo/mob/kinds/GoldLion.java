package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModSounds;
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
 * 金の獅子(獅子の門の台座の主。Lv27。依頼者の決定 2026-11-14)。門を守っていた獅子。たてがみが王の古い硬貨の板でできていて、撒くと飛ぶ。
 * 技: 噛みつき(前の小さな扇。パリィ可)/ 爪の薙ぎ(広い扇。攻めの構え)/ 跳びかかり(相手の足元の円。パリィ不可)/
 * 突進(前の直線。パリィ不可。壁でダウン)/ 尾の払い(後ろの扇。背後の相手)/ 硬貨撒き(たてがみの硬貨 5 枚を扇に撃つ。出血)/
 * 叩きつけ(立ち上がって前の円へ両前脚。パリィ不可)/ 守り(たてがみを前へ閉じる)/
 * 日輪(第二形態。たてがみを広げて爆ぜる。体の近くだけ安全な大きな輪。燃える)/ 流星(第二形態。高く跳んで相手の所へ落ちる大きな円)/ 咆哮。
 * 第二形態(体力 5 割): たてがみの外へ日輪の光の筋が開く(層 phase2)。
 * 弱点: 後ろ 1.2 倍、第二形態は開いたたてがみの下の胸(前)1.4 倍、崩れ・ダウン・突進・日輪・流星の後の隙 2.0 倍。数値は私の判断の初期値。
 */
public class GoldLion extends AltarBoss {

    public static final String ID = "gold_lion";
    public static final int COLOR = 0xFFD060, SUN = 0xFFB030;
    public static final double PHASE2 = 0.2;
    public static final float BACK_MULT = 1.2F, P2_FRONT_MULT = 1.4F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("rush", "sunburst", "meteor");
    public static final double BITE_R = 4.2 * BOSS_GROW, BITE_HALF = 35, CLAW_R = 6.0 * BOSS_GROW, CLAW_HALF = 75, POUNCE_R = 3.4 * BOSS_GROW;
    public static final double RUSH_LEN = 15 * BOSS_GROW, RUSH_HALF = 1.8 * BOSS_GROW, RUSH_SPEED = 0.75, TAIL_R = 5.0 * BOSS_GROW, TAIL_HALF = 70;
    public static final double SLAM_AHEAD = 3.5 * BOSS_GROW, SLAM_R = 3.2 * BOSS_GROW, SUN_IN = 3.5 * BOSS_GROW, SUN_OUT = 13 * BOSS_GROW, METEOR_R = 5.0 * BOSS_GROW;
    /** 硬貨の数と開き(ラジアン)。流星: 円を見せる時(発動から)と落ちる時。 */
    public static final int COINS = 5, METEOR_LAND = 14;
    public static final float COIN_SPREAD = 0.2F;

    public GoldLion(EntityType<? extends GoldLion> type, Level level) {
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
        return 2.5 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 6.0 * BOSS_GROW;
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
        return Mmmo.id("gold_lion_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.0, 0), 4.0, SUN);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        String dir = directionOf(source);
        if ("back".equals(dir)) return BACK_MULT;
        return phase() == 2 && "front".equals(dir) ? P2_FRONT_MULT : 1F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation sun = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "sun", 10, state -> phase() == 2 ? state.setAndContinue(sun) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    private static GoldLion self(MmmoMob m) {
        return (GoldLion) m;
    }

    private static boolean behind(MmmoMob m, LivingEntity t) {
        return Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.5;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(24).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.2, ModEffects.BLEED, 60);
                    Moves.sound(m, SoundEvents.RAVAGER_ATTACK, 1F, 0.8F);
                });
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(60).weight(3).timing(14, 5, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, claw, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.7), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
                });
        Move lunge = Move.of("lunge").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(90).weight(3).timing(18, 6, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        lunge.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), POUNCE_R), self(m).windup(lunge) + 4))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 0.9, 0.55);
                    Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1F, 1.2F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), POUNCE_R, 0xD8BC84);
                });
        Move rush = Move.of("rush").range(5 * BOSS_GROW, RUSH_LEN).run(RUSH_SPEED, 0, 1.2 * BOSS_GROW, RUSH_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 26).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), rush.runLen(m), RUSH_HALF), self(m).windup(rush)))
                .onFire((m, t) -> {
                    m.setMoveVec(Moves.facing(m));
                    com.mmmo.mob.Roars.play(m, 1F);
                })
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), RUSH_SPEED);
                    m.setYRot(Area.yawOf(m.moveVec()));
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.2, 0xD8BC84);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(1.2 * BOSS_GROW)), RUSH_HALF + 0.4 * BOSS_GROW))
                        if (m.markOnce("r" + e.getId())) Moves.hit(m, rush, e, Moves.atk(m, 1.5F), m.moveVec().scale(1.0), 0.4);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(4).timing(10, 4, 10).grade(HitGrade.HEAVY).noAim().when(GoldLion::behind);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                });
        Move coins = Move.of("coins").range(3, 16 * BOSS_GROW).cooldown(90).weight(3).timing(16, 6, 16).grade(HitGrade.LIGHT);
        coins.onFire((m, t) -> {
            for (int i = 0; i < COINS; i++) {
                MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.9F);
                if (b == null) continue;
                b.setColor(COLOR);
                b.setDeltaMovement(b.getDeltaMovement().yRot((i - (COINS - 1) / 2F) * COIN_SPREAD));
                b.setOnHit(e -> e.addEffect(new MobEffectInstance(ModEffects.BLEED, 60, 0)));
            }
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.6F, 1.4F);
        });
        Move slam = Move.of("slam").range(0, SLAM_AHEAD + SLAM_R).cooldown(110).weight(3).timing(20, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        slam.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(SLAM_AHEAD), SLAM_R), self(m).windup(slam)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, slam, e, Moves.atk(m, 1.6F), Moves.flat(a.origin(), e.position()).scale(0.8), 0.5, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SLAM_R, COLOR);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 1F, 0.5F);
                });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(200).weight(2).timing(6, 50, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.4F, 0.6F));
        Move sunburst = Move.of("sunburst").range(0, SUN_OUT).cooldown(320).weight(2).timing(36, 8, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(SUN).noAim()
                .when((m, t) -> phase2(m));
        sunburst.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), SUN_IN, SUN_OUT), self(m).windup(sunburst));
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, sunburst, e, Moves.atk(m, 2.0F), Moves.flat(m.position(), e.position()).scale(1.1), 0.5, ModEffects.BURN, 100);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), SUN_OUT, SUN);
            Moves.fx(m, MobFx.Kind.RADIANT_BURST, m.position(), 0F, SUN_OUT, SUN, false);   // 大技の演出: 太陽の閃光
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.6F);
        });
        Move meteor = Move.of("meteor").range(4 * BOSS_GROW, 16 * BOSS_GROW).cooldown(260).weight(2).timing(24, 20, 24).grade(HitGrade.HEAVY).unparryable().sign(SUN).noAim()
                .when((m, t) -> phase2(m));
        meteor.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), METEOR_R), self(m).windup(meteor) + METEOR_LAND))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 1.0, 1.1);
                    com.mmmo.mob.Roars.play(m, 1.4F);
                })
                .active((m, t, k) -> {
                    if (k != METEOR_LAND) return;
                    Area a = self(m).areas.get(0);
                    m.teleportTo(a.origin().x, m.getY(), a.origin().z);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, meteor, e, Moves.atk(m, 1.8F), Moves.flat(a.origin(), e.position()).scale(1.0), 0.6, ModEffects.BURN, 60);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), METEOR_R, SUN);
                    Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.origin(), 0F, METEOR_R, SUN, false);   // 大技の演出: 落ちた所の地面がめくれる
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.7F);
                });
        return List.of(bite, claw, lunge, rush, tail, coins, slam, guard, sunburst, meteor, roarMove(COLOR));
    }
}
