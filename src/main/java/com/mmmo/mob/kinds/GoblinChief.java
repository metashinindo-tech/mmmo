package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * ゴブリンの首領(リーフェのダンジョン「ゴブリンの地下砦」の主。Lv7。依頼者の決定 2026-11-14 案 A)。
 * 風穴の結晶の欠片を胸に埋めた大きなゴブリン。右手に鉄くずの大鉈、左の前腕は結晶。
 * 技: 振り下ろし(前の細い扇。パリィ可)/ 回し斬り(広い扇。攻めの構え。パリィで崩れる)/ 跳びかかり(相手の足元の円。パリィ不可)/
 * 鉄くず投げ(相手の周りに 3 つの円。遅れて落ちる)/ 呼び声(ゴブリン 2 匹を呼ぶ。溜めの構え)/ 突進(直線。パリィ不可。壁でダウン)/
 * 三連の叩きつけ(第二形態。前へ並ぶ 3 つの円を順に)/ 結晶の暴風(第二形態。自分の周りの大きな円。溜めの構え。スキルで崩れる)/ 咆哮。
 * 予兆は全部赤いエリア(当たりも同じ形。溜めの間は向きを変えない)。
 * 弱点は胸の結晶: 崩れ・ダウン・跳びかかり・突進・暴風の後の隙に、正面から 2 倍。
 */
public class GoblinChief extends AltarBoss {

    public static final String ID = "goblin_chief";
    public static final int COLOR = 0xC08060, WIND = 0xBFF2FF;
    public static final double PHASE2 = 0.2;
    public static final float EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("leap", "rush", "burst");
    public static final double CLEAVE_R = 4.5 * BOSS_GROW, CLEAVE_HALF = 30, SPIN_R = 5.0 * BOSS_GROW, SPIN_HALF = 100, LEAP_R = 3.2 * BOSS_GROW;
    public static final double SCRAP_R = 2.2 * BOSS_GROW, SCRAP_SPREAD = 4.0 * BOSS_GROW, SCRAP_RANGE = 18 * BOSS_GROW;
    public static final double RUSH_LEN = 13 * BOSS_GROW, RUSH_HALF = 1.6 * BOSS_GROW, RUSH_SPEED = 0.6;
    public static final double QUAKE_R = 2.8 * BOSS_GROW, QUAKE_STEP = 3.2 * BOSS_GROW, BURST_R = 9 * BOSS_GROW;
    /** 鉄くずが落ちるまでの tick、呼ぶ数・呼べる上限・子のレベルの下げ幅、叩きつけ 1 回の長さ(tick)。 */
    public static final int SCRAP_DELAY = 20, SCRAPS = 3, CALL = 2, CALL_MAX = 3, CALL_LEVEL_DROP = 2, QUAKE_EVERY = 8;

    public GoblinChief(EntityType<? extends GoblinChief> type, Level level) {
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
        return 2.5;
    }

    @Override
    public double preferredMax() {
        return 6.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("goblin_chief_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.GUST, position(), 6.0, WIND);
    }

    /** 胸の結晶がむき出しか(崩れ・ダウン・大技の後の隙)。 */
    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        return source.getEntity() != null && "front".equals(directionOf(source)) && exposed() ? EXPOSED_MULT : 1F;
    }

    /** 近くの呼ばれたゴブリンの数。 */
    public int gangNearby() {
        return level().getEntitiesOfClass(Goblin.class, new AABB(blockPosition()).inflate(24), g -> g.isAlive() && g.summoned() && !(g instanceof GoblinWarlord)).size();
    }

    private void callGang(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < CALL; i++) {
            Goblin g = ModEntityTypes.GOBLIN.get().create(sl);
            if (g == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 3.0 : -3.0);
            g.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            g.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            g.setMobLevel(Math.max(1, mobLevel() - CALL_LEVEL_DROP));
            g.setPartySize(partySize());
            g.setSummoned(true);
            if (t != null && t.isAlive()) g.setTarget(t);
            sl.addFreshEntity(g);
            Moves.fx(this, MobFx.Kind.APPEAR, g.position(), 1.2, COLOR);
        }
    }

    private static GoblinChief self(MmmoMob m) {
        return (GoblinChief) m;
    }

    /** 三連の叩きつけの n 番目の円の中心(溜めの始めの向きの前へ並ぶ)。 */
    public static Vec3 quakeSpot(Vec3 from, float yaw, int n) {
        return from.add(Vec3.directionFromRotation(0F, yaw).scale(QUAKE_STEP * (n + 1)));
    }

    @Override
    protected List<Move> buildMoves() {
        Move cleave = Move.of("cleave").range(0, CLEAVE_R).cooldown(30).weight(4).timing(16, 4, 16).grade(HitGrade.HEAVY).noAim();
        cleave.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLEAVE_R, CLEAVE_HALF), self(m).windup(cleave)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, cleave, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.5), 0.2);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, self(m).ahead(3.0 * BOSS_GROW), 2.0, COLOR);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 0.6F);
                });
        Move spin = Move.of("spin").range(0, SPIN_R).cooldown(60).weight(3).timing(18, 6, 18).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        spin.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SPIN_R, SPIN_HALF), self(m).windup(spin)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, spin, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.8), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SPIN_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.5F);
                });
        Move leap = Move.of("leap").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(100).weight(3).timing(18, 6, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        leap.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), LEAP_R), self(m).windup(leap) + 4))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 0.9, 0.6);
                    Moves.sound(m, SoundEvents.RAVAGER_ROAR, 0.8F, 1.6F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, leap, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), LEAP_R, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.0F);
                });
        Move scrap = Move.of("scrap").range(5 * BOSS_GROW, SCRAP_RANGE).cooldown(110).weight(2).timing(14, 24, 12).grade(HitGrade.HEAVY).unparryable();
        scrap.onFire((m, t) -> {
            for (Vec3 s : self(m).spots(t, SCRAPS, SCRAP_SPREAD, SCRAP_RANGE)) self(m).show(Area.circle(s, SCRAP_R), SCRAP_DELAY);
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1F, 0.6F);
        }).active((m, t, k) -> {
            if (k != SCRAP_DELAY) return;
            for (Area a : self(m).areas) {
                Moves.quake(m, scrap, a.origin(), SCRAP_R, Moves.atk(m, 1.1F), 0.3, 0.3, null, 0);
                Moves.fx(m, MobFx.Kind.DUST, a.origin(), SCRAP_R, 0x806050);
            }
            Moves.sound(m, SoundEvents.ANVIL_LAND, 0.8F, 0.8F);
        });
        Move call = Move.of("call").range(0, 16 * BOSS_GROW).cooldown(400).weight(2).timing(16, 24, 8).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).gangNearby() < CALL_MAX);
        call.onStart((m, t) -> Moves.sound(m, SoundEvents.VINDICATOR_CELEBRATE, 1.6F, 0.6F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).callGang(t);
                });
        Move rush = Move.of("rush").range(5 * BOSS_GROW, RUSH_LEN).run(RUSH_SPEED, 0, 1.2 * BOSS_GROW, RUSH_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 26).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), rush.runLen(m), RUSH_HALF), self(m).windup(rush)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), RUSH_SPEED);
                    m.setYRot(Area.yawOf(m.moveVec()));
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.2, 0x7A6A50);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(1.2 * BOSS_GROW)), RUSH_HALF + 0.4 * BOSS_GROW))
                        if (m.markOnce("r" + e.getId())) Moves.hit(m, rush, e, Moves.atk(m, 1.5F), m.moveVec().scale(1.0), 0.4);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        Move quake = Move.of("quake").range(0, QUAKE_STEP * 3).cooldown(200).weight(3).timing(16, 26, 22).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        quake.onStart((m, t) -> {
            for (int n = 0; n < 3; n++) self(m).show(Area.circle(quakeSpot(self(m).feet(), m.getYRot(), n), QUAKE_R), self(m).windup(quake) + n * QUAKE_EVERY);
        }).active((m, t, k) -> {
            if (k % QUAKE_EVERY != 0 || k / QUAKE_EVERY > 2) return;
            Area a = self(m).areas.get(k / QUAKE_EVERY);
            Moves.quake(m, quake, a.origin(), QUAKE_R, Moves.atk(m, 1.2F), 0.4, 0.4, ModEffects.STUN, 10);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), QUAKE_R, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.1F);
        });
        Move burst = Move.of("burst").range(0, BURST_R).cooldown(320).weight(2).timing(36, 6, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(WIND)
                .when((m, t) -> phase2(m));
        burst.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), BURST_R), self(m).windup(burst));
            Moves.sound(m, SoundEvents.BREEZE_CHARGE, 1.4F, 0.6F);
        }).onFire((m, t) -> {
            Moves.quake(m, burst, m.position(), BURST_R, Moves.atk(m, 1.8F), 1.2, 0.6, null, 0);
            Moves.fx(m, MobFx.Kind.GUST, m.position(), BURST_R, WIND);
            Moves.fx(m, MobFx.Kind.BURST, m.position(), BURST_R, WIND);
            Moves.fx(m, MobFx.Kind.WIND_STORM, m.position(), 24F, BURST_R, WIND, true);   // 大技の演出: 結晶の暴風(風の柱と、砕けて散る胸の結晶)
            Moves.fx(m, MobFx.Kind.CRYSTAL_ERUPT, m.position(), 0F, 3.0, WIND, false);
            Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.4F, 0.6F);
        });
        return new ArrayList<>(List.of(cleave, spin, leap, scrap, call, rush, quake, burst, roarMove(WIND)));
    }
}
