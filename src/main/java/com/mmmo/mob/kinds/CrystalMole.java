package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 晶掘りの大土竜(リーフェのダンジョンの中ボス。依頼者の指示 2026-11-27「ダンジョンの中ボスを考えて」→「その地域に一体で」。
 * 古の風穴とゴブリンの地下砦の、主の間の前の部屋の最後の波)。風穴の結晶を掘って食べ続けた大きなモグラ。背の毛を食い破って結晶の尾根が突き出し、
 * 前足の鋤の爪は結晶、鼻の星の触手は結晶の光の筋。
 * 技: 鼻の突き(前の小さな扇。パリィ可)/ 鋤の掻き(前の扇を 2 回。パリィ可)/ 土の掻き飛ばし(前の長い扇。当たると遅くなる)/ 突進(直線。壁でダウン)/
 *     結晶の逆立て(守りの構え。触れると刺さる)/ 潜り(地中を相手へ掘り進み、止まった所の円から突き上げる。出た後は穴にはまって隙)/
 *     結晶の共鳴(周りの円。溜めの長い大技。跳ぶか離れる)/ 結晶の群れ(第二形態。前と左右と後ろへ、結晶の列が順に突き出る)/ 咆哮。
 * 攻略の答え: 鼻(前から)は 1.3 倍。潜りの後・突進でダウンした時・崩れの時は 2.0 倍。潜っている間は当たらない。数値は私の判断の初期値。
 */
public class CrystalMole extends AltarBoss {

    public static final String ID = "crystal_mole";
    public static final int COLOR = 0xA8E8FF;
    public static final double PHASE2 = 0.15;
    public static final float NOSE_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("burrow", "charge");
    public static final double GORE_R = 3.2 * BOSS_GROW, GORE_HALF = 35, CLAW_R = 4.0 * BOSS_GROW, CLAW_HALF = 70, SPRAY_R = 8.0 * BOSS_GROW, SPRAY_HALF = 30;
    public static final double CHARGE_SPEED = 0.55, CHARGE_LEN = CHARGE_SPEED * 22, CHARGE_HALF = 1.4 * BOSS_GROW;
    public static final double HUM_R = 6.0 * BOSS_GROW, ERUPT_R = 3.0 * BOSS_GROW, SPIKE_R = 1.8 * BOSS_GROW, SPIKE_STEP = 2.6 * BOSS_GROW;
    /** 潜り: 地中を進む tick・進む速さ、突き上げの円を見せる長さ(tick)。結晶の群れ: 列の数・1 列の円の数・円の間隔(tick)。掻き: 2 回目の tick。 */
    public static final int BURROW_TRACK = 30, ERUPT_WARN = 20, SPIKE_LINES = 4, SPIKES = 4, SPIKE_EVERY = 4, CLAW_SECOND = 8, SLOW_TICKS = 60;
    public static final double BURROW_SPEED = 0.32;

    /** 潜っている間(当たらない)。潜りの技の外では必ず外す(入る経路と解く経路の対)。 */
    private boolean underground;

    public CrystalMole(EntityType<? extends CrystalMole> type, Level level) {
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
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 6.0;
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
        return Mmmo.id("crystal_mole_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position(), 6.0, COLOR);
    }

    public boolean underground() {
        return underground;
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return "front".equals(directionOf(source)) ? NOSE_MULT : 1F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (underground && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean isPickable() {
        return !underground && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !underground && super.isPushable();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (underground && !"burrow".equals(actionName())) underground = false;
    }

    private static CrystalMole self(com.mmmo.mob.MmmoMob m) {
        return (CrystalMole) m;
    }

    /** 結晶の群れの n 列目の i 番目の円の中心(列は前・右・後ろ・左)。 */
    public static Vec3 spikeSpot(Vec3 from, float yaw, int line, int i) {
        return from.add(Vec3.directionFromRotation(0F, yaw + line * 90F).scale(SPIKE_STEP * (i + 1)));
    }

    private void aimCharge(Move move, LivingEntity t, int ticks) {
        float yaw = Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, move.runLen(this), CHARGE_HALF), ticks);
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(30).weight(4).timing(10, 4, 12).grade(HitGrade.LIGHT).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.5), 0.3);
                    Moves.sound(m, SoundEvents.FOX_BITE, 1F, 0.5F);
                });
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(50).weight(4).timing(12, 14, 14).grade(HitGrade.HEAVY).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw) + CLAW_SECOND))
                .active((m, t, k) -> {
                    if (k != 0 && k != CLAW_SECOND) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, claw, e, Moves.atk(m, 0.8F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, k == 0 ? 0.6F : 0.8F);
                });
        Move spray = Move.of("spray").range(3, SPRAY_R).cooldown(90).weight(3).timing(16, 6, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        spray.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SPRAY_R, SPRAY_HALF), self(m).windup(spray)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, spray, e, Moves.atk(m, 0.7F), Moves.facing(m).scale(0.4), 0.1)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1));
                    for (int i = 1; i <= 3; i++) Moves.fx(m, MobFx.Kind.DUST, m.position().add(Moves.facing(m).scale(SPRAY_R * i / 3.0)), 1.6, 0x6A5A48);
                    Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.6F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.2 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(140).weight(2).timing(18, 22, 28).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimCharge(charge, t, self(m).windup(charge));
            Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.6F, 1.4F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> self(m).dashStep(charge, k));
        Move bristle = Move.of("bristle").range(0, 6 * BOSS_GROW).cooldown(240).weight(1).timing(6, 50, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 1F, 0.5F))
                .active((m, t, k) -> {
                    if (Moves.touch(m, t, 1.0) && m.markOnce("spike")) Moves.hit(m, bristle, t, Moves.atk(m, 0.7F), Moves.flat(m.position(), t.position()).scale(0.6), 0.2);
                });
        Move burrow = Move.of("burrow").range(4, 18 * BOSS_GROW).cooldown(220).weight(3).timing(20, 50, 30).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        burrow.onStart((m, t) -> {
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.2F, 0.5F);
            Moves.fx(m, MobFx.Kind.DUST, m.position(), 2.0, 0x6A5A48);
        }).onFire((m, t) -> {
            self(m).underground = true;
            Moves.fx(m, MobFx.Kind.DUST, m.position(), 3.0, 0x6A5A48);
            Moves.sound(m, SoundEvents.GRAVEL_BREAK, 1.4F, 0.5F);
        }).active((m, t, k) -> self(m).burrowStep(burrow, t, k));
        Move hum = Move.of("hum").range(0, HUM_R).cooldown(200).weight(2).timing(28, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        hum.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), HUM_R), self(m).windup(hum));
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 1.5, 0), 3.0, COLOR);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                if (e.onGround()) Moves.hit(m, hum, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.8), 0.4, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1.0, 0), HUM_R, COLOR);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), HUM_R, COLOR);
            Moves.fx(m, MobFx.Kind.RADIANT_BURST, m.position(), 0F, HUM_R, COLOR, false);   // 大技の演出: 背の結晶の共鳴の閃光
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 1.6F, 0.5F);
        });
        Move spikes = Move.of("spikes").range(0, SPIKE_STEP * SPIKES).cooldown(160).weight(3).timing(24, 20, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        spikes.onStart((m, t) -> {
            float yaw = m.getYRot() + 45F;
            for (int i = 0; i < SPIKES; i++)
                for (int line = 0; line < SPIKE_LINES; line++) self(m).show(Area.circle(spikeSpot(self(m).feet(), yaw, line, i), SPIKE_R), self(m).windup(spikes) + i * SPIKE_EVERY);
        }).active((m, t, k) -> {
            if (k % SPIKE_EVERY != 0 || k / SPIKE_EVERY >= SPIKES) return;
            int i = k / SPIKE_EVERY;
            for (int line = 0; line < SPIKE_LINES; line++) {
                Area a = self(m).areas.get(i * SPIKE_LINES + line);
                Moves.quake(m, spikes, a.origin(), SPIKE_R, Moves.atk(m, 1.1F), 0.2, 0.7, null, 0);
                Moves.fx(m, MobFx.Kind.ICE_ERUPT, a.origin(), SPIKE_R, COLOR);
            }
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2F, 0.7F + 0.1F * i);
        });
        return List.of(gore, claw, spray, charge, bristle, burrow, hum, spikes, roarMove(COLOR));
    }

    /** 潜りの 1 tick: 地中を相手へ進み(土の盛り上がり)、止まったら足元の円を見せ、最後に突き上げる。 */
    private void burrowStep(Move move, LivingEntity t, int k) {
        int last = move.timing(this).active() - 1;
        if (k < BURROW_TRACK) {
            if (t != null && t.isAlive()) {
                Vec3 d = Moves.flat(position(), t.position());
                if (d.lengthSqr() > 0.01 && distanceToSqr(t) > 1.0) {
                    Moves.dash(this, d, BURROW_SPEED);
                    setYRot(Area.yawOf(d));
                }
            }
            if (k % 3 == 0) {
                Moves.fx(this, MobFx.Kind.DUST, position(), 1.6, 0x6A5A48);
                Moves.sound(this, SoundEvents.GRAVEL_STEP, 1F, 0.6F);
            }
        } else if (k == BURROW_TRACK) {
            setDeltaMovement(Vec3.ZERO);
            show(Area.circle(feet(), ERUPT_R), last - BURROW_TRACK);
            Moves.sound(this, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F, 1.2F);
        } else if (k == last && !areas.isEmpty()) {
            underground = false;
            Area a = areas.get(areas.size() - 1);
            Moves.quake(this, move, a.origin(), ERUPT_R, Moves.atk(this, 1.4F), 0.3, 0.9, null, 0);
            Moves.fx(this, MobFx.Kind.ICE_ERUPT, a.origin(), ERUPT_R, COLOR);
            Moves.fx(this, MobFx.Kind.DUST, a.origin(), ERUPT_R, 0x6A5A48);
            Moves.sound(this, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.2F);
        }
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。壁に当たるとダウン。 */
    private void dashStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), CHARGE_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0x6A5A48);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), CHARGE_HALF + 0.4 * BOSS_GROW))
            if (markOnce("c" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.4F), moveVec().scale(1.0), 0.4);
        if (horizontalCollision && k > 2) {
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 1.5 * BOSS_GROW, 0), 1.2);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            down();
        }
    }
}
