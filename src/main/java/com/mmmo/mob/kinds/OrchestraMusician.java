package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 呪いの楽団の奏者(弦・角笛・竪琴。ノクトの墓の平原の夜の主の一員。Lv46。依頼者の指示 2026-11-19)。
 * 指揮者(OrchestraConductor)が振る順に 1 体ずつ演奏し、演奏中の奏者だけが傷を受ける(他は弾く)。演奏中は動かず、楽団の全員を強化する
 * (弦 = 攻撃、角笛 = 防御、竪琴 = 回復。指揮者が掛ける)。演奏していない奏者は戦う。
 * 体力が尽きると死なずに倒れる(FALLEN)。順番を外して倒すと、残りが倒れた奏者を蘇らせる(指揮者が決める)。
 * 技(演奏していない時): 払い(前の扇)・突き(前の直線)・音の糸(直線。当たると引き寄せる)と、奏者ごとの大技
 * (弦 = 金切り声: 長い直線を 2 回、角笛 = 吹き飛ばし: 前の扇で大きく押す、竪琴 = 音符の雨: 相手の周りに円が順に落ちる)。
 * 指揮者の無い奏者(卵から出した時)は、ふつうの精鋭として戦う。数値は私の判断の初期値。
 */
public class OrchestraMusician extends MmmoMob {

    public enum Part {
        VIOLIN("orchestra_violin", 0xFF7A7A, 1.0F), HORN("orchestra_horn", 0x7AB8FF, 0.6F), HARP("orchestra_harp", 0x8CF0B0, 1.4F);

        public final String id;
        public final int color;
        /** 演奏の音の高さ。 */
        public final float pitch;

        Part(String id, int color, float pitch) {
            this.id = id;
            this.color = color;
            this.pitch = pitch;
        }

        @Nullable
        public static Part of(String id) {
            for (Part p : values()) if (p.id.equals(id)) return p;
            return null;
        }
    }

    /** 指揮者から離れてよい距離(これより離れたら戻る)。 */
    public static final double LEASH = 10;
    /** 払いの届く長さと扇の半分の角度・突きの長さと幅・音の糸の長さと幅と引く強さ。 */
    public static final double SLASH_R = 3.6, SLASH_HALF = 70, LUNGE_LEN = 6, LUNGE_HALF = 0.8, HOOK_LEN = 9, HOOK_HALF = 0.7, HOOK_PULL = 0.9;
    /** 弦の金切り声の長さと幅、角笛の吹き飛ばしの長さと扇の半分の角度、竪琴の音符の数と間と落ちるまでと円の大きさと広がり。 */
    public static final double SHRIEK_LEN = 14, SHRIEK_HALF = 1.0, BLAST_R = 7, BLAST_HALF = 45, NOTE_R = 2.0, NOTE_SPREAD = 3.5;
    public static final int NOTE_N = 4, NOTE_STEP = 6, NOTE_FALL = 10;

    private static final EntityDataAccessor<Boolean> PLAYING = SynchedEntityData.defineId(OrchestraMusician.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FALLEN = SynchedEntityData.defineId(OrchestraMusician.class, EntityDataSerializers.BOOLEAN);

    /** 指揮者(null = 指揮者の無い奏者)。 */
    @Nullable
    private UUID conductor;
    private final List<Area> areas = new ArrayList<>();
    private final List<Vec3> pending = new ArrayList<>();

    public OrchestraMusician(EntityType<? extends OrchestraMusician> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    public String kindId() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath();
    }

    public Part part() {
        Part p = Part.of(kindId());
        return p == null ? Part.VIOLIN : p;
    }

    @Override
    public int hitColor() {
        return part().color;
    }

    @Override
    public double preferredMax() {
        return part() == Part.HARP ? 8.0 : 3.5;
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PLAYING, false);
        builder.define(FALLEN, false);
    }

    public boolean playing() {
        return entityData.get(PLAYING);
    }

    public boolean fallen() {
        return entityData.get(FALLEN);
    }

    @Nullable
    public UUID conductorId() {
        return conductor;
    }

    public void setConductor(@Nullable UUID id) {
        conductor = id;
    }

    @Nullable
    public OrchestraConductor conductor() {
        if (conductor == null || !(level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(conductor);
        return e instanceof OrchestraConductor c && c.isAlive() ? c : null;
    }

    /** 演奏を始める・止める(指揮者から)。 */
    public void setPlaying(boolean on) {
        if (playing() == on) return;
        entityData.set(PLAYING, on);
        if (on) {
            if (moveGoal != null) moveGoal.interrupt();
            getNavigation().stop();
        }
    }

    /** 倒れる(体力が尽きた時。死なずに残る)。 */
    public void fall() {
        entityData.set(FALLEN, true);
        entityData.set(PLAYING, false);
        setHealth(1F);
        if (moveGoal != null) moveGoal.interrupt();
        getNavigation().stop();
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.2, 0), 2.5, part().color);
        Moves.sound(this, SoundEvents.SKELETON_DEATH, 1.2F, 0.8F);
    }

    /** 蘇る(残りの奏者の曲で。体力は満タン)。入る経路は fall。 */
    public void revive() {
        if (!fallen()) return;
        entityData.set(FALLEN, false);
        setHealth(getMaxHealth());
        Moves.fx(this, MobFx.Kind.GATHER, position().add(0, 1.4, 0), 2.5, part().color);
        Moves.sound(this, SoundEvents.ZOMBIE_VILLAGER_CURE, 0.8F, 1.4F);
    }

    /** 指揮者の居る奏者は、演奏中だけ傷を受ける。倒れている間は受けない。 */
    public boolean exposed() {
        return !fallen() && (conductor == null || playing());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !isInvulnerableTo(source) && !exposed() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof Player p && !fallen()) {
                Moves.fx(this, MobFx.Kind.SIGN, position().add(0, getBbHeight() * 0.6, 0), 1.0, 0xC0C0C0);
                Moves.sound(this, SoundEvents.SHIELD_BLOCK, 0.8F, 1.4F);
                p.displayClientMessage(Component.translatable("mmmo.orchestra.deflect"), true);
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    /** 角笛の演奏中は、受ける傷が減る(指揮者の倍率)。 */
    @Override
    protected float weakness(DamageSource source) {
        OrchestraConductor c = conductor();
        return super.weakness(source) * (c == null ? 1F : c.defenseMult());
    }

    /** 体力が尽きた時: 指揮者の居る間は倒れて残る(死なない)。 */
    @Override
    public void die(DamageSource source) {
        OrchestraConductor c = conductor();
        if (c != null && !level().isClientSide) {
            fall();
            c.onFall(this);
            return;
        }
        super.die(source);
    }

    @Override
    public boolean canAct() {
        return super.canAct() && !playing() && !fallen();
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || fallen() || playing();
    }

    @Nullable
    @Override
    public String loopOverride() {
        if (fallen()) return "fallen";
        return playing() ? "play" : null;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || conductor == null || tickCount % 10 != 0) return;
        OrchestraConductor c = conductor();
        if (c == null) {
            // 指揮者が居なくなった(夜明けで消えた・遠くへ離れた): 奏者も消える
            discard();
            return;
        }
        if (fallen() || playing()) {
            getNavigation().stop();
            if (playing()) getLookControl().setLookAt(c);
            return;
        }
        if (distanceToSqr(c) > LEASH * LEASH) getNavigation().moveTo(c, 1.1);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (conductor != null) tag.putUUID("OrchestraConductor", conductor);
        tag.putBoolean("OrchestraFallen", fallen());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        conductor = tag.hasUUID("OrchestraConductor") ? tag.getUUID("OrchestraConductor") : null;
        entityData.set(FALLEN, tag.getBoolean("OrchestraFallen"));
    }

    // ---- 技

    private static OrchestraMusician self(MmmoMob m) {
        return (OrchestraMusician) m;
    }

    private Area show(Area a, int ticks) {
        areas.add(a);
        Telegraphs.show(this, a, ticks);
        return a;
    }

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        areas.clear();
    }

    private static boolean is(MmmoMob m, Part p) {
        return self(m).part() == p;
    }

    @Override
    protected List<Move> buildMoves() {
        int color = 0xC8F0E0;
        Move slash = Move.of("slash").range(0, SLASH_R).cooldown(40).weight(4).timing(14, 4, 14).grade(HitGrade.LIGHT).noAim();
        slash.onStart((m, t) -> self(m).show(Area.fan(m.position(), m.getYRot(), SLASH_R, SLASH_HALF), slash.timing(m).windup()))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, slash, e, Moves.atk(m, 1.0F), Moves.flat(m.position(), e.position()).scale(0.5), 0.1);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SLASH_R, self(m).part().color);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.2F);
                });
        Move lunge = Move.of("lunge").range(2, LUNGE_LEN).cooldown(60).weight(3).timing(14, 5, 14).grade(HitGrade.HEAVY);
        lunge.onStart((m, t) -> self(m).show(Area.line(m.position(), Area.yawOf(Moves.flat(m.position(), t.position())), LUNGE_LEN, LUNGE_HALF), lunge.timing(m).windup()))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, lunge, e, Moves.atk(m, 1.3F), Vec3.directionFromRotation(0, a.yaw()).scale(0.6), 0.2);
                    Moves.sound(m, SoundEvents.TRIDENT_THROW.value(), 1.0F, 1.1F);
                });
        Move hook = Move.of("hook").range(4, HOOK_LEN).cooldown(120).weight(2).timing(18, 8, 18).grade(HitGrade.LIGHT).sign(color);
        hook.onStart((m, t) -> self(m).show(Area.line(m.position(), Area.yawOf(Moves.flat(m.position(), t.position())), HOOK_LEN, HOOK_HALF), hook.timing(m).windup()))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    // 音の糸: 当たった相手を引き寄せる
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, hook, e, Moves.atk(m, 0.8F), Moves.flat(e.position(), m.position()).scale(HOOK_PULL), 0.2);
                    Moves.sound(m, SoundEvents.FISHING_BOBBER_THROW, 1.2F, 0.8F);
                });
        Move shriek = Move.of("shriek").range(3, SHRIEK_LEN).cooldown(140).weight(3).timing(20, 10, 16).grade(HitGrade.HEAVY).unparryable().sign(Part.VIOLIN.color)
                .when((m, t) -> is(m, Part.VIOLIN));
        shriek.onStart((m, t) -> self(m).show(Area.line(m.position(), Area.yawOf(Moves.flat(m.position(), t.position())), SHRIEK_LEN, SHRIEK_HALF), shriek.timing(m).windup()))
                .active((m, t, k) -> {
                    if (k != 0 && k != 6) return;
                    Area a = self(m).areas.get(0);
                    m.setYRot(a.yaw());
                    for (LivingEntity e : Moves.foesIn(m, a)) {
                        e.invulnerableTime = 0;
                        Moves.hit(m, shriek, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.0);
                    }
                    Moves.fx(m, MobFx.Kind.GUST, m.position().add(Vec3.directionFromRotation(0, a.yaw()).scale(SHRIEK_LEN / 2)), SHRIEK_LEN / 2, Part.VIOLIN.color);
                    Moves.sound(m, SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 1.9F);
                });
        Move blast = Move.of("blast").range(0, BLAST_R).cooldown(140).weight(3).timing(22, 6, 18).grade(HitGrade.HEAVY).sign(Part.HORN.color).noAim()
                .when((m, t) -> is(m, Part.HORN));
        blast.onStart((m, t) -> self(m).show(Area.fan(m.position(), m.getYRot(), BLAST_R, BLAST_HALF), blast.timing(m).windup()))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, blast, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(1.6), 0.5);
                    Moves.fx(m, MobFx.Kind.GUST, m.position().add(Moves.facing(m).scale(BLAST_R / 2)), BLAST_R / 2, Part.HORN.color);
                    Moves.sound(m, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), 2.0F, 0.7F);
                });
        Move notes = Move.of("notes").range(0, 14).cooldown(160).weight(3).timing(20, 24, 16).grade(HitGrade.LIGHT).unparryable().sign(Part.HARP.color).noAim()
                .when((m, t) -> is(m, Part.HARP));
        notes.onStart((m, t) -> {
            OrchestraMusician s = self(m);
            s.pending.clear();
            Vec3 c = new Vec3(t.getX(), m.getY(), t.getZ());
            s.pending.add(c);
            double a0 = m.getRandom().nextDouble() * Math.PI * 2;
            for (int i = 1; i < NOTE_N; i++) s.pending.add(c.add(Math.cos(a0 + i * 2.1) * NOTE_SPREAD, 0, Math.sin(a0 + i * 2.1) * NOTE_SPREAD));
        }).active((m, t, k) -> {
            OrchestraMusician s = self(m);
            int i = k / NOTE_STEP;
            if (k % NOTE_STEP == 0 && i < s.pending.size()) s.show(Area.circle(s.pending.get(i), NOTE_R), NOTE_FALL);
            int land = k - NOTE_FALL;
            if (land >= 0 && land % NOTE_STEP == 0 && land / NOTE_STEP < s.areas.size()) {
                Area a = s.areas.get(land / NOTE_STEP);
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, notes, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1);
                }
                Moves.fx(m, MobFx.Kind.STARS, a.origin(), NOTE_R, Part.HARP.color);
                Moves.sound(m, SoundEvents.NOTE_BLOCK_HARP.value(), 1.4F, 0.6F + 0.3F * (land / NOTE_STEP));
            }
        });
        return List.of(slash, lunge, hook, shriek, blast, notes);
    }

    /** ボスの取り巻きでも少し素材を落とす(2026-12-14)。 */
    @Override
    protected boolean dropsWhenSummoned() {
        return true;
    }
}
