package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.world.WaterfallLayout;
import com.mmmo.world.WaterfallShape;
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
 * 凍て鯉の登り竜(グラシエの凍った大滝の頂の泉の主。docs/notes/p4-climb.md)。滝の頂まで登りきって竜になりかけた瞬間に、滝ごと凍りついた錦鯉。
 * 前の半分は竜(氷の角・氷の刃のたてがみ・爪の前脚)、後ろの半分はまだ鯉(紅白の鱗・二叉の尾びれ)。
 * 技: 噛みつき(前の細い扇。パリィ可)/ 髭の薙ぎ(前の広い扇。冷える)/ 腰の体当たり(相手の側の横の扇。強く飛ばす)/ 尾の打ち(後ろの扇)/
 *     凍る息(前の直線。通った所はしばらく凍って滑り、冷える)/ 滝登りの跳ね(跳び上がって相手の所へ叩きつける。後は頭が氷に刺さって隙)/
 *     泉への潜り(凍った泉に潜って見えなくなり、相手の下から跳び出す)/ 氷柱の雨(第二形態。相手の周りに氷柱が落ちる)/
 *     たてがみの冷気(第二形態。周りの円。冷える)/ 咆哮。
 * 攻略の答え: 鯉の後ろ半分は柔らかく 1.5 倍、跳ねの後・目を回した時・崩れの間は 2.0 倍。泉の縁から外へ出ない(出たら真ん中へ戻る)。数値は私の判断の初期値。
 */
public class FrostKoi extends AltarBoss {

    public static final String ID = "frost_koi";
    public static final int COLOR = 0x96E6FF;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("leap");
    public static final double BITE_R = 4.4 * BOSS_GROW, BITE_HALF = 25, WHISKER_R = 5.0 * BOSS_GROW, WHISKER_HALF = 70, HIP_R = 5.0 * BOSS_GROW,
            HIP_HALF = 50, TAIL_R = 5.5 * BOSS_GROW, TAIL_HALF = 60, BEAM_LEN = 12 * BOSS_GROW, BEAM_HALF = 0.9 * BOSS_GROW, LEAP_R = 3.5 * BOSS_GROW,
            DIVE_R = 2.6 * BOSS_GROW, HAIL_R = 1.6 * BOSS_GROW, HAIL_SPREAD = 4.0 * BOSS_GROW, HAIL_RANGE = 16 * BOSS_GROW, MANE_R = 5.5 * BOSS_GROW;
    /** 冷える長さ。凍った線が残る長さと、打つ間。氷柱の数と落ちるまで。潜ってから跳び出すまで。 */
    public static final int CHILL_TICKS = 60, FROST_TICKS = 100, FROST_EVERY = 10, HAILS = 5, HAIL_DELAY = 22, SURFACE_AT = 36;
    public static final double EDGE_PUSH = WaterfallShape.ARENA_R - 2.0, EDGE_RETURN = WaterfallShape.ARENA_R + 1.0;

    /** 凍った線: {Area, 消える tick}。 */
    private final List<Object[]> frost = new ArrayList<>();

    /** 跳びの技: 発動から着くまで(tick。発動の長さより短く)と高さ。前は着く前に発動が終わり、誰にも当たらなかった(2026-12-23)。 */
    public static final int LEAP_TICKS = 14;
    public static final double LEAP_UP = 6.0;

    public FrostKoi(EntityType<? extends FrostKoi> type, Level level) {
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
        return phase == 1 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("frost_koi_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.FROST_NOVA, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static FrostKoi self(com.mmmo.mob.MmmoMob m) {
        return (FrostKoi) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
    }

    /** 相手が右(+1)か左(−1)か。 */
    private int sideOf(LivingEntity t) {
        if (t == null) return 1;
        Vec3 f = Moves.facing(this), d = Moves.flat(position(), t.position());
        return f.x * d.z - f.z * d.x > 0 ? 1 : -1;
    }

    /** 潜っている間(状態異常の付け外しで姿が戻るので、毎 tick 消し直す)。 */
    private boolean hidden;

    /** 潜っている(見えず、打たれない)。 */
    private void submerge(boolean on) {
        hidden = on;
        setInvisible(on);
        setInvulnerable(on);
        setNoGravity(false);
    }

    private static void chill(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CHILL_TICKS, 1));
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.2);
                    Moves.sound(m, SoundEvents.EVOKER_FANGS_ATTACK, 1.2F, 0.7F);
                });
        Move whisker = Move.of("whisker").range(0, WHISKER_R).cooldown(60).weight(3).timing(16, 6, 16).grade(HitGrade.LIGHT).sign(COLOR).noAim();
        whisker.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), WHISKER_R, WHISKER_HALF), self(m).windup(whisker)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, whisker, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2)) chill(e);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), WHISKER_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.9F);
                });
        Move hip = Move.of("hip").range(0, HIP_R).cooldown(80).weight(3).timing(18, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        hip.onStart((m, t) -> {
            int side = self(m).sideOf(t);
            self(m).show(Area.fan(self(m).feet(), m.getYRot() + side * 90F, HIP_R, HIP_HALF), self(m).windup(hip));
            Moves.sound(m, SoundEvents.HOGLIN_ANGRY, 1F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, hip, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(1.4), 0.5);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), HIP_R * 0.6, COLOR);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1F, 0.6F);
        });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(3).timing(14, 4, 16).grade(HitGrade.HEAVY).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.4);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.7F);
                });
        Move beam = Move.of("beam").range(3 * BOSS_GROW, BEAM_LEN).cooldown(140).weight(3).timing(24, 20, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        beam.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.line(self(m).feet(), yaw, BEAM_LEN, BEAM_HALF), self(m).windup(beam));
            Moves.fx(m, MobFx.Kind.ICE_GATHER, self(m).ahead(2.5).add(0, 1.5 * BOSS_GROW, 0), 1.4, COLOR);
            Moves.sound(m, SoundEvents.GLASS_HIT, 1.4F, 0.5F);
        }).onFire((m, t) -> {
            self(m).frost.add(new Object[] {self(m).areas.get(0), m.tickCount + FROST_TICKS});
            Moves.sound(m, SoundEvents.PLAYER_HURT_FREEZE, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            if (k % 2 == 0) Moves.fx(m, MobFx.Kind.FROST_BREATH, self(m).ahead(2.0).add(0, 1.0, 0), BEAM_LEN * 0.5, COLOR);
            if (k % 5 != 0) return;
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, beam, e, Moves.atk(m, 0.5F), Moves.facing(m).scale(0.3), 0.1)) chill(e);
        });
        Move leap = Move.of("leap").range(4 * BOSS_GROW, 14 * BOSS_GROW).cooldown(200).weight(2).timing(22, 18, 40).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        leap.onStart((m, t) -> {
            Vec3 to = t == null ? self(m).ahead(6) : t.position();
            self(m).face(self(m).yawTo(t));
            self(m).setMoveVec(to);
            self(m).show(Area.circle(to, LEAP_R), self(m).windup(leap) + LEAP_TICKS + 1);
            Moves.sound(m, SoundEvents.DOLPHIN_JUMP, 2F, 0.5F);
        }).active((m, t, k) -> {
            Moves.arc(m, self(m).moveVec(), LEAP_UP, k, LEAP_TICKS);
            if (k == LEAP_TICKS) {
                m.setDeltaMovement(Vec3.ZERO);
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, leap, e, Moves.atk(m, 1.6F), Moves.flat(m.position(), e.position()).scale(0.9), 0.4);
                Moves.fx(m, MobFx.Kind.ICE_SHATTER, m.position(), LEAP_R, COLOR);
                Moves.sound(m, SoundEvents.GLASS_BREAK, 1.6F, 0.5F);
            }
        });
        Move dive = Move.of("dive").range(0, 16 * BOSS_GROW).cooldown(260).weight(2).timing(20, 46, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        dive.onFire((m, t) -> {
            self(m).submerge(true);
            Moves.fx(m, MobFx.Kind.ICE_SHATTER, m.position(), 2.0, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k == SURFACE_AT - 20) {
                Vec3 at = t == null ? m.position() : t.position();
                self(m).setMoveVec(at);
                self(m).show(Area.circle(at, DIVE_R), 20);
                Moves.fx(m, MobFx.Kind.ICE_GATHER, at, DIVE_R, COLOR);
            }
            if (k == SURFACE_AT) {
                Vec3 at = self(m).moveVec();
                m.teleportTo(at.x, at.y, at.z);
                self(m).submerge(false);
                for (LivingEntity e : Moves.foes(m, at, DIVE_R)) Moves.hit(m, dive, e, Moves.atk(m, 1.5F), Vec3.ZERO, 0.9);
                Moves.fx(m, MobFx.Kind.ICE_ERUPT, at, DIVE_R, COLOR);
                Moves.sound(m, SoundEvents.GLASS_BREAK, 2F, 0.6F);
            }
        }).onEnd((m, t) -> self(m).submerge(false));
        Move hail = Move.of("hail").range(0, HAIL_RANGE).cooldown(220).weight(3).timing(24, 30, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        hail.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, HAILS, HAIL_SPREAD, HAIL_RANGE)) {
                self(m).show(Area.circle(s, HAIL_R), HAIL_DELAY);
                Moves.fx(m, MobFx.Kind.SWORD_RAIN, s, HAIL_DELAY, HAIL_R, 0xC8ECFF, false);   // 大技の演出: 降る氷柱
            }
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k != HAIL_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, hail, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.ICE_ERUPT, a.origin(), HAIL_R, COLOR);
            }
            Moves.sound(m, SoundEvents.GLASS_BREAK, 1.2F, 1.0F);
        });
        Move mane = Move.of("mane").range(0, MANE_R).cooldown(200).weight(3).timing(22, 4, 24).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        mane.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), MANE_R), self(m).windup(mane));
            Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (Moves.hit(m, mane, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2)) chill(e);
            Moves.fx(m, MobFx.Kind.FROST_NOVA, m.position(), MANE_R, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_HURT_FREEZE, 2F, 0.5F);
        });
        return List.of(bite, whisker, hip, tail, beam, leap, dive, hail, mane, roarMove(COLOR));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        tickFrost();
        confine();
        if (hidden && (isDown() || isBroken())) submerge(false);
        else if (hidden && !isInvisible()) setInvisible(true);
    }

    /** 凍った線の上の相手を冷やす。 */
    private void tickFrost() {
        if (frost.isEmpty()) return;
        frost.removeIf(o -> tickCount > (int) o[1]);
        if (tickCount % FROST_EVERY != 0) return;
        for (Object[] o : frost) {
            Area a = (Area) o[0];
            Moves.fx(this, MobFx.Kind.FROST_TRAIL, a.origin(), BEAM_LEN * 0.5, COLOR);
            for (LivingEntity e : Moves.foesIn(this, a)) chill(e);
        }
    }

    /** 凍った線の数(試験用)。 */
    public int frostLines() {
        return frost.size();
    }

    /** 凍った大滝の頂の泉の上なら、縁から外へ出ない。出たら押し戻し、外へ落ちかけたら真ん中へ戻す。戻したら true。 */
    public boolean confine() {
        if (!WaterfallLayout.covers(getBlockX(), getBlockZ())) return false;
        var room = WaterfallLayout.plan().room("boss");
        if (room == null) return false;
        int floor = WaterfallLayout.roomFloor("boss");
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
