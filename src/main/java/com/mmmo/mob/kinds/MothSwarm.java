package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 灯蛾の群れ(カルムの塩原の夜の主。Lv27。依頼者の指示 2026-11-19)。塩原で死んだ旅人たちの願い「灯りが欲しい」が蛾になって群れた。
 * 蛾 400 匹が大剣・獣・弓・短剣の群れの形をとる(形は client/mob/MothSwarmModel が assets/mmmo/swarm/moth_swarm.json から蛾ごとに動かす)。
 * 超絶強化(依頼者の指示 2026-12-08「蛾の群れのエフェクトと技を超絶強化して」「短剣の群れと大剣と獣と弓に変形し、モーションも凝って」「エフェクトも考えられる最大限で楽しく豪華に」):
 * 形を 4 つに(大剣 → 獣 → 弓 → 短剣の群れ → 大剣)、技を形ごとに足し、散る時は鱗粉が弾けて近くを打ち、組み直しの終わりは周りを押しのける。演出は蛾の絵が技の形をなぞる専用の物(MobFx の MOTH_*)。
 * 倒し方: 群れを叩いても散らすだけで、傷は SWARM_MULT 倍しか入らない。群れへの攻撃が最大体力の SCATTER_AT 割(倍率の前)たまると散り、
 * REFORM_TICKS の間に次の形(剣 → 獣 → 弓 → 剣…)へ組み直す。組み直す間だけ女王の蛾が姿を見せ、QUEEN_MULT 倍の傷が入る(当たり判定も女王の大きさ)。
 * 女王の体力 = この敵の体力。体力が無くなれば群れごと崩れる。
 * 技: 大剣 = 薙ぎ払い・突き・回転斬り・三連斬(右 → 左 → 叩きつけ)・鱗刃(扇に刃を飛ばす。第二形態は 5 本)・天降る大剣(大技。空から刺さって爆発。パリィ不可)。
 * 獣 = 飛びかかり(パリィ不可)・左右の爪・突進・群れ喰らい(蛾の川になって貫く。遅くする。パリィ不可)・鱗粉の息(扇へ吹きつけ続ける。遅くする)。
 * 弓 = 三連射・矢の雨・扇の矢・灯の大矢(長く引き絞って場を貫く)・狙い撃ち(全員の足元へ 2 回。パリィ不可)。
 * 短剣の群れ = 連射(8 本)・刃の輪(周りの輪を 2 回)・短剣の雨(円へ順に落とす。パリィ不可)。
 * 第二形態 = 灯火の夜(全員の足元へ蛾が 5 波降り、最後に真ん中が弾ける。パリィ不可)。咆哮。
 * 出る所と時刻は world/MothNight(カルムの塩原・夜だけ)。数値は私の判断の初期値。
 */
public class MothSwarm extends AltarBoss {

    public static final String ID = "moth_swarm";
    public static final int COLOR = 0xFFD890, QUEEN_COLOR = 0xFFF6E0;
    public static final double PHASE2 = 0.2;

    /** 形(並びは保存と形の表の添字。短剣の群れは 2026-12-08 に足した。剣 = 大剣)。 */
    public enum Form { SWORD, BEAST, BOW, DAGGERS }

    /** 組み直しの長さ(tick)と、散り切るまで(見た目。client/mob/MothSwarmModel)。 */
    public static final int REFORM_TICKS = 60, SCATTER_OUT = 14;
    /** 群れへの傷の倍率・女王への傷の倍率・散るまでにためる攻撃(最大体力の割合。倍率の前)。 */
    public static final float SWARM_MULT = 0.15F, QUEEN_MULT = 2.0F, SCATTER_AT = 0.10F;
    /** 形ごとの当たり判定(幅・高さ。ブロック)。組み直しの間は女王の周り(地面から女王の高さまで)。 */
    public static final float SWORD_W = 3.0F, SWORD_H = 7.6F, BEAST_W = 4.0F, BEAST_H = 3.6F, BOW_W = 2.6F, BOW_H = 6.6F, DAGGERS_W = 5.0F, DAGGERS_H = 5.0F,
            QUEEN_W = 1.6F, QUEEN_H = 3.6F;
    /** 大剣の届く長さ・扇の半分の角度・突きの長さと幅・回転斬りの半径。 */
    public static final double BLADE_R = 6.0, CLEAVE_HALF = 80, THRUST_LEN = 9.5, THRUST_HALF = 1.0, WHIRL_R = 6.0;
    /** 三連斬: 2 つの扇のずれ(度)と半分の角度、叩きつけの長さと幅、1 振りの間(tick)。鱗刃: 長さ・幅・刃の間の角度。 */
    public static final float TRIPLE_SKEW = 35F, CRESCENT_STEP = 18F;
    public static final double TRIPLE_HALF = 60, SLAM_LEN = 11, SLAM_HALF = 1.4, CRESCENT_LEN = 16, CRESCENT_HALF = 1.1;
    public static final int TRIPLE_STEP = 8;
    /** 天降る大剣: 届く所・内の円・外の円・内と外の倍率。 */
    public static final double SKYFALL_RANGE = 20, SKYFALL_IN = 3.0, SKYFALL_OUT = 7.0;
    public static final float SKYFALL_CORE = 2.6F, SKYFALL_EDGE = 1.3F;
    /** 獣: 群れ喰らいの長さ・幅・速さ・触れる距離・当たる間(tick)・遅くする長さ。鱗粉の息の長さ・扇の半分の角度・当たる間・遅くする長さ・吹く長さ(tick。動きの表の発動と同じ)。 */
    public static final double DEVOUR_LEN = 16, DEVOUR_HALF = 1.6, DEVOUR_SPEED = 1.5, DEVOUR_TOUCH = 3.5, BREATH_LEN = 9, BREATH_HALF = 35;
    public static final int DEVOUR_STEP = 4, DEVOUR_SLOW = 60, BREATH_STEP = 6, BREATH_SLOW = 40, BREATH_TICKS = 24;
    /** 弓: 灯の大矢の長さと幅。狙い撃ちの届く所・円・2 回目までの間・落ちるまで。 */
    public static final double COMET_LEN = 26, COMET_HALF = 1.6, SNIPE_RANGE = 20, SNIPE_R = 2.6;
    public static final int SNIPE_STEP = 12, SNIPE_FALL = 10;
    /** 短剣の群れ: 連射の数・間・散らばり(度)、刃の輪の内と外、短剣の雨の数・広がり・円・落ちるまで・間。 */
    public static final int BARRAGE_N = 8, BARRAGE_STEP = 3, STORM_N = 4, STORM_FALL = 8, STORM_STEP = 4;
    public static final double BARRAGE_SPREAD = 7, DAGGER_RING_IN = 2.0, DAGGER_RING_OUT = 7.5, STORM_SPREAD = 4.5, STORM_R = 2.4;
    /** 灯火の夜: 場の半径・続く長さ(発動 tick)・波の間・最後の波・落ちるまで・円・最後の弾けの時刻と半径。 */
    public static final double NIGHT_R = 18, NIGHT_SPOT_R = 3.0, NIGHT_BURST_R = 8;
    public static final int NIGHT_TICKS = 70, NIGHT_WAVE = 10, NIGHT_LAST_WAVE = 40, NIGHT_FALL = 12, NIGHT_BURST_AT = 52;
    /** 散る時の鱗粉の弾け(半径・遅くする長さ)と、組み直しの終わりの押しのけ(半径・強さ)。 */
    public static final double SCATTER_BLAST_R = 4.5, REFORM_PUSH_R = 4.5, REFORM_PUSH = 1.1;
    public static final int SCATTER_SLOW = 40;
    /** 獣: 飛びかかりの円・爪の扇・突進の長さと幅。 */
    public static final double POUNCE_R = 3.0, CLAW_R = 4.5, CLAW_HALF = 50, RUSH_LEN = 12, RUSH_HALF = 1.3;
    /** 弓: 三連射の間・矢の雨の数と間と落ちるまで・円の大きさと広がり・扇の矢の本数と開き。 */
    public static final int VOLLEY_STEP = 6, RAIN_N = 6, RAIN_STEP = 5, RAIN_FALL = 10, FAN_N = 5;
    public static final double RAIN_R = 2.2, RAIN_SPREAD = 4.0;
    public static final float FAN_SPREAD = 40F;

    private static final EntityDataAccessor<Integer> FORM = SynchedEntityData.defineId(MothSwarm.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PREV_FORM = SynchedEntityData.defineId(MothSwarm.class, EntityDataSerializers.INT);
    /** 組み直しを始めた時刻(ゲーム内の時刻の下位 31 ビット。-1 = 組み直していない)。 */
    private static final EntityDataAccessor<Integer> REFORM_AT = SynchedEntityData.defineId(MothSwarm.class, EntityDataSerializers.INT);

    /** 散るまでにためた攻撃(倍率の前)。 */
    private float meter;
    private final List<Vec3> pending = new ArrayList<>();

    public MothSwarm(EntityType<? extends MothSwarm> type, Level level) {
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
        return 3.0 * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return form() == Form.BOW ? 10.0 * BOSS_GROW : form() == Form.DAGGERS ? 7.0 * BOSS_GROW : 5.0 * BOSS_GROW;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("moth_swarm_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.MOTH_BURST, position().add(0, 2.5, 0), 0F, 6.0, QUEEN_COLOR, false);
    }

    // ---- 形と組み直し

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FORM, Form.SWORD.ordinal());
        builder.define(PREV_FORM, Form.SWORD.ordinal());
        builder.define(REFORM_AT, -1);
    }

    public Form form() {
        return Form.values()[Math.floorMod(entityData.get(FORM), Form.values().length)];
    }

    public Form prevForm() {
        return Form.values()[Math.floorMod(entityData.get(PREV_FORM), Form.values().length)];
    }

    /** 次の形(大剣 → 獣 → 弓 → 短剣の群れ → 大剣)。 */
    public static Form next(Form f) {
        return Form.values()[(f.ordinal() + 1) % Form.values().length];
    }

    private int now() {
        return (int) (level().getGameTime() & 0x7FFFFFFF);
    }

    /** 組み直しを始めてからの tick(組み直していなければ -1)。 */
    public int reformTicks() {
        int at = entityData.get(REFORM_AT);
        return at < 0 ? -1 : Math.max(0, now() - at);
    }

    /** 組み直しの最中(女王が見えている)か。 */
    public boolean reforming() {
        int t = reformTicks();
        return t >= 0 && t < REFORM_TICKS;
    }

    public float meter() {
        return meter;
    }

    /** 散って、次の形へ組み直し始める(技は止める)。 */
    public void scatter() {
        if (level().isClientSide || reforming()) return;
        meter = 0;
        if (moveGoal != null) moveGoal.interrupt();
        getNavigation().stop();
        entityData.set(PREV_FORM, form().ordinal());
        entityData.set(FORM, next(form()).ordinal());
        entityData.set(REFORM_AT, now());
        refreshDimensions();
        Moves.fx(this, MobFx.Kind.MOTH_BURST, position().add(0, 2.8, 0), 0F, 6.0, COLOR, false);
        Moves.sound(this, SoundEvents.PHANTOM_FLAP, 2.0F, 0.6F);
        Moves.sound(this, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6F, 1.4F);
        // 鱗粉が弾けて近くを打ち、遅くする(散らした人への手痛い返し)
        if (blast != null)
            for (LivingEntity e : Moves.foes(this, position(), SCATTER_BLAST_R))
                Moves.hit(this, blast, e, Moves.atk(this, 0.6F), Moves.flat(position(), e.position()).scale(0.8), 0.3, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, SCATTER_SLOW);
        // 散り切ったら、蛾が螺旋を描いて女王へ集まり始める
        if (level() instanceof net.minecraft.server.level.ServerLevel sl)
            com.mmmo.core.Scheduler.later(sl, SCATTER_OUT, () -> {
                if (isAlive() && reforming()) Moves.fx(this, MobFx.Kind.MOTH_GATHER, position().add(0, 2.8, 0), REFORM_TICKS - SCATTER_OUT, 9.0, COLOR, false);
            });
    }

    private void finishReform() {
        entityData.set(REFORM_AT, -1);
        refreshDimensions();
        Moves.fx(this, MobFx.Kind.MOTH_IMPACT, position(), 0F, REFORM_PUSH_R, COLOR, false);
        Moves.sound(this, SoundEvents.PHANTOM_FLAP, 1.6F, 1.2F);
        Moves.sound(this, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.6F, 0.8F);
        // 組み上がった勢いで周りを押しのける(傷は無い)
        for (LivingEntity e : Moves.foes(this, position(), REFORM_PUSH_R)) {
            Vec3 d = Moves.flat(position(), e.position()).scale(REFORM_PUSH);
            e.push(d.x, 0.35, d.z);
            e.hurtMarked = true;
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        int t = reformTicks();
        if (t >= REFORM_TICKS) finishReform();
        else if (t >= 0) {
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
        }
    }

    @Override
    public boolean canAct() {
        return super.canAct() && !reforming();
    }

    @Override
    public String loopOverride() {
        return reforming() ? "scatter" : null;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (reforming()) return EntityDimensions.scalable(QUEEN_W, QUEEN_H);
        return switch (form()) {
            case SWORD -> EntityDimensions.scalable(SWORD_W, SWORD_H);
            case BEAST -> EntityDimensions.scalable(BEAST_W, BEAST_H);
            case BOW -> EntityDimensions.scalable(BOW_W, BOW_H);
            case DAGGERS -> EntityDimensions.scalable(DAGGERS_W, DAGGERS_H);
        };
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FORM.equals(key) || REFORM_AT.equals(key)) refreshDimensions();
    }

    /** 群れ(形のある間)は SWARM_MULT 倍、女王(組み直しの間)は QUEEN_MULT 倍。 */
    @Override
    protected float weakness(DamageSource source) {
        return reforming() ? QUEEN_MULT : SWARM_MULT;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean swarmHit = !level().isClientSide && !reforming() && source.getEntity() instanceof LivingEntity && !isInvulnerableTo(source);
        boolean ok = super.hurt(source, amount);
        if (ok && swarmHit && isAlive()) {
            meter += amount;
            if (meter >= getMaxHealth() * SCATTER_AT) scatter();
        }
        return ok;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SwarmForm", form().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(FORM, Math.floorMod(tag.getInt("SwarmForm"), Form.values().length));
        entityData.set(PREV_FORM, entityData.get(FORM));
        entityData.set(REFORM_AT, -1);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof net.minecraft.server.level.ServerLevel sl && !summoned()) com.mmmo.world.MothNight.onDefeated(sl);
    }

    // ---- 技

    private static MothSwarm self(MmmoMob m) {
        return (MothSwarm) m;
    }

    private static boolean is(MmmoMob m, Form f) {
        return self(m).form() == f && !self(m).reforming();
    }

    private void fanShot(float yawOffset) {
        MagicBolt b = MagicBolt.shoot(this, HitGrade.LIGHT, 1.0F, yawOffset);
        if (b != null) b.setColor(COLOR);
    }

    @Override
    protected List<Move> buildMoves() {
        int ARC_R = 0, ARC_L = 1;
        // ---- 大剣
        Move cleave = Move.of("cleave").range(0, BLADE_R).cooldown(60).weight(4).timing(16, 5, 14).grade(HitGrade.HEAVY).noAim().when((m, t) -> is(m, Form.SWORD));
        cleave.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), BLADE_R, CLEAVE_HALF), self(m).windup(cleave)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, cleave, e, Moves.atk(m, 1.3F), Moves.flat(m.position(), e.position()).scale(0.8), 0.2);
                    Moves.fx(m, MobFx.Kind.MOTH_ARC, m.position(), m.getYRot(), BLADE_R, ARC_R, false);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.7F);
                    Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.4F, 1.3F);
                });
        Move thrust = Move.of("thrust").range(2, THRUST_LEN).cooldown(80).weight(3).timing(14, 6, 14).grade(HitGrade.HEAVY).sign(COLOR)
                .when((m, t) -> is(m, Form.SWORD));
        thrust.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), THRUST_LEN, THRUST_HALF), self(m).windup(thrust)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, thrust, e, Moves.atk(m, 1.5F), Vec3.directionFromRotation(0, a.yaw()).scale(0.7), 0.2);
                    Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), a.yaw(), THRUST_LEN, COLOR, false);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.4F, 0.8F);
                });
        Move whirl = Move.of("whirl").range(0, WHIRL_R).cooldown(160).weight(2).timing(18, 20, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).sign(COLOR).noAim()
                .when((m, t) -> is(m, Form.SWORD));
        whirl.onStart((m, t) -> self(m).show(Area.circle(self(m).feet(), WHIRL_R), self(m).windup(whirl)))
                .active((m, t, k) -> {
                    if (k == 0) Moves.fx(m, MobFx.Kind.MOTH_CYCLONE, m.position(), 20F, WHIRL_R, COLOR, false);
                    if (k != 4 && k != 14) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, whirl, e, Moves.atk(m, 0.9F), Moves.flat(m.position(), e.position()).scale(0.6), 0.2);
                    }
                    Moves.fx(m, MobFx.Kind.MOTH_ARC, m.position(), m.getYRot() + k * 18, WHIRL_R, k == 4 ? ARC_R : ARC_L, false);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 1.0F);
                });
        // 三連斬: 右から左 → 左から右 → 前へ叩きつけ(3 つの範囲を最初に全部見せる)
        Move triple = Move.of("triple").range(0, BLADE_R).cooldown(140).weight(3).timing(14, 22, 16).grade(HitGrade.HEAVY).sign(COLOR).noAim().when((m, t) -> is(m, Form.SWORD));
        triple.onStart((m, t) -> {
            MothSwarm s = self(m);
            float y = m.getYRot();
            int w = s.windup(triple);
            s.show(Area.fan(s.feet(), y - TRIPLE_SKEW, BLADE_R, TRIPLE_HALF), w);
            s.show(Area.fan(s.feet(), y + TRIPLE_SKEW, BLADE_R, TRIPLE_HALF), w + TRIPLE_STEP);
            s.show(Area.line(s.feet(), y, SLAM_LEN, SLAM_HALF), w + 2 * TRIPLE_STEP);
        }).active((m, t, k) -> {
            MothSwarm s = self(m);
            int i = k / TRIPLE_STEP;
            if (k % TRIPLE_STEP != 0 || i > 2 || i >= s.areas.size()) return;
            Area a = s.areas.get(i);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                e.invulnerableTime = 0;
                Moves.hit(m, triple, e, Moves.atk(m, i == 2 ? 1.6F : 0.9F), Moves.flat(m.position(), e.position()).scale(i == 2 ? 1.0 : 0.4), i == 2 ? 0.4 : 0.1);
            }
            if (i < 2) {
                Moves.fx(m, MobFx.Kind.MOTH_ARC, m.position(), m.getYRot(), BLADE_R, i == 0 ? ARC_R : ARC_L, false);
                Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.8F + 0.2F * i);
            } else {
                Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), a.yaw(), SLAM_LEN, COLOR, false);
                Vec3 d = Vec3.directionFromRotation(0, a.yaw());
                Moves.fx(m, MobFx.Kind.MOTH_IMPACT, m.position().add(d.scale(SLAM_LEN * 0.4)), 0F, 3.5, COLOR, false);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 1.3F);
            }
        });
        // 鱗刃: 大剣から蛾の刃を扇に飛ばす(第二形態は 5 本)
        Move crescents = Move.of("crescents").range(3, CRESCENT_LEN).cooldown(130).weight(3).timing(18, 8, 16).grade(HitGrade.LIGHT).sign(COLOR).when((m, t) -> is(m, Form.SWORD));
        crescents.onStart((m, t) -> {
            MothSwarm s = self(m);
            int n = phase2(m) ? 5 : 3;
            float y0 = Area.yawOf(Moves.flat(m.position(), t.position()));
            for (int i = 0; i < n; i++) s.show(Area.line(s.feet(), y0 + (i - (n - 1) / 2F) * CRESCENT_STEP, CRESCENT_LEN, CRESCENT_HALF), s.windup(crescents));
        }).onFire((m, t) -> {
            MothSwarm s = self(m);
            for (Area a : s.areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) if (m.markOnce("c" + e.getId())) Moves.hit(m, crescents, e, Moves.atk(m, 1.1F), Vec3.directionFromRotation(0, a.yaw()).scale(0.5), 0.15);
                Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), a.yaw(), CRESCENT_LEN, COLOR, false);
            }
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.8F, 1.3F);
            Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.4F, 1.4F);
        });
        // 天降る大剣(依頼者の指示 2026-12-08「大技として大剣が上空からとんでもない速度で刺さって爆発する技」): 群れが空へ昇って見えなくなり、
        // 相手の足元に内と外の円。溜めの終わりに大剣が真上から刺さって爆発する(内 2.6 倍・外 1.3 倍、吹き飛ばす。パリィ不可)。主は刺さった所へ移る
        Move skyfall = Move.of("skyfall").range(0, SKYFALL_RANGE).cooldown(400).weight(3).timing(34, 8, 24).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE)
                .sign(QUEEN_COLOR).noAim().when((m, t) -> is(m, Form.SWORD));
        skyfall.onStart((m, t) -> {
            MothSwarm s = self(m);
            int w = s.windup(skyfall);
            Vec3 at = new Vec3(t.getX(), t.onGround() ? t.getY() : m.getY(), t.getZ());
            s.show(Area.circle(at, SKYFALL_OUT), w);
            s.show(Area.circle(at, SKYFALL_IN), w);
            Moves.fx(m, MobFx.Kind.MOTH_SKYFALL, at, w, SKYFALL_OUT, COLOR, false);
            Moves.sound(m, SoundEvents.BEACON_ACTIVATE, 2.0F, 0.6F);
            Moves.sound(m, SoundEvents.PHANTOM_FLAP, 2.0F, 0.5F);
        }).onFire((m, t) -> {
            MothSwarm s = self(m);
            Area out = s.areas.get(0), in = s.areas.get(1);
            Vec3 at = out.origin();
            m.teleportTo(at.x, at.y, at.z);
            for (LivingEntity e : Moves.foesIn(m, out)) {
                boolean core = in.contains(e.position(), 0);
                e.invulnerableTime = 0;
                Moves.hit(m, skyfall, e, Moves.atk(m, core ? SKYFALL_CORE : SKYFALL_EDGE), Moves.flat(at, e.position()).scale(core ? 1.6 : 1.1), core ? 0.8 : 0.5);
            }
            Moves.fx(m, MobFx.Kind.MOTH_CRATER, at, 0F, SKYFALL_OUT, COLOR, false);
            Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.7F);
            Moves.sound(m, SoundEvents.TRIDENT_THUNDER.value(), 1.6F, 0.8F);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1.2F, 0.5F);
        });
        // ---- 獣
        Move pounce = Move.of("pounce").range(4, 12).cooldown(80).weight(3).timing(12, 6, 14).grade(HitGrade.HEAVY).unparryable().sign(COLOR)
                .when((m, t) -> is(m, Form.BEAST));
        pounce.onStart((m, t) -> self(m).show(Area.circle(new Vec3(t.getX(), m.getY(), t.getZ()), POUNCE_R), self(m).windup(pounce) + 4))
                .onFire((m, t) -> {
                    Moves.leapAt(m, self(m).areas.get(0).origin(), 0.9, 0.5);
                    Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.6F, 0.8F);
                })
                .active((m, t, k) -> {
                    if (k != 4) return;
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, pounce, e, Moves.atk(m, 1.5F), Moves.flat(a.origin(), e.position()).scale(0.6), 0.3);
                    Moves.fx(m, MobFx.Kind.MOTH_IMPACT, a.origin(), 0F, POUNCE_R, COLOR, false);
                });
        Move claws = Move.of("claws").range(0, CLAW_R).cooldown(40).weight(4).timing(10, 8, 12).grade(HitGrade.LIGHT).noAim().when((m, t) -> is(m, Form.BEAST));
        claws.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), CLAW_R, CLAW_HALF), self(m).windup(claws)))
                .active((m, t, k) -> {
                    if (k != 1 && k != 5) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, claws, e, Moves.atk(m, 0.8F), Moves.facing(m).scale(0.3), 0.1);
                    }
                    Moves.fx(m, MobFx.Kind.MOTH_ARC, m.position().add(Moves.facing(m).scale(1.0)), m.getYRot(), CLAW_R * 0.8, k == 1 ? ARC_R : ARC_L, false);
                    Moves.sound(m, SoundEvents.PHANTOM_BITE, 1.2F, 0.9F);
                });
        Move rush = Move.of("rush").range(3, RUSH_LEN).cooldown(100).weight(3).timing(14, 10, 14).grade(HitGrade.HEAVY).sign(COLOR).when((m, t) -> is(m, Form.BEAST));
        rush.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), RUSH_LEN, RUSH_HALF), self(m).windup(rush)))
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    Vec3 d = Vec3.directionFromRotation(0, a.yaw());
                    m.setDeltaMovement(d.x * 1.1, m.getDeltaMovement().y, d.z * 1.1);
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (e.distanceTo(m) < 3.0 && m.markOnce("r" + e.getId())) Moves.hit(m, rush, e, Moves.atk(m, 1.3F), d.scale(0.9), 0.3);
                    if (k == 0) {
                        Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.8F, 0.8F);
                        Moves.fx(m, MobFx.Kind.MOTH_STREAM, m.position(), a.yaw(), RUSH_LEN, COLOR, false);
                    }
                });
        // 群れ喰らい: 体が蛾の川になって相手を貫き、向こう側で獣に戻る。触れている間 4 tick ごとに当たり、遅くする(パリィ不可)
        Move devour = Move.of("devour").range(3, DEVOUR_LEN - 2).cooldown(150).weight(3).timing(14, 14, 16).grade(HitGrade.LIGHT).unparryable().sign(COLOR)
                .when((m, t) -> is(m, Form.BEAST));
        devour.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), DEVOUR_LEN, DEVOUR_HALF), self(m).windup(devour)))
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    Vec3 d = Vec3.directionFromRotation(0, a.yaw());
                    m.setDeltaMovement(d.x * DEVOUR_SPEED, m.getDeltaMovement().y, d.z * DEVOUR_SPEED);
                    if (k == 0) {
                        Moves.fx(m, MobFx.Kind.MOTH_STREAM, m.position(), a.yaw(), DEVOUR_LEN, COLOR, false);
                        Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 2.0F, 0.6F);
                    }
                    if (k % DEVOUR_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (e.distanceTo(m) < DEVOUR_TOUCH) {
                            e.invulnerableTime = 0;
                            Moves.hit(m, devour, e, Moves.atk(m, 0.55F), d.scale(0.2), 0.05, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, DEVOUR_SLOW);
                            Moves.sound(m, SoundEvents.PHANTOM_BITE, 1.0F, 1.4F);
                        }
                });
        // 鱗粉の息: 首を振りながら扇へ鱗粉を吹きつけ続ける(6 tick ごとに当たり、遅くする)
        Move breath = Move.of("breath").range(0, BREATH_LEN).cooldown(170).weight(2).timing(18, 24, 14).grade(HitGrade.LIGHT).stance(Stance.ATTACK).sign(COLOR)
                .when((m, t) -> is(m, Form.BEAST));
        breath.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), BREATH_LEN, BREATH_HALF), self(m).windup(breath)))
                .active((m, t, k) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    if (k == 0) {
                        Moves.fx(m, MobFx.Kind.MOTH_BREATH, m.position().add(Vec3.directionFromRotation(0, a.yaw()).scale(1.5)), a.yaw(), BREATH_LEN, COLOR, false);
                        Moves.sound(m, SoundEvents.ENDER_DRAGON_GROWL, 0.8F, 1.8F);
                    }
                    if (k % BREATH_STEP != 0) return;
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, breath, e, Moves.atk(m, 0.45F), Vec3.directionFromRotation(0, a.yaw()).scale(0.15), 0.0, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, BREATH_SLOW);
                    }
                    Moves.sound(m, SoundEvents.PHANTOM_FLAP, 1.0F, 1.6F);
                });
        // ---- 弓
        Move volley = Move.of("volley").range(3, 18).cooldown(70).weight(4).timing(14, 18, 12).grade(HitGrade.LIGHT).when((m, t) -> is(m, Form.BOW));
        volley.active((m, t, k) -> {
            if (k % VOLLEY_STEP != 0 || k / VOLLEY_STEP >= 3) return;
            self(m).fanShot(0F);
            Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), m.getYRot(), 4.0, COLOR, false);
            Moves.sound(m, SoundEvents.ARROW_SHOOT, 1.2F, 1.2F);
        });
        Move rain = Move.of("rain").range(0, 18).cooldown(200).weight(2).timing(20, 30, 16).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> is(m, Form.BOW));
        rain.onStart((m, t) -> {
            MothSwarm s = self(m);
            s.pending.clear();
            s.pending.addAll(s.spots(t, RAIN_N, RAIN_SPREAD, 18));
            Moves.sound(m, SoundEvents.ARROW_SHOOT, 1.6F, 0.7F);
        }).active((m, t, k) -> {
            MothSwarm s = self(m);
            int i = k / RAIN_STEP;
            if (k % RAIN_STEP == 0 && i < s.pending.size()) {
                s.show(Area.circle(s.pending.get(i), RAIN_R), RAIN_FALL);
                Moves.fx(m, MobFx.Kind.MOTH_DIVE, s.pending.get(i), RAIN_FALL, RAIN_R, COLOR, false);
            }
            int land = k - RAIN_FALL;
            if (land >= 0 && land % RAIN_STEP == 0 && land / RAIN_STEP < s.areas.size()) {
                Area a = s.areas.get(land / RAIN_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, rain, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.1);
                }
                Moves.sound(m, SoundEvents.ARROW_HIT, 1.2F, 0.8F);
            }
        });
        Move fan = Move.of("fan").range(3, 14).cooldown(110).weight(3).timing(16, 6, 14).grade(HitGrade.LIGHT).when((m, t) -> is(m, Form.BOW));
        fan.onFire((m, t) -> {
            for (int i = 0; i < FAN_N; i++) {
                float off = -FAN_SPREAD + 2 * FAN_SPREAD * i / (FAN_N - 1);
                self(m).fanShot(off);
                Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), m.getYRot() + off, 5.0, COLOR, false);
            }
            Moves.sound(m, SoundEvents.ARROW_SHOOT, 1.6F, 0.9F);
        });
        // 灯の大矢: 長く引き絞り、場を貫く光の矢を放つ(真っ直ぐの長い帯)
        Move comet = Move.of("comet").range(4, COMET_LEN - 4).cooldown(220).weight(2).timing(30, 6, 18).grade(HitGrade.HEAVY).stance(Stance.CHARGE).sign(COLOR)
                .when((m, t) -> is(m, Form.BOW));
        comet.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), Area.yawOf(Moves.flat(m.position(), t.position())), COMET_LEN, COMET_HALF), self(m).windup(comet));
            Moves.fx(m, MobFx.Kind.MOTH_GATHER, m.position().add(0, 2.5, 0), self(m).windup(comet), 6.0, COLOR, false);
            Moves.sound(m, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 1.6F, 0.6F);
        }).onFire((m, t) -> {
            Area a = self(m).areas.get(0);
            m.setYRot(a.yaw());
            Vec3 d = Vec3.directionFromRotation(0, a.yaw());
            for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, comet, e, Moves.atk(m, 2.2F), d.scale(1.4), 0.4);
            Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), a.yaw(), COMET_LEN, COLOR, false);
            Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), a.yaw(), COMET_LEN, COLOR, false);
            Moves.fx(m, MobFx.Kind.MOTH_IMPACT, m.position().add(d.scale(COMET_LEN)), 0F, 3.0, COLOR, false);
            Moves.sound(m, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 1.6F);
            Moves.sound(m, SoundEvents.ARROW_SHOOT, 2.0F, 0.5F);
        });
        // 狙い撃ち: 近くの全員の足元へ 2 回、蛾の矢を落とす
        Move snipe = Move.of("snipe").range(3, SNIPE_RANGE).cooldown(140).weight(3).timing(16, 24, 12).grade(HitGrade.LIGHT).unparryable().noAim()
                .when((m, t) -> is(m, Form.BOW));
        snipe.onStart((m, t) -> self(m).waves.clear())
                .active((m, t, k) -> {
                    MothSwarm s = self(m);
                    if (k == 0 || k == SNIPE_STEP) {
                        for (LivingEntity e : Moves.foes(m, m.position(), SNIPE_RANGE)) s.drop(new Vec3(e.getX(), m.getY(), e.getZ()), SNIPE_R, k, k + SNIPE_FALL);
                        Moves.sound(m, SoundEvents.ARROW_SHOOT, 1.6F, 1.1F);
                    }
                    s.land(snipe, k, 1.0F);
                });
        // ---- 短剣の群れ
        Move barrage = Move.of("barrage").range(3, 18).cooldown(70).weight(4).timing(12, 24, 12).grade(HitGrade.LIGHT).when((m, t) -> is(m, Form.DAGGERS));
        barrage.active((m, t, k) -> {
            if (k % BARRAGE_STEP != 0 || k / BARRAGE_STEP >= BARRAGE_N) return;
            float off = (float) (m.getRandom().nextGaussian() * BARRAGE_SPREAD);
            self(m).fanShot(off);
            Moves.fx(m, MobFx.Kind.MOTH_LANCE, m.position(), m.getYRot() + off, 5.0, COLOR, false);
            Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 0.9F, 1.6F + 0.05F * (k / BARRAGE_STEP));
        });
        Move blades = Move.of("blades").range(0, DAGGER_RING_OUT).cooldown(120).weight(3).timing(16, 16, 14).grade(HitGrade.LIGHT).stance(Stance.ATTACK).sign(COLOR).noAim()
                .when((m, t) -> is(m, Form.DAGGERS));
        blades.onStart((m, t) -> self(m).show(Area.ring(self(m).feet(), DAGGER_RING_IN, DAGGER_RING_OUT), self(m).windup(blades)))
                .active((m, t, k) -> {
                    if (k == 0) Moves.fx(m, MobFx.Kind.MOTH_CYCLONE, m.position(), 16F, DAGGER_RING_OUT, COLOR, false);
                    if (k != 2 && k != 10) return;
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, blades, e, Moves.atk(m, 0.9F), Moves.flat(m.position(), e.position()).scale(0.5), 0.1);
                    }
                    Moves.fx(m, MobFx.Kind.MOTH_ARC, m.position(), m.getYRot() + k * 30, DAGGER_RING_OUT, k == 2 ? ARC_R : ARC_L, false);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 1.5F);
                });
        Move storm = Move.of("storm").range(0, 18).cooldown(160).weight(2).timing(18, 22, 14).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(COLOR).noAim()
                .when((m, t) -> is(m, Form.DAGGERS));
        storm.onStart((m, t) -> self(m).waves.clear())
                .active((m, t, k) -> {
                    MothSwarm s = self(m);
                    if (k == 0) {
                        int n = phase2(m) ? STORM_N + 2 : STORM_N;
                        List<Vec3> at = s.spots(t, n, STORM_SPREAD, 18);
                        for (int i = 0; i < at.size(); i++) s.drop(at.get(i), STORM_R, k, STORM_FALL + i * STORM_STEP);
                    }
                    s.land(storm, k, 1.1F);
                });
        // ---- 第二形態: 灯火の夜(群れが空へほどけ、場の全員へ蛾が降り続け、最後に真ん中が弾ける)
        Move night = Move.of("night").range(0, NIGHT_R).cooldown(600).weight(4).timing(24, 70, 30).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(QUEEN_COLOR).noAim()
                .when((m, t) -> phase2(m) && !self(m).reforming());
        night.onStart((m, t) -> {
            self(m).waves.clear();
            self(m).burst = null;
            Moves.fx(m, MobFx.Kind.MOTH_NIGHT, m.position(), self(m).windup(night) + NIGHT_TICKS, NIGHT_R, QUEEN_COLOR, false);
            Moves.sound(m, SoundEvents.WITHER_SPAWN, 0.6F, 1.8F);
        }).active((m, t, k) -> {
            MothSwarm s = self(m);
            if (k % NIGHT_WAVE == 0 && k <= NIGHT_LAST_WAVE) {
                for (LivingEntity e : Moves.foes(m, m.position(), NIGHT_R)) s.drop(new Vec3(e.getX(), m.getY(), e.getZ()), NIGHT_SPOT_R, k, k + NIGHT_FALL);
                for (Vec3 v : s.spots(t, 2, NIGHT_R * 0.6, NIGHT_R)) s.drop(v, NIGHT_SPOT_R, k, k + NIGHT_FALL);
                Moves.sound(m, SoundEvents.PHANTOM_SWOOP, 1.6F, 1.2F);
            }
            if (k == NIGHT_BURST_AT) {
                s.burst = s.show(Area.circle(s.feet(), NIGHT_BURST_R), NIGHT_FALL);
                Moves.fx(m, MobFx.Kind.MOTH_GATHER, m.position().add(0, 2.5, 0), NIGHT_FALL, NIGHT_BURST_R, QUEEN_COLOR, false);
            }
            if (k == NIGHT_BURST_AT + NIGHT_FALL && s.burst != null) {
                Area a = s.burst;
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, s.nightMove, e, Moves.atk(m, 1.8F), Moves.flat(m.position(), e.position()).scale(1.2), 0.5);
                }
                Moves.fx(m, MobFx.Kind.MOTH_BURST, m.position().add(0, 2.5, 0), 0F, NIGHT_BURST_R, QUEEN_COLOR, false);
                Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 1.1F);
            }
            s.land(night, k, 1.0F);
        });
        nightMove = night;
        blast = Move.of("scatter_blast").grade(HitGrade.LIGHT).unparryable();
        return List.of(cleave, thrust, whirl, triple, crescents, skyfall, pounce, claws, rush, devour, breath, volley, rain, fan, comet, snipe, barrage, blades, storm,
                night, roarMove(COLOR));
    }

    // ---- 降らせる攻撃(狙い撃ち・短剣の雨・灯火の夜): 見せてから決まった tick に当てる

    private record Drop(Vec3 at, double r, int land) {}

    private final List<Drop> waves = new ArrayList<>();
    private Move nightMove, blast;
    /** 灯火の夜の最後に弾ける円。 */
    private Area burst;

    /** at に半径 r の円を見せ、land(技の中の tick。今は now)に蛾が着くよう降らせる。 */
    private void drop(Vec3 at, double r, int now, int land) {
        int fall = Math.max(4, land - now);
        show(Area.circle(at, r), fall);
        Moves.fx(this, MobFx.Kind.MOTH_DIVE, at, fall, r, COLOR, false);
        waves.add(new Drop(at, r, land));
    }

    /** 技の中の tick k に着く物を当てる。 */
    private void land(Move move, int k, float mult) {
        for (Drop d : waves) {
            if (d.land() != k) continue;
            for (LivingEntity e : Moves.foesIn(this, Area.circle(d.at(), d.r()))) {
                e.invulnerableTime = 0;
                Moves.hit(this, move, e, Moves.atk(this, mult), Vec3.ZERO, 0.15);
            }
            Moves.sound(this, SoundEvents.PHANTOM_BITE, 1.0F, 1.2F);
        }
    }
}
