package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.world.Architecture;
import com.mmmo.world.ColossusLayout;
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
 * 緑青浴びの大髭鷲(カルムの倒れかけた巨像の冠の主。docs/notes/p4-climb.md)。巨像の冠に何百年も巣くい、像の緑青で砂浴びを続けてきたヒゲワシ。
 * 浴び続けた青銅が風切羽と尾羽に食い込んで刃の板になり、頭には像の冠の欠片を組んだ羽冠。骨を落として割る代わりに、像から剥がした青銅の塊を落とす。
 * 技: 啄み(前の細い扇。パリィ可)/ 爪の蹴り(跳んで前の扇。出血)/ 翼打ち(左右の扇。外へ強く飛ばす)/ 刃の羽(前へ 3 本の線。落ちた羽は
 *     しばらく床に残り、踏むと切れる)/ 突風(周りの円。外へ押す)/ 塊落とし(舞い上がり、相手の周りの 3 か所へ青銅の塊を落として降りる)/
 *     急降下(舞い上がって狙い、相手へ落ちる。着いた後は嘴が刺さって隙)/ 緑青浴び(第二形態。周りに緑青の砂煙が残り、毒)/
 *     尾の回転(後ろの相手へ。尾を軸に回って爪で薙ぐ)/ 咆哮。
 * 攻略の答え: 急降下と塊落としで降りた後・目を回した時・崩れの間は 2.0 倍。高い冠の上なので、外へ飛ばす技(翼打ち・突風)の時は縁から離れる
 * (落ちても冠の上へ戻される: ColossusClimb)。冠の縁から外へ出ない(出たら冠の真ん中へ戻る)。数値は私の判断の初期値。
 */
public class BronzeVulture extends AltarBoss {

    public static final String ID = "bronze_vulture";
    public static final int COLOR = 0x54A082;
    public static final double PHASE2 = 0.15;
    public static final float EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("dive", "drop");
    public static final double PECK_R = 4.5 * BOSS_GROW, PECK_HALF = 25, RAKE_R = 4.0 * BOSS_GROW, RAKE_HALF = 60, WING_R = 5.0 * BOSS_GROW, WING_HALF = 55,
            BLADE_LEN = 9 * BOSS_GROW, BLADE_HALF = 0.7 * BOSS_GROW, BLADE_SPREAD = 22, GUST_R = 5.5 * BOSS_GROW, DROP_R = 1.8 * BOSS_GROW,
            DROP_SPREAD = 3.5 * BOSS_GROW, DROP_RANGE = 14 * BOSS_GROW, DIVE_LAND = 3.0 * BOSS_GROW, BATH_R = 4.5 * BOSS_GROW,
            SPIN_R = 4.5 * BOSS_GROW;
    /** 舞い上がる速さ(1 tick)、急降下の速さ。落とす塊の数と落ちるまで。刃の羽と砂煙が床に残る長さと、打つ間(tick)。出血の長さ。 */
    public static final double RISE = 0.28;
    /** 急降下: 舞い上がって相手の所へ着くまで(tick。発動の長さより短く)と、地から始める時の高さ。 */
    public static final int DIVE_TICKS = 13;
    public static final double DIVE_UP = 7.0;
    private double diveUp;
    public static final int CHUNKS = 3, CHUNK_DELAY = 20, MARK_TICKS = 80, MARK_EVERY = 10, BLEED_TICKS = 60, POISON_TICKS = 60;
    /** 冠の縁: 真ん中からこれより外へ出たら押し戻し、さらに外か下なら真ん中へ戻す。 */
    public static final double EDGE_PUSH = Architecture.ARENA_R - 2.0, EDGE_RETURN = Architecture.ARENA_R + 1.0;

    /** 床に残った刃の羽と砂煙: {Area, 消える tick, 毒か}。 */
    private final List<Object[]> marks = new ArrayList<>();

    public BronzeVulture(EntityType<? extends BronzeVulture> type, Level level) {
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
        return 7.0;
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
        return Mmmo.id("bronze_vulture_rage");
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
        return exposed() ? EXPOSED_MULT : 1F;
    }

    private static BronzeVulture self(com.mmmo.mob.MmmoMob m) {
        return (BronzeVulture) m;
    }

    private float yawTo(LivingEntity t) {
        return t == null ? getYRot() : Area.yawOf(Moves.flat(position(), t.position()));
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
    }

    /** 舞い上がる・降りる。 */
    private void airborne(boolean on) {
        setNoGravity(on);
        if (!on) fallDistance = 0;
    }

    @Override
    protected List<Move> buildMoves() {
        Move peck = Move.of("peck").range(0, PECK_R).cooldown(30).weight(4).timing(10, 4, 12).grade(HitGrade.HEAVY).noAim();
        peck.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), PECK_R, PECK_HALF), self(m).windup(peck)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, peck, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.4), 0.2);
                    Moves.sound(m, SoundEvents.PARROT_HURT, 1.4F, 0.5F);
                });
        Move rake = Move.of("rake").range(0, RAKE_R + 3).cooldown(60).weight(3).timing(16, 8, 16).grade(HitGrade.HEAVY).sign(COLOR).noAim();
        rake.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            self(m).show(Area.fan(self(m).ahead(2.0), yaw, RAKE_R, RAKE_HALF), self(m).windup(rake));
            Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            Moves.leapAt(m, self(m).ahead(3.0), 0.25, 0.35);
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, rake, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.6), 0.3, ModEffects.BLEED, BLEED_TICKS);
            Moves.fx(m, MobFx.Kind.SWEEP, self(m).ahead(2.0), RAKE_R, COLOR);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.6F);
        });
        Move wing = Move.of("wing").range(0, WING_R).cooldown(90).weight(3).timing(18, 4, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        wing.onStart((m, t) -> {
            int w = self(m).windup(wing);
            self(m).show(Area.fan(self(m).feet(), m.getYRot() + 90F, WING_R, WING_HALF), w);
            self(m).show(Area.fan(self(m).feet(), m.getYRot() - 90F, WING_R, WING_HALF), w);
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1F, 0.8F);
        }).onFire((m, t) -> {
            for (Area a : self(m).areas)
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, wing, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(1.3), 0.4);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position(), WING_R, COLOR);
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 0.6F);
        });
        Move blades = Move.of("blades").range(3 * BOSS_GROW, BLADE_LEN).cooldown(120).weight(3).timing(20, 6, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        blades.onStart((m, t) -> {
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            int w = self(m).windup(blades);
            for (int i = -1; i <= 1; i++) self(m).show(Area.line(self(m).feet(), yaw + (float) (i * BLADE_SPREAD), BLADE_LEN, BLADE_HALF), w);
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 2.5 * BOSS_GROW, 0), 1.6, COLOR);
            Moves.sound(m, SoundEvents.TRIDENT_RETURN, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, blades, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1, ModEffects.BLEED, BLEED_TICKS);
                self(m).marks.add(new Object[] {a, m.tickCount + MARK_TICKS, false});
                Moves.fx(m, MobFx.Kind.WIND_BLADE, a.origin(), a.yaw(), BLADE_LEN, COLOR, false);   // 大技の演出: 走る刃の羽の風
            }
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.4F, 0.7F);
        });
        Move gust = Move.of("gust").range(0, GUST_R).cooldown(160).weight(2).timing(24, 4, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        gust.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), GUST_R), self(m).windup(gust));
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1.2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, gust, e, Moves.atk(m, 0.5F), Moves.flat(m.position(), e.position()).scale(1.6), 0.5);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), GUST_R, COLOR);
            Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.4F, 0.6F);
        });
        Move drop = Move.of("drop").range(0, DROP_RANGE).cooldown(220).weight(2).timing(20, 40, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        drop.onStart((m, t) -> {
            self(m).airborne(true);
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k < 8) m.setDeltaMovement(0, RISE, 0);
            else m.setDeltaMovement(0, 0, 0);
            if (k == 8 && t != null) {
                double floor = Math.min(m.getY() - 8 * RISE, t.getY());   // 浮いた高さでなく床に落とす(2026-12-23。前は当たりの高さから床の人が外れた)
                for (Vec3 at : self(m).spots(t, CHUNKS, DROP_SPREAD, DROP_RANGE)) {
                    Vec3 s = new Vec3(at.x, floor, at.z);
                    self(m).show(Area.circle(s, DROP_R), CHUNK_DELAY);
                    Moves.fx(m, MobFx.Kind.ROCKFALL, s, CHUNK_DELAY + 1, DROP_R, COLOR, false);   // 大技の演出: 落ちてくる青銅の塊と影
                }
                Moves.sound(m, SoundEvents.ANVIL_PLACE, 0.8F, 0.6F);
            }
            if (k == 8 + CHUNK_DELAY) {
                for (Area a : self(m).areas) {
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, drop, e, Moves.atk(m, 1.5F), Vec3.ZERO, 0.4);
                    Moves.fx(m, MobFx.Kind.BURST, a.origin(), DROP_R, COLOR);
                }
                Moves.sound(m, SoundEvents.ANVIL_LAND, 1.2F, 0.5F);
            }
            if (k >= 32) self(m).airborne(false);
        }).onEnd((m, t) -> self(m).airborne(false));
        Move dive = Move.of("dive").range(4 * BOSS_GROW, 16 * BOSS_GROW).cooldown(200).weight(2).timing(26, 16, 40).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        dive.onStart((m, t) -> {
            self(m).airborne(true);
            float yaw = self(m).yawTo(t);
            self(m).face(yaw);
            Vec3 to = t == null ? self(m).ahead(6) : t.position();
            self(m).setMoveVec(to);
            self(m).show(Area.circle(to, DIVE_LAND), self(m).windup(dive) + DIVE_TICKS + 1);
            Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.6F, 0.6F);
        }).active((m, t, k) -> {
            // 地に居ても舞い上がってから落ち、着く時刻が決まっている(2026-12-23。前は地に居るとその場で着地の判定が出た)
            Vec3 to = self(m).moveVec();
            if (k == 0) self(m).diveUp = m.getY() - to.y < 3 ? DIVE_UP : 0.5;
            Moves.arc(m, to, self(m).diveUp, k, DIVE_TICKS);
            if (k == DIVE_TICKS) {
                m.setDeltaMovement(Vec3.ZERO);
                self(m).airborne(false);
                for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                    Moves.hit(m, dive, e, Moves.atk(m, 1.6F), Moves.flat(m.position(), e.position()).scale(0.8), 0.3);
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), DIVE_LAND, COLOR);
                Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, DIVE_LAND, COLOR, false);   // 大技の演出: 急降下で床がめくれる
                Moves.sound(m, SoundEvents.ANVIL_LAND, 1.4F, 0.6F);
            }
        }).onEnd((m, t) -> self(m).airborne(false));
        Move bath = Move.of("bath").range(0, BATH_R).cooldown(260).weight(3).timing(20, 40, 20).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        bath.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), BATH_R), self(m).windup(bath));
            Moves.sound(m, SoundEvents.SAND_BREAK, 1.6F, 0.6F);
        }).onFire((m, t) -> {
            self(m).marks.add(new Object[] {Area.circle(self(m).feet(), BATH_R), m.tickCount + MARK_TICKS + 40, true});
            Moves.fx(m, MobFx.Kind.DUST, m.position(), BATH_R, COLOR);
        }).active((m, t, k) -> {
            if (k % 6 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), BATH_R * 0.8, COLOR);
        });
        Move spin = Move.of("spin").range(0, SPIN_R).cooldown(70).weight(3).timing(14, 10, 18).grade(HitGrade.HEAVY).sign(COLOR).noAim()
                .when((m, t) -> t != null && Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.3);
        spin.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SPIN_R), self(m).windup(spin)))
                .active((m, t, k) -> {
                    if (k != 4) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, spin, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3, ModEffects.BLEED, BLEED_TICKS);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SPIN_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.5F);
                });
        return List.of(peck, rake, wing, blades, gust, drop, dive, bath, spin, roarMove(COLOR));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        tickMarks();
        confine();
        // 技が切れたのに浮いたまま(崩れ・怯みで途切れた)なら降ろす
        if (isNoGravity() && (isDown() || isBroken())) airborne(false);
    }

    /** 床に残った刃の羽と砂煙: MARK_EVERY ごとに、中の相手を切る(出血)・毒にする。 */
    private void tickMarks() {
        if (marks.isEmpty()) return;
        marks.removeIf(o -> tickCount > (int) o[1]);
        if (tickCount % MARK_EVERY != 0) return;
        for (Object[] o : marks) {
            Area a = (Area) o[0];
            boolean poison = (boolean) o[2];
            Moves.fx(this, poison ? MobFx.Kind.DUST : MobFx.Kind.SIGN, a.origin(), poison ? BATH_R * 0.6 : 0.8, COLOR);
            for (LivingEntity e : Moves.foesIn(this, a)) {
                if (poison) com.mmmo.mob.status.Statuses.keepPoison(e, POISON_TICKS);
                else e.addEffect(new MobEffectInstance(ModEffects.BLEED, BLEED_TICKS, 0));
            }
        }
    }

    /** 床に残っている物の数(試験用)。 */
    public int marks() {
        return marks.size();
    }

    /** 巨像の冠の上なら、縁から外へ出ない。出たら押し戻し、外へ落ちかけたら真ん中へ戻す。戻したら true。 */
    public boolean confine() {
        if (!ColossusLayout.covers(getBlockX(), getBlockZ())) return false;
        var room = ColossusLayout.plan().room("boss");
        if (room == null) return false;
        int floor = ColossusLayout.roomFloor("boss");
        if (getY() < floor - 20) return false;
        double dx = getX() - (room.x() + 0.5), dz = getZ() - (room.z() + 0.5);
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > EDGE_RETURN || getY() < floor - 2) {
            airborne(false);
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
