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
 * 平原狼の主(リーフェの西の岩丘の祭壇の主。Lv6。依頼者の決定 2026-11-14 案 A)。風の刃の鬣と風の渦の尾をまとう、平原狼の群れの長。
 * 技: 噛みつき(前の小さな扇。パリィ可。出血)/ 爪の薙ぎ(広い扇。攻めの構え)/ 跳びかかり(相手の足元の円)/ 突進(直線。壁でダウン)/
 * 遠吠え(平原狼 2 匹を呼ぶ。溜めの構え)/ 尾の払い(後ろの扇。風で吹き飛ばす)/ 風の刃(第二形態。前へ扇に広がる直線 3 本)/
 * 旋風(第二形態。自分の周りの大きな円。溜めの構え。スキルで崩れる)/ 咆哮。予兆は全部赤いエリア(当たりも同じ形)。
 * 弱点は頭(正面): 崩れ・ダウン・跳びかかり・突進・旋風の後の隙に正面から 1.8 倍。
 */
public class PlainsWolfLord extends AltarBoss {

    public static final String ID = "plains_wolf_lord";
    public static final int COLOR = 0xC8F0E0;
    public static final double PHASE2 = 0.2;
    public static final float EXPOSED_MULT = 1.8F;
    public static final Set<String> EXPOSING = Set.of("lunge", "rush", "cyclone");
    public static final double BITE_R = 4.0 * BOSS_GROW, BITE_HALF = 35, CLAW_R = 5.5 * BOSS_GROW, CLAW_HALF = 75, POUNCE_R = 3.2 * BOSS_GROW;
    public static final double RUSH_LEN = 14 * BOSS_GROW, RUSH_HALF = 1.6 * BOSS_GROW, RUSH_SPEED = 0.7, TAIL_R = 4.5 * BOSS_GROW, TAIL_HALF = 70;
    public static final double GALE_LEN = 12 * BOSS_GROW, GALE_HALF = 1.1 * BOSS_GROW, CYCLONE_R = 9 * BOSS_GROW;
    /** 風の刃の 3 本の向き(正面からの度)。 */
    public static final float[] GALE_YAWS = {-28F, 0F, 28F};
    /** 遠吠えで呼ぶ数・呼べる上限・子のレベルの下げ幅。 */
    public static final int PACK = 2, PACK_MAX = 3, PACK_LEVEL_DROP = 2;

    public PlainsWolfLord(EntityType<? extends PlainsWolfLord> type, Level level) {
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
        return phase == 1 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("plains_wolf_lord_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.GUST, position(), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        return source.getEntity() != null && "front".equals(directionOf(source)) && exposed() ? EXPOSED_MULT : 1F;
    }

    public int packNearby() {
        return level().getEntitiesOfClass(PlainsWolf.class, new AABB(blockPosition()).inflate(24), w -> w.isAlive() && w.summoned()).size();
    }

    private void callPack(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < PACK; i++) {
            PlainsWolf w = ModEntityTypes.PLAINS_WOLF.get().create(sl);
            if (w == null) continue;
            Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? 2.5 : -2.5);
            w.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
            w.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            w.setMobLevel(Math.max(1, mobLevel() - PACK_LEVEL_DROP));
            w.setPartySize(partySize());
            w.setSummoned(true);
            if (t != null && t.isAlive()) w.setTarget(t);
            sl.addFreshEntity(w);
            Moves.fx(this, MobFx.Kind.APPEAR, w.position(), 1.2, COLOR);
        }
    }

    private static PlainsWolfLord self(MmmoMob m) {
        return (PlainsWolfLord) m;
    }

    private static boolean behind(MmmoMob m, LivingEntity t) {
        return Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.5;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(24).weight(4).timing(10, 3, 10).grade(HitGrade.LIGHT).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.2, ModEffects.BLEED, 60);
                    Moves.sound(m, SoundEvents.WOLF_GROWL, 1F, 0.6F);
                });
        Move claw = Move.of("claw").range(0, CLAW_R).cooldown(60).weight(3).timing(14, 5, 14).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        claw.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claw)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, claw, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.7), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), CLAW_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
                });
        Move lunge = Move.of("lunge").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(90).weight(3).timing(18, 6, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR);
        lunge.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), POUNCE_R), self(m).windup(lunge) + 4))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 0.9, 0.55);
                    Moves.sound(m, SoundEvents.WOLF_GROWL, 1.2F, 0.5F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), POUNCE_R, 0x8A7A58);
                });
        Move rush = Move.of("rush").range(5 * BOSS_GROW, RUSH_LEN).run(RUSH_SPEED, 0, 1.2 * BOSS_GROW, RUSH_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 26).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), rush.runLen(m), RUSH_HALF), self(m).windup(rush)))
                .onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> self(m).dashStep(rush, k, 1.5F, "r"));
        Move howl = Move.of("howl").range(0, 16 * BOSS_GROW).cooldown(400).weight(2).timing(16, 24, 8).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).packNearby() < PACK_MAX);
        howl.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_HOWL, 1.6F, 0.7F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).callPack(t);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(4).timing(10, 4, 10).grade(HitGrade.HEAVY).noAim().when(PlainsWolfLord::behind);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(1.3), 0.4);
                    Moves.fx(m, MobFx.Kind.GUST, m.position(), TAIL_R, COLOR);
                    Moves.sound(m, SoundEvents.BREEZE_SHOOT, 1F, 0.8F);
                });
        Move gale = Move.of("gale").range(0, GALE_LEN).cooldown(160).weight(3).timing(20, 6, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        gale.onStart((m, t) -> {
            for (float dy : GALE_YAWS) self(m).show(Area.line(self(m).feet(), m.getYRot() + dy, GALE_LEN, GALE_HALF), self(m).windup(gale));
            Moves.sound(m, SoundEvents.BREEZE_CHARGE, 1F, 1.2F);
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("g" + e.getId()))
                Moves.hit(m, gale, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.6), 0.3, ModEffects.BLEED, 60);
            for (Area a : self(m).areas) Moves.fx(m, MobFx.Kind.GUST, a.center(), GALE_HALF * 2, COLOR);
            for (Area a : self(m).areas) Moves.fx(m, MobFx.Kind.WIND_BLADE, a.origin(), a.yaw(), GALE_LEN, COLOR, false);   // 大技の演出: 走る風の刃
            Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1F, 1.2F);
        });
        Move cyclone = Move.of("cyclone").range(0, CYCLONE_R).cooldown(300).weight(2).timing(34, 6, 28).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> phase2(m));
        cyclone.onStart((m, t) -> {
            self(m).show(Area.circle(self(m).feet(), CYCLONE_R), self(m).windup(cyclone));
            Moves.sound(m, SoundEvents.WOLF_HOWL, 2F, 0.5F);
        }).onFire((m, t) -> {
            Moves.quake(m, cyclone, m.position(), CYCLONE_R, Moves.atk(m, 1.7F), 1.2, 0.8, null, 0);
            Moves.fx(m, MobFx.Kind.GUST, m.position(), CYCLONE_R, COLOR);
            Moves.fx(m, MobFx.Kind.WIND_STORM, m.position(), 24F, CYCLONE_R, COLOR, true);   // 大技の演出: 大竜巻
            Moves.sound(m, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 1.4F, 0.6F);
        });
        return List.of(bite, claw, lunge, rush, howl, tail, gale, cyclone, roarMove(COLOR));
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。壁に当たるとダウン。 */
    private void dashStep(Move move, int k, float mult, String key) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), RUSH_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0x8A7A58);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), RUSH_HALF + 0.4 * BOSS_GROW))
            if (markOnce(key + e.getId())) Moves.hit(this, move, e, Moves.atk(this, mult), moveVec().scale(1.0), 0.4);
        if (horizontalCollision && k > 2) {
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            down();
        }
    }
}
