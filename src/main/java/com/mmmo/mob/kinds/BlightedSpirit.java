package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * 蝕まれた森の精霊(泉の底の根の洞の主。Lv20)。茸に乗っ取られた、大きな牡鹿の姿の森の精霊。強靱はボス。
 * 体力が半分を切ると咆哮して第二形態: 背中の茸が開き(弱点)、速さ +15%、開花・根の陣が増え、根の突き上げが 2 連になり、胞子の雨が増える。
 * 攻撃の範囲は、溜めの間に赤いエリア(mob/fx/Telegraphs)で地面に出る。範囲は出た時に決まり、溜めの間は向きを変えない。赤が埋まり切った時が発動。
 * 技: 突き上げ(前の扇。パリィ可)/ 薙ぎ払い(広い扇。攻めの構え = パリィで崩れる)/ 踏み鳴らし(前の円。パリィ不可。跳べば当たらない)/
 * 突進(直線。パリィ不可。壁でダウン)/ 根の突き上げ(相手の足元の円。遅れて突き出す)/ 胞子の雨(溜めの構え = スキルで崩れる。円が順に降る。毒)/
 * 角の構え(守りの構え = スキルで崩れる)/ 根の走り(前へ走る直線)/ 開花(第二形態。体の近くだけ安全な輪。溜めの構え)/
 * 根の陣(第二形態。8 本の放射 → 半分ずらしてもう 8 本)/ 咆哮(登場と形態の変わり目)。
 * 攻略の答え: 背中の茸が弱点。第一形態はつぼみで背後から 1.2 倍。第二形態は開いて 1.6 倍、崩れ・ダウン・突進と開花の後の隙は 2.2 倍。
 */
public class BlightedSpirit extends MmmoMob {

    public static final String ID = "blighted_spirit";
    /** 第二形態に入る体力の割合と、速さの上乗せ。 */
    public static final float PHASE2_HP = 0.5F;
    public static final double PHASE2_SPEED = 0.15;
    /** 背後からの倍率: つぼみ(第一形態)・開いた茸(第二形態)・隙の間の開いた茸。 */
    public static final float BUD_MULT = 1.2F, BLOOM_MULT = 1.6F, EXPOSED_MULT = 2.2F;
    /** 後の隙に茸がむき出しになる技。 */
    public static final Set<String> EXPOSING = Set.of("charge", "bloom");
    /** 胞子・根の色。 */
    public static final int SPORE_COLOR = 0xB8E06A, ROOT_COLOR = 0x7A5A3A;

    public static final double GORE_R = 5.5 * BOSS_GROW, GORE_HALF = 35, SWEEP_R = 7 * BOSS_GROW, SWEEP_HALF = 80;
    public static final double STOMP_R = 6 * BOSS_GROW, STOMP_AHEAD = 3.5 * BOSS_GROW;
    public static final double CHARGE_LEN = 16 * BOSS_GROW, CHARGE_HALF = 2.2 * BOSS_GROW, CHARGE_SPEED = 0.6;
    /** 根の突き上げ: 円の半径、発動から突き出すまでの tick、円の数の下限、ばらける広さ、第二形態の 2 連目の遅れ。 */
    public static final double ROOTS_R = 2.8 * BOSS_GROW, ROOTS_SPREAD = 4.5 * BOSS_GROW, ROOTS_RANGE = 24 * BOSS_GROW;
    public static final int ROOTS_DELAY = 17, ROOTS_COUNT = 3, ROOTS_SECOND = 8;
    /** 胞子の雨: 円の半径・数(第一・第二形態)・最初の円が降るまでの発動からの tick・円ごとの遅れ・ばらける広さ・しずくを先に降らせる tick。 */
    public static final double RAIN_R = 3.2 * BOSS_GROW, RAIN_RANGE = 11 * BOSS_GROW;
    public static final int RAIN_COUNT = 5, RAIN_COUNT_2 = 7, RAIN_FIRST = 6, RAIN_STEP = 3, RAIN_FALL = 6;
    /** 根の走り: 長さ・半分の幅・区切りの数と、区切りごとの遅れ。 */
    public static final double LINE_LEN = 16 * BOSS_GROW, LINE_HALF = 1.7 * BOSS_GROW;
    public static final int LINE_PARTS = 4, LINE_STEP = 2;
    /** 開花: 安全な内側の半径と、外の半径。 */
    public static final double BLOOM_IN = 4.5 * BOSS_GROW, BLOOM_OUT = 13 * BOSS_GROW;
    /** 根の陣: 放射の数・長さ・半分の幅、2 回目までの tick。 */
    public static final int FIELD_SPOKES = 8, FIELD_SECOND = 14;
    public static final double FIELD_LEN = 18 * BOSS_GROW, FIELD_HALF = 1.3 * BOSS_GROW;
    public static final double ROAR_R = 9 * BOSS_GROW;
    public static final net.minecraft.resources.ResourceLocation RAGE = Mmmo.id("blighted_spirit_rage");

    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BlightedSpirit.class, EntityDataSerializers.INT);

    private final ServerBossEvent bossEvent = new ServerBossEvent(Component.translatable("entity.mmmo.blighted_spirit"), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);

    {
        bossEvent.setPlayBossMusic(true);   // ボス戦の曲の合図(クライアントの client/audio/Bgm が体力の帯のこの印を見る)
    }
    /** 今の技の範囲(出した順)。 */
    private final List<Area> areas = new ArrayList<>();
    /** 第二形態に入った時の演出を、次の咆哮で出すか。 */
    private boolean bloomPending;

    public BlightedSpirit(EntityType<? extends BlightedSpirit> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE, 1);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return SPORE_COLOR;
    }

    @Override
    public double preferredMin() {
        return 3.5;
    }

    @Override
    public double preferredMax() {
        return 7.0;
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    public int phase() {
        return entityData.get(PHASE);
    }

    /** 今の技の範囲(テスト用)。 */
    public List<Area> areas() {
        return areas;
    }

    /** 背中の茸がむき出しか(第二形態で、崩れ・ダウン・突進と開花の後の隙)。 */
    public boolean bloomExposed() {
        if (phase() < 2) return false;
        if (isBroken() || isDown()) return true;
        return moveGoal != null && moveGoal.recovering() && moveGoal.current() != null && EXPOSING.contains(moveGoal.current().id);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null || !"back".equals(directionOf(source))) return 1F;
        return phase() < 2 ? BUD_MULT : bloomExposed() ? EXPOSED_MULT : BLOOM_MULT;
    }

    // ---- 形態

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (phase() == 1 && isAlive() && getHealth() < getMaxHealth() * PHASE2_HP) enterPhase2();
    }

    /** 第二形態へ: 今の技を止めて咆哮、背中の茸を開き、速さを上げる。入る経路はここだけ(戻る経路なし。保存して読み込み時に付け直す)。 */
    public void enterPhase2() {
        entityData.set(PHASE, 2);
        applyRage();
        bossEvent.setColor(BossEvent.BossBarColor.PURPLE);
        bloomPending = true;
        if (moveGoal != null) {
            moveGoal.interrupt();
            moveGoal.force("roar");
        }
    }

    private void applyRage() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(RAGE, PHASE2_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SpiritPhase", phase());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int p = Math.max(1, Math.min(2, tag.getInt("SpiritPhase")));
        entityData.set(PHASE, p);
        if (p == 2) {
            applyRage();
            bossEvent.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (hasCustomName()) bossEvent.setName(getDisplayName());
    }

    /** ダンジョンで出された時は、咆哮で登場する(相手を見つけた時)。 */
    @Override
    public void onDungeonSpawn() {
        if (moveGoal != null) moveGoal.force("roar");
    }

    // ---- 体力の帯

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    // ---- 動き(第二形態の開いた茸は、別の層で流し続ける。技の動きが同じ骨を書く時は、技が勝つ)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation open = RawAnimation.begin().thenLoop("animation." + ID + ".phase2");
        controllers.add(new AnimationController<>(this, "bloom", 10, state -> phase() == 2 ? state.setAndContinue(open) : PlayState.STOP));
        super.registerControllers(controllers);
    }

    // ---- 技

    @Override
    public void onMoveStart(Move move) {
        super.onMoveStart(move);
        areas.clear();
    }

    private static BlightedSpirit self(MmmoMob m) {
        return (BlightedSpirit) m;
    }

    private static boolean phase2(MmmoMob m) {
        return m instanceof BlightedSpirit s && s.phase() == 2;
    }

    /** 範囲を覚えて、赤いエリアを ticks の間見せる(埋まり切った時が発動)。 */
    private Area show(Area a, int ticks) {
        areas.add(a);
        Telegraphs.show(this, a, ticks);
        return a;
    }

    private int windup(Move move) {
        return move.timing(this).windup();
    }

    /** 範囲の地面の高さ(体の足元)。 */
    private Vec3 feet() {
        return position();
    }

    private Vec3 ahead(double d) {
        return position().add(Moves.facing(this).scale(d));
    }

    /** 狙う円の中心: 近くの相手の足元 + 主な相手の周りにばらけた点(count に足りるまで)。 */
    private List<Vec3> spots(LivingEntity target, int count, double spread, double range) {
        List<Vec3> out = new ArrayList<>();
        for (LivingEntity e : Moves.foes(this, position(), range)) if (out.size() < count) out.add(new Vec3(e.getX(), getY(), e.getZ()));
        Vec3 c = new Vec3(target.getX(), getY(), target.getZ());
        if (out.isEmpty()) out.add(c);
        double a = getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; out.size() < count; i++) {
            double ang = a + i * 2.4, d = spread * (0.75 + 0.5 * getRandom().nextDouble());
            out.add(c.add(Math.cos(ang) * d, 0, Math.sin(ang) * d));
        }
        return out;
    }

    @Override
    protected List<Move> buildMoves() {
        // 突き上げ: 前の扇。パリィできる
        Move gore = Move.of("gore").range(0, GORE_R).cooldown(40).weight(3).timing(14, 4, 14).grade(HitGrade.HEAVY).noAim();
        gore.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), GORE_R, GORE_HALF), self(m).windup(gore)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, gore, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.5), 0.5);
                    Moves.fx(m, MobFx.Kind.DUST, self(m).ahead(3.5), 2.0, ROOT_COLOR);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.5F);
                });
        // 薙ぎ払い: 広い扇。攻めの構え(パリィで崩れる)
        Move sweep = Move.of("sweep").range(0, SWEEP_R).cooldown(70).weight(2).timing(18, 5, 16).grade(HitGrade.HEAVY).stance(Stance.ATTACK).noAim();
        sweep.onStart((m, t) -> self(m).show(Area.fan(self(m).feet(), m.getYRot(), SWEEP_R, SWEEP_HALF), self(m).windup(sweep)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, sweep, e, Moves.atk(m, 1.1F), Moves.flat(m.position(), e.position()).scale(0.9), 0.25);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position(), SWEEP_R);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.4F);
                });
        // 踏み鳴らし: 前の円。パリィ不可。跳べば当たらない
        Move stomp = Move.of("stomp").range(0, STOMP_AHEAD + STOMP_R - 1).cooldown(120).weight(2).timing(20, 4, 18).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR).noAim();
        stomp.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(STOMP_AHEAD), STOMP_R), self(m).windup(stomp)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a))
                        if (e.onGround()) Moves.hit(m, stomp, e, Moves.atk(m, 1.3F), Moves.flat(a.origin(), e.position()).scale(0.5), 0.3, ModEffects.STUN, 20);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), STOMP_R, ROOT_COLOR);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 0.9F, 0.7F);
                });
        // 突進: 直線。パリィ不可。壁に当たるとダウン。終わりの隙に茸がむき出し
        Move charge = Move.of("charge").range(6 * BOSS_GROW, CHARGE_LEN).run(CHARGE_SPEED, 0, 1.2 * BOSS_GROW, CHARGE_HALF).cooldown(170).weight(2).timing(24, 22, 30).grade(HitGrade.HEAVY).unparryable().sign(0xD8CFC0).noAim();
        charge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), charge.runLen(m), CHARGE_HALF), self(m).windup(charge)))
                .onFire((m, t) -> {
                    m.setMoveVec(Moves.facing(m));
                    com.mmmo.mob.Roars.play(m, 1F);
                })
                .active((m, t, k) -> {
                    if (m.moveVec() == Vec3.ZERO) return;
                    Moves.dash(m, m.moveVec(), CHARGE_SPEED);
                    m.setYRot(Area.yawOf(m.moveVec()));
                    if (k % 3 == 0) Moves.fx(m, MobFx.Kind.DUST, m.position(), 1.4, ROOT_COLOR);
                    for (LivingEntity e : Moves.lane(m, self(m).areas, m.position().add(m.moveVec().scale(1.2 * BOSS_GROW)), CHARGE_HALF))
                        if (m.markOnce("hit" + e.getId())) Moves.hit(m, charge, e, Moves.atk(m, 1.6F), m.moveVec().scale(1.3), 0.45);
                    if (m.horizontalCollision && k > 2) {
                        Moves.fx(m, MobFx.Kind.STARS, m.position().add(0, 2.4 * BOSS_GROW, 0).add(m.moveVec().scale(1.2)), 1.4);
                        Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 0.5F);
                        m.setMoveVec(Vec3.ZERO);
                        m.down();
                    }
                });
        // 根の突き上げ: 相手の足元の円が、遅れて突き出す。第二形態は 2 連
        Move roots = Move.of("roots").range(0, ROOTS_RANGE).cooldown(150).weight(2).timing(16, 26, 12).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR);
        roots.onStart((m, t) -> {
            BlightedSpirit s = self(m);
            for (Vec3 c : s.spots(t, ROOTS_COUNT, ROOTS_SPREAD, ROOTS_RANGE)) s.show(Area.circle(c, ROOTS_R), s.windup(roots) + ROOTS_DELAY);
            Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.5F);
        }).active((m, t, k) -> {
            BlightedSpirit s = self(m);
            if (k == ROOTS_DELAY - 1) {
                int n = s.areas.size();
                for (int i = 0; i < n; i++) s.erupt(roots, s.areas.get(i));
                // 第二形態: 突き出した瞬間に、今の足元へもう一度
                if (phase2(m)) for (Vec3 c : s.spots(t, ROOTS_COUNT, ROOTS_SPREAD, ROOTS_RANGE)) s.show(Area.circle(c, ROOTS_R), ROOTS_SECOND);
            } else if (k == ROOTS_DELAY - 1 + ROOTS_SECOND) {
                for (int i = ROOTS_COUNT; i < s.areas.size(); i++) if (i >= s.areas.size() - ROOTS_COUNT) s.erupt(roots, s.areas.get(i));
            }
        });
        // 胞子の雨: 円が順に降る。溜めの構え(スキルで崩れる)。毒
        Move rain = Move.of("spore_rain").range(4 * BOSS_GROW, 20 * BOSS_GROW).cooldown(220).weight(2).timing(30, 30, 16).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(SPORE_COLOR);
        rain.onStart((m, t) -> {
            BlightedSpirit s = self(m);
            int n = phase2(m) ? RAIN_COUNT_2 : RAIN_COUNT, i = 0;
            for (Vec3 c : s.spots(t, n, RAIN_RANGE, 20 * BOSS_GROW)) s.show(Area.circle(c, RAIN_R), s.windup(rain) + RAIN_FIRST + RAIN_STEP * i++ + 1);
            Moves.sound(m, SoundEvents.SPORE_BLOSSOM_BREAK, 1.6F, 0.5F);
        }).active((m, t, k) -> {
            BlightedSpirit s = self(m);
            for (int i = 0; i < s.areas.size(); i++) {
                int land = RAIN_FIRST + RAIN_STEP * i;
                Area a = s.areas.get(i);
                if (k == land - RAIN_FALL) Moves.fx(m, MobFx.Kind.RAIN, a.origin(), RAIN_R, SPORE_COLOR);
                if (k == land) {
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, rain, e, Moves.atk(m, 0.9F), Vec3.ZERO, 0.1, ModEffects.POISON, 100);
                    Moves.fx(m, MobFx.Kind.SPORES, a.origin(), RAIN_R, SPORE_COLOR);
                }
            }
        });
        // 角の構え: 守りの構え(スキルで崩れる)
        Move guard = Move.of("guard").range(0, 8 * BOSS_GROW).cooldown(240).weight(1).timing(6, 60, 6).stance(Stance.GUARD)
                .when((m, t) -> m.getHealth() < m.getMaxHealth() * 0.9F);
        guard.onStart((m, t) -> Moves.sound(m, SoundEvents.WOOD_HIT, 1.2F, 0.5F));
        // 根の走り: 前へ走る直線。手前から順に突き出す
        Move line = Move.of("root_line").range(3 * BOSS_GROW, LINE_LEN).cooldown(110).weight(2).timing(18, 12, 16).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR).noAim();
        line.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), LINE_LEN, LINE_HALF), self(m).windup(line)))
                .onFire((m, t) -> {
                    Moves.sound(m, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.6F);
                    Moves.fx(m, MobFx.Kind.ROOT_LINE, self(m).feet(), m.getYRot(), LINE_LEN, ROOT_COLOR, false);   // 大技の演出: 走って突き出る根
                })
                .active((m, t, k) -> {
                    if (k % LINE_STEP != 0 || k / LINE_STEP >= LINE_PARTS) return;
                    Area whole = self(m).areas.get(0);
                    double part = LINE_LEN / LINE_PARTS, from = part * (k / LINE_STEP);
                    Vec3 dir = Vec3.directionFromRotation(0F, whole.yaw());
                    Area seg = Area.line(whole.origin().add(dir.scale(from)), whole.yaw(), part, LINE_HALF);
                    for (LivingEntity e : Moves.foesIn(m, seg)) if (m.markOnce("line" + e.getId())) Moves.hit(m, line, e, Moves.atk(m, 1.3F), dir.scale(0.3), 0.7);
                    Moves.fx(m, MobFx.Kind.ROOTS, seg.center(), LINE_HALF + 0.3, ROOT_COLOR);
                });
        // 開花(第二形態): 体の近くだけ安全な輪。溜めの構え。噴いた後の隙に茸がむき出し
        Move bloom = Move.of("bloom").range(0, BLOOM_OUT).cooldown(320).weight(2).timing(36, 6, 30).grade(HitGrade.ULTIMATE).unparryable().stance(Stance.CHARGE).sign(SPORE_COLOR)
                .when((m, t) -> phase2(m));
        bloom.onStart((m, t) -> self(m).show(Area.ring(self(m).feet(), BLOOM_IN, BLOOM_OUT), self(m).windup(bloom)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                        Moves.hit(m, bloom, e, Moves.atk(m, 1.8F), Moves.flat(m.position(), e.position()).scale(0.9), 0.4, ModEffects.POISON, 120);
                    Moves.fx(m, MobFx.Kind.BURST, m.position(), BLOOM_OUT, SPORE_COLOR);
                    Moves.fx(m, MobFx.Kind.SPORES, m.position(), BLOOM_OUT, SPORE_COLOR);
                    Moves.fx(m, MobFx.Kind.GROUND_RUPTURE, m.position(), 0F, BLOOM_OUT * 0.7, ROOT_COLOR, false);   // 大技の演出: 地を割って咲く胞子の花
                    Moves.fx(m, MobFx.Kind.MAGIC_CIRCLE, m.position(), 30F, BLOOM_OUT, SPORE_COLOR, false);
                    Moves.sound(m, SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
                });
        // 根の陣(第二形態): 8 本の放射。発動の瞬間に、半分ずらした 8 本がもう一度出る
        Move field = Move.of("root_field").range(0, FIELD_LEN).cooldown(260).weight(2).timing(22, 20, 18).grade(HitGrade.HEAVY).unparryable().sign(ROOT_COLOR).noAim()
                .when((m, t) -> phase2(m));
        field.onStart((m, t) -> {
            BlightedSpirit s = self(m);
            for (int i = 0; i < FIELD_SPOKES; i++) s.show(Area.line(s.feet(), m.getYRot() + 360F / FIELD_SPOKES * i, FIELD_LEN, FIELD_HALF), s.windup(field));
        }).onFire((m, t) -> {
            BlightedSpirit s = self(m);
            for (int i = 0; i < FIELD_SPOKES; i++) s.eruptLine(field, s.areas.get(i));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), 4.0, ROOT_COLOR);
            for (int i = 0; i < FIELD_SPOKES; i++) s.show(Area.line(s.feet(), m.getYRot() + 360F / FIELD_SPOKES * (i + 0.5F), FIELD_LEN, FIELD_HALF), FIELD_SECOND);
        }).active((m, t, k) -> {
            BlightedSpirit s = self(m);
            if (k != FIELD_SECOND - 1) return;
            for (int i = FIELD_SPOKES; i < s.areas.size(); i++) s.eruptLine(field, s.areas.get(i));
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), 4.0, ROOT_COLOR);
        });
        // 咆哮: 登場と形態の変わり目に force で出すだけ(自分では選ばない)。周りを押し返す。第二形態へ入る時は茸が開く
        Move roar = Move.of("roar").cooldown(0).weight(1).timing(0, 30, 10).armor(1000F).when((m, t) -> false);
        roar.onFire((m, t) -> {
            BlightedSpirit s = self(m);
            com.mmmo.mob.Roars.play(m, 2F);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), ROAR_R);
            if (s.bloomPending) {
                s.bloomPending = false;
                Moves.fx(m, MobFx.Kind.SPORES, m.position().add(0, 2.5 * BOSS_GROW, 0), 5.0, SPORE_COLOR);
                Moves.fx(m, MobFx.Kind.BURST, m.position(), 6.0, SPORE_COLOR);
            }
            for (LivingEntity e : Moves.foes(m, m.position(), ROAR_R)) {
                Vec3 v = Moves.flat(m.position(), e.position()).scale(1.2);
                e.push(v.x, 0.4, v.z);
                e.hurtMarked = true;
            }
        });
        return List.of(gore, sweep, stomp, charge, roots, rain, guard, line, bloom, field, roar);
    }

    /** 円の根の突き上げ。 */
    private void erupt(Move move, Area a) {
        for (LivingEntity e : Moves.foesIn(this, a)) Moves.hit(this, move, e, Moves.atk(this, 1.3F), Vec3.ZERO, 0.8);
        Moves.fx(this, MobFx.Kind.ROOTS, a.origin(), a.a(), ROOT_COLOR);
        Moves.sound(this, SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.7F);
    }

    /** 直線の根の突き上げ(線に沿って 3 か所に根を出す)。 */
    private void eruptLine(Move move, Area a) {
        for (LivingEntity e : Moves.foesIn(this, a)) Moves.hit(this, move, e, Moves.atk(this, 1.3F), Vec3.ZERO, 0.7);
        Vec3 dir = Vec3.directionFromRotation(0F, a.yaw());
        for (int i = 0; i < 3; i++) Moves.fx(this, MobFx.Kind.ROOTS, a.origin().add(dir.scale(a.a() * (0.25 + 0.3 * i))), a.b() + 0.2, ROOT_COLOR);
    }

    @Override
    public double fxScale() {
        return BOSS_GROW;
    }

}
