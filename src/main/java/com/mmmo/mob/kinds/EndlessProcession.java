package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 終わらない葬列(ノクトの祭壇「葬列の参道」の主。Lv43。依頼者の決定 2026-11-15。願いの裏返し 自由 → さまよう)。
 * 墓へ着けなかった葬列が澱で一つの体になった大百足。頭は担がれていた棺(蓋が左右に割れて顎)、背に灯籠と小さな棺、尾の先に弔いの鈴。
 * 技: 棺の顎(前の扇。パリィ可)/ 尾の薙ぎ(体の周りの円。攻めの構え。白い布で目が眩む)/ 起き上がりの踏みつけ(前の円。重い)/
 * 葬列の行進(長い直線を走り抜ける。壁でダウン)/ 迷い火の灯籠(相手の周りに 4 つ、第二形態 6 つ。遅れて燃え、惑う)/
 * 弔いの鈴(自分の周りの輪。内は安全。鈍りと惑い)/ 棺の守り(守りの構え)/ 弔いの大行進(第二形態。相手の周りに迷い火が 3 重に降る)/ 咆哮。
 * 第二形態(体力が半分を切る): 喪の布が燃え落ち、棺の蓋が開いたまま(弱点: 頭の部位 = 棺の中の魂 1.5 倍。2026-11-19 に正面から頭の部位へ)。崩れ・ダウン・行進と大行進の後の隙は 2.0 倍。
 * 参考: オオムカデ(脚の逆行波・前の節を起こしてから抱え込む)、ショウグンギザミ(多脚の回り込み・長い薙ぎ)。形・名前は写さない。数値は私の判断の初期値。
 */
public class EndlessProcession extends AltarBoss {

    public static final String ID = "endless_procession";
    public static final int COLOR = 0xE8E2D4, LANTERN = 0xFFC870, SOUL = 0x96ECFF;
    public static final double PHASE2 = 0.15;
    public static final float FRONT_MULT = 1.5F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("march", "dirge");
    public static final double BITE_R = 5.0 * BOSS_GROW, BITE_HALF = 32, SWEEP_R = 6.5 * BOSS_GROW, TRAMPLE_R = 3.4 * BOSS_GROW, TRAMPLE_AHEAD = 4.0 * BOSS_GROW,
            MARCH_LEN = 16 * BOSS_GROW, MARCH_HALF = 1.8 * BOSS_GROW, MARCH_SPEED = 0.62, LANTERN_R = 2.0 * BOSS_GROW, LANTERN_SPREAD = 4.5 * BOSS_GROW,
            BELL_IN = 3.0 * BOSS_GROW, BELL_OUT = 8.0 * BOSS_GROW, DIRGE_R = 1.8 * BOSS_GROW;
    /** 灯籠の数(第一形態 / 第二形態)。灯籠が燃える tick(発動から)。惑いと鈍りと目眩みの長さ。大行進の輪の数・輪ごとの灯の数・輪の間隔(tick)・輪の半径の幅。 */
    public static final int LANTERNS = 4, LANTERNS_2 = 6, LANTERN_FUSE = 12, DAZE_TICKS = 100, SLOW_TICKS = 60, BLIND_TICKS = 30,
            DIRGE_RINGS = 3, DIRGE_PER_RING = 6, DIRGE_GAP = 8;
    public static final double DIRGE_STEP = 3.5 * BOSS_GROW;

    public EndlessProcession(EntityType<? extends EndlessProcession> type, Level level) {
        super(type, level);
        initParts();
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
        return 9.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.YELLOW;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("endless_procession_rage");
    }

    @Override
    protected void onPhase2Roar() {
        // 喪の布が燃え落ち、棺の蓋が開く
        Moves.fx(this, MobFx.Kind.FLAME, position().add(0, 1.2 * BOSS_GROW, 0), 4.0, LANTERN);
        Moves.fx(this, MobFx.Kind.BURST, position().add(Moves.facing(this).scale(2.5 * BOSS_GROW)).add(0, 1.2 * BOSS_GROW, 0), 2.5, SOUL);
        Moves.sound(this, SoundEvents.WOOD_BREAK, 2F, 0.6F);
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
        // 部位の当たり判定(2026-11-19): 弱点は向きでなく頭の部位(棺の中の魂)。assets/mmmo/parts/endless_procession.json
        return phase() == 2 && "head".equals(hitPartId()) ? FRONT_MULT : 1F;
    }

    private static EndlessProcession self(MmmoMob m) {
        return (EndlessProcession) m;
    }

    /** 迷わせる: 惑い(吐き気)と鈍り。 */
    static void daze(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, DAZE_TICKS, 0));
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 1));
    }

    /** 行進の 1 tick: 前へ走り抜け、触れた相手を撥ね、壁でダウン。 */
    private void marchStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), MARCH_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.4, 0x5A5048);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.3 * BOSS_GROW)), MARCH_HALF + 0.3 * BOSS_GROW))
            if (markOnce("m" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.5F), moveVec().scale(1.0), 0.4);
        if (horizontalCollision && k > 2) {
            setMoveVec(Vec3.ZERO);
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 1.6 * BOSS_GROW, 0), 1.0);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            down();
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 14).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.3), 0.2);
                    Moves.sound(m, SoundEvents.WOODEN_DOOR_CLOSE, 1.6F, 0.5F);
                });
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(80).weight(3).timing(16, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SWEEP_R), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        if (Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25))
                            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0));
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move trample = Move.of("trample").range(0, TRAMPLE_AHEAD + TRAMPLE_R).cooldown(90).weight(3).timing(22, 4, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        trample.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(TRAMPLE_AHEAD), TRAMPLE_R), self(m).windup(trample)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, trample, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.7), 0.4);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), TRAMPLE_R, COLOR);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), TRAMPLE_R, 0x5A5048);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.9F, 0.7F);
                });
        Move march = Move.of("march").range(5 * BOSS_GROW, MARCH_LEN).run(MARCH_SPEED, 0, 1.3 * BOSS_GROW, MARCH_HALF + 0.3 * BOSS_GROW).cooldown(160).weight(2).timing(18, 24, 28).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        march.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), march.runLen(m), MARCH_HALF), self(m).windup(march));
            Moves.sound(m, SoundEvents.BELL_BLOCK, 1.2F, 0.6F);
        }).onFire((m, t) -> m.setMoveVec(Moves.facing(m))).active((m, t, k) -> self(m).marchStep(march, k));
        Move lanterns = Move.of("lanterns").range(0, 14 * BOSS_GROW).cooldown(170).weight(3).timing(20, 16, 18).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(LANTERN).noAim();
        lanterns.onStart((m, t) -> {
            EndlessProcession s = self(m);
            for (Vec3 c : s.spots(t, phase2(m) ? LANTERNS_2 : LANTERNS, LANTERN_SPREAD, 14 * BOSS_GROW)) s.show(Area.circle(c, LANTERN_R), s.windup(lanterns) + LANTERN_FUSE);
            Moves.sound(m, SoundEvents.LANTERN_PLACE, 1.6F, 0.6F);
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) Moves.fx(m, MobFx.Kind.GATHER, a.origin().add(0, 1.5, 0), LANTERN_R, LANTERN);
        }).active((m, t, k) -> {
            if (k != LANTERN_FUSE - 1) return;
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (self(m).markOnce("l" + e.getId()) && Moves.hit(m, lanterns, e, Moves.atk(m, 1.1F), Moves.flat(a.origin(), e.position()).scale(0.4), 0.3)) daze(e);
                Moves.fx(m, MobFx.Kind.FLAME, a.origin(), LANTERN_R, LANTERN);
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, a.origin(), 0F, LANTERN_R, LANTERN, false);   // 大技の演出: 灯籠の迷い火の柱
            }
            Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1.4F, 0.7F);
        });
        Move bell = Move.of("bell").range(BELL_IN, BELL_OUT).cooldown(150).weight(3).timing(18, 10, 18).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(SOUL).noAim();
        bell.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), BELL_IN, BELL_OUT), self(m).windup(bell));
            Moves.sound(m, SoundEvents.BELL_BLOCK, 1.0F, 1.4F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) if (Moves.hit(m, bell, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.0)) daze(e);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), BELL_OUT, SOUL);
            Moves.fx(m, MobFx.Kind.BELL_TOLL, m.position(), 0F, BELL_OUT, SOUL, false);   // 大技の演出: 弔いの鈴の響き
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.8F);
        });
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(260).weight(1).timing(6, 60, 8).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.WOODEN_DOOR_CLOSE, 1.6F, 0.4F));
        Move dirge = Move.of("dirge").range(0, 16 * BOSS_GROW).cooldown(260).weight(3).timing(32, 30, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(LANTERN).noAim()
                .when((m, t) -> phase2(m));
        dirge.onStart((m, t) -> {
            EndlessProcession s = self(m);
            Vec3 c = new Vec3(t.getX(), m.getY(), t.getZ());
            for (int ring = 0; ring < DIRGE_RINGS; ring++) {
                double rr = DIRGE_STEP * (ring + 0.6);
                for (int i = 0; i < DIRGE_PER_RING; i++) {
                    double ang = (i + ring * 0.5) * Math.PI * 2 / DIRGE_PER_RING;
                    s.show(Area.circle(c.add(Math.cos(ang) * rr, 0, Math.sin(ang) * rr), DIRGE_R), s.windup(dirge) + ring * DIRGE_GAP);
                }
            }
            Moves.sound(m, SoundEvents.BELL_BLOCK, 2F, 0.5F);
        }).active((m, t, k) -> {
            if (k % DIRGE_GAP != 0 || k / DIRGE_GAP >= DIRGE_RINGS) return;
            int ring = k / DIRGE_GAP;
            List<Area> all = self(m).areas;
            for (int i = ring * DIRGE_PER_RING; i < Math.min(all.size(), (ring + 1) * DIRGE_PER_RING); i++) {
                Area a = all.get(i);
                for (LivingEntity e : Moves.foesIn(m, a))
                    if (self(m).markOnce("d" + ring + "_" + e.getId()) && Moves.hit(m, dirge, e, Moves.atk(m, 1.2F), Vec3.ZERO, 0.3)) daze(e);
                Moves.fx(m, MobFx.Kind.FLAME, a.origin(), DIRGE_R, LANTERN);
                Moves.fx(m, MobFx.Kind.SOUL_PILLAR, a.origin(), 0F, DIRGE_R, SOUL, false);   // 大技の演出: 葬列の魂の火柱
            }
            Moves.sound(m, SoundEvents.BELL_BLOCK, 1.6F, 0.6F + ring * 0.2F);
        });
        return List.of(bite, sweep, trample, march, lanterns, bell, guard, dirge, roarMove(LANTERN));
    }
}
