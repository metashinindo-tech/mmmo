package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.HitGrades;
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
 * 虚ろの騎士(崩れた決闘場の主。Lv20)。願いを奪われて虚ろになった騎士。剣の技で戦う、人の大きさの強いボス。
 * 技: 斬り払い(前の扇。攻めの構え)/ 三連斬り(向きを変えながら扇 3 回。パリィ可)/ 突き(前の細い直線。パリィ可)/
 * 踏み込み(長い直線を走る。パリィ不可)/ 受け流しの構え(守りの構え。構えの間にスキル以外で正面から打つと弾いて斬り返す)/
 * 兜割り(前の円。溜めの構え。パリィ不可)/ 剣気の波(第二形態。扇に 3 本の直線)/ 剣の雨(第二形態。円が順に降る。溜めの構え)/ 咆哮。
 * 弱点は胸の穴(正面): 正面から 1.3 倍、崩れ・ダウン・兜割りと踏み込みの後の隙は 2.0 倍。
 */
public class HollowKnight extends AltarBoss {

    public static final String ID = "hollow_knight";
    public static final int COLOR = 0xB8C8E8, GHOST = 0x8090C0;
    public static final double PHASE2 = 0.2;
    public static final float FRONT_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("cleave", "lunge");
    public static final double SLASH_R = 4.2 * BOSS_GROW, SLASH_HALF = 60, COMBO_R = 3.8 * BOSS_GROW, COMBO_HALF = 50, THRUST_LEN = 6.5 * BOSS_GROW, THRUST_HALF = 1.0 * BOSS_GROW;
    public static final double LUNGE_LEN = 12 * BOSS_GROW, LUNGE_HALF = 1.5 * BOSS_GROW, LUNGE_SPEED = 0.85, CLEAVE_AHEAD = 2.5 * BOSS_GROW, CLEAVE_R = 4.0 * BOSS_GROW;
    public static final double WAVE_LEN = 13 * BOSS_GROW, WAVE_HALF = 1.2 * BOSS_GROW, BLADE_R = 2.5 * BOSS_GROW, BLADE_SPREAD = 5 * BOSS_GROW;
    public static final float WAVE_SPREAD = 25F;
    /** 三連斬りの当たり(技の始めからではなく、発動からの tick)と、次の扇の予兆の長さ。剣の雨の数・最初の落ちる時・間。 */
    public static final int[] COMBO_HITS = {2, 12, 22};
    public static final int COMBO_WARN = 9, BLADES = 6, BLADE_FIRST = 6, BLADE_STEP = 4;

    public HollowKnight(EntityType<? extends HollowKnight> type, Level level) {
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
        return 2.0;
    }

    @Override
    public double preferredMax() {
        return 5.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("hollow_knight_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position(), 5.0, GHOST);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null || !"front".equals(directionOf(source))) return 1F;
        return exposed() ? EXPOSED_MULT : FRONT_MULT;
    }

    /** 受け流しの構えの発動の間か。 */
    public boolean parrying() {
        if (moveGoal == null || moveGoal.current() == null || !"parry".equals(moveGoal.current().id)) return false;
        var tm = moveGoal.current().timing(this);
        int e = moveGoal.elapsed();
        return e > tm.windup() && e <= tm.windup() + tm.active();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 受け流し: スキル以外の正面からの打撃を弾いて斬り返す(スキルは構えを崩す: MmmoMob.hurt)
        if (!level().isClientSide && parrying() && !HitGrades.isSkill(source) && source.getEntity() instanceof LivingEntity foe
                && foe != this && "front".equals(directionOf(source))) {
            Move parry = moveGoal.current();
            if (markOnce("riposte" + foe.getId())) {
                Moves.hit(this, parry, foe, Moves.atk(this, 1.3F), Moves.flat(position(), foe.position()).scale(0.8), 0.2);
                Moves.fx(this, MobFx.Kind.SWEEP, position(), 3.0, COLOR);
            }
            Moves.sound(this, SoundEvents.SHIELD_BLOCK, 1.2F, 0.8F);
            return false;
        }
        return super.hurt(source, amount);
    }

    private static HollowKnight self(MmmoMob m) {
        return (HollowKnight) m;
    }

    private void comboSlash(Move move, LivingEntity target, int k) {
        for (int i = 0; i < COMBO_HITS.length; i++) {
            if (k == COMBO_HITS[i]) {
                Area a = areas.get(i);
                for (LivingEntity e : Moves.foesIn(this, a)) Moves.hit(this, move, e, Moves.atk(this, i == 2 ? 1.2F : 0.8F), Moves.facing(this).scale(0.3), 0.15);
                Moves.fx(this, MobFx.Kind.SWEEP, position(), COMBO_R, COLOR);
                Moves.sound(this, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.8F + 0.1F * i);
            }
            // 次の一太刀: 相手へ向き直して扇を予兆する
            if (i < COMBO_HITS.length - 1 && k == COMBO_HITS[i] + 1 && target != null && target.isAlive()) {
                float yaw = Area.yawOf(Moves.flat(position(), target.position()));
                setYRot(yaw);
                setYBodyRot(yaw);
                show(Area.fan(feet(), yaw, COMBO_R, COMBO_HALF), COMBO_WARN);
            }
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, SLASH_R).cooldown(40).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        slash.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SLASH_R, SLASH_HALF), self(m).windup(slash)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, slash, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2, ModEffects.BLEED, 60);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SLASH_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.7F);
                });
        Move combo = Move.of("combo").range(0, COMBO_R).cooldown(90).weight(3).timing(10, 30, 16).grade(HitGrade.LIGHT).noAim();
        combo.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), COMBO_R, COMBO_HALF), self(m).windup(combo) + COMBO_HITS[0] + 1))
                .active((m, t, k) -> self(m).comboSlash(combo, t, k));
        Move thrust = Move.of("thrust").range(2 * BOSS_GROW, THRUST_LEN).cooldown(60).weight(3).timing(14, 4, 12).grade(HitGrade.HEAVY).noAim();
        thrust.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), THRUST_LEN, THRUST_HALF), self(m).windup(thrust)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, thrust, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.8), 0.1);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1F, 0.7F);
                });
        Move lunge = Move.of("lunge").range(5 * BOSS_GROW, LUNGE_LEN).run(LUNGE_SPEED, 0, BOSS_GROW, LUNGE_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(2).timing(16, 14, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lunge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), lunge.runLen(m), LUNGE_HALF), self(m).windup(lunge)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), LUNGE_SPEED);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(BOSS_GROW)), LUNGE_HALF + 0.4 * BOSS_GROW))
                        if (m.markOnce("l" + e.getId())) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), m.moveVec().scale(0.9), 0.3, ModEffects.BLEED, 80);
                    if (m.horizontalCollision && k > 2) m.setMoveVec(Vec3.ZERO);
                });
        Move parry = Move.of("parry").range(0, 6 * BOSS_GROW).cooldown(160).weight(2).timing(4, 40, 6).stance(Stance.GUARD).grade(HitGrade.HEAVY)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.95F);
        parry.onStart((m, t) -> Moves.sound(m, SoundEvents.ARMOR_EQUIP_IRON.value(), 1.2F, 0.7F));
        Move cleave = Move.of("cleave").range(0, CLEAVE_AHEAD + CLEAVE_R).cooldown(200).weight(2).timing(28, 4, 26).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        cleave.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(CLEAVE_AHEAD), CLEAVE_R), self(m).windup(cleave)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, cleave, e, Moves.atk(m, 2.0F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.4, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), CLEAVE_R, COLOR);
                    Moves.fx(m, MobFx.Kind.GHOST_CLEAVE, a.origin(), m.getYRot(), CLEAVE_R, GHOST, false);   // 大技の演出: 巨大な剣筋と割れ目
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.9F);
                });
        Move wave = Move.of("wave").range(3 * BOSS_GROW, WAVE_LEN).cooldown(170).weight(2).timing(22, 14, 18).grade(HitGrade.HEAVY).unparryable().sign(GHOST).noAim()
                .when((m, t) -> phase2(m));
        wave.onStart((m, t) -> {
            for (int i = -1; i <= 1; i++) self(m).show(Area.line(self(m).feet(), m.getYRot() + i * WAVE_SPREAD, WAVE_LEN, WAVE_HALF), self(m).windup(wave));
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("w" + e.getId())) Moves.hit(m, wave, e, Moves.atk(m, 1.3F), Vec3.directionFromRotation(0F, a.yaw()).scale(0.7), 0.2);
                Moves.fx(m, MobFx.Kind.SWEEP, a.center(), a.a() / 2, GHOST);
                Moves.fx(m, MobFx.Kind.WIND_BLADE, a.origin(), a.yaw(), a.a(), GHOST, false);   // 大技の演出: 走る剣気の三日月
            }
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
        });
        Move blades = Move.of("blades").range(2 * BOSS_GROW, 16 * BOSS_GROW).cooldown(240).weight(2).timing(26, 26, 16).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(GHOST)
                .when((m, t) -> phase2(m));
        blades.onStart((m, t) -> {
            int i = 0;
            for (Vec3 c : self(m).spots(t, BLADES, BLADE_SPREAD, 16 * BOSS_GROW)) {
                int land = self(m).windup(blades) + BLADE_FIRST + BLADE_STEP * i++ + 1;
                self(m).show(Area.circle(c, BLADE_R), land);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, c, land, BLADE_R, GHOST, false);   // 大技の演出: 落ちて突き刺さる光の剣
            }
            Moves.sound(m, SoundEvents.ENCHANTMENT_TABLE_USE, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            List<Area> as = self(m).areas;
            for (int i = 0; i < as.size(); i++) {
                if (k != BLADE_FIRST + BLADE_STEP * i) continue;
                for (LivingEntity e : Moves.foesIn(m, as.get(i))) Moves.hit(m, blades, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.2, ModEffects.BLEED, 60);
                Moves.fx(m, MobFx.Kind.BURST, as.get(i).origin(), BLADE_R, GHOST);
                Moves.sound(m, SoundEvents.TRIDENT_HIT, 1F, 0.6F);
            }
        });
        return List.of(slash, combo, thrust, lunge, parry, cleave, wave, blades, roarMove(GHOST));
    }
}
