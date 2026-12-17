package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.mob.status.Statuses;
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
 * 歩く古樹(大切り株の広場の主。Lv17)。足のある大樹の巨人で、自然魔法を使う(依頼者の指示 2026-11-13)。重く遅く、広い範囲と根で場を支配する。
 * 技: 叩きつけ(前の円。パリィ可。茨が芽吹く)/ 蔓の鞭(前の直線。パリィ不可。当たると引き寄せて足を絡める)/
 * 大地の鼓動(体の周りの円。パリィ不可。跳べば当たらない。スタン)/ 茨の召喚(相手の足元の円 3 つ。遅れて突き出す)/ 花嵐(円が順に降る。溜めの構え。出血)/
 * 樹皮の加護(守りの構え。構えの間に少し癒える)/ 森の光弾(扇に 3 発の魔法の弾。毒)/ 根こそぎ(第二形態。前へ扇に 3 本の直線)/
 * 倒れ込み(第二形態。前の太い直線。長い隙)/ 花の魔法陣(第二形態。相手の足元に残る円。脈打つたびに傷と毒。溜めの構え)/ 咆哮。
 * 弱点は背中の洞の心臓: 背後から 1.3 倍、崩れ・ダウン・踏み鳴らしと倒れ込みの後の隙は 2.2 倍。
 */
public class WalkingAncient extends AltarBoss {

    public static final String ID = "walking_ancient";
    public static final int COLOR = 0x8AC24A, ROOT_COLOR = 0x7A5A3A, LEAF_COLOR = 0x6AA040;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.3F, EXPOSED_MULT = 2.2F;
    public static final Set<String> EXPOSING = Set.of("stomp", "topple");
    public static final double SMASH_AHEAD = 3.5 * BOSS_GROW, SMASH_R = 3.5 * BOSS_GROW, LASH_LEN = 12 * BOSS_GROW, LASH_HALF = 1.2 * BOSS_GROW, LASH_PULL = 0.9, STOMP_R = 6.5 * BOSS_GROW;
    public static final double BLOOM_R = 4.5 * BOSS_GROW;
    /** 蔓の足絡み(鈍化の tick と強さ)、樹皮の加護の癒え(20 tick ごとの最大体力の割合)、花の魔法陣の脈(間隔と回数)。 */
    public static final int LASH_SLOW_TICKS = 50, LASH_SLOW_AMP = 2, BLOOM_PULSE = 10, BLOOM_PULSES = 6;
    public static final float GUARD_HEAL = 0.01F;
    public static final double ROOTS_R = 2.8 * BOSS_GROW, ROOTS_SPREAD = 4.5 * BOSS_GROW, ROOTS_RANGE = 22 * BOSS_GROW, STORM_R = 3.2 * BOSS_GROW, STORM_RANGE = 10 * BOSS_GROW;
    public static final double UPROOT_LEN = 15 * BOSS_GROW, UPROOT_HALF = 1.4 * BOSS_GROW, TOPPLE_LEN = 12 * BOSS_GROW, TOPPLE_HALF = 3.0 * BOSS_GROW;
    public static final int ROOTS_COUNT = 3, ROOTS_DELAY = 17, STORM_COUNT = 5, STORM_COUNT_2 = 7, STORM_FIRST = 6, STORM_STEP = 3, SEEDS = 3;
    public static final float SEED_SPREAD = 18F, UPROOT_SPREAD = 28F;

    public WalkingAncient(EntityType<? extends WalkingAncient> type, Level level) {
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
        return 3.5;
    }

    @Override
    public double preferredMax() {
        return 8.0;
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
        return Mmmo.id("walking_ancient_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position(), 7.0, LEAF_COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null || !"back".equals(directionOf(source))) return 1F;
        return exposed() ? EXPOSED_MULT : BACK_MULT;
    }

    private static WalkingAncient self(MmmoMob m) {
        return (WalkingAncient) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move smash = Move.of("smash").range(0, SMASH_AHEAD + SMASH_R).cooldown(50).weight(4).timing(20, 4, 22).grade(HitGrade.HEAVY).noAim();
        smash.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(SMASH_AHEAD), SMASH_R), self(m).windup(smash)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, smash, e, Moves.atk(m, 1.4F), Moves.flat(a.origin(), e.position()).scale(0.5), 0.3);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SMASH_R, ROOT_COLOR);
                    Moves.fx(m, MobFx.Kind.ROOTS, a.origin(), SMASH_R * 0.6, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.6F);
                });
        Move lash = Move.of("vine_lash").range(3 * BOSS_GROW, LASH_LEN).cooldown(80).weight(3).timing(16, 6, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lash.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), LASH_LEN, LASH_HALF), self(m).windup(lash));
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 3 * BOSS_GROW, 0), 1.5, COLOR);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                Moves.hit(m, lash, e, Moves.atk(m, 1.0F), Moves.flat(e.position(), m.position()).scale(LASH_PULL), 0.2);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LASH_SLOW_TICKS, LASH_SLOW_AMP));
            }
            Vec3 dir = Vec3.directionFromRotation(0F, a.yaw());
            for (int i = 0; i < 3; i++) Moves.fx(m, MobFx.Kind.ROOTS, a.origin().add(dir.scale(LASH_LEN * (0.25 + 0.3 * i))), LASH_HALF + 0.4, COLOR);
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.2F, 1.2F);
        });
        Move stomp = Move.of("stomp").range(0, STOMP_R - 1).cooldown(140).weight(2).timing(22, 4, 20).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR).noAim();
        stomp.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), STOMP_R), self(m).windup(stomp)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (e.onGround()) Moves.hit(m, stomp, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), STOMP_R, COLOR);
                    Moves.fx(m, MobFx.Kind.SPORES, m.position(), STOMP_R * 0.7, LEAF_COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.5F);
                });
        Move roots = Move.of("roots").range(0, ROOTS_RANGE).cooldown(150).weight(2).timing(20, 24, 16).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR);
        roots.onStart((m, t) -> {
            for (Vec3 c : self(m).spots(t, ROOTS_COUNT, ROOTS_SPREAD, ROOTS_RANGE)) self(m).show(Area.circle(c, ROOTS_R), self(m).windup(roots) + ROOTS_DELAY);
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.5F);
        }).active((m, t, k) -> {
            if (k != ROOTS_DELAY - 1) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, roots, e, Moves.atk(m, 1.3F), Vec3.ZERO, 0.8);
                Moves.fx(m, MobFx.Kind.ROOTS, a.origin(), a.a(), ROOT_COLOR);
            }
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.7F);
        });
        Move storm = Move.of("leaf_storm").range(3 * BOSS_GROW, 18 * BOSS_GROW).cooldown(220).weight(2).timing(30, 30, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(LEAF_COLOR);
        storm.onStart((m, t) -> {
            int n = phase2(m) ? STORM_COUNT_2 : STORM_COUNT, i = 0;
            for (Vec3 c : self(m).spots(t, n, STORM_RANGE, 18 * BOSS_GROW)) self(m).show(Area.circle(c, STORM_R), self(m).windup(storm) + STORM_FIRST + STORM_STEP * i++ + 1);
            Moves.sound(m, SoundEvents.AZALEA_LEAVES_BREAK, 1.6F, 0.5F);
        }).active((m, t, k) -> {
            List<Area> as = self(m).areas;
            for (int i = 0; i < as.size(); i++) {
                int land = STORM_FIRST + STORM_STEP * i;
                if (k == land - 5) Moves.fx(m, MobFx.Kind.RAIN, as.get(i).origin(), STORM_R, LEAF_COLOR);
                int pre = Math.min(12, land);
                if (k == land - pre) Moves.fx(m, MobFx.Kind.PETAL_RAIN, as.get(i).origin(), pre, STORM_R, LEAF_COLOR, false);   // 大技の演出: 降り注ぐ花と葉
                if (k == land) {
                    for (LivingEntity e : Moves.foesIn(m, as.get(i))) Moves.hit(m, storm, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1, ModEffects.BLEED, 80);
                    Moves.fx(m, MobFx.Kind.GUST, as.get(i).origin(), STORM_R, LEAF_COLOR);
                }
            }
        });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(260).weight(1).timing(6, 60, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.WOOD_HIT, 1.2F, 0.5F))
                .active((m, t, k) -> {
                    if (k % 20 != 0) return;
                    m.heal(m.getMaxHealth() * GUARD_HEAL);
                    Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 2.5 * BOSS_GROW, 0), 2.0, COLOR);
                });
        Move seeds = Move.of("seeds").range(5 * BOSS_GROW, 16 * BOSS_GROW).cooldown(90).weight(3).timing(14, 10, 12).grade(HitGrade.LIGHT).sign(COLOR);
        seeds.onStart((m, t) -> Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 4 * BOSS_GROW, 0), 1.5, COLOR)).onFire((m, t) -> {
            for (int i = 0; i < SEEDS; i++) {
                MagicBolt b = MagicBolt.shoot(m, HitGrade.LIGHT, 1.1F, (i - 1) * SEED_SPREAD);
                if (b != null) {
                    b.setColor(COLOR);
                    b.setOnHit(e -> Statuses.apply(e, ModEffects.POISON, 60));
                }
            }
            Moves.sound(m, SoundEvents.BAMBOO_SAPLING_BREAK, 1.2F, 0.6F);
        });
        Move uproot = Move.of("uproot").range(3 * BOSS_GROW, UPROOT_LEN).cooldown(180).weight(2).timing(22, 14, 18).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR).noAim()
                .when((m, t) -> phase2(m));
        uproot.onStart((m, t) -> {
            for (int i = -1; i <= 1; i++) self(m).show(Area.line(self(m).feet(), m.getYRot() + i * UPROOT_SPREAD, UPROOT_LEN, UPROOT_HALF), self(m).windup(uproot));
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("u" + e.getId())) Moves.hit(m, uproot, e, Moves.atk(m, 1.4F), Vec3.ZERO, 0.8);
                Vec3 dir = Vec3.directionFromRotation(0F, a.yaw());
                for (int i = 0; i < 3; i++) Moves.fx(m, MobFx.Kind.ROOTS, a.origin().add(dir.scale(a.a() * (0.25 + 0.3 * i))), a.b() + 0.3, ROOT_COLOR);
                Moves.fx(m, MobFx.Kind.ROOT_LINE, a.origin(), a.yaw(), a.a(), ROOT_COLOR, false);   // 大技の演出: 走って突き出る根
            }
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.6F, 0.6F);
        });
        Move topple = Move.of("topple").range(0, TOPPLE_LEN).cooldown(300).weight(2).timing(40, 8, 44).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(ROOT_COLOR).noAim()
                .when((m, t) -> phase2(m));
        topple.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), TOPPLE_LEN, TOPPLE_HALF), self(m).windup(topple)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, topple, e, Moves.atk(m, 2.0F), Vec3.ZERO, 0.6, ModEffects.STUN, 30);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.center(), TOPPLE_LEN / 2, ROOT_COLOR);
                    Moves.fx(m, MobFx.Kind.DUST, a.center(), TOPPLE_LEN / 2, ROOT_COLOR);
                    Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, a.center(), 0F, TOPPLE_LEN / 2, ROOT_COLOR, false);   // 大技の演出: 倒れ込みで地面がめくれる
                    Moves.fx(m, MobFx.Kind.ROOT_LINE, a.origin(), a.yaw(), TOPPLE_LEN, ROOT_COLOR, false);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 0.5F);
                });
        // 花の魔法陣(第二形態): 相手の足元に円を描き、BLOOM_PULSE ごとに脈打って円の中を打つ。脈のたびに赤いエリアを出し直す
        Move bloom = Move.of("bloom").range(0, 16 * BOSS_GROW).cooldown(320).weight(2).timing(30, 60, 16).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> phase2(m));
        bloom.onStart((m, t) -> {
            self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), BLOOM_R), self(m).windup(bloom) + 1);
            Moves.fx(m, MobFx.Kind.MAGIC_CIRCLE, new Vec3(t.getX(), m.getY(), t.getZ()), self(m).windup(bloom) + BLOOM_PULSE * BLOOM_PULSES, BLOOM_R, 0xF0A0D0, false);   // 大技の演出: 花の魔法陣
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.6F);
        }).active((m, t, k) -> {
            if (k % BLOOM_PULSE != 0 || k / BLOOM_PULSE >= BLOOM_PULSES) return;
            Area a = self(m).areas.get(0);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                e.invulnerableTime = 0;
                Moves.hit(m, bloom, e, Moves.atk(m, 0.45F), Vec3.ZERO, 0.05, ModEffects.POISON, 40);
            }
            Moves.fx(m, MobFx.Kind.SPORES, a.origin(), BLOOM_R, 0xF0A0D0);
            if (k / BLOOM_PULSE < BLOOM_PULSES - 1) Telegraphs.show(m, a, BLOOM_PULSE);
        });
        return List.of(smash, lash, stomp, roots, storm, guard, seeds, uproot, topple, bloom, roarMove(LEAF_COLOR));
    }
}
