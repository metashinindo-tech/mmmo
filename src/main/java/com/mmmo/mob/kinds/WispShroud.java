package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.world.BonesLayout;
import com.mmmo.world.BonesShape;
import java.util.ArrayList;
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
 * 骨纏いの鬼火(ノクトの巨獣の骸の頭骨の上の主。docs/notes/p4-climb.md)。巨獣の魂が鬼火になって骸に残り、沼の根と泥と小さな獣の骨を編んで体にした。
 * 肋骨の籠の中で青い魂の火が燃え、根の束の腕の先に骨の爪、頭は角のある獣の頭骨。脚は無く、根の裾で宙に浮く。背の 3 本の根の先に誘いの鬼火。
 * 技: 爪の薙ぎ(前の扇。パリィ可)/ 根の薙ぎ払い(周りの円。根が絡んで遅くなる)/ 掴みかかり(前へ滑る直線)/ 根の棘(相手へ走る長い直線)/
 *     瘴気の息(前の扇。毒。吐いた所はしばらく瘴気が残る)/ 鬼火(相手の周り 4 か所が遅れて弾ける)/ 消えて相手の後ろに現れ爪を振る/
 *     浮き上がって叩きつける(後は骨の鎧が割れて隙)/ 第二形態: 引き寄せて弾ける・骨の雨 / 咆哮。
 * 攻略の答え: 背の灯りの根元は骨が無く 1.5 倍、叩きつけの後・目を回した時・崩れの間は 2.0 倍。頭骨の上の縁から外へ出ない。数値は私の判断の初期値。
 */
public class WispShroud extends AltarBoss {

    public static final String ID = "wisp_shroud";
    public static final int COLOR = 0x78E6FF;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("slam");
    public static final double CLAW_R = 4.2 * BOSS_GROW, CLAW_HALF = 35, SWEEP_R = 4.6 * BOSS_GROW, GRASP_LEN = 8 * BOSS_GROW, GRASP_HALF = 1.0 * BOSS_GROW,
            SPIKE_LEN = 14 * BOSS_GROW, SPIKE_HALF = 1.1 * BOSS_GROW, MIASMA_R = 6 * BOSS_GROW, MIASMA_HALF = 40, WISP_R = 1.5 * BOSS_GROW,
            WISP_SPREAD = 3.5 * BOSS_GROW, WISP_RANGE = 16 * BOSS_GROW, BLINK_R = 4.0 * BOSS_GROW, BLINK_HALF = 50, SLAM_R = 3.6 * BOSS_GROW,
            PULL_R = 7 * BOSS_GROW, PULL_BURST = 3.4 * BOSS_GROW, RAIN_R = 1.5 * BOSS_GROW, RAIN_SPREAD = 5 * BOSS_GROW;
    /** 根が絡む長さ・毒の長さ。瘴気が残る長さと打つ間。鬼火と骨の雨の数と弾けるまで。消えてから現れる・振るまで。 */
    public static final int BIND_TICKS = 50, POISON_TICKS = 80, CLOUD_TICKS = 100, CLOUD_EVERY = 10, WISPS = 4, WISP_DELAY = 24, RAINS = 6,
            APPEAR_AT = 10, STRIKE_AT = 20;
    public static final double EDGE_PUSH = BonesShape.ARENA_R - 2.0, EDGE_RETURN = BonesShape.ARENA_R + 1.0;

    /** 残る瘴気: {Area, 消える tick}。 */
    private final List<Object[]> clouds = new ArrayList<>();

    /** 跳びの技: 発動から着くまで(tick。発動の長さより短く)と高さ。前は着く前に発動が終わり、誰にも当たらなかった(2026-12-23)。 */
    public static final int LEAP_TICKS = 14;
    public static final double LEAP_UP = 6.0;

    public WispShroud(EntityType<? extends WispShroud> type, Level level) {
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
        return HitMaterial.FLESH;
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
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.PURPLE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("wisp_shroud_rage");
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

    private static WispShroud self(com.mmmo.mob.MmmoMob m) {
        return (WispShroud) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** 消えている間(状態異常の付け外しで姿が戻るので、毎 tick 消し直す)。 */
    private boolean hidden;

    /** 消えている(見えず、打たれない)。 */
    private void vanish(boolean on) {
        hidden = on;
        setInvisible(on);
        setInvulnerable(on);
    }

    private static void bind(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BIND_TICKS, 2));
    }

    private static void poison(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 0));
    }

    @Override
    protected List<Move> buildMoves() {
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, claw, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.6F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(3).timing(18, 4, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        sweep.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), SWEEP_R), self(m).windup(sweep));
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.5F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, sweep, e, Moves.atk(m, 0.9F), Moves.flat(m.position(), e.position()).scale(0.9), 0.2)) bind(e);
            Moves.fx(m, MobFx.Kind.ROOTS, m.position(), SWEEP_R, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.6F);
        });
        Move grasp = Move.of("grasp").range(2 * BOSS_GROW, GRASP_LEN).cooldown(90).weight(3).timing(16, 10, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        grasp.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, GRASP_LEN, GRASP_HALF), self(m).windup(grasp));
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, grasp, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(-0.6), 0.1);
            Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.5F, 0.6F);
        }).active((m, t, k) -> {
            if (k < 6) Moves.dash(m, Moves.facing(m), 0.55);
        });
        Move spikes = Move.of("spikes").range(3 * BOSS_GROW, SPIKE_LEN).cooldown(120).weight(3).timing(20, 14, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        spikes.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, SPIKE_LEN, SPIKE_HALF), self(m).windup(spikes));
            Moves.sound(m, SoundEvents.ROOTED_DIRT_PLACE, 2F, 0.4F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) if (Moves.hit(m, spikes, e, Moves.atk(m, 1.4F), Vec3.ZERO, 0.8)) bind(e);
            for (int i = 1; i <= 5; i++) Moves.fx(m, MobFx.Kind.ROOTS, self(m).ahead(SPIKE_LEN * i / 5.5), 1.6, COLOR);
            Moves.fx(m, MobFx.Kind.ROOT_LINE, m.position(), m.getYRot(), SPIKE_LEN, 0xE2DCC8, false);   // 大技の演出: 走って突き出る骨の棘
            Moves.sound(m, SoundEvents.BONE_BLOCK_BREAK, 2F, 0.5F);
        });
        Move miasma = Move.of("miasma").range(0, MIASMA_R).cooldown(140).weight(3).timing(22, 20, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        miasma.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.fan(self(m).feet(), yaw, MIASMA_R, MIASMA_HALF), self(m).windup(miasma));
            Moves.sound(m, SoundEvents.WITCH_AMBIENT, 1.4F, 0.5F);
        }).onFire((m, t) -> {
            self(m).clouds.add(new Object[] {self(m).areas.get(0), m.tickCount + CLOUD_TICKS});
            Moves.sound(m, SoundEvents.BREEZE_INHALE, 1.6F, 0.5F);
        }).active((m, t, k) -> {
            if (k % 2 == 0) Moves.fx(m, MobFx.Kind.SPORES, self(m).ahead(MIASMA_R * 0.5), MIASMA_R * 0.5, 0x6E8A50);
            if (k % 5 != 0) return;
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, miasma, e, Moves.atk(m, 0.45F), Moves.facing(m).scale(0.3), 0.05)) poison(e);
        });
        Move wisps = Move.of("wisps").range(0, WISP_RANGE).cooldown(160).weight(3).timing(20, 30, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        wisps.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, WISPS, WISP_SPREAD, WISP_RANGE)) {
                self(m).show(Area.circle(s, WISP_R), WISP_DELAY);
                Moves.fx(m, MobFx.Kind.GATHER, s.add(0, 1.5, 0), 1.0, COLOR);
            }
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.8F);
        }).active((m, t, k) -> {
            if (k != WISP_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, wisps, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.3);
                Moves.fx(m, MobFx.Kind.BURST, a.origin(), WISP_R, COLOR);
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, a.origin(), 0F, WISP_R, COLOR, false);   // 大技の演出: 鬼火の柱
            }
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.2F, 0.6F);
        });
        Move blink = Move.of("blink").range(2 * BOSS_GROW, 14 * BOSS_GROW).cooldown(180).weight(2).timing(14, 24, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        blink.onFire((m, t) -> {
            self(m).vanish(true);
            Moves.fx(m, MobFx.Kind.APPEAR, m.position(), 2.0, COLOR);
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k == APPEAR_AT) {
                Vec3 at = m.position();
                if (t != null) {
                    Vec3 back = Moves.facing(t).scale(-3.0 * BOSS_GROW);
                    at = t.position().add(back.x, 0, back.z);
                }
                m.teleportTo(at.x, at.y, at.z);
                self(m).vanish(false);
                float yaw = self(m).yawTo(t);
                self(m).face(yaw);
                self(m).show(Area.fan(self(m).feet(), yaw, BLINK_R, BLINK_HALF), STRIKE_AT - APPEAR_AT);
                Moves.fx(m, MobFx.Kind.APPEAR, at, 2.5, COLOR);
            }
            if (k == STRIKE_AT && !self(m).areas.isEmpty()) {
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, blink, e, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.8), 0.3);
                Moves.fx(m, MobFx.Kind.SWEEP, m.position(), BLINK_R, COLOR);
                Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
            }
        }).onEnd((m, t) -> self(m).vanish(false));
        Move slam = Move.of("slam").range(3 * BOSS_GROW, 12 * BOSS_GROW).cooldown(200).weight(2).timing(22, 18, 40).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        slam.onStart((m, t) -> {
            Vec3 to = t == null ? self(m).ahead(5) : t.position();
            self(m).face(self(m).yawTo(t));
            self(m).setMoveVec(to);
            self(m).show(Area.circle(to, SLAM_R), self(m).windup(slam) + LEAP_TICKS + 1);
            Moves.sound(m, SoundEvents.PHANTOM_FLAP, 2F, 0.5F);
        }).active((m, t, k) -> {
            Moves.arc(m, self(m).moveVec(), LEAP_UP, k, LEAP_TICKS);
            if (k == LEAP_TICKS) {
                m.setDeltaMovement(Vec3.ZERO);
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, slam, e, Moves.atk(m, 1.6F), Moves.flat(m.position(), e.position()).scale(0.9), 0.4);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), SLAM_R, COLOR);
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, SLAM_R, COLOR, false);   // 大技の演出: 叩きつけで床がめくれる
                Moves.sound(m, SoundEvents.BONE_BLOCK_BREAK, 2F, 0.4F);
            }
        });
        Move pull = Move.of("pull").range(0, PULL_R).cooldown(220).weight(3).timing(24, 14, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        pull.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), PULL_BURST), self(m).windup(pull) + 14);
            Moves.sound(m, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.4F);
        }).onFire((m, t) -> Moves.fx(m, MobFx.Kind.VORTEX, m.position(), PULL_R, COLOR)).active((m, t, k) -> {
            if (k < 12) {
                for (LivingEntity e : Moves.foes(m, m.position(), PULL_R)) {
                    Vec3 in = Moves.flat(e.position(), m.position()).scale(0.16);
                    e.push(in.x, 0, in.z);
                    e.hurtMarked = true;
                }
                return;
            }
            if (k == 12) {
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, pull, e, Moves.atk(m, 1.4F), Moves.flat(m.position(), e.position()).scale(1.2), 0.5);
                Moves.fx(m, MobFx.Kind.BURST, m.position(), PULL_BURST, COLOR);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.8F);
            }
        });
        Move rain = Move.of("rain").range(0, WISP_RANGE).cooldown(220).weight(3).timing(24, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        rain.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, RAINS, RAIN_SPREAD, WISP_RANGE)) self(m).show(Area.circle(s, RAIN_R), WISP_DELAY);
            Moves.sound(m, SoundEvents.SKELETON_AMBIENT, 2F, 0.4F);
        }).active((m, t, k) -> {
            if (k != WISP_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, rain, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), RAIN_R, 0xE2DCC8);
            }
            Moves.sound(m, SoundEvents.BONE_BLOCK_BREAK, 1.6F, 0.8F);
        });
        return List.of(claw, sweep, grasp, spikes, miasma, wisps, blink, slam, pull, rain, roarMove(COLOR));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        tickClouds();
        confine();
        if (hidden && (isDown() || isBroken())) vanish(false);
        else if (hidden && !isInvisible()) setInvisible(true);
    }

    /** 残る瘴気の中の相手に毒。 */
    private void tickClouds() {
        if (clouds.isEmpty()) return;
        clouds.removeIf(o -> tickCount > (int) o[1]);
        if (tickCount % CLOUD_EVERY != 0) return;
        for (Object[] o : clouds) {
            Area a = (Area) o[0];
            Moves.fx(this, MobFx.Kind.SPORES, a.origin(), MIASMA_R * 0.5, 0x6E8A50);
            for (LivingEntity e : Moves.foesIn(this, a)) poison(e);
        }
    }

    /** 残る瘴気の数(試験用)。 */
    public int clouds() {
        return clouds.size();
    }

    /** 巨獣の骸の頭骨の上なら、縁から外へ出ない。出たら押し戻し、外へ落ちかけたら真ん中へ戻す。戻したら true。 */
    public boolean confine() {
        if (!BonesLayout.covers(getBlockX(), getBlockZ())) return false;
        var room = BonesLayout.plan().room("boss");
        if (room == null) return false;
        int floor = BonesLayout.roomFloor("boss");
        if (getY() < floor - 20) return false;
        double dx = getX() - (room.x() + 0.5), dz = getZ() - (room.z() + 0.5);
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > EDGE_RETURN || getY() < floor - 2) {
            teleportTo(room.x() + 0.5, floor + 1, room.z() + 0.5);
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (d > EDGE_PUSH) {
            setDeltaMovement(getDeltaMovement().add(-dx / d * 0.15, 0, -dz / d * 0.15));
            hasImpulse = true;
        }
        return false;
    }
}
