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
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.world.StarCrystal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 星降りの大角羊(リーフェ平原・東の牧場の夜の主。Lv8。依頼者の指示 2026-11-20)。毛が夜空になり、巻いた角が星の水晶の大きな雄羊。
 * 決まり「星の水晶」: 踏み鳴らすと星が落ち、落ちた所に星の水晶が刺さって残る(STAR_LIFE tick の後に弾ける。弾ける前に円を見せる)。
 * 突進が水晶にぶつかると、角が刺さってダウン(大きな隙)。水晶はその時に割れる。突進を水晶へ誘うのが攻め方。
 * 技: 頭突き(前の扇。後ろ脚で立ち上がってから)/ 角のすくい上げ(前の扇。打ち上げ)/ 突進(直線。水晶か壁でダウン)/ 後ろ蹴り(後ろの扇)/
 * 踏み鳴らし(相手の周りの円に星が落ち、水晶が残る)/ 跳びかかり(相手の所の円)/
 * 星座の線(依頼者の指示 2026-11-20: 周りの SKY_R ブロックに、実際の星座と同じ並びで水晶の柱が落ち、星座の線で結んだ線の上を打つ。Constellations)/
 * 流れ星(第二形態。相手の周りに円が順に落ちる)/ 咆哮。序盤のボスなので溜めは長め(1.5 倍)。弱点は背(星座の線のある所)。数値は私の判断の初期値。
 */
public class StarRam extends AltarBoss implements com.mmmo.mob.prop.IceProp.Owner {

    public static final String ID = "star_ram";
    public static final int COLOR = 0xB4C8FF;
    public static final double PHASE2 = 0.15;
    public static final float BACK_MULT = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("charge");
    public static final double BUTT_R = 4.0 * BOSS_GROW, BUTT_HALF = 35, TOSS_R = 3.5 * BOSS_GROW, TOSS_HALF = 50, KICK_R = 4.0 * BOSS_GROW, KICK_HALF = 50;
    public static final double CHARGE_SPEED = 0.55, CHARGE_LEN = CHARGE_SPEED * 24, CHARGE_HALF = 1.4 * BOSS_GROW;
    /** 水晶に角が刺さる距離(突進の前の端から)。 */
    public static final double CRYSTAL_HIT = 1.4 * BOSS_GROW;
    public static final double STAR_R = 2.0 * BOSS_GROW, STAR_SPREAD = 4.0 * BOSS_GROW, STAR_RANGE = 18 * BOSS_GROW, BURST_R = 2.2 * BOSS_GROW;
    public static final double LEAP_R = 3.0 * BOSS_GROW, LINE_HALF = 0.9 * BOSS_GROW, METEOR_R = 1.8 * BOSS_GROW, METEOR_SPREAD = 5.0 * BOSS_GROW;
    /** 星が落ちるまで(tick)・水晶の寿命(tick)・弾ける前に円を見せる長さ(tick)・水晶の最大の数・落とす星の数(第一 / 第二形態)。 */
    public static final int STAR_FALL = 18, STAR_LIFE = 300, BURST_WARN = 30, MAX_CRYSTALS = 12, STARS = 3, STARS2 = 4;
    /** 星座の線: 星座を広げる半径(ブロック)・柱が落ちる円の半径・柱が落ちてから線が打つまで(tick)。 */
    public static final double SKY_R = 15, PILLAR_R = 1.6;
    public static final int LINE_WARN = 20;
    /** 流れ星の数と間(tick)と落ちるまで(tick)。 */
    public static final int METEORS = 8, METEOR_STEP = 4, METEOR_FALL = 10;

    /** 今の水晶(古い順)と、刺さった時刻。 */
    private final List<UUID> crystals = new ArrayList<>();
    private final List<Long> crystalBorn = new ArrayList<>();
    private final List<Vec3> pending = new ArrayList<>();
    /** 星座の線で今使っている星座。 */
    @Nullable
    private Constellations.Sky sky;
    /** 水晶の弾けで傷を与える時に使う技(踏み鳴らし)。buildMoves で入れる(初期化子を付けない)。 */
    private Move starMove;

    public StarRam(EntityType<? extends StarRam> type, Level level) {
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
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 7.0;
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
        return Mmmo.id("star_ram_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.STARS, position().add(0, 3.0, 0), 6.0, COLOR);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        Entity a = source.getEntity();
        if (a == null || !"back".equals(directionOf(source))) return 1F;
        return exposed() ? EXPOSED_MULT : BACK_MULT;
    }

    private static StarRam self(MmmoMob m) {
        return (StarRam) m;
    }

    // ---- 星の水晶

    /** 今の水晶(居る分だけ。古い順)。 */
    public List<StarCrystal> crystals() {
        List<StarCrystal> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (UUID id : crystals) if (sl.getEntity(id) instanceof StarCrystal c && c.isAlive()) out.add(c);
        return out;
    }

    /** 水晶を 1 本刺す(数が上限なら刺さない)。刺したら true。 */
    public boolean plantCrystal(Vec3 at) {
        if (!(level() instanceof ServerLevel sl) || crystals().size() >= MAX_CRYSTALS) return false;
        StarCrystal c = ModEntityTypes.STAR_CRYSTAL.get().create(sl);
        if (c == null) return false;
        c.moveTo(at.x, at.y, at.z, getRandom().nextFloat() * 360F, 0F);
        c.setOwner(getUUID());
        if (!sl.addFreshEntity(c)) return false;
        crystals.add(c.getUUID());
        crystalBorn.add(level().getGameTime());
        return true;
    }

    /** 星座の柱を落とす前に、柱の数だけ場所を空ける(古い水晶から割る)。 */
    private void makeRoom(int n) {
        List<StarCrystal> cs = crystals();
        for (int i = 0; i < cs.size() && cs.size() - i > MAX_CRYSTALS - n; i++) shatter(cs.get(i));
    }

    /** 水晶を割る(突進が当たった・弾けた)。 */
    private void shatter(StarCrystal c) {
        int i = crystals.indexOf(c.getUUID());
        if (i >= 0) {
            crystals.remove(i);
            crystalBorn.remove(i);
        }
        Moves.fx(this, MobFx.Kind.BURST, c.position().add(0, 1.0, 0), 2.0, COLOR);
        Moves.sound(this, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6F, 0.8F);
        c.discard();
    }

    /** 水晶の寿命: 弾ける前に円を見せ、時刻が来たら周りを打って割れる。消えた水晶は忘れる。 */
    private void tickCrystals() {
        if (!(level() instanceof ServerLevel sl)) return;
        long now = level().getGameTime();
        for (int i = crystals.size() - 1; i >= 0; i--) {
            if (!(sl.getEntity(crystals.get(i)) instanceof StarCrystal c) || !c.isAlive()) {
                crystals.remove(i);
                crystalBorn.remove(i);
                continue;
            }
            long age = now - crystalBorn.get(i);
            if (age == STAR_LIFE - BURST_WARN) Telegraphs.show(this, Area.circle(c.position(), BURST_R), BURST_WARN);
            if (age >= STAR_LIFE) {
                if (starMove != null)
                    for (LivingEntity e : Moves.foes(this, c.position(), BURST_R)) Moves.hit(this, starMove, e, Moves.atk(this, 0.9F), Moves.flat(c.position(), e.position()).scale(0.5), 0.3);
                shatter(c);
            }
        }
    }

    /** 突進の先に水晶があれば、角が刺さってダウンする(水晶は割れる)。刺さったら true(GameTest からも呼ぶ)。星座の鎖の錨も同じ(割れて、つながれた人が外れる)。 */
    public boolean hornIntoCrystal() {
        Vec3 tip = position().add(moveVec().scale(1.2 * BOSS_GROW));
        for (com.mmmo.mob.prop.IceProp a : new ArrayList<>(anchors)) {
            if (!a.isAlive() || horizontal(tip, a.position()) > CRYSTAL_HIT) continue;
            freeChain(a, true);
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.6, COLOR);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 1.2F);
            setMoveVec(Vec3.ZERO);
            down();
            return true;
        }
        for (StarCrystal c : crystals()) {
            if (horizontal(tip, c.position()) > CRYSTAL_HIT) continue;
            shatter(c);
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.6, COLOR);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 1.2F);
            setMoveVec(Vec3.ZERO);
            down();
            return true;
        }
        return false;
    }

    private static boolean behind(MmmoMob m, LivingEntity t) {
        return Moves.flat(m.position(), t.position()).dot(Moves.facing(m)) < -0.5;
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) tickCrystals();
        if (level() instanceof ServerLevel sl) tickRaidChains(sl);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide || reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER) return;
        for (StarCrystal c : crystals()) c.discard();
        for (com.mmmo.mob.prop.IceProp a : anchors) a.discard();
        anchors.clear();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        endShower();
        if (level() instanceof ServerLevel sl && !summoned() && com.mmmo.world.ModDimensions.isWorld(sl)) com.mmmo.world.StarRamNight.onDefeated(sl);   // レイドの場の大角羊は牧場の主と別
    }

    /** 相手へ向き直って、突進の直線を見せる。 */
    private void aimCharge(Move move, LivingEntity t, int ticks) {
        float yaw = Area.yawOf(Moves.flat(position(), t.position()));
        setYRot(yaw);
        yBodyRot = yaw;
        show(Area.line(feet(), yaw, move.runLen(this), CHARGE_HALF), ticks);
    }

    /** 突進の 1 tick: 前へ走り、当たった相手を 1 回だけ打つ。水晶か壁に当たるとダウン。 */
    private void dashStep(Move move, int k) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), CHARGE_SPEED);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.DUST, position(), 1.4, 0x6A6A8A);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.2 * BOSS_GROW)), CHARGE_HALF + 0.4 * BOSS_GROW))
            if (markOnce("c" + e.getId())) Moves.hit(this, move, e, Moves.atk(this, 1.5F), moveVec().scale(1.1), 0.4);
        if (hornIntoCrystal()) return;
        if (horizontalCollision && k > 2) {
            Moves.fx(this, MobFx.Kind.STARS, position().add(0, 2.0 * BOSS_GROW, 0), 1.2);
            Moves.sound(this, SoundEvents.ANVIL_LAND, 0.6F, 0.6F);
            setMoveVec(Vec3.ZERO);
            down();
        }
    }

    @Override
    protected List<Move> buildMoves() {
        Move butt = Move.of("butt").range(0, BUTT_R).cooldown(40).weight(4).timing(20, 4, 16).grade(HitGrade.HEAVY).noAim();
        butt.onStart((m, t) -> {
            self(m).show(Area.fan(self(m).feet(), m.getYRot(), BUTT_R, BUTT_HALF), self(m).windup(butt));
            Moves.sound(m, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 1.2F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, butt, e, Moves.atk(m, 1.3F), Moves.facing(m).scale(0.9), 0.3);
            Moves.sound(m, SoundEvents.GOAT_RAM_IMPACT, 1.6F, 0.6F);
        });
        Move toss = Move.of("toss").range(0, TOSS_R).cooldown(50).weight(3).timing(18, 4, 14).grade(HitGrade.HEAVY).noAim();
        toss.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), TOSS_R, TOSS_HALF), self(m).windup(toss)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, toss, e, Moves.atk(m, 1.1F), Moves.facing(m).scale(0.3), 0.9);
                    Moves.sound(m, SoundEvents.GOAT_HORN_BREAK, 1.2F, 0.8F);
                });
        Move charge = Move.of("charge").range(5 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.2 * BOSS_GROW, CHARGE_HALF + 0.4 * BOSS_GROW).cooldown(120).weight(4).timing(26, 24, 34).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        charge.onStart((m, t) -> {
            self(m).aimCharge(charge, t, self(m).windup(charge));
            Moves.sound(m, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 1.6F, 0.5F);
        }).onFire((m, t) -> m.setMoveVec(Vec3.directionFromRotation(0F, self(m).areas.get(0).yaw())))
                .active((m, t, k) -> self(m).dashStep(charge, k));
        Move kick = Move.of("kick").range(0, KICK_R).cooldown(50).weight(3).timing(16, 4, 16).grade(HitGrade.HEAVY).noAim()
                .when((m, t) -> behind(m, t));
        kick.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot() + 180F, KICK_R, KICK_HALF), self(m).windup(kick)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, kick, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(-1.0), 0.3);
                    Moves.sound(m, SoundEvents.HORSE_ANGRY, 1.2F, 0.7F);
                });
        Move stamp = Move.of("stamp").range(0, STAR_RANGE).cooldown(140).weight(4).timing(22, 22, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        starMove = stamp;
        stamp.onFire((m, t) -> {
            StarRam s = self(m);
            for (Vec3 p : s.spots(t, phase2(m) ? STARS2 : STARS, STAR_SPREAD, STAR_RANGE)) s.show(Area.circle(p, STAR_R), STAR_FALL);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), 3.0 * BOSS_GROW, COLOR);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.4F);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 2.0F, 0.6F);
        }).active((m, t, k) -> {
            if (k != STAR_FALL) return;
            StarRam s = self(m);
            for (Area a : s.areas) {
                Moves.quake(m, stamp, a.origin(), STAR_R, Moves.atk(m, 1.0F), 0.3, 0.3, null, 0);
                Moves.fx(m, MobFx.Kind.STARS, a.origin(), STAR_R, COLOR);
                s.plantCrystal(a.origin());
            }
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_PLACE, 2.0F, 0.6F);
        });
        Move leap = Move.of("leap").range(4 * BOSS_GROW, 12 * BOSS_GROW).cooldown(120).weight(2).timing(24, 8, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        leap.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), LEAP_R), self(m).windup(leap) + 7))
                .onFire((m, t) -> {
                    Vec3 to = self(m).areas.get(0).origin();
                    Moves.leapAt(m, to, Math.sqrt(m.distanceToSqr(to)) / 8.0, 0.35);
                    Moves.sound(m, SoundEvents.GOAT_LONG_JUMP, 1.6F, 0.6F);
                }).active((m, t, k) -> {
                    if (k != 7) return;
                    Area a = self(m).areas.get(0);
                    Moves.quake(m, leap, a.origin(), LEAP_R, Moves.atk(m, 1.4F), 0.6, 0.4, ModEffects.STUN, 10);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), LEAP_R, COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.9F);
                });
        Move lines = Move.of("lines").range(0, SKY_R).cooldown(240).weight(3).timing(24, 24, 18).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        lines.onStart((m, t) -> {
            StarRam s = self(m);
            s.sky = Constellations.ALL.get(m.getRandom().nextInt(Constellations.ALL.size()));
            s.pending.clear();
            for (Vec3 o : Constellations.layout(s.sky, SKY_R)) s.pending.add(s.feet().add(o));
            for (Vec3 p : s.pending) s.show(Area.circle(p, PILLAR_R), s.windup(lines));
            for (net.minecraft.world.entity.player.Player p : m.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, m.getBoundingBox().inflate(SKY_R * 2)))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.star_ram.sky",
                        net.minecraft.network.chat.Component.translatable("mmmo.star_ram.sky." + s.sky.id())), true);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 2.0F, 1.2F);
        }).onFire((m, t) -> {
            // 柱が落ちる: 円の中を打ち、柱(星の水晶)が刺さる。続けて星座の線を見せる
            StarRam s = self(m);
            s.makeRoom(s.pending.size());
            for (Vec3 p : s.pending) {
                Moves.quake(m, lines, p, PILLAR_R, Moves.atk(m, 0.9F), 0.4, 0.3, null, 0);
                Moves.fx(m, MobFx.Kind.STARS, p, PILLAR_R, COLOR);
                s.plantCrystal(p);
            }
            if (s.sky != null)
                for (int[] e : s.sky.lines()) {
                    Vec3 a = s.pending.get(e[0]), b = s.pending.get(e[1]);
                    Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
                    s.show(Area.line(a, Area.yawOf(d.normalize()), d.length(), LINE_HALF), LINE_WARN);
                }
            Moves.sound(m, SoundEvents.AMETHYST_CLUSTER_PLACE, 2.0F, 0.5F);
        }).active((m, t, k) -> {
            if (k != LINE_WARN) return;
            StarRam s = self(m);
            for (int i = s.pending.size(); i < s.areas.size(); i++) {
                Area a = s.areas.get(i);
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("l" + e.getId())) Moves.hit(m, lines, e, Moves.atk(m, 1.2F), Vec3.ZERO, 0.2);
                Moves.fx(m, MobFx.Kind.GUST, a.origin(), 2.0, COLOR);
            }
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 1.6F, 1.6F);
        });
        Move meteor = Move.of("meteor").range(0, STAR_RANGE).cooldown(260).weight(2).timing(26, 40, 18).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim()
                .stance(Stance.CHARGE).when((m, t) -> phase2(m));
        meteor.onStart((m, t) -> {
            StarRam s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, METEORS, METEOR_SPREAD, STAR_RANGE));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 2.0F, 0.5F);
        }).active((m, t, k) -> {
            StarRam s = self(m);
            int i = k / METEOR_STEP;
            if (k % METEOR_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), METEOR_R), METEOR_FALL);
            int land = k - METEOR_FALL;
            if (land >= 0 && land % METEOR_STEP == 0 && land / METEOR_STEP < s.areas.size()) {
                Area a = s.areas.get(land / METEOR_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, meteor, e, Moves.atk(m, 0.8F), Vec3.ZERO, 0.2);
                }
                Moves.fx(m, MobFx.Kind.STARS, a.origin(), METEOR_R, COLOR);
                Moves.sound(m, SoundEvents.FIREWORK_ROCKET_BLAST, 1.2F, 1.4F);
            }
        });
        return List.of(butt, toss, charge, kick, stamp, leap, lines, meteor, roarMove(COLOR));
    }

    // ---- レイドの大技(2026-11-25。依頼者の決定: 流星群 = 避け続ける、星座の鎖 = 星の水晶につながれる・水晶を壊すか、羊の突進を水晶へ誘って割ると外れる)
    /**
     * 流星群(動き raid_shower。時刻は表から: 溜め 40・発動 216・硬直 30): 流星の波が 3 回、場を渡る。円(半径 SHOWER_R_HIT)が MobFx.METEOR_TICKS 前に出て、そこへ落ちる。
     * 1 波目 = 場を横切る列(互い違い)、2 波目 = 真ん中から外へ巻く 3 本の渦、3 波目 = 別の向きから速い列。3 波目には、人の居る所へ金の火球(半径 FIREBALL_R。MobFx.FIREBALL_TICKS 前に円)が
     * FIREBALLS 回落ちる。同じ波の流星は同じ向きから平行に落ちる(流星群は空の 1 点 = 放射点から飛んで来るように見える)。波ごとに、落ちた所のいくつかに星の水晶が残る(SHOWER_CRYSTALS 本まで)。
     * 星座の鎖(動き raid_chain。溜め 30・発動 28・硬直 22): 狙われた人(3 人につき 1 人・CHAIN_MAX まで・全員はつながない。1 人の時はその人)に印が付き、発動でその人のそばへ星の水晶(錨。mob/prop/IceProp の CHAIN)が落ちて、
     * 鎖でつながれる。つながれた人は錨から CHAIN_LEN より離れられない(引き戻される)。錨を誰かが壊すか、羊の突進が錨に当たる(角が刺さってダウン。hornIntoCrystal)と外れる。
     * CHAIN_LIFE の間に外れないと星が弾け、つながれた人は最大体力の CHAIN_FAIL の傷。錨の体力 = 主の最大体力の CHAIN_HP ÷ 参加者の数。流星群と鎖は同時に出さない。
     * 数値・波の形・出る体力は私の判断の初期値。
     */
    public static final int SHOWER_COOLDOWN = 1500, SHOWER_CRYSTALS = 2, FIREBALLS = 3, FIREBALL_EVERY = 16, CHAIN_COOLDOWN = 1300, CHAIN_LIFE = 260, CHAIN_MAX = 4, CHAIN_FALL = 20;
    public static final float SHOWER_AT = 0.85F, SHOWER_ATK = 1.2F, FIREBALL_ATK = 1.8F, CHAIN_AT = 0.7F, CHAIN_HP = 0.012F, CHAIN_FAIL = 0.6F;
    public static final double SHOWER_R = 30, SHOWER_R_HIT = 2.8, FIREBALL_R = 4.5, CHAIN_LEN = 4.5, CHAIN_REACH = 60, CHAIN_NEAR = 2.5, CHAIN_MARK = 1.3;
    /** 波の始まり(発動からの tick)。 */
    public static final int[] WAVE_AT = {0, 70, 140};

    /** 流星 1 つ: 着く時刻(発動からの tick。円はその MobFx.METEOR_TICKS 前に出る)・場の真ん中からの場所・どの波か。 */
    public record Drop(int tick, double x, double z, int wave) {}

    private Vec3 raidAt = Vec3.ZERO;
    private final List<Drop> drops = new ArrayList<>();
    private final float[] waveYaw = new float[WAVE_AT.length];
    private final List<long[]> fireballs = new ArrayList<>();
    private final List<Vec3> fireballAt = new ArrayList<>();
    private int showerK = Integer.MAX_VALUE;
    private final List<com.mmmo.mob.prop.IceProp> anchors = new ArrayList<>();
    private final List<UUID> chainMarks = new ArrayList<>();
    private final List<Vec3> chainSpots = new ArrayList<>();
    private int chainMarking;
    private Move showerMove;

    /** 場の真ん中(レイド専用の次元なら場の真ん中、違えば自分の足元)。 */
    private Vec3 raidCenter() {
        if (com.mmmo.world.ModDimensions.isRaid(level())) {
            Vec3 c = com.mmmo.world.Raids.PASTURE.arena.center();
            return new Vec3(c.x, getY(), c.z);
        }
        return position();
    }

    private List<LivingEntity> raidFoes(double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(raidAt, raidAt).inflate(r, 12, r),
                e -> Moves.foe(this, e) && horizontal(raidAt, e.position()) <= r);
    }

    /** 場を横切る列の波(純関数): 進む向き ang(ラジアン)へ、step ごとの列。列の中は gap おきで、列ごとに半分ずらす(互い違い)。列 1 本につき every tick。 */
    public static List<Drop> sweepWave(net.minecraft.util.RandomSource r, double ang, double step, double gap, int every, int at, int wave) {
        List<Drop> out = new ArrayList<>();
        double dx = Math.cos(ang), dz = Math.sin(ang);
        int row = 0;
        for (double s = -SHOWER_R + 2; s <= SHOWER_R - 2; s += step, row++) {
            for (double l = -SHOWER_R + (row % 2) * gap * 0.5; l <= SHOWER_R; l += gap) {
                double x = dx * s - dz * l + (r.nextDouble() - 0.5) * 1.2, z = dz * s + dx * l + (r.nextDouble() - 0.5) * 1.2;
                if (x * x + z * z <= SHOWER_R * SHOWER_R) out.add(new Drop(at + row * every, x, z, wave));
            }
        }
        return out;
    }

    /** 真ん中から外へ巻く渦の波(純関数): arms 本の腕。外ほど間が開くので、外の方は腕の間にもう 1 つ足す。 */
    public static List<Drop> spiralWave(net.minecraft.util.RandomSource r, double ang, int arms, int every, int at, int wave) {
        List<Drop> out = new ArrayList<>();
        for (int i = 0; 4 + 2.1 * i <= SHOWER_R; i++) {
            double rho = 4 + 2.1 * i;
            for (int a = 0; a < arms; a++) {
                double th = ang + Math.PI * 2 * a / arms + i * 0.42;
                out.add(new Drop(at + i * every, Math.cos(th) * rho, Math.sin(th) * rho, wave));
                if (rho > 13) out.add(new Drop(at + i * every + 2, Math.cos(th + 0.26) * (rho + 1.2), Math.sin(th + 0.26) * (rho + 1.2), wave));
            }
        }
        return out;
    }

    /** 流星群の 3 波を決める。波ごとに落ちて来る向き(放射点)が違う。 */
    public void planShower(net.minecraft.util.RandomSource r) {
        drops.clear();
        fireballs.clear();
        fireballAt.clear();
        double a = r.nextDouble() * Math.PI * 2;
        drops.addAll(sweepWave(r, a, 5.4, 7.6, 5, WAVE_AT[0] + MobFx.METEOR_TICKS, 0));
        drops.addAll(spiralWave(r, r.nextDouble() * Math.PI * 2, 3, 4, WAVE_AT[1] + MobFx.METEOR_TICKS, 1));
        double b = a + Math.toRadians(70 + r.nextDouble() * 40) * (r.nextBoolean() ? 1 : -1);
        drops.addAll(sweepWave(r, b, 5.4, 7.6, 4, WAVE_AT[2] + MobFx.METEOR_TICKS, 2));
        waveYaw[0] = Area.yawOf(new Vec3(Math.cos(a), 0, Math.sin(a)));
        waveYaw[1] = r.nextFloat() * 360F;
        waveYaw[2] = Area.yawOf(new Vec3(Math.cos(b), 0, Math.sin(b)));
        showerK = -1;
    }

    public List<Drop> drops() {
        return drops;
    }

    /** 流星群が終わる時刻(発動からの tick。最後の流星・火球が落ち切るまで)。 */
    public int showerEnd() {
        int end = WAVE_AT[2] + 10 + (FIREBALLS - 1) * FIREBALL_EVERY + MobFx.FIREBALL_TICKS;
        for (Drop d : drops) end = Math.max(end, d.tick());
        return end;
    }

    public boolean showerOn() {
        return showerK < showerEnd();
    }

    /** テスト用: 場の真ん中を決める。 */
    public void setRaidSpot(Vec3 at) {
        raidAt = at;
    }

    /** 流星群の進み(発動から k tick 目)。who = 場に居る相手。当たった数。 */
    public int tickShower(ServerLevel sl, int k, java.util.Collection<? extends LivingEntity> who) {
        showerK = k;
        int hits = 0, planted = 0;
        boolean landed = false;
        for (Drop d : drops) {
            Vec3 at = raidAt.add(d.x(), 0, d.z());
            if (k == d.tick() - MobFx.METEOR_TICKS) {
                Telegraphs.show(this, Area.circle(at, SHOWER_R_HIT / sizeScale()), MobFx.METEOR_TICKS);
                MobFx.playFar(sl, MobFx.Kind.METEOR_FALL, at, waveYaw[d.wave()], SHOWER_R_HIT, COLOR);
            } else if (k == d.tick()) {
                landed = true;
                for (LivingEntity e : who) {
                    if (horizontal(at, e.position()) > SHOWER_R_HIT) continue;
                    hits++;
                    e.invulnerableTime = 0;
                    if (showerMove != null) Moves.hit(this, showerMove, e, Moves.atk(this, SHOWER_ATK), Moves.flat(at, e.position()).scale(0.4), 0.3);
                }
                // 波ごとに、いくつかは星の水晶になって残る(突進を誘える)
                if (planted < 1 && getRandom().nextInt(12) == 0 && waveCrystals[d.wave()] < SHOWER_CRYSTALS && plantCrystal(at)) {
                    waveCrystals[d.wave()]++;
                    planted++;
                }
            }
        }
        if (landed && k % 2 == 0) sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.FIREWORK_ROCKET_BLAST, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.7F + getRandom().nextFloat() * 0.5F);
        for (int w = 0; w < WAVE_AT.length; w++)
            if (k == WAVE_AT[w]) sl.playSound(null, raidAt.x, raidAt.y, raidAt.z, SoundEvents.AMETHYST_BLOCK_RESONATE, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.5F + 0.2F * w);
        // 金の火球: 3 波目の間、人の居る所へ
        for (int i = 0; i < FIREBALLS; i++) {
            if (k != WAVE_AT[2] + 10 + i * FIREBALL_EVERY) continue;
            List<LivingEntity> list = new ArrayList<>(who);
            if (list.isEmpty()) break;
            LivingEntity e = list.get(getRandom().nextInt(list.size()));
            Vec3 at = new Vec3(e.getX(), raidAt.y, e.getZ());
            fireballs.add(new long[] {k + MobFx.FIREBALL_TICKS});
            fireballAt.add(at);
            Telegraphs.show(this, Area.circle(at, FIREBALL_R / sizeScale()), MobFx.FIREBALL_TICKS);
            MobFx.playFar(sl, MobFx.Kind.FIREBALL_FALL, at, waveYaw[2], FIREBALL_R, 0xFFC860);
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.5F);
        }
        for (int i = fireballs.size() - 1; i >= 0; i--) {
            if (k < fireballs.get(i)[0]) continue;
            Vec3 at = fireballAt.get(i);
            for (LivingEntity e : who) {
                if (horizontal(at, e.position()) > FIREBALL_R) continue;
                hits++;
                e.invulnerableTime = 0;
                if (showerMove != null) Moves.hit(this, showerMove, e, Moves.atk(this, FIREBALL_ATK), Moves.flat(at, e.position()).scale(0.9), 0.6);
            }
            plantCrystal(at);
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.7F);
            fireballs.remove(i);
            fireballAt.remove(i);
        }
        return hits;
    }

    private final int[] waveCrystals = new int[WAVE_AT.length];

    /** 流星群を止める(終わった・途中で止められた)。途中なら空が晴れる。 */
    public void endShower() {
        if (showerOn() && level() instanceof ServerLevel sl) MobFx.playFar(sl, MobFx.Kind.SKY_CLEAR, raidAt, 0F, SHOWER_R, COLOR);
        showerK = Integer.MAX_VALUE;
        drops.clear();
        fireballs.clear();
        fireballAt.clear();
    }

    /** 鎖でつなぐ人数(純関数): 3 人につき 1 人(CHAIN_MAX まで)。2 人以上なら必ず 1 人は自由に残す。1 人の時はその人。 */
    public static int chainCount(int players) {
        if (players <= 1) return Math.max(0, players);
        return Math.min(players - 1, Math.min(CHAIN_MAX, Math.max(1, players / 3)));
    }

    public int chainsNow() {
        return anchors.size();
    }

    /** 鎖の長さに収めた場所(純関数): 錨から len より離れていたら、錨と人を結ぶ線の上の len の所。収まっていれば null。 */
    @Nullable
    public static Vec3 leash(Vec3 anchor, Vec3 at, double len) {
        double dx = at.x - anchor.x, dz = at.z - anchor.z, d = Math.sqrt(dx * dx + dz * dz);
        if (d <= len) return null;
        return new Vec3(anchor.x + dx / d * (len - 0.2), at.y, anchor.z + dz / d * (len - 0.2));
    }

    /** 錨を落として、その人をつなぐ。 */
    @Nullable
    public com.mmmo.mob.prop.IceProp chainTo(ServerLevel sl, LivingEntity e, Vec3 spot) {
        com.mmmo.mob.prop.IceProp a = ModEntityTypes.ICE_PROP.get().create(sl);
        if (a == null) return null;
        a.setup(com.mmmo.mob.prop.IceProp.CHAIN, getMaxHealth() * CHAIN_HP / Math.max(1, raidPlayers()), CHAIN_LIFE, getUUID(), e.getUUID());
        a.setEnds(a, e);
        a.hold(e);
        a.moveTo(spot.x, spot.y, spot.z, 0F, 0F);
        if (!sl.addFreshEntity(a)) return null;
        anchors.add(a);
        Vec3 top = spot.add(0, 3.1, 0), d = e.position().add(0, e.getBbHeight() * 0.6, 0).subtract(top);
        MobFx.play(sl, MobFx.Kind.STAR_CHAIN, top, Area.yawOf(new Vec3(d.x, 0, d.z).normalize()), Math.max(1.0, d.length()), COLOR);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.6F);
        sl.playSound(null, spot.x, spot.y, spot.z, SoundEvents.AMETHYST_CLUSTER_PLACE, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.6F);
        if (e instanceof net.minecraft.server.level.ServerPlayer p) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.raid.chain.self"), false);
        return a;
    }

    /** 鎖を外す(錨が割れる)。byHorn = 羊の角が刺さって割れた。 */
    private void freeChain(com.mmmo.mob.prop.IceProp a, boolean byHorn) {
        anchors.remove(a);
        if (level() instanceof ServerLevel sl) {
            a.shatter(sl, 1.4);
            if (a.heldEntity(sl) instanceof LivingEntity e)
                com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable(byHorn ? "mmmo.raid.chain.horn" : "mmmo.raid.chain.free", e.getDisplayName()));
        }
        a.discard();
    }

    /** 鎖の印・鎖の進み(毎 tick)。 */
    public void tickRaidChains(ServerLevel sl) {
        if (chainMarking > 0) {
            if (chainMarking % 4 == 0) for (UUID id : chainMarks) if (sl.getEntity(id) instanceof LivingEntity e && e.isAlive())
                Telegraphs.show(this, Area.circle(e.position(), CHAIN_MARK / sizeScale()), 5);
            chainMarking--;
        }
        for (java.util.Iterator<com.mmmo.mob.prop.IceProp> it = anchors.iterator(); it.hasNext(); ) {
            com.mmmo.mob.prop.IceProp a = it.next();
            LivingEntity e = a.heldEntity(sl);
            if (!a.isAlive() || a.isRemoved()) {
                it.remove();
                continue;
            }
            if (e == null || !e.isAlive() || com.mmmo.world.Raids.isDowned(e.getUUID())) {
                a.discard();
                it.remove();
                continue;
            }
            if (a.tickCount >= CHAIN_LIFE) {
                // 時間切れ: 星が弾ける
                e.invulnerableTime = 0;
                e.hurt(damageSources().indirectMagic(a, this), e.getMaxHealth() * CHAIN_FAIL);
                MobFx.play(sl, MobFx.Kind.BURST, e.position().add(0, 1.0, 0), 3.0, 0xFFC860);
                com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.chain.fail", e.getDisplayName()));
                a.shatter(sl, 1.4);
                a.discard();
                it.remove();
                continue;
            }
            Vec3 back = leash(a.position(), e.position(), CHAIN_LEN);
            if (back != null) {
                e.teleportTo(back.x, back.y, back.z);
                e.setPos(back.x, back.y, back.z);      // 通信の無い人(テスト用)でも場所が変わるように
                e.setDeltaMovement(Vec3.ZERO);
                e.hurtMarked = true;
                if (a.tickCount % 6 == 0) sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.CHAIN_HIT, net.minecraft.sounds.SoundSource.HOSTILE, 1.5F, 1.4F);
            }
        }
    }

    /** 錨が壊された(mob/prop/IceProp から)。 */
    @Override
    public void onPropBroken(com.mmmo.mob.prop.IceProp prop, @Nullable net.minecraft.world.entity.player.Player by) {
        anchors.remove(prop);
        if (level() instanceof ServerLevel sl && prop.heldEntity(sl) instanceof LivingEntity e)
            com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.chain.free", e.getDisplayName()));
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new ArrayList<>(super.raidMoves());
        Move shower = Move.of("raid_shower").range(0, 60).cooldown(SHOWER_COOLDOWN).weight(4).timing(40, 216, 30).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR).when((m, t) -> self(m).raid() && self(m).anchors.isEmpty() && self(m).chainMarks.isEmpty() && m.getHealth() < m.getMaxHealth() * SHOWER_AT);
        shower.onStart((m, t) -> {
            StarRam s = self(m);
            var tm = shower.timing(m);
            s.raidAt = s.raidCenter();
            s.planShower(m.getRandom());
            java.util.Arrays.fill(s.waveCrystals, 0);
            if (m.level() instanceof ServerLevel sl) MobFx.playFar(sl, MobFx.Kind.STAR_SKY, s.raidAt, tm.windup() + s.showerEnd(), SHOWER_R, COLOR);
            com.mmmo.world.Raids.announce(s, net.minecraft.network.chat.Component.translatable("mmmo.raid.shower"));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 3F, 0.4F);
        }).active((m, t, k) -> {
            StarRam s = self(m);
            if (m.level() instanceof ServerLevel sl) s.tickShower(sl, k, s.raidFoes(SHOWER_R + 4));
        }).onEnd((m, t) -> self(m).endShower());
        showerMove = shower;
        out.add(shower);
        Move chain = Move.of("raid_chain").range(0, CHAIN_REACH).cooldown(CHAIN_COOLDOWN).weight(4).timing(30, 28, 22).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR).when((m, t) -> self(m).raid() && self(m).anchors.isEmpty() && self(m).chainMarks.isEmpty() && m.getHealth() < m.getMaxHealth() * CHAIN_AT);
        chain.onStart((m, t) -> {
            StarRam s = self(m);
            List<LivingEntity> foes = new ArrayList<>(Moves.foes(m, m.position(), CHAIN_REACH / m.sizeScale()));
            foes.removeIf(e -> !(e instanceof net.minecraft.world.entity.player.Player));
            java.util.Collections.shuffle(foes, new java.util.Random(m.getRandom().nextLong()));
            if (foes.size() > 1 && t != null && foes.remove(t)) foes.add(t);      // 今の相手(盾役)は後回し(突進を錨へ誘う役)
            int n = chainCount(foes.size());
            s.chainMarks.clear();
            s.chainSpots.clear();
            for (int i = 0; i < n; i++) s.chainMarks.add(foes.get(i).getUUID());
            s.chainMarking = chain.timing(m).windup();
            com.mmmo.world.Raids.announce(s, net.minecraft.network.chat.Component.translatable("mmmo.raid.chain"));
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_RESONATE, 3F, 1.3F);
        }).onFire((m, t) -> {
            // 錨の星が落ち始める: その人のそば(羊の側へ CHAIN_NEAR)に円
            StarRam s = self(m);
            if (!(m.level() instanceof ServerLevel sl)) return;
            s.chainSpots.clear();
            for (UUID id : s.chainMarks) {
                if (!(sl.getEntity(id) instanceof LivingEntity e) || !e.isAlive()) {
                    s.chainSpots.add(null);
                    continue;
                }
                Vec3 to = Moves.flat(e.position(), m.position());
                Vec3 spot = new Vec3(e.getX() + to.x * CHAIN_NEAR, e.getY(), e.getZ() + to.z * CHAIN_NEAR);
                s.chainSpots.add(spot);
                Telegraphs.show(m, Area.circle(spot, 1.2 / m.sizeScale()), CHAIN_FALL);
                MobFx.play(sl, MobFx.Kind.METEOR_FALL, spot, m.getYRot(), 1.2, COLOR);
            }
            s.chainMarking = 0;
        }).active((m, t, k) -> {
            if (k != CHAIN_FALL - 1) return;
            StarRam s = self(m);
            if (!(m.level() instanceof ServerLevel sl)) return;
            for (int i = 0; i < s.chainMarks.size() && i < s.chainSpots.size(); i++)
                if (s.chainSpots.get(i) != null && sl.getEntity(s.chainMarks.get(i)) instanceof LivingEntity e && e.isAlive()) s.chainTo(sl, e, s.chainSpots.get(i));
            s.chainMarks.clear();
            s.chainSpots.clear();
        }).onEnd((m, t) -> {
            self(m).chainMarks.clear();
            self(m).chainSpots.clear();
            self(m).chainMarking = 0;
        });
        out.add(chain);
        return out;
    }

    /** レイドの星降りの大角羊は、構え(予兆の赤が満ちるまで)を今の 6 割に(依頼者の決定 2026-11-26)。落ちてくる物の予兆(落ちる時間で決まる)は変えていない。 */
    public static final float RAID_WINDUP = 0.6F;

    @Override
    public float windupScale() {
        return raid() ? RAID_WINDUP : 1F;
    }
}
