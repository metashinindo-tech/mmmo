package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModEffects;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 氷晶の飛竜(氷の砦の主。Lv40。依頼者の決定 2026-11-14: 案 B)。鍵守りと契り、砦の地下で封印の鍵を守る白い飛竜。翼の膜は氷晶の板、背と冠は氷の結晶、
 * 尾の先は封印の鍵の形の氷塊。形と動きの部品は Modular Staves のファフニール(依頼者の MOD)を作り替えた(tools/dragon/gen_frost_wyvern.py)。
 * 技の考え方はイヴェルカーナ(尾の突き・足元への息で氷柱の輪・薙ぎ払いの息・地を走る氷柱・翼の突風・滑空・大技と後ろの安全な所)から借りた。
 * 技: 噛みつき(前の扇。パリィ可)/ 尾の突き(直線を 2 回、第二形態は 3 回。パリィ不可)/ 尾の薙ぎ(体の周りの円。攻めの構え)/ 氷の息(長い直線。凍え)/
 * 薙ぎ払いの息(広い扇。凍え)/ 氷柱の輪(足元へ息 → 内の輪・外の輪の順に氷柱。第二形態は 3 重)/ 氷柱の列(相手へ向かって氷柱が順に突き出す)/
 * 翼の突風(前の扇で押し返し、氷の塊が降る円)/ 滑空(第二形態。低く飛ぶ長い直線)/ 絶対零度(第二形態。溜めの構え。後ろの狭い扇だけが安全)/ 咆哮。
 * 弱点は頭(正面): 1.2 倍、第二形態 1.3 倍。崩れ・ダウン・滑空と絶対零度の後の隙は 2.0 倍。数値は私の判断の初期値。
 */
public class FrostWyvern extends AltarBoss implements com.mmmo.mob.prop.IceProp.Owner {

    public static final String ID = "frost_wyvern";
    public static final int COLOR = 0x8CE6FF;
    public static final double PHASE2 = 0.15;
    public static final float FRONT_MULT = 1.2F, FRONT_MULT2 = 1.3F, EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("glide", "absolute_zero");
    public static final double BITE_R = 4.5 * BOSS_GROW, BITE_HALF = 40, STAB_LEN = 7 * BOSS_GROW, STAB_HALF = 0.9 * BOSS_GROW, SWEEP_R = 5.5 * BOSS_GROW;
    public static final double BREATH_LEN = 14 * BOSS_GROW, BREATH_HALF = 1.5 * BOSS_GROW, FAN_R = 12 * BOSS_GROW, FAN_HALF = 70;
    public static final double RING_STEP = 3 * BOSS_GROW, RING_IN = 2 * BOSS_GROW, PILLAR_R = 1.6 * BOSS_GROW, PILLAR_GAP = 2.2 * BOSS_GROW;
    public static final double GUST_R = 9 * BOSS_GROW, GUST_HALF = 50, CHUNK_R = 1.8 * BOSS_GROW, GLIDE_LEN = 14 * BOSS_GROW, GLIDE_HALF = 2 * BOSS_GROW, GLIDE_SPEED = 0.7;
    public static final double ZERO_R = 16 * BOSS_GROW, ZERO_HALF = 150;
    /** 尾の突きの間隔(tick)、息の脈の間隔、氷柱の輪の間隔、氷柱の列の数と間隔、氷の塊の数と落ちる tick、凍えの長さ。 */
    public static final int STAB_STEP = 8, BREATH_STEP = 4, RING_DELAY = 6, RING_GAP = 8, PILLARS = 7, PILLAR_STEP = 2, PILLAR_DELAY = 4, CHUNKS = 6, CHUNK_FALL = 12,
            FREEZE_TICKS = 40;

    public FrostWyvern(EntityType<? extends FrostWyvern> type, Level level) {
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
        return 4.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.WHITE : BossEvent.BossBarColor.BLUE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("frost_wyvern_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.GUST, position(), 7.0, COLOR);
        ice(MobFx.Kind.FROST_NOVA, position(), 0F, 9.0);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        if (exposed()) return EXPOSED_MULT;
        if (!"front".equals(directionOf(source))) return 1F;
        return phase() == 2 ? FRONT_MULT2 : FRONT_MULT;
    }

    private static FrostWyvern self(MmmoMob m) {
        return (FrostWyvern) m;
    }

    /** 氷の当たり: 打って、凍えを付ける。 */
    private void frost(Move move, LivingEntity e, float mult, Vec3 push, double lift, int freeze) {
        if (freeze > 0) Moves.hit(this, move, e, Moves.atk(this, mult), push, lift, ModEffects.FREEZE, freeze);
        else Moves.hit(this, move, e, Moves.atk(this, mult), push, lift);
    }

    /** 氷のエフェクト(向き yaw を使う物・長さを入れる物は、ここから直に送る)。size は体の大きさで広げる(赤いエリアと揃える)。 */
    private void ice(MobFx.Kind kind, Vec3 at, float yaw, double size) {
        if (level() instanceof ServerLevel sl) MobFx.play(sl, kind, at, yaw, size * fxScale() * sizeScale(), COLOR);
    }

    /** 範囲から氷柱が突き出す: 中の相手を打ち上げる。輪の形は、輪に沿って結晶の房を並べる。 */
    private void erupt(Move move, Area a, float mult) {
        for (LivingEntity e : Moves.foesIn(this, a)) {
            e.invulnerableTime = 0;
            frost(move, e, mult, Moves.flat(a.origin(), e.position()).scale(0.3), 0.55, 20);
        }
        if (a.shape() == Area.Shape.RING) {
            double s = sizeScale(), mid = (a.a() + a.b()) * 0.5 * s, w = (a.a() - a.b()) * 0.5;
            int n = Math.max(5, (int) Math.round(mid * 2 * Math.PI / Math.max(2.0, w * s * 2.6)));
            double off = getRandom().nextDouble() * Math.PI * 2;
            for (int i = 0; i < n; i++) {
                double ang = off + Math.PI * 2 * i / n;
                ice(MobFx.Kind.ICE_ERUPT, a.origin().add(Math.cos(ang) * mid, 0, Math.sin(ang) * mid), 0F, w * 0.9);
            }
        } else ice(MobFx.Kind.ICE_ERUPT, a.origin(), 0F, Math.max(1.2, a.a()));
        Moves.sound(this, SoundEvents.GLASS_BREAK, 1F, 0.6F);
        Moves.sound(this, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6F, 0.7F);
    }

    /** 直線に飛ぶ 1 tick(滑空): 前の相手を 1 回だけ打つ。壁に当たると止まる。 */
    private void runStep(Move move, int k, double speed, double half, float mult) {
        if (moveVec() == Vec3.ZERO) return;
        Moves.dash(this, moveVec(), speed);
        setYRot(Area.yawOf(moveVec()));
        if (k % 3 == 0) Moves.fx(this, MobFx.Kind.GUST, position(), 1.6, COLOR);
        if (k % 2 == 0) ice(MobFx.Kind.FROST_TRAIL, position(), 0F, half * 0.9);
        for (LivingEntity e : Moves.lane(this, areas, position().add(moveVec().scale(1.3 * BOSS_GROW)), half + 0.3 * BOSS_GROW))
            if (markOnce("g" + e.getId())) frost(move, e, mult, moveVec().scale(1.0), 0.4, 20);
        if (horizontalCollision && k > 2) setMoveVec(Vec3.ZERO);
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, BITE_R).cooldown(30).weight(4).timing(12, 4, 12).grade(HitGrade.HEAVY).noAim();
        bite.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BITE_R, BITE_HALF), self(m).windup(bite)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(bite, e, 1.2F, Moves.facing(m).scale(0.3), 0.2, 0);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.5F);
                });
        // 尾の突き: 体を横へ向けて尾を持ち上げ、相手へ向かって突く。発動の中でもう一度(第二形態は 2 度)狙い直して突く
        Move stab = Move.of("tail_stab").range(0, STAB_LEN).cooldown(70).weight(3).timing(18, 16, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        stab.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), STAB_LEN, STAB_HALF), self(m).windup(stab)))
                .active((m, t, k) -> {
                    FrostWyvern w = self(m);
                    int n = phase2(m) ? 3 : 2;
                    int i = k / STAB_STEP;
                    if (i >= n) return;
                    if (k % STAB_STEP == 0) {
                        Area a = w.areas.get(w.areas.size() - 1);
                        for (LivingEntity e : Moves.foesIn(m, a)) {
                            e.invulnerableTime = 0;
                            w.frost(stab, e, 1.1F, Moves.flat(m.position(), e.position()).scale(0.6), 0.25, 0);
                        }
                        Moves.fx(m, MobFx.Kind.SWEEP, m.position(), STAB_LEN * 0.6, COLOR);
                        w.ice(MobFx.Kind.FROST_TRAIL, w.ahead(STAB_LEN * 0.85 * m.sizeScale()), 0F, 1.4);
                        Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.2F, 0.6F);
                        // 次の突きの狙い直し(赤いエリアは次の突きまで)
                        if (i + 1 < n && t != null && t.isAlive()) {
                            m.setYRot(Area.yawOf(Moves.flat(m.position(), t.position())));
                            w.show(Area.line(w.feet(), m.getYRot(), STAB_LEN, STAB_HALF), STAB_STEP);
                        }
                    }
                });
        Move sweep = Move.of("tail_sweep").range(0, SWEEP_R).cooldown(80).weight(3).timing(16, 6, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), SWEEP_R), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) self(m).frost(sweep, e, 1.1F, Moves.flat(m.position(), e.position()).scale(0.9), 0.25, 0);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R, COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
                });
        Move breath = Move.of("breath").range(3 * BOSS_GROW, BREATH_LEN).cooldown(140).weight(3).timing(24, 20, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        breath.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), BREATH_LEN, BREATH_HALF), self(m).windup(breath)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        self(m).frost(breath, e, 0.45F, Moves.facing(m).scale(0.15), 0.02, FREEZE_TICKS);
                    }
                    self(m).ice(MobFx.Kind.FROST_BREATH, self(m).ahead(2.0 * m.sizeScale()), m.getYRot(), BREATH_LEN);
                    Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 1.5F, 0.6F);
                });
        Move fan = Move.of("sweep_breath").range(0, FAN_R).cooldown(170).weight(2).timing(22, 24, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR).noAim();
        fan.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), FAN_R, FAN_HALF), self(m).windup(fan)))
                .active((m, t, k) -> {
                    if (k % BREATH_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        self(m).frost(fan, e, 0.4F, Vec3.ZERO, 0.02, FREEZE_TICKS);
                    }
                    double sw = Math.toRadians(-FAN_HALF + 2 * FAN_HALF * k / 24.0);
                    Vec3 dir = Moves.facing(m).yRot((float) -sw);
                    self(m).ice(MobFx.Kind.FROST_BREATH, m.position().add(dir.scale(2.0 * m.sizeScale())), Area.yawOf(dir), FAN_R);
                    Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 1.5F, 0.7F);
                });
        // 氷柱の輪: 足元へ息を吐き、内の輪から外へ順に氷柱が突き出す(第二形態は 3 重)
        Move ring = Move.of("pillar_ring").range(0, RING_IN + 3 * RING_STEP).cooldown(160).weight(2).timing(20, 30, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        ring.onStart((m, t) -> {
            FrostWyvern w = self(m);
            int n = phase2(m) ? 3 : 2;
            for (int i = 0; i < n; i++)
                w.show(Area.ring(w.feet(), RING_IN + RING_STEP * i, RING_IN + RING_STEP * (i + 1)), w.windup(ring) + RING_DELAY + RING_GAP * i);
            w.ice(MobFx.Kind.ICE_GATHER, w.feet(), w.windup(ring), 2.4);
            Moves.sound(m, SoundEvents.POWDER_SNOW_STEP, 2F, 0.4F);
        }).active((m, t, k) -> {
            FrostWyvern w = self(m);
            for (int i = 0; i < w.areas.size(); i++) if (k == RING_DELAY + RING_GAP * i - 1) w.erupt(ring, w.areas.get(i), 1.3F);
        });
        // 氷柱の列: 前足を踏み鳴らすと、相手へ向かって氷柱が順に突き出す
        Move line = Move.of("pillar_line").range(0, PILLAR_GAP * PILLARS).cooldown(120).weight(3).timing(18, 24, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        line.onStart((m, t) -> {
            FrostWyvern w = self(m);
            Vec3 f = Moves.facing(m);
            for (int i = 0; i < PILLARS; i++) w.show(Area.circle(w.feet().add(f.scale(PILLAR_GAP * (i + 1))), PILLAR_R), w.windup(line) + PILLAR_DELAY + PILLAR_STEP * i);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.4F);
        }).active((m, t, k) -> {
            FrostWyvern w = self(m);
            for (int i = 0; i < w.areas.size(); i++) if (k == PILLAR_DELAY + PILLAR_STEP * i - 1) w.erupt(line, w.areas.get(i), 1.2F);
        });
        // 翼の突風: 前の扇を押し返し、少し遅れて相手の周りへ氷の塊が降る
        Move gust = Move.of("wing_gust").range(0, GUST_R).cooldown(150).weight(2).timing(16, 20, 14).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim();
        gust.onStart((m, t) -> {
            FrostWyvern w = self(m);
            w.show(Area.fan(w.feet(), m.getYRot(), GUST_R, GUST_HALF), w.windup(gust));
            for (Vec3 c : w.spots(t, CHUNKS, 3 * BOSS_GROW, GUST_R * 1.6)) w.show(Area.circle(c, CHUNK_R), w.windup(gust) + CHUNK_FALL);
        }).active((m, t, k) -> {
            FrostWyvern w = self(m);
            if (k == 0) {
                for (LivingEntity e : Moves.foesIn(m, w.areas.get(0))) w.frost(gust, e, 0.4F, Moves.flat(m.position(), e.position()).scale(1.4), 0.3, 0);
                w.ice(MobFx.Kind.FROST_GUST, w.feet(), m.getYRot(), GUST_R);
                Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 2F, 0.8F);
            }
            if (k == CHUNK_FALL - 1) for (int i = 1; i < w.areas.size(); i++) w.erupt(gust, w.areas.get(i), 1.0F);
        });
        Move glide = Move.of("glide").range(4 * BOSS_GROW, GLIDE_LEN).run(GLIDE_SPEED, 0, 1.3 * BOSS_GROW, GLIDE_HALF + 0.3 * BOSS_GROW).cooldown(220).weight(2).timing(16, 26, 24).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        glide.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), glide.runLen(m), GLIDE_HALF), self(m).windup(glide));
            Moves.sound(m, SoundEvents.ENDER_DRAGON_FLAP, 2F, 1.0F);
        }).onFire((m, t) -> m.setMoveVec(Moves.facing(m)))
                .active((m, t, k) -> {
                    if (k * GLIDE_SPEED > GLIDE_LEN) m.setMoveVec(Vec3.ZERO);
                    self(m).runStep(glide, k, GLIDE_SPEED, GLIDE_HALF, 1.4F);
                });
        // 絶対零度: 体を起こして冷気を溜め、前の広い扇(後ろの 60 度だけ安全)を凍らせる
        Move zero = Move.of("absolute_zero").range(0, ZERO_R).cooldown(400).weight(2).timing(40, 8, 36).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> phase2(m));
        zero.onStart((m, t) -> {
            self(m).show(Area.fan(self(m).feet(), m.getYRot(), ZERO_R, ZERO_HALF), self(m).windup(zero));
            self(m).ice(MobFx.Kind.ICE_GATHER, self(m).feet(), self(m).windup(zero), 3.2);
            Moves.sound(m, SoundEvents.BEACON_POWER_SELECT, 2F, 0.5F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                self(m).frost(zero, e, 2.2F, Moves.flat(m.position(), e.position()).scale(1.0), 0.4, FREEZE_TICKS * 2);
            self(m).ice(MobFx.Kind.FROST_NOVA, m.position(), 0F, ZERO_R);
            // 前の扇に結晶の房が並ぶ(後ろの安全な所には生えない)
            for (int i = 0; i < 7; i++) {
                double ang = Math.toRadians(-ZERO_HALF + 2 * ZERO_HALF * (i + m.getRandom().nextDouble()) / 7.0), d = ZERO_R * m.sizeScale() * (0.35 + 0.5 * m.getRandom().nextDouble());
                self(m).ice(MobFx.Kind.ICE_ERUPT, m.position().add(Moves.facing(m).yRot((float) -ang).scale(d)), 0F, 2.2);
            }
            Moves.sound(m, SoundEvents.GLASS_BREAK, 2F, 0.4F);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_BREAK, 2.5F, 0.5F);
        });
        return List.of(bite, stab, sweep, breath, fan, ring, line, gust, glide, zero, roarMove(COLOR));
    }

    // ---- レイドの大技(2026-11-25。依頼者の選択: 氷結の檻 = 仲間が檻を壊して救出、凍てつく星 = 星を壊す)
    /**
     * 氷結の檻: 狙われた人の足元に霜が這い寄り(印は付いて回る。避けられない)、CAGE_WINDUP の後に氷の檻(mob/prop/IceProp)が閉じる。
     * 中の人は動けないが、叩く事はできる。檻が守るので他の技の傷は受けない。誰かが檻を壊せば出られ、CAGE_LIFE の間に壊せないと檻が砕けて最大体力の CAGE_FAIL を失い、凍える。
     * 狙う数は cageCount(参加者 3 人につき 1 人。全員は閉じ込めない。1 人の時はその人で、自分で壊す)。檻の体力は主の最大体力の CAGE_HP ÷ 参加者の数。
     * 凍てつく星: 相手との間の空高く(STAR_HIGH)に星(IceProp)が現れ、STAR_LIFE をかけて降ってくる(starHeight。依頼者の選択 2026-11-26「空高くに出し、時間とともに降りてくる」。
     * 前は地面の少し上に昇って浮いていた)。初めの STAR_DROP_AT の間に近接で届く高さ(STAR_FLOAT)まで降り、その後は地へ沈み続け、着くと絶対零度。STAR_PULSE ごとに冷気の波(だんだん広がる)を出す。STAR_LIFE の間に壊せないと絶対零度(場の全員が最大体力の STAR_FAIL を失い、凍える)。
     * 壊すと飛竜が体勢を崩す(崩れ。受ける傷が増える)。星の体力は主の最大体力の STAR_HP。数値・狙い方は私の判断の初期値。
     */
    public static final int CAGE_WINDUP = 34, CAGE_COOLDOWN = 1200, CAGE_LIFE = 240, CAGE_MAX = 4, CAGE_FREEZE = 60;
    public static final float CAGE_AT = 0.9F, CAGE_HP = 0.015F, CAGE_FAIL = 0.6F;
    public static final double CAGE_REACH = 60, CAGE_MARK = 1.3;
    public static final int STAR_WINDUP = 50, STAR_COOLDOWN = 1800, STAR_LIFE = 400, STAR_PULSE = 60, STAR_FREEZE = 80;
    public static final float STAR_AT = 0.6F, STAR_HP = 0.03F, STAR_FAIL = 0.7F, STAR_PULSE_ATK = 0.5F;
    /** 星が現れる高さ(地面から)と、近接で届く高さ(STAR_FLOAT)まで降りる時(寿命に対する割合)。私の判断。 */
    public static final double STAR_HIGH = 26;
    public static final float STAR_DROP_AT = 0.3F;
    public static final double STAR_AHEAD = 9, STAR_FLOAT = 1.6, STAR_PULSE_R = 8, STAR_PULSE_GROW = 2.5, WHITEOUT_R = 64, WHITEOUT_FX = 30;

    private final List<java.util.UUID> cageMarks = new java.util.ArrayList<>();
    private int cageMarking;
    private final List<com.mmmo.mob.prop.IceProp> cages = new java.util.ArrayList<>();
    @javax.annotation.Nullable
    private com.mmmo.mob.prop.IceProp star;
    private Vec3 starAt = Vec3.ZERO;
    private Move starMove;

    /** 檻に閉じ込める人数(純関数): 3 人につき 1 人(CAGE_MAX まで)。2 人以上なら必ず 1 人は外に残す。1 人の時はその人。 */
    public static int cageCount(int players) {
        if (players <= 1) return Math.max(0, players);
        return Math.min(players - 1, Math.min(CAGE_MAX, Math.max(1, players / 3)));
    }

    public int cageCountNow() {
        return cages.size();
    }

    public boolean starUp() {
        return star != null && star.isAlive();
    }

    @Override
    protected List<Move> raidMoves() {
        List<Move> out = new java.util.ArrayList<>(super.raidMoves());
        Move cage = Move.of("raid_cage").range(0, CAGE_REACH).cooldown(CAGE_COOLDOWN).weight(4).timing(CAGE_WINDUP, 4, 24).grade(HitGrade.HEAVY).unparryable()
                .noAim().sign(COLOR)
                .when((m, t) -> self(m).raid() && self(m).cages.isEmpty() && self(m).cageMarks.isEmpty() && m.getHealth() < m.getMaxHealth() * CAGE_AT);
        cage.onStart((m, t) -> {
            FrostWyvern w = self(m);
            List<LivingEntity> foes = new java.util.ArrayList<>(Moves.foes(m, m.position(), CAGE_REACH));
            foes.removeIf(e -> !(e instanceof net.minecraft.world.entity.player.Player));
            java.util.Collections.shuffle(foes, new java.util.Random(m.getRandom().nextLong()));
            // 今の相手(盾役)は後回し
            if (foes.size() > 1 && t != null && foes.remove(t)) foes.add(t);
            int n = cageCount(foes.size());
            w.cageMarks.clear();
            for (int i = 0; i < n; i++) w.cageMarks.add(foes.get(i).getUUID());
            w.cageMarking = w.windup(cage);
            w.ice(MobFx.Kind.ICE_GATHER, w.feet(), w.windup(cage), 2.6);
            com.mmmo.world.Raids.announce(w, net.minecraft.network.chat.Component.translatable("mmmo.raid.cage"));
            com.mmmo.mob.Roars.play(m, 2.5F);
        }).onFire((m, t) -> {
            FrostWyvern w = self(m);
            if (m.level() instanceof ServerLevel sl) for (java.util.UUID id : w.cageMarks) if (sl.getEntity(id) instanceof LivingEntity e && e.isAlive()) w.closeCage(sl, e);
            w.cageMarks.clear();
            w.cageMarking = 0;
        }).onEnd((m, t) -> {
            self(m).cageMarks.clear();
            self(m).cageMarking = 0;
        });
        out.add(cage);
        Move st = Move.of("raid_star").range(0, 60).cooldown(STAR_COOLDOWN).weight(4).timing(STAR_WINDUP, 4, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE)
                .noAim().sign(COLOR)
                .when((m, t) -> self(m).raid() && !self(m).starUp() && m.getHealth() < m.getMaxHealth() * STAR_AT);
        st.onStart((m, t) -> {
            FrostWyvern w = self(m);
            Vec3 to = t != null ? Moves.flat(m.position(), t.position()) : Moves.facing(m);
            if (to.lengthSqr() < 1e-6) to = Moves.facing(m);
            w.starAt = m.position().add(to.normalize().scale(STAR_AHEAD));
            if (m.level() instanceof ServerLevel sl) MobFx.play(sl, MobFx.Kind.STAR_FORM, w.starAt, w.windup(st), STAR_HIGH + 1.4, COLOR);   // 現れる高さで光る
            w.ice(MobFx.Kind.ICE_GATHER, w.feet(), w.windup(st), 3.0);
            com.mmmo.world.Raids.announce(w, net.minecraft.network.chat.Component.translatable("mmmo.raid.star"));
            Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 3F, 0.5F);
        }).onFire((m, t) -> {
            if (m.level() instanceof ServerLevel sl) self(m).raiseStar(sl);
        });
        starMove = st;
        out.add(st);
        return out;
    }

    /** 檻を閉じる。 */
    public com.mmmo.mob.prop.IceProp closeCage(ServerLevel sl, LivingEntity e) {
        com.mmmo.mob.prop.IceProp c = com.mmmo.core.registry.ModEntityTypes.ICE_PROP.get().create(sl);
        if (c == null) return null;
        c.setup(com.mmmo.mob.prop.IceProp.CAGE, getMaxHealth() * CAGE_HP / Math.max(1, raidPlayers()), CAGE_LIFE, getUUID(), e.getUUID());
        c.hold(e);
        c.moveTo(e.getX(), e.getY(), e.getZ(), 0F, 0F);
        if (!sl.addFreshEntity(c)) return null;
        cages.add(c);
        e.setDeltaMovement(Vec3.ZERO);
        MobFx.play(sl, MobFx.Kind.ICE_ERUPT, e.position(), 1.3, COLOR);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GLASS_PLACE, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 0.5F);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 0.6F);
        if (e instanceof net.minecraft.server.level.ServerPlayer p) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.raid.cage.self"), false);
        return c;
    }

    /** 星を出す。 */
    public com.mmmo.mob.prop.IceProp raiseStar(ServerLevel sl) {
        com.mmmo.mob.prop.IceProp s = com.mmmo.core.registry.ModEntityTypes.ICE_PROP.get().create(sl);
        if (s == null) return null;
        s.setup(com.mmmo.mob.prop.IceProp.STAR, getMaxHealth() * STAR_HP, STAR_LIFE, getUUID(), null);
        s.moveTo(starAt.x, starAt.y + starHeight(0), starAt.z, 0F, 0F);
        if (!sl.addFreshEntity(s)) return null;
        star = s;
        MobFx.play(sl, MobFx.Kind.FROST_NOVA, starAt, 5.0, COLOR);
        sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.5F);
        sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, net.minecraft.sounds.SoundSource.HOSTILE, 2F, 1.4F);
        return s;
    }

    /** 星の高さ(地面から。age = 星が出てからの tick): 初めは速く、STAR_FLOAT に近づくほどゆっくり降り、その後は地へまっすぐ沈む(STAR_LIFE で 0)。 */
    public static double starHeight(int age) {
        float k = Math.max(0F, Math.min(1F, age / (float) STAR_LIFE));
        if (k < STAR_DROP_AT) {
            double u = 1.0 - k / STAR_DROP_AT;
            return STAR_FLOAT + (STAR_HIGH - STAR_FLOAT) * u * u;
        }
        return STAR_FLOAT * (1.0 - (k - STAR_DROP_AT) / (1.0 - STAR_DROP_AT));
    }

    /** テスト用: 星の昇る所を決める。 */
    public void setStarSpot(Vec3 at) {
        starAt = at;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel sl) tickRaidIce(sl);
    }

    /** 檻の印・檻・星の進み(毎 tick)。 */
    public void tickRaidIce(ServerLevel sl) {
        // 檻の印: 狙った人の足元に付いて回る
        if (cageMarking > 0) {
            if (cageMarking % 4 == 0) for (java.util.UUID id : cageMarks) if (sl.getEntity(id) instanceof LivingEntity e && e.isAlive()) {
                com.mmmo.mob.fx.Telegraphs.show(this, Area.circle(e.position(), CAGE_MARK / sizeScale()), 5);
                MobFx.play(sl, MobFx.Kind.FROST_TRAIL, e.position(), 1.1, COLOR);
            }
            cageMarking--;
        }
        for (java.util.Iterator<com.mmmo.mob.prop.IceProp> it = cages.iterator(); it.hasNext(); ) {
            com.mmmo.mob.prop.IceProp c = it.next();
            LivingEntity e = c.heldEntity(sl);
            if (!c.isAlive() || c.isRemoved()) {
                it.remove();
                continue;
            }
            if (e == null || !e.isAlive() || com.mmmo.world.Raids.isDowned(e.getUUID())) {
                c.discard();
                it.remove();
                continue;
            }
            // 中の人は動けない(叩く事はできる)
            double hx = e.getX() - c.getX(), hz = e.getZ() - c.getZ();
            if (hx * hx + hz * hz > 0.36 || Math.abs(e.getY() - c.getY()) > 2.0) e.teleportTo(c.getX(), c.getY(), c.getZ());
            if (c.tickCount % 5 == 0) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 12, 9, false, false, false));
            if (c.tickCount >= CAGE_LIFE) {
                // 時間切れ: 檻が砕けて、中の人が凍りつく
                c.shatter(sl, 1.6);
                MobFx.play(sl, MobFx.Kind.ICE_ERUPT, c.position(), 1.8, COLOR);
                e.invulnerableTime = 0;
                e.hurt(damageSources().indirectMagic(c, this), e.getMaxHealth() * CAGE_FAIL);
                if (e.isAlive()) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.FREEZE, CAGE_FREEZE, 0));
                com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.cage.fail", e.getDisplayName()));
                c.discard();
                it.remove();
            }
        }
        if (star != null) {
            if (star.isAlive() && !star.isRemoved()) star.setPos(starAt.x, starAt.y + starHeight(star.tickCount), starAt.z);   // 降ってくる
            if (!star.isAlive() || star.isRemoved()) star = null;
            else if (star.tickCount >= STAR_LIFE) whiteout(sl);
            else if (star.tickCount % STAR_PULSE == 0) {
                // 冷気の波(だんだん広がる)
                double r = STAR_PULSE_R + STAR_PULSE_GROW * (star.tickCount / STAR_PULSE - 1);
                MobFx.play(sl, MobFx.Kind.FROST_NOVA, starAt, r, COLOR);
                sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.HOSTILE, 3F, 0.6F + 0.1F * (star.tickCount / STAR_PULSE));
                sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.POWDER_SNOW_BREAK, net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.5F);
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(starAt, starAt).inflate(r, 4, r), e -> Moves.foe(this, e) && e.position().distanceTo(starAt) <= r)) {
                    e.invulnerableTime = 0;
                    if (starMove != null) frost(starMove, e, STAR_PULSE_ATK, Moves.flat(starAt, e.position()).scale(0.5), 0.15, FREEZE_TICKS);
                }
            }
        }
    }

    /** 絶対零度: 星が落ちて、場の全部が凍る。 */
    private void whiteout(ServerLevel sl) {
        MobFx.play(sl, MobFx.Kind.WHITEOUT, starAt, WHITEOUT_FX, COLOR);
        if (star != null) {
            star.shatter(sl, 2.2);
            star.discard();
            star = null;
        }
        sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.4F);
        sl.playSound(null, starAt.x, starAt.y, starAt.z, SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.HOSTILE, 4F, 0.3F);
        com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.star.fail"));
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(starAt, starAt).inflate(WHITEOUT_R, 24, WHITEOUT_R), e -> Moves.foe(this, e))) {
            if (com.mmmo.mob.prop.IceProp.cageOf(e) != null) continue;      // 檻の中は檻が守る
            e.invulnerableTime = 0;
            e.hurt(damageSources().indirectMagic(this, this), e.getMaxHealth() * STAR_FAIL);
            if (e.isAlive()) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.FREEZE, STAR_FREEZE, 0));
        }
    }

    /** 氷の物が壊された(mob/prop/IceProp から)。 */
    @Override
    public void onPropBroken(com.mmmo.mob.prop.IceProp prop, @javax.annotation.Nullable net.minecraft.world.entity.player.Player by) {
        if (!(level() instanceof ServerLevel sl)) return;
        if (prop.kind() == com.mmmo.mob.prop.IceProp.STAR) {
            star = null;
            com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.star.broken"));
            MobFx.play(sl, MobFx.Kind.FROST_NOVA, starAt, 6.0, COLOR);
            if (isAlive()) breakStance(by);
            return;
        }
        cages.remove(prop);
        if (prop.heldEntity(sl) instanceof LivingEntity e) {
            e.removeEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
            com.mmmo.world.Raids.announce(this, net.minecraft.network.chat.Component.translatable("mmmo.raid.cage.free", e.getDisplayName()));
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        for (com.mmmo.mob.prop.IceProp c : cages) c.discard();
        cages.clear();
        if (star != null) star.discard();
        star = null;
        super.remove(reason);
    }
}
