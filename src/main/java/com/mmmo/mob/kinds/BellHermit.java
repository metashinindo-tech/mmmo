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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 沈み鐘の大宿借り(ノクトの祭壇「沈み鐘の池」の主。Lv46。依頼者の決定 2026-11-15。願いの裏返し 守護 → 閉じ込める)。
 * 霧の鐘の村から沈んだ、上の折れた鐘楼を殻に背負うヤドカリ。鐘の窓の奥に、守るつもりで閉じ込めた迷い人の魂。
 * 技: 大鋏(前の扇。パリィ可)/ 鋏の薙ぎ(前の広い扇。攻めの構え)/ 抱き込み(前の近い扇。長いスタン)/ 鐘打ち(自分の周りの円。スタン)/
 * 鐘の檻(相手の周りに鐘の印 2 つ、第二形態 3 つ。遅れて幻の鐘が落ちて閉じ込める = スタン)/ 潜って突き上げ(泥に潜り、相手の足元の円から殻ごと突き上げる)/
 * 澱の泡(前の直線。毒)/ 殻にこもる(守りの構え)/ 弔鐘(第二形態。内・中・外の輪が順に鳴る。スタン)/ 咆哮。
 * 第二形態(体力が半分を切る): 鐘楼の背の壁が崩れて、柔らかい腹と魂が見える(弱点: 背中 1.5 倍)。崩れ・ダウン・潜りと弔鐘の後の隙は 2.0 倍。
 * 参考: ヤドカリ(殻に腹を差し込む・大きい鋏で殻の口を塞ぐ)、ダイミョウザザミ(殻にこもる・潜って下から突き上げる・抱き込み・泡)、
 * ショウグンギザミ(殻が壊れると背が弱点)。形・名前は写さない。数値は私の判断の初期値。
 */
public class BellHermit extends AltarBoss {

    public static final String ID = "bell_hermit";
    public static final int COLOR = 0xC48A4A, BELL = 0x96ECFF, SLUDGE = 0x7A6AB0;
    public static final double PHASE2 = 0.12;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("burrow", "knell");
    public static final double PINCH_R = 5.0 * BOSS_GROW, PINCH_HALF = 30, SWEEP_R = 6.0 * BOSS_GROW, SWEEP_HALF = 90, HUG_R = 3.8 * BOSS_GROW, HUG_HALF = 50,
            TOLL_R = 5.0 * BOSS_GROW, CAGE_R = 2.2 * BOSS_GROW, CAGE_SPREAD = 4.0 * BOSS_GROW, BURROW_R = 3.2 * BOSS_GROW, SPIT_LEN = 11 * BOSS_GROW,
            SPIT_HALF = 1.3 * BOSS_GROW, KNELL_STEP = 4.0 * BOSS_GROW;
    /** 抱き込みと鐘の檻と鐘打ちのスタン。檻の数(第一形態 / 第二形態)と落ちる tick(発動から)。泡の脈の間隔。弔鐘の輪の数と間隔(tick)。 */
    public static final int HUG_STUN = 50, CAGE_STUN = 50, TOLL_STUN = 30, CAGES = 2, CAGES_2 = 3, CAGE_DROP = 10, SPIT_STEP = 4, KNELL_RINGS = 3, KNELL_GAP = 12;

    public BellHermit(EntityType<? extends BellHermit> type, Level level) {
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
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("bell_hermit_rage");
    }

    @Override
    protected void onPhase2Roar() {
        // 鐘楼の背の壁が崩れ落ちる
        Moves.fx(this, MobFx.Kind.DUST, position().add(Moves.facing(this).scale(-1.5 * BOSS_GROW)).add(0, 2.0 * BOSS_GROW, 0), 3.0, 0x80807A);
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 2.4 * BOSS_GROW, 0), 2.5, BELL);
        Moves.sound(this, SoundEvents.STONE_BREAK, 2F, 0.5F);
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

    private static BellHermit self(MmmoMob m) {
        return (BellHermit) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move pinch = Move.of("pinch").range(0, PINCH_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        pinch.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), PINCH_R, PINCH_HALF), self(m).windup(pinch)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, pinch, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.3), 0.2, ModEffects.BLEED, 60);
                    Moves.sound(m, SoundEvents.ANVIL_PLACE, 0.8F, 1.2F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move hug = Move.of("hug").range(0, HUG_R).cooldown(140).weight(2).timing(18, 8, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        hug.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), HUG_R, HUG_HALF), self(m).windup(hug)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, hug, e, Moves.atk(m, 1.3F), Vec3.ZERO, 0.0, ModEffects.STUN, HUG_STUN);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 0.6F);
                });
        Move toll = Move.of("toll").range(0, TOLL_R).cooldown(120).weight(3).timing(18, 10, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(BELL).noAim();
        toll.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), TOLL_R), self(m).windup(toll));
            Moves.sound(m, SoundEvents.BELL_BLOCK, 1.2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, toll, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2, ModEffects.STUN, TOLL_STUN);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), TOLL_R, BELL);
            Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, TOLL_R, BELL, false);   // 大技の演出: 沈み鐘の響き
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.4F);
        });
        Move cage = Move.of("cage").range(0, 14 * BOSS_GROW).cooldown(180).weight(3).timing(24, 12, 20).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(BELL).noAim();
        cage.onStart((m, t) -> {
            BellHermit s = self(m);
            for (Vec3 c : s.spots(t, phase2(m) ? CAGES_2 : CAGES, CAGE_SPREAD, 14 * BOSS_GROW)) {
                s.show(Area.circle(c, CAGE_R), s.windup(cage) + CAGE_DROP);
                Moves.fx(m, MobFx.Kind.ROCKFALL, c, s.windup(cage) + CAGE_DROP, CAGE_R, BELL, false);   // 大技の演出: 落ちてくる幻の鐘と影
            }
            Moves.sound(m, SoundEvents.BELL_RESONATE, 1.4F, 0.8F);
        }).active((m, t, k) -> {
            if (k != CAGE_DROP - 1) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (self(m).markOnce("c" + e.getId())) Moves.hit(m, cage, e, Moves.atk(m, 1.2F), Vec3.ZERO, 0.0, ModEffects.STUN, CAGE_STUN);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), CAGE_R, BELL);
                Moves.fx(m, MobFx.Kind.BURST, a.origin().add(0, 1.0, 0), CAGE_R, BELL);
                Moves.fx(m, MobFx.Kind.BELL_TOLL, a.origin(), 0F, CAGE_R * 1.5, BELL, false);
            }
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.6F);
        });
        Move burrow = Move.of("burrow").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(220).weight(2).timing(24, 14, 26).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        burrow.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), BURROW_R), self(m).windup(burrow));
            Moves.fx(m, MobFx.Kind.DUST, m.position(), 2.0 * BOSS_GROW, 0x4A4038);
            Moves.sound(m, SoundEvents.MUD_BREAK, 2F, 0.5F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            m.teleportTo(a.origin().x, a.origin().y, a.origin().z);
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, burrow, e, Moves.atk(m, 1.6F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.8);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), BURROW_R, COLOR);
            Moves.fx(m, MobFx.Kind.DUST, a.origin(), BURROW_R, 0x4A4038);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.6F);
        });
        Move spit = Move.of("spit").range(0, SPIT_LEN).cooldown(110).weight(3).timing(14, 12, 12).grade(HitGrade.LIGHT).unparryable().sign(SLUDGE).noAim();
        spit.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), SPIT_LEN, SPIT_HALF), self(m).windup(spit)))
                .active((m, t, k) -> {
                    if (k % SPIT_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (self(m).markOnce("s" + (k / SPIT_STEP) + "_" + e.getId())) Moves.hit(m, spit, e, Moves.atk(m, 0.5F), Vec3.ZERO, 0.0, ModEffects.POISON, 80);
                    Moves.fx(m, MobFx.Kind.SLIME, m.position().add(Moves.facing(m).scale(SPIT_LEN * 0.5)), SPIT_LEN * 0.3, SLUDGE);
                    Moves.sound(m, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 1.4F, 0.7F);
                });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(240).weight(2).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.STONE_PLACE, 1.6F, 0.5F));
        Move knell = Move.of("knell").range(0, KNELL_STEP * KNELL_RINGS).cooldown(260).weight(3).timing(30, 36, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(BELL).noAim()
                .when((m, t) -> phase2(m));
        knell.onStart((m, t) -> {
            BellHermit s = self(m);
            s.show(Area.circle(s.feet(), KNELL_STEP), s.windup(knell));
            for (int i = 1; i < KNELL_RINGS; i++) s.show(Area.ring(s.feet(), KNELL_STEP * i, KNELL_STEP * (i + 1)), s.windup(knell) + i * KNELL_GAP);
            Moves.sound(m, SoundEvents.BELL_RESONATE, 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k % KNELL_GAP != 0 || k / KNELL_GAP >= KNELL_RINGS) return;
            int ring = k / KNELL_GAP;
            Area a = self(m).areas.get(ring);
            for (LivingEntity e : Moves.foesIn(m, a))
                if (self(m).markOnce("k" + ring + "_" + e.getId())) Moves.hit(m, knell, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.5), 0.2, ModEffects.STUN, TOLL_STUN);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), KNELL_STEP * (ring + 1), BELL);
            Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, KNELL_STEP * (ring + 1), BELL, false);   // 大技の演出: 弔鐘の響きが輪ごとに広がる
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.5F + ring * 0.15F);
        });
        return List.of(pinch, sweep, hug, toll, cage, burrow, spit, guard, knell, roarMove(BELL));
    }
}
