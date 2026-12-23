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
 * 盗賊の首領(盗賊の砦の主。Lv26。依頼者の決定 2026-11-14: 案 A)。二振りの曲刀と、胸に埋めた遺跡の器の大きな欠片の力を使う人型。
 * 技: 二刀の連撃(前の扇を 3 回。パリィ可)/ 回転斬り(体の周りの円。攻めの構え)/ 投げ刀(3 本を扇に。当たると出血)/
 * 砂の煙幕(体の周りの円。当たると見えなくなる)/ 背後へ消える(相手の足元に円 → 相手の後ろへ跳んで振り下ろす。パリィ不可)/
 * 手下を呼ぶ(盗賊 2 人。溜めの構え)/ 突き(前の直線を走る。パリィ不可)/ 受け流しの構え(守り)/
 * 器の腕の叩きつけ(第二形態。前の円。燃える。パリィ不可)/ 欠片の嵐(第二形態。周りに円が順に 6 つ。出血)/ 咆哮。
 * 第二形態(体力 5 割): 胸の欠片が暴れ、左腕が金の器の殻に覆われる(層 phase2)。
 * 弱点: 背 1.2 倍、第二形態は胸の欠片(前)1.3 倍・背 1.4 倍、崩れ・ダウン・回転斬りと突きと叩きつけの後の隙 2.0 倍。数値は私の判断の初期値。
 */
public class BanditLord extends AltarBoss {

    public static final String ID = "bandit_lord";
    public static final int COLOR = 0xFFC860, BLADE = 0xE0E0E8, SAND = 0xD8BC84;
    public static final double PHASE2 = 0.15;
    /** 体の大きさ(模型の 1.2 倍 × ボスの 1.5 倍)。 */
    public static final double S = 1.2 * BOSS_GROW;
    public static final float BACK_MULT = 1.2F, P2_FRONT_MULT = 1.3F, P2_BACK_MULT = 1.4F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("spin", "lunge", "slam");
    public static final double COMBO_R = 2.2 * S, COMBO_HALF = 70, SPIN_R = 2.4 * S, SMOKE_R = 2.6 * S, VANISH_R = 1.3 * S, LUNGE_LEN = 7 * S, LUNGE_HALF = 0.7 * S;
    public static final double LUNGE_SPEED = 0.75, SLAM_AHEAD = 1.4 * S, SLAM_R = 1.4 * S, SHARD_R = 1.1 * S, SHARD_SPREAD = 3.0 * S;
    /** 連撃の打つ tick(発動から)。投げ刀の数と開き(ラジアン)。煙幕の目潰し(tick)。背後へ消えて振り下ろすまで(発動から tick)。 */
    public static final int[] COMBO_HITS = {0, 10, 20};
    public static final int KNIVES = 3, BLIND_TICKS = 60, VANISH_HIT = 6, SHARDS = 6, SHARD_STEP = 4, SHARD_FALL = 10;
    public static final float KNIFE_SPREAD = 0.22F;
    /** 呼ぶ数・呼べる上限(近くの呼ばれた盗賊)・子のレベルの下げ幅。 */
    public static final int CALL = 2, CALL_MAX = 3, CALL_LEVEL_DROP = 3;

    private final List<Vec3> pending = new ArrayList<>();

    public BanditLord(EntityType<? extends BanditLord> type, Level level) {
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
        return 1.2 * S;
    }

    @Override
    public double preferredMax() {
        return 2.4 * S;
    }

    @Override
    public double fxScale() {
        return S;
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
        return Mmmo.id("bandit_lord_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.6 * S, 0), 1.2 * S, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        boolean back = "back".equals(directionOf(source));
        if (phase() == 2) return back ? P2_BACK_MULT : P2_FRONT_MULT;
        return back ? BACK_MULT : 1F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation armored = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "armored", 10, state -> phase() == 2 ? state.setAndContinue(armored) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    public int banditsNearby() {
        return level().getEntitiesOfClass(Bandit.class, new AABB(blockPosition()).inflate(24), b -> b.isAlive() && b.summoned()).size();
    }

    private void callBandits(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < CALL; i++) {
            Bandit b = ModEntityTypes.BANDIT.get().create(sl);
            if (b == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 1.4 * S : -1.4 * S).add(Moves.facing(this).scale(-1.0 * S));
            b.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            b.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            b.setMobLevel(Math.max(1, mobLevel() - CALL_LEVEL_DROP));
            b.setPartySize(partySize());
            b.setSummoned(true);
            if (t != null && t.isAlive()) b.setTarget(t);
            sl.addFreshEntity(b);
            Moves.fx(this, MobFx.Kind.DUST, b.position(), 1.0, SAND);
        }
    }

    private static BanditLord self(MmmoMob m) {
        return (BanditLord) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move combo = Move.of("combo").range(0, COMBO_R).cooldown(40).weight(4).timing(10, 30, 16).grade(HitGrade.LIGHT);
        combo.active((m, t, k) -> {
            for (int h : COMBO_HITS) {
                if (k != h) continue;
                for (LivingEntity e : Moves.foesIn(m, Area.fan(self(m).feet(), m.getYRot(), COMBO_R, COMBO_HALF))) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, combo, e, Moves.atk(m, h == 20 ? 1.1F : 0.7F), Moves.facing(m).scale(0.3), 0.05);
                }
                Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.0, 0), COMBO_R, BLADE);
                Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 1.2F);
            }
        });
        Move spin = Move.of("spin").range(0, SPIN_R).cooldown(90).weight(3).timing(16, 10, 18).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        spin.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SPIN_R), self(m).windup(spin)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, spin, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 1.0, 0), SPIN_R, BLADE);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.7F);
                });
        Move knives = Move.of("knives").range(3, 14 * S).cooldown(80).weight(3).timing(12, 4, 14).grade(HitGrade.LIGHT);
        knives.onFire((m, t) -> {
            for (int i = 0; i < KNIVES; i++) {
                MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.7F);
                if (b == null) continue;
                b.setColor(BLADE);
                b.setDeltaMovement(b.getDeltaMovement().yRot((i - 1) * KNIFE_SPREAD));
                b.setOnHit(e -> e.addEffect(new MobEffectInstance(ModEffects.BLEED, 80, 0)));
            }
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1F, 1.4F);
        });
        Move smoke = Move.of("smoke").range(0, SMOKE_R).cooldown(200).weight(2).timing(14, 6, 12).grade(HitGrade.LIGHT).unparryable().sign(SAND).noAim();
        smoke.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SMOKE_R), self(m).windup(smoke)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, smoke, e, Moves.atk(m, 0.3F), Vec3.ZERO, 0)) e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
                    Moves.fx(m, MobFx.Kind.DUST, m.position().add(0, 0.8, 0), SMOKE_R, SAND);
                    Moves.sound(m, SoundEvents.SAND_BREAK, 1.6F, 0.6F);
                });
        Move vanish = Move.of("vanish").range(2, 10 * S).cooldown(160).weight(3).timing(10, 16, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        vanish.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), VANISH_R), self(m).windup(vanish) + VANISH_HIT))
                .onFire((m, t) -> {
                    // 相手の後ろへ跳ぶ(相手の向きの反対側)
                    Vec3 back = Vec3.directionFromRotation(0, t.getYRot()).scale(-1.6 * S);
                    Vec3 to = new Vec3(t.getX() + back.x, m.getY(), t.getZ() + back.z);
                    Moves.fx(m, MobFx.Kind.DUST, m.position().add(0, 0.8, 0), 1.2 * S, SAND);
                    m.teleportTo(to.x, to.y, to.z);
                    m.setYRot(Area.yawOf(Moves.flat(to, t.position())));
                    Moves.sound(m, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.4F);
                }).active((m, t, k) -> {
                    if (k != VANISH_HIT) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, vanish, e, Moves.atk(m, 1.5F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), VANISH_R, BLADE);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.8F);
                });
        Move call = Move.of("call").range(0, 14 * S).cooldown(400).weight(2).timing(12, 20, 8).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).banditsNearby() < CALL_MAX);
        call.onStart((m, t) -> Moves.sound(m, SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.2F))
                .active((m, t, k) -> {
                    if (k == 8) self(m).callBandits(t);
                });
        Move lunge = Move.of("lunge").range(3 * S, LUNGE_LEN).run(LUNGE_SPEED, 0, 0.8 * S, LUNGE_HALF + 0.4).cooldown(120).weight(3).timing(14, 10, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lunge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), lunge.runLen(m), LUNGE_HALF), self(m).windup(lunge)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    if (k * LUNGE_SPEED > LUNGE_LEN) {
                        m.setMoveVec(Vec3.ZERO);
                        return;
                    }
                    Moves.dash(m, m.moveVec(), LUNGE_SPEED);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(0.8 * S)), LUNGE_HALF + 0.4))
                        if (m.markOnce("l" + e.getId())) Moves.hit(m, lunge, e, Moves.atk(m, 1.4F), m.moveVec().scale(0.8), 0.2);
                    if (m.horizontalCollision && k > 2) m.setMoveVec(Vec3.ZERO);
                });
        Move parry = Move.of("parry").range(0, 6 * S).cooldown(180).weight(2).timing(4, 40, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.95F);
        parry.onStart((m, t) -> Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1F, 0.8F));
        Move slam = Move.of("slam").range(0, SLAM_AHEAD + SLAM_R).cooldown(120).weight(3).timing(20, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        slam.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(SLAM_AHEAD), SLAM_R), self(m).windup(slam)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, slam, e, Moves.atk(m, 1.7F), Moves.flat(a.origin(), e.position()).scale(0.8), 0.4, ModEffects.BURN, 60);
                    Moves.fx(m, MobFx.Kind.BURST, a.origin(), SLAM_R, COLOR);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 1F, 0.6F);
                });
        Move shards = Move.of("shards").range(0, 10 * S).cooldown(220).weight(2).timing(22, 24, 16).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        shards.onStart((m, t) -> {
            BanditLord q = self(m);
            q.pending.clear();
            q.pending.addAll(q.spots(t, SHARDS, SHARD_SPREAD * 0.5, 10 * S));
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            BanditLord q = self(m);
            int i = k / SHARD_STEP;
            if (k % SHARD_STEP == 0 && i < q.pending.size()) {
                q.show(Area.circle(q.pending.get(i), SHARD_R), SHARD_FALL);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, q.pending.get(i), SHARD_FALL, SHARD_R, 0xD8DCE8, false);   // 大技の演出: 降って突き刺さる刃
            }
            int land = k - SHARD_FALL;
            if (land >= 0 && land % SHARD_STEP == 0 && land / SHARD_STEP < q.areas.size()) {
                Area a = q.areas.get(land / SHARD_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, shards, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1, ModEffects.BLEED, 80);
                }
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SHARD_R, COLOR);
                Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2F, 1.2F);
            }
        });
        return List.of(combo, spin, knives, smoke, vanish, call, lunge, parry, slam, shards, roarMove(COLOR));
    }
}
