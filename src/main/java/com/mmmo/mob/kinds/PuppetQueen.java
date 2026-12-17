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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 糸繰りの女王(人形師の館の主。Lv45。依頼者の決定 2026-11-14: 案 A。願いの裏返し 支配 → 操る)。
 * 館の奥方の「家族をずっと手元に置きたい」願いが裏返り、腹が人形劇場に置き換わった大蜘蛛。腹の舞台に奥方の人形が糸で吊られ、前の脚の先は操り棒。
 * 技: 牙(前の扇。パリィ可。毒)/ 脚の薙ぎ(前の広い扇。攻めの構え)/ 糸の振り子(天井へ糸を放ち、相手の所へ振り子で飛びかかる。着地の円)/
 * 引き糸(前の直線。当たった相手を引き寄せる)/ 操り(相手の周りに印 3 つ、第二形態 5 つ。遅れて糸が絡みスタン)/
 * 糸の網(前の扇に網の玉 3 つ。鈍り)/ 人形落とし(相手の周りに簀の子から人形が落ちる 4 つ、第二形態 6 つ)/ 糸の繭の守り(守りの構え)/
 * 幕引き(第二形態。前の広い帯に幕を落とす。スタン)/ 咆哮。
 * 第二形態(体力が半分を切る): 腹の劇場の幕が開き、奥方の人形が見える(弱点: 背中 = 腹の劇場 1.5 倍)。崩れ・ダウン・振り子と幕引きの後の隙は 2.0 倍。
 * 参考: ネルスキュラ(天井の糸から振り子で飛びかかる・糸の玉を撃つ)、文楽(1 体の人形を 3 人で操る)。形・名前は写さない。
 */
public class PuppetQueen extends AltarBoss {

    public static final String ID = "puppet_queen";
    public static final int COLOR = 0xE8D8B0, CRIMSON = 0xA02838, STRING_COLOR = 0xFFE8A0;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("swing", "curtain");
    public static final double BITE_R = 4.5 * BOSS_GROW, BITE_HALF = 32, SWEEP_R = 6.0 * BOSS_GROW, SWEEP_HALF = 80, SWING_R = 3.6 * BOSS_GROW,
            STRING_LEN = 12 * BOSS_GROW, STRING_HALF = 1.2 * BOSS_GROW, PUPPET_R = 2.2 * BOSS_GROW, PUPPET_SPREAD = 4.5 * BOSS_GROW,
            WEB_R = 1.8 * BOSS_GROW, WEB_DIST = 6.5 * BOSS_GROW, DOLL_R = 1.8 * BOSS_GROW, DOLL_SPREAD = 4.5 * BOSS_GROW,
            CURTAIN_LEN = 14 * BOSS_GROW, CURTAIN_HALF = 4.5 * BOSS_GROW;
    /** 操りの印の数(第一形態 / 第二形態)・人形の数・網の玉の数。振り子の着地の tick(発動から)。 */
    public static final int PUPPETS = 3, PUPPETS_2 = 5, DOLLS = 4, DOLLS_2 = 6, WEBS = 3, SWING_LAND = 12, PUPPET_STUN = 40;

    public PuppetQueen(EntityType<? extends PuppetQueen> type, Level level) {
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
        return 8.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("puppet_queen_rage");
    }

    @Override
    protected void onPhase2Roar() {
        // 腹の劇場の幕が開く
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.0 * BOSS_GROW, 0), 3.0, CRIMSON);
        Moves.fx(this, MobFx.Kind.WEB, position(), 4.0, STRING_COLOR);
        Moves.sound(this, SoundEvents.WOOL_BREAK, 2F, 0.6F);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation open = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "open", 10, state -> phase() == 2 ? state.setAndContinue(open) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        return phase() == 2 && "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static PuppetQueen self(MmmoMob m) {
        return (PuppetQueen) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, bite, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.3), 0.2, ModEffects.POISON, 80);
                    Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.4F, 0.5F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move swing = Move.of("swing").range(5 * BOSS_GROW, 14 * BOSS_GROW).cooldown(200).weight(2).timing(22, 14, 26).grade(HitGrade.HEAVY).unparryable().sign(STRING_COLOR).noAim();
        swing.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), SWING_R), self(m).windup(swing) + SWING_LAND);
            Moves.fx(m, MobFx.Kind.WEB, m.position().add(0, 3.0 * BOSS_GROW, 0), 1.5, STRING_COLOR);
            Moves.sound(m, SoundEvents.SPIDER_STEP, 2F, 0.5F);
        }).onFire((m, t) -> Moves.leapAt(m, self(m).areas.get(0).origin(), 0.8, 0.9))
                .active((m, t, k) -> {
                    if (k != SWING_LAND - 1) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, swing, e, Moves.atk(m, 1.6F), Moves.flat(a.origin(), e.position()).scale(0.8), 0.5);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SWING_R, COLOR);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), SWING_R, 0x6A6050);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.8F);
                });
        Move strings = Move.of("strings").range(3 * BOSS_GROW, STRING_LEN).cooldown(100).weight(3).timing(16, 4, 14).grade(HitGrade.LIGHT).unparryable().sign(STRING_COLOR).noAim();
        strings.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), STRING_LEN, STRING_HALF), self(m).windup(strings)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        if (!Moves.hit(m, strings, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.0)) continue;
                        Vec3 pull = Moves.flat(e.position(), m.position()).scale(1.1);
                        e.setDeltaMovement(pull.x, 0.25, pull.z);
                        e.hurtMarked = true;
                    }
                    Moves.fx(m, MobFx.Kind.WEB, m.position().add(Moves.facing(m).scale(STRING_LEN * 0.5)), STRING_LEN * 0.3, STRING_COLOR);
                    Moves.sound(m, SoundEvents.FISHING_BOBBER_RETRIEVE, 1.6F, 0.6F);
                });
        Move puppet = Move.of("puppet").range(0, 14 * BOSS_GROW).cooldown(180).weight(3).timing(24, 12, 20).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(STRING_COLOR).noAim();
        puppet.onStart((m, t) -> {
            PuppetQueen s = self(m);
            for (Vec3 c : s.spots(t, phase2(m) ? PUPPETS_2 : PUPPETS, PUPPET_SPREAD, 14 * BOSS_GROW)) s.show(Area.circle(c, PUPPET_R), s.windup(puppet));
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.6F, 0.6F);
        }).onFire((m, t) -> {
            PuppetQueen s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (s.markOnce("p" + e.getId())) Moves.hit(m, puppet, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.1, ModEffects.STUN, PUPPET_STUN);
                Moves.fx(m, MobFx.Kind.WEB, a.origin(), PUPPET_R, STRING_COLOR);
            }
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.6F, 0.7F);
        });
        Move web = Move.of("web").range(0, WEB_DIST + WEB_R).cooldown(110).weight(3).timing(16, 6, 14).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        web.onStart((m, t) -> {
            PuppetQueen s = self(m);
            for (int i = 0; i < WEBS; i++) {
                float yaw = m.getYRot() + (i - (WEBS - 1) / 2F) * 28F;
                Vec3 at = s.feet().add(Vec3.directionFromRotation(0F, yaw).scale(WEB_DIST));
                s.show(Area.circle(at, WEB_R), s.windup(web));
            }
            Moves.sound(m, SoundEvents.SPIDER_AMBIENT, 1.2F, 1.2F);
        }).onFire((m, t) -> {
            PuppetQueen s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (s.markOnce("w" + e.getId()) && Moves.hit(m, web, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.0))
                        e.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                Moves.fx(m, MobFx.Kind.WEB, a.origin(), WEB_R, COLOR);
            }
            Moves.sound(m, SoundEvents.SLIME_SQUISH, 1.4F, 0.6F);
        });
        Move dolls = Move.of("dolls").range(0, 16 * BOSS_GROW).cooldown(160).weight(3).timing(20, 10, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(CRIMSON).noAim();
        dolls.onStart((m, t) -> {
            PuppetQueen s = self(m);
            for (Vec3 c : s.spots(t, phase2(m) ? DOLLS_2 : DOLLS, DOLL_SPREAD, 16 * BOSS_GROW)) s.show(Area.circle(c, DOLL_R), s.windup(dolls));
            Moves.sound(m, SoundEvents.WOOD_BREAK, 1.6F, 0.6F);
        }).onFire((m, t) -> {
            PuppetQueen s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (s.markOnce("d" + e.getId())) Moves.hit(m, dolls, e, Moves.atk(m, 1.2F), Moves.flat(a.origin(), e.position()).scale(0.5), 0.3);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), DOLL_R, CRIMSON);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), DOLL_R, 0x6A5040);
            }
            Moves.sound(m, SoundEvents.WOOD_BREAK, 2F, 0.8F);
        });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(260).weight(1).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> {
            Moves.fx(m, MobFx.Kind.WEB, m.position().add(0, 1.0 * BOSS_GROW, 0), 2.0, COLOR);
            Moves.sound(m, SoundEvents.WOOL_PLACE, 1.6F, 0.5F);
        });
        Move curtain = Move.of("curtain").range(0, CURTAIN_LEN).cooldown(240).weight(3).timing(28, 10, 26).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(CRIMSON).noAim()
                .when((m, t) -> phase2(m));
        curtain.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), CURTAIN_LEN, CURTAIN_HALF), self(m).windup(curtain));
            Moves.sound(m, SoundEvents.WOOL_BREAK, 2F, 0.5F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            for (LivingEntity e : Moves.foesIn(m, a))
                Moves.hit(m, curtain, e, Moves.atk(m, 1.8F), Moves.facing(m).scale(0.6), 0.2, ModEffects.STUN, 30);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(CURTAIN_LEN * 0.5)), CURTAIN_HALF, CRIMSON);
            Moves.fx(m, MobFx.Kind.WIND_BLADE, self(m).feet(), m.getYRot(), CURTAIN_LEN, CRIMSON, false);   // 大技の演出: 走る緋の幕
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        });
        return List.of(bite, sweep, swing, strings, puppet, web, dolls, guard, curtain, roarMove(CRIMSON));
    }
}
