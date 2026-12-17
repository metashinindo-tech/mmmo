package com.mmmo.mob.kinds;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.Set;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 天秤の徴税人(カルム荒野・沈んだ徴税の中庭の祭壇の主。Lv32。依頼者の指示 2026-11-19)。
 * 天秤: プレイヤーが与えた傷の TAX_RATE(第二形態 TAX_RATE2)は「税」として左の皿に溜まり、その分は本体に入らない。
 * 徴税人が当てた傷は右の皿に溜まる。皿の差が TIP を超えると天秤が傾く:
 * - 左(プレイヤー側)が重い → 返金: 溜まった税が一度に本体へ入り、崩れる(隙 = EXPOSED_MULT)。
 * - 右が重い → 取り立て: 溜まった分に応じた大技(周りの大きな円。パリィ不可)。
 * 皿の重さは割合で数える(左 = 税 ÷ 本体の最大体力、右 = 当てた傷 ÷ 相手の最大体力 × RIGHT_W)。所持金は取らない(依頼者の決定)。
 * 技: 棹秤の竿の振り下ろし・竿の突き・鎖の取り立て・硬貨投げ・分銅落とし・傾け・(第二形態)判決・秤の嵐・取り立て(傾いた時だけ)・咆哮。
 * 数値は私の判断の初期値。形・動きは tools/gen_mobs.py の tax_collector。竿の傾きの描画は client/mob/TaxCollectorModel。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public class TaxCollector extends AltarBoss {

    public static final String ID = "tax_collector";
    public static final int COLOR = 0xF2C94C, DEBT = 0xC84A3A;
    public static final double PHASE2 = 0.15;
    public static final float EXPOSED_MULT = 2.0F;
    public static final Set<String> EXPOSING = Set.of("collect", "verdict");
    /** 税の割合(第一・第二形態)、傾く差、右の皿の重み。 */
    public static final float TAX_RATE = 0.30F, TAX_RATE2 = 0.50F, TIP = 0.05F, RIGHT_W = 0.12F;
    /** 取り立ての倍率: 基 + 差 × 伸び(上限)。 */
    public static final float COLLECT_BASE = 1.4F, COLLECT_PER = 8F, COLLECT_MAX = 3.0F;
    private static final double K = 1.6;
    public static final double SLASH_AHEAD = 2.6 * K * BOSS_GROW, SLASH_R = 2.2 * K * BOSS_GROW, LUNGE_LEN = 6 * K * BOSS_GROW, LUNGE_HALF = 0.9 * K * BOSS_GROW,
            HOOK_LEN = 12 * K * BOSS_GROW, HOOK_HALF = 0.8 * K * BOSS_GROW, WEIGHT_R = 2.0 * K * BOSS_GROW, TILT_SIDE = 4.2 * K * BOSS_GROW,
            TILT_R = 2.8 * K * BOSS_GROW, COLLECT_R = 7.5 * K * BOSS_GROW, VERDICT_LEN = 16 * K * BOSS_GROW, VERDICT_HALF = 1.2 * K * BOSS_GROW,
            STORM_R = 1.6 * K * BOSS_GROW;
    /** 分銅の数と落ちる間(tick)、硬貨の数と開き、秤の嵐の数と間。 */
    public static final int WEIGHTS = 4, WEIGHT_STEP = 6, COINS = 5, STORM = 8, STORM_STEP = 3;
    public static final float COIN_SPREAD = 0.18F;
    /** 天秤が傾いたことを知らせる距離。 */
    public static final double TELL_RANGE = 40;

    /** 竿の傾き(−1 = 左が重い … 1 = 右が重い)。描画のため。 */
    private static final EntityDataAccessor<Float> TILT = SynchedEntityData.defineId(TaxCollector.class, EntityDataSerializers.FLOAT);

    private float left, right;
    private boolean refunding, collectPending;
    private float tiltO, tiltC;

    public TaxCollector(EntityType<? extends TaxCollector> type, Level level) {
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
        return 2.5 * K * BOSS_GROW;
    }

    @Override
    public double preferredMax() {
        return 6.0 * K * BOSS_GROW;
    }

    @Override
    protected BossEvent.BossBarColor barColor(int phase) {
        return phase == 1 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED;
    }

    @Override
    protected double phase2Speed() {
        return PHASE2;
    }

    @Override
    protected ResourceLocation rageId() {
        return Mmmo.id("tax_collector_rage");
    }

    @Override
    protected void onPhase2Roar() {
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 4.0, 0), 5.0, COLOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TILT, 0F);
    }

    // ---- 天秤

    /** 左の皿(税。本体の最大体力に対する割合)。 */
    public float leftPan() {
        return left;
    }

    /** 右の皿(徴税人が当てた傷。相手の最大体力に対する割合 × RIGHT_W)。 */
    public float rightPan() {
        return right;
    }

    public float taxRate() {
        return phase() == 2 ? TAX_RATE2 : TAX_RATE;
    }

    /** 竿の傾き(純関数): 差 ÷ TIP を −1〜1 に。 */
    public static float tiltOf(float left, float right) {
        return Mth.clamp((right - left) / TIP, -1F, 1F);
    }

    /** 竿の傾き(描画用。tick の間を均す)。 */
    public float tilt(float pt) {
        return Mth.lerp(pt, tiltO, tiltC);
    }

    public boolean exposed() {
        return isBroken() || isDown() || recoveringFrom(EXPOSING);
    }

    @Override
    protected float weakness(DamageSource source) {
        if (source.getEntity() == null) return 1F;
        return exposed() ? EXPOSED_MULT : 1F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || refunding || !(source.getEntity() instanceof Player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !isAlive())
            return super.hurt(source, amount);
        float taxed = amount * taxRate();
        float before = getHealth();
        boolean hit = super.hurt(source, amount - taxed);
        if (hit || getHealth() < before) {
            left += taxed / getMaxHealth();
            weigh();
        }
        return hit;
    }

    /** 徴税人が当てた傷を右の皿へ。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof TaxCollector tc && event.getEntity() instanceof Player p && !tc.level().isClientSide)
            tc.charge(event.getNewDamage(), p.getMaxHealth());
    }

    /** 相手(最大体力 victimMax)に dealt の傷を当てた分を、右の皿へ載せる。 */
    public void charge(float dealt, float victimMax) {
        if (victimMax <= 0) return;
        right += dealt / victimMax * RIGHT_W;
        weigh();
    }

    /** 皿を量る: 傾きを描画へ送り、傾き切ったら返金か取り立て。 */
    private void weigh() {
        entityData.set(TILT, tiltOf(left, right));
        if (left - right >= TIP) refund();
        else if (right - left >= TIP && !collectPending && moveGoal != null) {
            collectPending = true;
            moveGoal.force("collect");
            Moves.sound(this, SoundEvents.CHAIN_PLACE, 2.0F, 0.5F);
            tell("mmmo.tax_collector.collect");
        }
    }

    /** 返金: 溜まった税を一度に受けて崩れる。 */
    public void refund() {
        float due = left * getMaxHealth();
        left = 0F;
        right = 0F;
        collectPending = false;
        entityData.set(TILT, 0F);
        if (moveGoal != null) moveGoal.interrupt();
        refunding = true;
        try {
            invulnerableTime = 0;
            super.hurt(damageSources().generic(), due);
        } finally {
            refunding = false;
        }
        if (isAlive()) breakStance(null);
        Moves.fx(this, MobFx.Kind.BURST, position().add(0, 5.0, 0), 4.0, COLOR);
        Moves.sound(this, SoundEvents.CHAIN_BREAK, 2.0F, 0.6F);
        Moves.sound(this, SoundEvents.PLAYER_LEVELUP, 1.4F, 1.6F);
        tell("mmmo.tax_collector.refund");
    }

    /** 近くの人に一行で知らせる。 */
    private void tell(String key) {
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(TELL_RANGE)))
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable(key), true);
    }

    /** 取り立ての倍率(純関数)。 */
    public static float collectMult(float left, float right) {
        return Math.min(COLLECT_MAX, COLLECT_BASE + Math.max(0F, right - left) * COLLECT_PER);
    }

    @Override
    public void tick() {
        super.tick();
        tiltO = tiltC;
        tiltC += Mth.clamp(entityData.get(TILT) - tiltC, -0.08F, 0.08F);
    }

    // ---- 技

    private static TaxCollector self(MmmoMob m) {
        return (TaxCollector) m;
    }

    @Override
    protected List<Move> buildMoves() {
        Move slash = Move.of("slash").range(0, SLASH_AHEAD + SLASH_R).cooldown(50).weight(5).timing(14, 4, 14).grade(HitGrade.HEAVY).sign(COLOR).noAim();
        slash.onStart((m, t) -> self(m).show(Area.circle(self(m).ahead(SLASH_AHEAD), SLASH_R), self(m).windup(slash)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, slash, e, Moves.atk(m, 1.2F), Moves.facing(m).scale(0.5), 0.2);
                    Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), SLASH_R, COLOR);
                    Moves.sound(m, SoundEvents.ANVIL_LAND, 0.9F, 0.7F);
                });
        Move lunge = Move.of("lunge").range(0, LUNGE_LEN).cooldown(50).weight(4).timing(14, 5, 16).grade(HitGrade.LIGHT).sign(COLOR).noAim();
        lunge.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), LUNGE_LEN, LUNGE_HALF), self(m).windup(lunge)))
                .onFire((m, t) -> {
                    for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0))) Moves.hit(m, lunge, e, Moves.atk(m, 0.9F), Moves.facing(m).scale(0.8), 0.1);
                    Moves.sound(m, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.7F);
                });
        Move hook = Move.of("hook").range(3 * BOSS_GROW, HOOK_LEN).cooldown(120).weight(3).timing(18, 8, 20).grade(HitGrade.HEAVY).unparryable().stance(Stance.ATTACK)
                .sign(COLOR).noAim();
        hook.onStart((m, t) -> {
            self(m).show(Area.line(self(m).feet(), m.getYRot(), HOOK_LEN, HOOK_HALF), self(m).windup(hook));
            Moves.sound(m, SoundEvents.CHAIN_STEP, 1.2F, 0.6F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, self(m).areas.get(0)))
                Moves.hit(m, hook, e, Moves.atk(m, 0.9F), Moves.flat(e.position(), m.position()).scale(1.2), 0.25);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.2F, 0.8F);
        });
        Move coins = Move.of("coins").range(3, 16 * K * BOSS_GROW).cooldown(80).weight(3).timing(14, 6, 14).grade(HitGrade.LIGHT);
        coins.onFire((m, t) -> {
            for (int i = 0; i < COINS; i++) {
                MagicBolt b = Moves.shoot(m, HitGrade.LIGHT, 0.9F);
                if (b == null) continue;
                b.setColor(COLOR);
                b.setDeltaMovement(b.getDeltaMovement().yRot((i - (COINS - 1) / 2F) * COIN_SPREAD));
            }
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.6F, 1.4F);
        });
        Move weights = Move.of("weights").range(0, 16 * K * BOSS_GROW).cooldown(130).weight(3).timing(18, 24, 16).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        weights.onStart((m, t) -> {
            TaxCollector s = self(m);
            List<Vec3> at = s.spots(t, WEIGHTS, 2.5 * K * BOSS_GROW, 16 * K * BOSS_GROW);
            for (int i = 0; i < at.size(); i++) s.show(Area.circle(at.get(i), WEIGHT_R), s.windup(weights) + WEIGHT_STEP * i + 2);
        }).active((m, t, k) -> {
            TaxCollector s = self(m);
            if (k % WEIGHT_STEP != 0 || k / WEIGHT_STEP >= s.areas.size()) return;
            Area a = s.areas.get(k / WEIGHT_STEP);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                e.invulnerableTime = 0;
                Moves.hit(m, weights, e, Moves.atk(m, 1.1F), Vec3.ZERO, 0.0);
            }
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), WEIGHT_R, COLOR);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1.0F, 0.5F);
        });
        Move tilt = Move.of("tilt").range(0, TILT_SIDE + TILT_R).cooldown(90).weight(3).timing(16, 6, 18).grade(HitGrade.HEAVY).sign(COLOR).noAim();
        tilt.onStart((m, t) -> {
            TaxCollector s = self(m);
            Vec3 side = Moves.facing(m).yRot((float) Math.PI / 2).scale(TILT_SIDE);
            s.show(Area.circle(m.position().add(side), TILT_R), s.windup(tilt));
            s.show(Area.circle(m.position().subtract(side), TILT_R), s.windup(tilt));
        }).onFire((m, t) -> {
            for (Area a : self(m).areas) {
                for (LivingEntity e : Moves.foesIn(m, a)) {
                    e.invulnerableTime = 0;
                    Moves.hit(m, tilt, e, Moves.atk(m, 1.2F), Moves.flat(a.origin(), e.position()).scale(0.7), 0.3);
                }
                Moves.fx(m, MobFx.Kind.SHOCKWAVE, a.origin(), TILT_R, COLOR);
            }
            Moves.sound(m, SoundEvents.ANVIL_LAND, 1.2F, 0.6F);
        });
        // 取り立て: 天秤が右へ傾いた時だけ(weigh が force する)。周りの大きな円、溜まった分で重くなる
        Move collect = Move.of("collect").range(0, 99).cooldown(0).weight(0).timing(30, 6, 30).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(DEBT).noAim()
                .when((m, t) -> self(m).collectPending);
        collect.onStart((m, t) -> {
            self(m).show(Area.circle(m.position(), COLLECT_R), self(m).windup(collect));
            Moves.sound(m, SoundEvents.CHAIN_PLACE, 2.0F, 0.4F);
        }).onFire((m, t) -> {
            TaxCollector s = self(m);
            float mult = collectMult(s.left, s.right);
            for (LivingEntity e : Moves.foesIn(m, s.areas.get(0))) Moves.hit(m, collect, e, Moves.atk(m, mult), Moves.flat(m.position(), e.position()).scale(1.0), 0.4);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position(), COLLECT_R, DEBT);
            Moves.fx(m, MobFx.Kind.COIN_BURST, m.position(), 0F, COLLECT_R, COLOR, false);   // 大技の演出: 取り立てた硬貨が跳ね上がって散る
            Moves.sound(m, SoundEvents.ANVIL_LAND, 2.0F, 0.4F);
            s.left = 0F;
            s.right = 0F;
            s.collectPending = false;
            s.entityData.set(TILT, 0F);
        });
        Move verdict = Move.of("verdict").range(0, VERDICT_LEN).cooldown(140).weight(3).timing(22, 8, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim()
                .when((m, t) -> self(m).phase() == 2);
        verdict.onStart((m, t) -> self(m).show(Area.line(self(m).feet(), m.getYRot(), VERDICT_LEN, VERDICT_HALF), self(m).windup(verdict)))
                .onFire((m, t) -> {
                    Area a = self(m).areas.get(0);
                    for (LivingEntity e : Moves.foesIn(m, a)) Moves.hit(m, verdict, e, Moves.atk(m, 1.6F), Moves.facing(m).scale(1.0), 0.3);
                    Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(Moves.facing(m).scale(VERDICT_LEN / 2)), VERDICT_LEN / 2, COLOR);
                    Moves.sound(m, SoundEvents.BELL_BLOCK, 2.0F, 0.6F);
                });
        Move storm = Move.of("storm").range(0, 16 * K * BOSS_GROW).cooldown(160).weight(3).timing(22, 30, 16).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE)
                .sign(COLOR).noAim().when((m, t) -> self(m).phase() == 2);
        storm.onStart((m, t) -> {
            TaxCollector s = self(m);
            List<Vec3> at = s.spots(t, STORM, 4 * K * BOSS_GROW, 16 * K * BOSS_GROW);
            for (int i = 0; i < at.size(); i++) s.show(Area.circle(at.get(i), STORM_R), s.windup(storm) + STORM_STEP * i + 2);
            Moves.sound(m, SoundEvents.AMETHYST_BLOCK_CHIME, 2F, 0.6F);
        }).active((m, t, k) -> {
            TaxCollector s = self(m);
            if (k % STORM_STEP != 0 || k / STORM_STEP >= s.areas.size()) return;
            Area a = s.areas.get(k / STORM_STEP);
            for (LivingEntity e : Moves.foesIn(m, a)) {
                e.invulnerableTime = 0;
                Moves.hit(m, storm, e, Moves.atk(m, 0.7F), Vec3.ZERO, 0.0);
            }
            Moves.fx(m, MobFx.Kind.BURST, a.origin(), STORM_R, COLOR);
            Moves.fx(m, MobFx.Kind.COIN_BURST, a.origin(), 0F, STORM_R, COLOR, false);   // 大技の演出: 硬貨の雨の着弾
        });
        return List.of(slash, lunge, hook, coins, weights, tilt, collect, verdict, storm, roarMove(COLOR));
    }

    /** テスト用: 皿を置く。 */
    public void setPans(float left, float right) {
        this.left = left;
        this.right = right;
        entityData.set(TILT, tiltOf(left, right));
    }

    public boolean collectPending() {
        return collectPending;
    }
}
