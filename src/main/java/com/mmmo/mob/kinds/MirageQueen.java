package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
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
 * 蜃気楼の女王狐(鏡の水盤の主。Lv30。依頼者の決定 2026-11-14)。蜃気楼の狐たちの女王。陽炎の尾と、額の大きな硬貨の鏡、硬貨の冠。
 * 技: 噛みつき(パリィ可)/ 跳びかかり(相手の足元の円。パリィ不可)/ 幻の群れ(蜃気楼の狐 2 匹を呼ぶ。溜めの構え)/
 * 狐火(3 つを順に撃つ。燃える)/ 尾の薙ぎ(体ごと回って周りの円)/ 鏡の光(額の鏡から前の直線。パリィ不可)/
 * 陽炎(相手の足元の円。見えなくなり、遅くなる)/ 消えて背後へ(相手の後ろへ跳んで噛む。パリィ不可)/
 * 鏡の光の放射(第二形態。周りへ 6 本の直線。パリィ不可)/ 鏡の嵐(第二形態。相手の周りに円が順に 6 つ)/ 咆哮。
 * 第二形態(体力 5 割): 鏡の板の尾 6 本が扇に開いて九尾になる(層 phase2)。
 * 弱点: 尾(後ろ)1.2 倍、第二形態は 1.5 倍、鏡の光の後は額の鏡(前)1.5 倍、崩れ・ダウン・跳びかかり・鏡の光の放射の後の隙 2.0 倍。数値は私の判断の初期値。
 */
public class MirageQueen extends AltarBoss {

    public static final String ID = "mirage_queen";
    public static final int COLOR = 0xFFE8AA, MIRROR = 0xCFF0FF, FIRE = 0xFF9A40;
    public static final double PHASE2 = 0.2;
    public static final float BACK_MULT = 1.2F, P2_BACK_MULT = 1.5F, MIRROR_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("lunge", "prism"), MIRROR_OPEN = Set.of("beam");
    public static final double BITE_R = 4.0 * BOSS_GROW, BITE_HALF = 45, POUNCE_R = 3.0 * BOSS_GROW, SWEEP_R = 5.5 * BOSS_GROW;
    public static final double BEAM_LEN = 16 * BOSS_GROW, BEAM_HALF = 1.0 * BOSS_GROW, HAZE_R = 3.5 * BOSS_GROW, BLINK_R = 2.4 * BOSS_GROW;
    public static final double PRISM_LEN = 14 * BOSS_GROW, PRISM_HALF = 0.9 * BOSS_GROW, STORM_R = 1.8 * BOSS_GROW, STORM_SPREAD = 5.0 * BOSS_GROW;
    /** 幻の群れの数・上限・子のレベルの下げ幅。狐火の数と間。消えて背後へ噛むまで(発動から)。放射の本数。嵐の数・間・落ちるまで。 */
    public static final int CALL = 2, CALL_MAX = 3, CALL_LEVEL_DROP = 4, FIRES = 3, FIRE_STEP = 8, BLINK_HIT = 6, RAYS = 6,
            STORM_N = 6, STORM_STEP = 4, STORM_FALL = 10, HAZE_TICKS = 80;

    private final List<Vec3> pending = new ArrayList<>();

    public MirageQueen(EntityType<? extends MirageQueen> type, Level level) {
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
        return 3.0 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 8.0 * BOSS_GROW;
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
        return Mmmo.id("mirage_queen_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.6, 0), 4.0, MIRROR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        String dir = directionOf(source);
        if ("back".equals(dir)) return phase() == 2 ? P2_BACK_MULT : BACK_MULT;
        return "front".equals(dir) && recoveringFrom(MIRROR_OPEN) ? MIRROR_MULT : 1F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation tails = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "tails", 10, state -> phase() == 2 ? state.setAndContinue(tails) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public int foxesNearby() {
        return level().getEntitiesOfClass(MirageFox.class, new AABB(blockPosition()).inflate(24), f -> f.isAlive() && f.summoned() && !f.illusion()).size();
    }

    private void callFoxes(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < CALL; i++) {
            MirageFox f = ModEntityTypes.MIRAGE_FOX.get().create(sl);
            if (f == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 2.5 * BOSS_GROW : -2.5 * BOSS_GROW);
            f.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            f.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            f.setMobLevel(Math.max(1, mobLevel() - CALL_LEVEL_DROP));
            f.setPartySize(partySize());
            f.setSummoned(true);
            if (t != null && t.isAlive()) f.setTarget(t);
            sl.addFreshEntity(f);
            Moves.fx(this, MobFx.Kind.APPEAR, f.position(), 1.2, COLOR);
        }
    }

    private static MirageQueen self(MmmoMob m) {
        return (MirageQueen) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(24).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1);
                    Moves.sound(m, SoundEvents.FOX_BITE, 1.2F, 0.6F);
                });
        Move lunge = Move.of("lunge").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(90).weight(3).timing(12, 6, 12).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        lunge.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), POUNCE_R), self(m).windup(lunge) + 4))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 0.9, 0.5);
                    Moves.sound(m, SoundEvents.FOX_AGGRO, 1.4F, 0.7F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), POUNCE_R, 0xD8BC84);
                });
        Move mirage = Move.of("mirage").range(0, 14 * BOSS_GROW).cooldown(400).weight(2).timing(12, 8, 10).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).foxesNearby() < CALL_MAX);
        mirage.onStart((m, t) -> Moves.sound(m, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.6F, 0.8F))
                .active((m, t, k) -> {
                    if (k == 3) self(m).callFoxes(t);
                });
        Move foxfire = Move.of("foxfire").range(3, 16 * BOSS_GROW).cooldown(90).weight(3).timing(14, 20, 12).grade(HitGrade.LIGHT);
        foxfire.active((m, t, k) -> {
            if (k % FIRE_STEP != 0 || k / FIRE_STEP >= FIRES) return;
            MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 1.0F);
            if (b == null) return;
            b.setColor(FIRE);
            b.setOnHit(e -> e.addEffect(new MobEffectInstance(ModEffects.BURN, 60, 0)));
            Moves.sound(m, SoundEvents.BLAZE_SHOOT, 0.8F, 1.4F);
        });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(12, 5, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SWEEP_R), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, sweep, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.8F);
                });
        Move beam = Move.of("beam").range(3, BEAM_LEN).cooldown(140).weight(3).timing(20, 10, 18).grade(HitGrade.HEAVY).unparryable().sign(MIRROR);
        beam.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), BEAM_LEN, BEAM_HALF), self(m).windup(beam) + 10))
                .active((m, t, k) -> {
                    if (k % 3 != 0 || self(m).areas.isEmpty()) return;
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("b" + e.getId())) Moves.hit(m, beam, e, Moves.atk(m, 1.6F), Vec3.ZERO, 0.2, ModEffects.BURN, 60);
                    Moves.fx(m, MobFx.Kind.SWEEP, a.origin().add(Vec3.directionFromRotation(0, a.yaw()).scale(BEAM_LEN * 0.5)), BEAM_LEN * 0.5, MIRROR);
                    if (k == 0) Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 1.6F, 1.6F);
                });
        Move haze = Move.of("haze").range(0, 14 * BOSS_GROW).cooldown(200).weight(2).timing(16, 6, 14).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        haze.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), HAZE_R), self(m).windup(haze)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (Moves.hit(m, haze, e, Moves.atk(m, 0.4F), Vec3.ZERO, 0)) {
                            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HAZE_TICKS, 0));
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HAZE_TICKS, 1));
                        }
                    Moves.fx(m, MobFx.Kind.GUST, a.origin(), HAZE_R, COLOR);
                    Moves.sound(m, SoundEvents.FIRE_EXTINGUISH, 1.4F, 0.6F);
                });
        Move blink = Move.of("blink").range(2, 12 * BOSS_GROW).cooldown(160).weight(3).timing(10, 10, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        blink.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), BLINK_R), self(m).windup(blink) + BLINK_HIT))
                .onFire((m, t) -> {
                    Vec3 back = Vec3.directionFromRotation(0, t.getYRot()).scale(-2.0 * BOSS_GROW);
                    Vec3 to = new Vec3(t.getX() + back.x, m.getY(), t.getZ() + back.z);
                    Moves.fx(m, MobFx.Kind.GUST, m.position().add(0, 1.0, 0), 2.0, COLOR);
                    m.teleportTo(to.x, to.y, to.z);
                    m.setYRot(Area.yawOf(Moves.flat(to, t.position())));
                    Moves.sound(m, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.6F);
                }).active((m, t, k) -> {
                    if (k != BLINK_HIT) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, blink, e, Moves.atk(m, 1.5F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), BLINK_R, COLOR);
                });
        Move prism = Move.of("prism").range(0, PRISM_LEN).cooldown(300).weight(2).timing(30, 8, 24).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(MIRROR).noAim()
                .when((m, t) -> phase2(m));
        prism.onStart((m, t) -> {
            float base = Area.yawOf(Moves.flat(m.position(), t.position()));
            for (int i = 0; i < RAYS; i++) self(m).show(Area.line(self(m).feet(), base + i * 360F / RAYS, PRISM_LEN, PRISM_HALF), self(m).windup(prism));
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 1.4F);
        }).onFire((m, t) -> {
            for (Area a : self(m).areas)
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("p" + e.getId())) Moves.hit(m, prism, e, Moves.atk(m, 1.9F), Vec3.ZERO, 0.4, ModEffects.BURN, 80);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), PRISM_LEN, MIRROR);
            List<Area> rays = self(m).areas;   // 大技の演出: 虹の色に分かれた光線
            for (int i = 0; i < rays.size(); i++)
                Moves.fx(m, MobFx.Kind.LIGHT_RAY, rays.get(i).origin(), rays.get(i).yaw(), PRISM_LEN, java.awt.Color.HSBtoRGB(i / (float) rays.size(), 0.55F, 1F) & 0xFFFFFF, false);
            Moves.sound(m, SoundEvents.GLASS_BREAK, 2F, 1.2F);
        });
        Move storm = Move.of("storm").range(0, 14 * BOSS_GROW).cooldown(240).weight(2).timing(24, 30, 18).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(MIRROR).noAim()
                .when((m, t) -> phase2(m));
        storm.onStart((m, t) -> {
            MirageQueen q = self(m);
            q.pending.clear();
            q.pending.addAll(q.spots(t, STORM_N, STORM_SPREAD * 0.5, 14 * BOSS_GROW));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.8F);
        }).active((m, t, k) -> {
            MirageQueen q = self(m);
            int i = k / STORM_STEP;
            if (k % STORM_STEP == 0 && i < q.pending.size()) {
                q.show(Area.circle(q.pending.get(i), STORM_R), STORM_FALL);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, q.pending.get(i), STORM_FALL, STORM_R, MIRROR, false);   // 大技の演出: 降る鏡の欠片
            }
            int land = k - STORM_FALL;
            if (land >= 0 && land % STORM_STEP == 0 && land / STORM_STEP < q.areas.size()) {
                Area a = q.areas.get(land / STORM_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, storm, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1, ModEffects.BURN, 40);
                }
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), STORM_R, MIRROR);
                Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 1.4F);
            }
        });
        return List.of(bite, lunge, mirage, foxfire, sweep, beam, haze, blink, prism, storm, roarMove(COLOR));
    }
}
