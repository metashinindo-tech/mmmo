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
 * 根纏いの大熊(エルダのダンジョンの中ボス。依頼者の指示 2026-11-27「その地域に一体で」→「鹿は被ってない?」で角鹿と被らない熊に作り直した。
 * 泉の底の根の洞の広間 2・森に呑まれた神殿の水路の間の最後の波)。神殿の大樹の根元の穴で眠り続けた森の主。眠る間に神殿を呑んだ根が体を通り抜け、
 * 背に森(若木・棚の茸・花)が育ち、前足の肘から先は樹皮の鎧と根の爪になった。
 * 技: 前足の払い(前の扇。パリィ可)/ 突進(直線。壁でダウン)/ 背の森の逆立て(守り)/ 立ち上がりの打ち下ろし(前の円。気絶。打ち下ろした後は隙)/
 *     根の走り(相手へ向けた 3 本の帯に、根が順に突き出る)/ 胞子撒き(相手の周りに背の茸の胞子が落ち、遅れて弾けて毒)/ 吠え声(前の扇。押し返して遅くする)/
 *     根の輪(第二形態。周りの輪に根が立つ。内側の足元と外は安全)/ 咆哮。
 * 攻略の答え: 後ろ(尻)は 1.3 倍。打ち下ろしの後・突進のダウン・崩れの間は 2.0 倍。数値は私の判断の初期値。
 */
public class RootboundBear extends AltarBoss {

    public static final String ID = "rootbound_bear";
    public static final int COLOR = 0xC8F08C;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("rear", "charge");
    public static final double SWIPE_R = 4.0 * BOSS_GROW, SWIPE_HALF = 40, REAR_R = 3.6 * BOSS_GROW, REAR_AHEAD = 2.6 * BOSS_GROW, BELLOW_R = 9.0 * BOSS_GROW, BELLOW_HALF = 35;
    public static final double CHARGE_SPEED = 0.6, CHARGE_LEN = CHARGE_SPEED * 20, CHARGE_HALF = 1.3 * BOSS_GROW;
    public static final double ROOT_LEN = 12 * BOSS_GROW, ROOT_HALF = 0.9 * BOSS_GROW, ROOT_SPREAD = 22, SEED_R = 1.8 * BOSS_GROW, SEED_SPREAD = 4.0 * BOSS_GROW,
            SEED_RANGE = 16 * BOSS_GROW, GROVE_IN = 3.0 * BOSS_GROW, GROVE_OUT = 8.0 * BOSS_GROW;
    /** 根の走り: 帯の本数。実: 数・弾けるまで(tick)。毒・遅くなる長さ(tick)。 */
    public static final int ROOTS = 3, SEEDS = 5, SEED_DELAY = 20, POISON_TICKS = 80, SLOW_TICKS = 60;

    public RootboundBear(EntityType<? extends RootboundBear> type, Level level) {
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
        return Mmmo.id("rootbound_bear_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.ROOTS, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (exposed()) return EXPOSED_MULT;
        return "back".equals(directionOf(source)) ? BACK_MULT : 1F;
    }

    private static RootboundBear self(com.mmmo.mob.MmmoMob m) {
        return (RootboundBear) m;
    }

    private void aimCharge(Move move, LivingEntity t, int ticks) {
        float yaw = Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, move.runLen(this), CHARGE_HALF), ticks);
    }

    @Override
    protected List<Move> buildMoves() {
        Move gore = Move.of("gore").range(0, SWIPE_R).cooldown(30).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWIPE_R, SWIPE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.5), 0.6);
                    Moves.sound(m, SoundEvents.POLAR_BEAR_HURT, 1F, 0.6F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.2 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(18, 20, 28).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimCharge(charge, t, self(m).windup(charge));
            Moves.sound(m, SoundEvents.POLAR_BEAR_WARNING, 1F, 0.6F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> self(m).dashStep(charge, k));
        Move bristle = Move.of("bristle").range(0, 6 * BOSS_GROW).cooldown(240).weight(1).timing(4, 40, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.85F);
        bristle.onStart((m, t) -> Moves.sound(m, SoundEvents.WOOD_PLACE, 1F, 0.5F));
        Move rear = Move.of("rear").range(0, REAR_AHEAD + REAR_R).cooldown(90).weight(3).timing(22, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rear.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).ahead(REAR_AHEAD), REAR_R), self(m).windup(rear));
            Moves.sound(m, SoundEvents.POLAR_BEAR_WARNING, 1.2F, 0.5F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            Moves.quake(m, rear, a.origin(), REAR_R, Moves.atk(m, 1.4F), 0.4, 0.3, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), REAR_R, 0x6A5A3A);
            Moves.fx(m, MobFx.Kind.ROOTS, a.origin(), REAR_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 0.9F);
        });
        Move roots = Move.of("roots").range(3, ROOT_LEN).cooldown(120).weight(3).timing(16, 18, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        roots.onStart((m, t) -> {
            float yaw = t == null ? m.getYRot() : Area.yawOf(Moves.flat(m.position(), t.position()));
            m.setYRot(yaw);
            for (int i = 0; i < ROOTS; i++) self(m).show(Area.line(self(m).feet(), yaw + (i - 1) * (float) ROOT_SPREAD, ROOT_LEN, ROOT_HALF), self(m).windup(roots) + 12);
            Moves.sound(m, SoundEvents.ROOTED_DIRT_PLACE, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k == 0) for (Area a : self(m).areas) Moves.fx(m, MobFx.Kind.ROOT_LINE, self(m).feet(), a.yaw(), ROOT_LEN, COLOR, false);   // 大技の演出: 走って突き出る根
            if (k % 6 != 0 || k / 6 > 2) return;
            double d = ROOT_LEN * (k / 6 + 1) / 3.0;
            for (Area a : self(m).areas) {
                Vec3 p = self(m).feet().add(Vec3.directionFromRotation(0F, a.yaw()).scale(d - ROOT_LEN / 6.0));
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (e.position().distanceToSqr(p) <= (ROOT_LEN / 6.0 + ROOT_HALF) * (ROOT_LEN / 6.0 + ROOT_HALF) && m.markOnce("r" + e.getId()))
                        Moves.hit(m, roots, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.8);
                Moves.fx(m, MobFx.Kind.ROOTS, p, 1.4 * BOSS_GROW, COLOR);
            }
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.2F, 0.7F + 0.1F * (k / 6));
        });
        Move spores = Move.of("spores").range(0, SEED_RANGE).cooldown(160).weight(2).timing(14, 24, 12).grade(HitGrade.LIGHT).unparryable().sign(COLOR);
        spores.onFire((m, t) -> {
            if (t == null) return;
            for (Vec3 s : self(m).spots(t, SEEDS, SEED_SPREAD, SEED_RANGE)) self(m).show(Area.circle(s, SEED_R), SEED_DELAY);
            Moves.sound(m, SoundEvents.AZALEA_LEAVES_BREAK, 1.4F, 0.6F);
        }).active((m, t, k) -> {
            if (k != SEED_DELAY) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (Moves.hit(m, spores, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.1)) e.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 0));
                Moves.fx(m, MobFx.Kind.SPORES, a.origin(), SEED_R, COLOR);
            }
            Moves.sound(m, SoundEvents.SPORE_BLOSSOM_BREAK, 1.2F, 0.8F);
        });
        Move bellow = Move.of("bellow").range(0, BELLOW_R).cooldown(140).weight(2).timing(18, 6, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        bellow.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BELLOW_R, BELLOW_HALF), self(m).windup(bellow)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, bellow, e, Moves.atk(m, 0.5F), Moves.flat(m.position(), e.position()).scale(1.2), 0.2))
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1));
                    Moves.fx(m, MobFx.Kind.ROAR, m.position().add(0, 2.0, 0), BELLOW_R * 0.5, COLOR);
                    Moves.sound(m, SoundEvents.RAVAGER_ROAR, 1.2F, 0.7F);
                });
        Move grove = Move.of("grove").range(0, GROVE_OUT).cooldown(200).weight(3).timing(26, 24, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR)
                .when((m, t) -> phase2(m));
        grove.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), GROVE_IN, GROVE_OUT), self(m).windup(grove));
            Moves.fx(m, MobFx.Kind.GATHER, m.position().add(0, 2.0, 0), 3.0, COLOR);
            Moves.sound(m, SoundEvents.ROOTED_DIRT_PLACE, 1.6F, 0.5F);
        }).onFire((m, t) -> {
            Vec3 c = self(m).areas.get(0).origin();
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))   // 予兆の輪と同じ形(内側は安全。2026-12-23)
                Moves.hit(m, grove, e, Moves.atk(m, 1.5F), Moves.flat(c, e.position()).scale(0.6), 0.9);
            for (int i = 0; i < 12; i++) {
                double ang = Math.PI * 2 * i / 12, r = (GROVE_IN + GROVE_OUT) / 2;
                Moves.fx(m, MobFx.Kind.ROOTS, c.add(Math.cos(ang) * r, 0, Math.sin(ang) * r), 1.6 * BOSS_GROW, COLOR);
            }
            Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, c, 0F, GROVE_OUT, COLOR, false);   // 大技の演出: 森が生える輪の地面がめくれる
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.6F, 0.5F);
        });
        return List.of(gore, charge, bristle, rear, roots, spores, bellow, grove, roarMove(COLOR));
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。壁に当たるとダウン。 */
    private void dashStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), CHARGE_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0x6A5A3A);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), CHARGE_HALF + 0.4 * BOSS_GROW))
            if (markOnce("c" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.4F), moveVec().scale(1.0), 0.5);
        if (horizontalCollision && k > 2) {
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            down();
        }
    }
}
