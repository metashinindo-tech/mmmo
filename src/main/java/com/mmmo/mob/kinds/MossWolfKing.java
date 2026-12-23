package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModSounds;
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
 * 苔狼の王(岩の巣の窪地の主。Lv14)。苔狼の群れを率いる大きな狼。速く、噛みつきと跳びかかり、群れを呼ぶ。
 * 技: 噛みつき(前の小さな扇。パリィ可)/ 爪の薙ぎ(広い扇。攻めの構え)/ 跳びかかり(相手の足元の円。パリィ不可)/
 * 突進の噛みつき(直線。パリィ不可。壁でダウン)/ 遠吠え(苔狼 2 匹を呼ぶ。溜めの構え)/ 尾の払い(後ろの扇。背後に回った相手)/
 * 駆け巡り(第二形態。相手の周りを 3 回の突進)/ 月の遠吠え(第二形態。体の近くだけ安全な輪)/ 咆哮。
 * 弱点は頭(正面): 崩れ・ダウン・跳びかかり・突進・月の遠吠えの後の隙に正面から 1.8 倍。
 */
public class MossWolfKing extends AltarBoss {

    public static final String ID = "moss_wolf_king";
    public static final int COLOR = 0x9AD86A;
    public static final double PHASE2 = 0.2;
    public static final float EXPOSED_MULT = 1.8F;
    public static final Set<String> EXPOSING = Set.of("lunge", "rush", "moon");
    public static final double BITE_R = 4.0 * BOSS_GROW, BITE_HALF = 35, CLAW_R = 5.5 * BOSS_GROW, CLAW_HALF = 75, POUNCE_R = 3.2 * BOSS_GROW, RUSH_LEN = 14 * BOSS_GROW, RUSH_HALF = 1.6 * BOSS_GROW, RUSH_SPEED = 0.7;
    public static final double TAIL_R = 4.5 * BOSS_GROW, TAIL_HALF = 70, MOON_IN = 3.5 * BOSS_GROW, MOON_OUT = 11 * BOSS_GROW, CIRCLE_LEN = 10 * BOSS_GROW;
    /** 遠吠えで呼ぶ数・呼べる上限(近くの子)・子のレベルの下げ幅。駆け巡りの 1 回の長さと、その前の予兆の長さ(tick)。 */
    public static final int PACK = 2, PACK_MAX = 3, PACK_LEVEL_DROP = 3, CIRCLE_STEP = 13, CIRCLE_WARN = 5;

    public MossWolfKing(EntityType<? extends MossWolfKing> type, Level level) {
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
        return Mmmo.id("moss_wolf_king_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position(), 6.0, COLOR);
    }

    /** 頭がむき出しか(崩れ・ダウン・大技の後の隙)。 */
    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        return source.getEntity() != null && "front".equals(directionOf(source)) && exposed() ? EXPOSED_MULT : 1F;
    }

    /** 近くの呼ばれた苔狼の数。 */
    public int packNearby() {
        return level().getEntitiesOfClass(MossWolf.class, new AABB(blockPosition()).inflate(24), w -> w.isAlive() && w.summoned()).size();
    }

    private void callPack(LivingEntity t) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < PACK; i++) {
            MossWolf w = ModEntityTypes.MOSS_WOLF.get().create(sl);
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

    private static MossWolfKing self(MmmoMob m) {
        return (MossWolfKing) m;
    }

    /** 相手が背中側(向きから 120 度より外)に居るか。 */
    private static boolean behind(MmmoMob m, LivingEntity t) {
        Vec3 to = Moves.flat(m.position(), t.position());
        return to.dot(Moves.facing(m)) < -0.5;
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
                    Vec3 to = self(m).areas.get(0).origin();
                    Moves.leapAt(m, to, 0.9, 0.55);
                    Moves.sound(m, SoundEvents.WOLF_GROWL, 1.2F, 0.5F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.DUST, a.origin(), POUNCE_R, 0x7A6A50);
                });
        Move rush = Move.of("rush").range(5 * BOSS_GROW, RUSH_LEN).run(RUSH_SPEED, 0, 1.2 * BOSS_GROW, RUSH_HALF + 0.4 * BOSS_GROW).cooldown(150).weight(2).timing(18, 22, 26).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), rush.runLen(m), RUSH_HALF), self(m).windup(rush)))
                .onFire((m, t) -> {
                    m.setMoveVec(Moves.facing(m));
                    com.mmmo.mob.Roars.play(m, 1F);
                })
                .active((m, t, k) -> self(m).dashStep(rush, k, 1.5F, "r"));
        Move howl = Move.of("howl").range(0, 16 * BOSS_GROW).cooldown(400).weight(2).timing(16, 24, 8).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> self(m).packNearby() < PACK_MAX);
        howl.onStart((m, t) -> Moves.sound(m, SoundEvents.WOLF_HOWL, 1.6F, 0.6F))
                .active((m, t, k) -> {
                    if (k == 6) self(m).callPack(t);
                });
        Move tail = Move.of("tail").range(0, TAIL_R).cooldown(50).weight(4).timing(10, 4, 10).grade(HitGrade.HEAVY).noAim()
                .when(MossWolfKing::behind);
        tail.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, TAIL_R, TAIL_HALF), self(m).windup(tail)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, tail, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.9), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), TAIL_R, COLOR);
                });
        // 駆け巡り(第二形態): 相手の脇へ回り込むように 3 回突進する。毎回、走る前に短い予兆
        Move circle = Move.of("circle").range(3 * BOSS_GROW, 14 * BOSS_GROW).run(RUSH_SPEED, CIRCLE_STEP - CIRCLE_WARN, 1.2 * BOSS_GROW, RUSH_HALF + 0.4 * BOSS_GROW).cooldown(260).weight(2).timing(10, 40, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        circle.onStart((m, t) -> self(m).aimCircle(circle, t, 0, self(m).windup(circle)))
                .active((m, t, k) -> {
                    MossWolfKing s = self(m);
                    int seg = k / CIRCLE_STEP, in = k % CIRCLE_STEP;
                    if (seg > 2) return;
                    if (in == 0) {
                        Area a = s.areas.get(s.areas.size() - 1);
                        m.setMoveVec(Vec3.directionFromRotation(0F, a.yaw()));
                        m.setYRot(a.yaw());
                    }
                    if (in < CIRCLE_STEP - CIRCLE_WARN) s.dashStep(circle, in, 1.2F, "c" + seg);
                    else if (in == CIRCLE_STEP - CIRCLE_WARN && seg < 2 && t != null) {
                        m.setMoveVec(Vec3.ZERO);
                        s.aimCircle(circle, t, seg + 1, CIRCLE_WARN);
                    }
                });
        Move moon = Move.of("moon").range(0, MOON_OUT).cooldown(300).weight(2).timing(30, 6, 24).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> phase2(m));
        moon.onStart((m, t) -> {
            self(m).show(Area.ring(self(m).feet(), MOON_IN, MOON_OUT), self(m).windup(moon));
            Moves.sound(m, SoundEvents.WOLF_HOWL, 2F, 0.4F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, moon, e, Moves.atk(m, 1.7F), Moves.flat(m.position(), e.position()).scale(1.0), 0.4, ModEffects.STUN, 20);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), MOON_OUT, 0xE8F0FF);
            Moves.fx(m, MobFx.Kind.MOONLIGHT, self(m).feet(), (float) MOON_IN, MOON_OUT, 0xE8F0FF, false);   // 大技の演出: 頭上の月と降る月光
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1F, 0.8F);
        });
        return List.of(bite, claw, lunge, rush, howl, tail, circle, moon, roarMove(COLOR));
    }

    /** 駆け巡りの n 回目の向き: 相手の脇を抜ける(左右に振る)直線を予兆する。 */
    private void aimCircle(Move move, LivingEntity t, int n, int ticks) {
        Vec3 to = Moves.flat(position(), t.position());
        float yaw = Area.yawOf(to) + (n % 2 == 0 ? -25F : 25F);
        setYRot(yaw);
        show(Area.line(feet(), yaw, move.runLen(this), RUSH_HALF), ticks);
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。壁に当たるとダウン。 */
    private void dashStep(Move move, int k, float mult, String key) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), RUSH_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.2, 0x7A6A50);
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
