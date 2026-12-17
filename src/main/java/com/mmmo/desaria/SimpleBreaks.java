package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.desaria.Breaks.Field;
import com.mmmo.desaria.Breaks.Kind;
import com.mmmo.economy.Money;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 単純な権能(依頼者の決定 2026-11-23「もっと時間限定の分かりやすい効果がいい」。背後・縮地は前のまま)。
 * どの権能も「◯ 秒の間、△ が □」。形の違い: 武器 = 攻めの効果、防具 = 守りの効果、陣 = 両方を半分の強さで陣の中の味方全員に、変身 = 両方を自分に。
 * 前の働き(Breaks・BreakWishes)は消さずに残す: ENABLED を false にすると前の権能に戻る。
 * 強さは「強く」の倍率(Breaks.power)を掛ける。確率で起きる物は、陣では半分の確率。倒れる傷を耐える物(巻き戻し・身代金の防具)は自分の権能だけ(陣は無し)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SimpleBreaks {
    /** 単純な権能を使う(false = 前の権能)。 */
    public static final boolean ENABLED = true;
    /** 陣の強さ(自分の権能に対して)。仲間に効く範囲(分け合い・借用・誓約)。 */
    public static final float FIELD_SHARE = 0.5F;
    public static final double ALLY_RANGE = 8, REVERSE_RANGE = 16, MELEE_REACH = 3.5, SLOW_RANGE = 8, TURN_RANGE = 16, OATH_RANGE = 32;
    /** 逆因果の跳ね返し、死の継承の回復、確定の守り、巻き戻しの二撃目と耐える体力、遅延の速さ、時止めの止まる長さ(tick)と守り。 */
    public static final float REFLECT = 0.5F, INHERIT_HEAL = 0.1F, CERTAIN_GUARD = 0.5F, AGAIN = 0.3F, SAVE_HEALTH = 0.5F, DELAY_SPEED = 0.5F, STOP_GUARD = 0.3F;
    public static final int STOP_TICKS = 40, AGAIN_DELAY = 4;
    /** 確定の攻め: 会心率の上げ幅(依頼者の指示 2026-11-24: 全部会心 → 会心率 +50%)。陣は半分。 */
    public static final float CERTAIN_CRIT = 0.5F;
    /** 反転の吸収と回復、盾化の守りと次の一撃、等価のマナの減り、無重の空中、分け合い、借用の待ちの速さ、誓約の回復(1 秒)。 */
    public static final float DRAIN = 0.1F, REVERT_HEAL = 0.3F, SHIELD_GUARD = 0.4F, SHIELD_NEXT = 0.5F, EQUAL_COST = 0.5F, AIR = 0.5F, SHARE = 0.2F,
            BORROW = 1.0F, OATH_REGEN = 0.02F;
    /** 身代金の一撃(+50%)と払う量(武器 = 雑魚 RANSOM_MOBS 体ぶん、防具 = 1 レベルの稼ぎの RANSOM_RISE 倍)、耐える体力。 */
    public static final float RANSOM_HIT = 0.5F, RANSOM_RISE_HEALTH = 0.3F;
    public static final double RANSOM_MOBS = 100, RANSOM_RISE = 5.0, INVEST_FEE = 3.0;
    /** 投資の能力値(+20%)・終わった後(−10%、30 秒)・最大体力(+30%)。 */
    public static final float INVEST_STAT = 0.2F, INVEST_AFTER = -0.1F, INVEST_HEALTH = 0.3F;
    public static final int INVEST_AFTER_TICKS = 600;
    /** 同士討ち(狙いを変える長さ・防具で向きを変える割合)・禁止(技を封じる長さ)・隷属(味方になる長さ)。 */
    public static final int TURN_TICKS = 100, FORBID_TICKS = 100, THRALL_TICKS = 200;
    public static final float TURN_CHANCE = 0.3F;

    /** 権能ごとの長さ(秒。依頼者の決定 2026-11-23: 20〜30 秒)。 */
    public static final Map<Kind, Integer> SECONDS = new EnumMap<>(Kind.class);

    static {
        for (Kind k : Kind.values()) SECONDS.put(k, 25);
        SECONDS.put(Kind.INHERIT, 30);
        SECONDS.put(Kind.CERTAIN, 20);
        SECONDS.put(Kind.STOP, 20);
        SECONDS.put(Kind.OATH, 30);
    }

    public static final ResourceLocation SPEED_ID = Mmmo.id("desaria_simple_speed"), HEALTH_ID = Mmmo.id("desaria_simple_health"), KNOCK_ID = Mmmo.id("desaria_simple_knock");

    static final class S {
        @Nullable
        Kind kind;
        Form form = Form.ARMS;
        long until;
        float scale = 1F;
        boolean paid, saved;
        long afterUntil;
        final Set<UUID> once = new HashSet<>();
    }

    private static final Map<UUID, S> STATES = new HashMap<>();
    /** 盾化(武器): 次に受ける一撃が軽くなる人 → 強さ。 */
    private static final Map<UUID, Float> NEXT_HALF = new HashMap<>();

    private SimpleBreaks() {}

    /** 前の権能で動かす人(テスト用。前の働きのテストが使う)。 */
    private static final Set<UUID> CLASSIC = new HashSet<>();

    /** テスト用: p の権能を前の働きで動かす。 */
    public static void classic(Player p, boolean on) {
        if (on) CLASSIC.add(p.getUUID());
        else CLASSIC.remove(p.getUUID());
    }

    /** この権能を単純な形で動かすか(背後・縮地は前のまま)。 */
    public static boolean covers(@Nullable Kind k) {
        return ENABLED && k != null && k != Kind.BEHIND && k != Kind.BLINK;
    }

    /** p のこの権能を単純な形で動かすか。 */
    public static boolean covers(Player p, @Nullable Kind k) {
        return covers(k) && !CLASSIC.contains(p.getUUID());
    }

    public static int ticks(Kind k, int longer) {
        return Math.round(SECONDS.get(k) * 20 * (1 + Breaks.GROW_STEP * longer));
    }

    private static S s(Player p) {
        return STATES.computeIfAbsent(p.getUUID(), u -> new S());
    }

    /** 自分の権能が効いている。 */
    public static boolean active(Player p) {
        S s = STATES.get(p.getUUID());
        return s != null && s.kind != null && p.level().getGameTime() < s.until;
    }

    // ---- 放つ(Breaks.fire から。ゲージは使った後)

    static void fire(ServerPlayer p, Kind k, Form f, float scale, int longer) {
        int ticks = ticks(k, longer);
        switch (f) {
            case ARMS -> {
                if (!Desarias.inhabiting(p)) {
                    Desarias.inhabit(p, ticks, ok -> {   // 宿る長さ = 効き目の長さ(2026-11-25)
                        if (ok) start(p, k, f, scale, ticks);
                        else Breaks.setGauge(p, Breaks.GAUGE_MAX);   // 宿れなかった時はゲージを戻す
                        SkillRunner.sync(p);
                    });
                } else {
                    start(p, k, f, scale, ticks);
                }
                Desarias.inhabitAgain(p, ticks);
            }
            case FIELD -> {
                int[] t = Breaks.FORM_TIME.get(k);
                Field fd = Breaks.plantSimpleField(p, k, t == null ? 10 : t[1], FIELD_SHARE * scale, ticks);
                Breaks.lock(p, ticks);
                if (k == Kind.RANSOM) fd.paid = Money.spend(p, ransomFee(p));
                else if (k == Kind.INVEST) fd.paid = Money.spend(p, investFee(p));
                p.displayClientMessage(Component.translatable("mmmo.desaria.break.fire", Breaks.name(Desarias.get(p))), true);
            }
            case MORPH -> {
                Desarias.toggleOn(p);
                if (!Desarias.get(p).arms().on()) {
                    Breaks.setGauge(p, Breaks.GAUGE_MAX);   // 変身できなかった(マナ不足など)
                    return;
                }
                start(p, k, f, scale, ticks);
            }
            default -> {
                Desarias.fx(p, SoundEvents.BEACON_ACTIVATE);
                start(p, k, f, scale, ticks);
            }
        }
    }

    /** 効果を始める(テストからも)。 */
    public static void start(ServerPlayer p, Kind k, Form f, float scale, int ticks) {
        S s = s(p);
        if (s.kind != null) end(p, s);
        s.kind = k;
        s.form = f;
        s.until = p.serverLevel().getGameTime() + ticks;
        Breaks.lock(p, ticks);
        s.scale = scale;
        s.saved = false;
        s.paid = false;
        s.once.clear();
        // 払いの要る効果: 身代金の攻め(武器・変身)と投資の守り(防具・変身)。払えない時はその効果だけ出ない
        boolean needPay = k == Kind.RANSOM && f != Form.ARMOR || k == Kind.INVEST && f != Form.ARMS;
        if (needPay) {
            s.paid = Money.spend(p, k == Kind.RANSOM ? ransomFee(p) : investFee(p));
            if (!s.paid) p.displayClientMessage(Component.translatable("mmmo.desaria.break.unpaid"), false);
        }
        p.displayClientMessage(Component.translatable("mmmo.desaria.break.fire", Breaks.name(Desarias.get(p))), true);
        if (f == Form.ARMS) Breaks.glint(p, true);
        if (k == Kind.INVEST) Progression.applyStats(p, false);
        refresh(p);
    }

    static void end(ServerPlayer p, S s) {
        Kind k = s.kind;
        if (k == null) return;
        boolean loan = k == Kind.INVEST && s.form != Form.ARMOR;
        if (s.form == Form.ARMS) Breaks.glint(p, false);
        s.kind = null;
        if (loan) s.afterUntil = p.serverLevel().getGameTime() + INVEST_AFTER_TICKS;   // 投資の後の 30 秒は能力値 −10%
        if (k == Kind.INVEST) Progression.applyStats(p, false);
        refresh(p);
    }

    /** テスト用: 自分の権能を消す。 */
    public static void reset(ServerPlayer p) {
        S s = STATES.remove(p.getUUID());
        if (s != null && s.kind != null) {
            if (s.form == Form.ARMS) Breaks.glint(p, false);
        }
        NEXT_HALF.remove(p.getUUID());
        refresh(p);
    }

    static long ransomFee(ServerPlayer p) {
        return Math.max(1, Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, Progression.get(p).level()) * RANSOM_MOBS));
    }

    static long investFee(ServerPlayer p) {
        return Math.max(1, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * INVEST_FEE));
    }

    // ---- 強さ

    /**
     * p に今効いているその権能の強さ(0 = 無し)。attack = 攻めの効果(武器・変身)か守りの効果(防具・変身)か。
     * 自分の権能(強さ = 強くの倍率)と、味方の陣の中(陣の強さ = 半分)の大きい方。
     */
    public static float level(Player p, Kind k, boolean attack) {
        if (!covers(p, k) || !(p instanceof ServerPlayer sp)) return 0F;
        long now = p.level().getGameTime();
        float best = 0F;
        S s = STATES.get(p.getUUID());
        if (s != null && s.kind == k && now < s.until && (s.form == Form.MORPH || (s.form == Form.ARMS) == attack) && paidOk(k, s.form, attack, s.paid)) best = s.scale;
        for (Field f : Breaks.fields())
            if (f.simple && f.kind == k && f.until > now && f.strength > best && f.contains(p) && Breaks.ally(sp, f.owner) && paidOk(k, Form.FIELD, attack, f.paid)) best = f.strength;
        return best;
    }

    /** 味方の単純な陣の中に居る。 */
    private static boolean inField(ServerPlayer p) {
        long now = p.level().getGameTime();
        for (Field f : Breaks.fields()) if (f.simple && f.until > now && f.contains(p) && Breaks.ally(p, f.owner)) return true;
        return false;
    }

    /** 払いの要る効果(身代金の攻め・投資の守り。陣は両方)が払えているか。 */
    private static boolean paidOk(Kind k, Form f, boolean attack, boolean paid) {
        if (k == Kind.RANSOM && attack) return paid;
        if (k == Kind.INVEST && !attack) return paid;
        if (f == Form.FIELD && (k == Kind.RANSOM || k == Kind.INVEST)) return paid;
        return true;
    }

    /** 近くの仲間の権能も効く物(分け合い・借用・誓約): 自分の強さと、近く(8 マス)の仲間の自分の権能の大きい方。 */
    public static float aura(ServerPlayer p, Kind k, boolean attack) {
        float best = level(p, k, attack);
        for (ServerPlayer a : BreakWishes.allies(p, ALLY_RANGE)) {
            S s = STATES.get(a.getUUID());
            if (s != null && s.kind == k && a.level().getGameTime() < s.until && (s.form == Form.MORPH || (s.form == Form.ARMS) == attack)) best = Math.max(best, s.scale);
        }
        return best;
    }

    /** 強さが 1 未満の時は確率(陣 = 半分の確率)。 */
    private static boolean roll(LivingEntity e, float level) {
        return level >= 1F || (level > 0F && e.getRandom().nextFloat() < level);
    }

    // ---- フック(Breaks・BreakWishes から)

    /** 死の継承(攻め): 倒した敵の報酬が 2 倍(陣は半分の確率で 2 倍)。 */
    static int kills(ServerPlayer p) {
        return roll(p, level(p, Kind.INHERIT, true)) ? 2 : 1;
    }

    /** 誓約(攻め): o は killer(仲間)の倒した敵の報酬も受け取るか。 */
    static boolean oath(ServerPlayer o, ServerPlayer killer) {
        return o.level() == killer.level() && o.distanceTo(killer) <= OATH_RANGE && roll(o, level(o, Kind.OATH, true));
    }

    /** 投資の能力値の上げ下げ(Desarias.rankScale へ足す)。 */
    static double statBoost(ServerPlayer p) {
        float l = level(p, Kind.INVEST, true);
        if (l > 0) return INVEST_STAT * l;
        S s = STATES.get(p.getUUID());
        return s != null && s.afterUntil > p.level().getGameTime() ? INVEST_AFTER : 0;
    }

    /** 逆因果(攻め): 通常攻撃を振ると、届かない敵(16 マスまで)にも当たる。 */
    static void onSwing(ServerPlayer p, HitGrade grade) {
        float l = level(p, Kind.REVERSE, true);
        if (l <= 0) return;
        LivingEntity t = Breaks.aimed(p, REVERSE_RANGE);
        if (t == null || p.distanceTo(t) <= MELEE_REACH) return;
        Breaks.hurtInner(t, p, (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) * Math.min(1F, l));
        HitFeel.play(p.serverLevel(), p, t, t.position().add(0, t.getBbHeight() * 0.6, 0), grade, Breaks.color(p));
    }

    /** 補正(足し算: DamageSum。依頼者の決定 2026-11-25): 攻めの上乗せと、守りの軽減。 */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        if (!ENABLED || Breaks.inner()) return;
        LivingEntity hurt = event.getEntity();
        DamageSource src = event.getSource();
        if (event.getNewDamage() <= 0) return;
        if (src.getEntity() instanceof ServerPlayer a && hurt != a && !(hurt instanceof Player) && SkillEffects.canHit(a, hurt)) {
            float add = 0F;
            float w = level(a, Kind.WEIGHTLESS, true);
            if (w > 0 && !a.onGround()) add += AIR * w;
            add += SHARE * aura(a, Kind.SHARE, true);
            add += RANSOM_HIT * level(a, Kind.RANSOM, true);
            if (add != 0) com.mmmo.combat.DamageSum.out(hurt, src, add);
        }
        if (hurt instanceof ServerPlayer p) {
            double cut = guardCut(p);
            Float half = NEXT_HALF.remove(p.getUUID());
            if (half != null) cut += SHIELD_NEXT * half;
            if (cut != 0) com.mmmo.combat.DamageSum.cut(p, src, cut);
        }
    }

    /** 補正の後の傷で決まる物(吸収・もう一度・跳ね返し・倒れる傷)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!ENABLED || Breaks.inner()) return;
        LivingEntity hurt = event.getEntity();
        DamageSource src = event.getSource();
        float dmg = event.getNewDamage();
        if (dmg <= 0) return;
        long now = hurt.level().getGameTime();
        // 攻め
        if (src.getEntity() instanceof ServerPlayer a && hurt != a && !(hurt instanceof Player) && SkillEffects.canHit(a, hurt)) {
            float l = level(a, Kind.REVERT, true);
            if (l > 0) a.heal(dmg * DRAIN * l);
            l = level(a, Kind.REWIND, true);
            if (l > 0) {
                float again = dmg * AGAIN * l;
                Scheduler.later(a.serverLevel(), AGAIN_DELAY, () -> {
                    if (hurt.isAlive() && a.isAlive()) Breaks.hurtInner(hurt, a, again);
                });
            }
            l = level(a, Kind.SHIELD, true);
            if (l > 0) NEXT_HALF.merge(a.getUUID(), l, Math::max);
            boolean boss = Breaks.boss(hurt);
            S s = s(a);
            l = level(a, Kind.STOP, true);
            if (roll(a, l) && s.once.add(hurt.getUUID())) {
                hurt.addEffect(new MobEffectInstance(ModEffects.STUN, Math.round(STOP_TICKS * (boss ? 0.5F : 1F)), 0, false, true, true));
                hurt.setDeltaMovement(Vec3.ZERO);
            }
            l = level(a, Kind.TURN, true);
            if (!boss && hurt instanceof Mob && roll(a, l)) BreakWishes.charm(a, hurt, TURN_TICKS, false);
            l = level(a, Kind.FORBID, true);
            if (hurt instanceof MmmoMob && roll(a, l)) BreakWishes.BANS.put(hurt.getUUID(), new BreakWishes.Ban(Set.of(), true, now + FORBID_TICKS));
            l = level(a, Kind.THRALL, true);
            if (!boss && hurt instanceof MmmoMob && roll(a, l) && s.once.add(hurt.getUUID())) BreakWishes.charm(a, hurt, THRALL_TICKS, true);
        }
        // 守り
        if (hurt instanceof ServerPlayer p) {
            float l = level(p, Kind.FORBID, false);
            if (src.getDirectEntity() instanceof Projectile && roll(p, l)) {
                event.setNewDamage(0F);
                return;
            }
            if (src.is(DamageTypeTags.IS_FALL) && level(p, Kind.WEIGHTLESS, false) > 0) {
                event.setNewDamage(0F);
                return;
            }
            l = level(p, Kind.REVERSE, false);
            if (l > 0 && src.getEntity() instanceof LivingEntity at && at != p && at.isAlive()) Breaks.hurtInner(at, p, dmg * REFLECT * l);
            // 倒れる傷: 巻き戻し・身代金(自分の権能だけ。1 回)
            S s = STATES.get(p.getUUID());
            if (dmg >= p.getHealth() && s != null && s.kind != null && now < s.until && s.form != Form.ARMS && !s.saved) {
                if (s.kind == Kind.REWIND) {
                    s.saved = true;
                    dmg = 0F;
                    p.setHealth(p.getMaxHealth() * SAVE_HEALTH);
                } else if (s.kind == Kind.RANSOM && Money.spend(p, Math.max(1, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * RANSOM_RISE)))) {
                    s.saved = true;
                    dmg = 0F;
                    p.setHealth(p.getMaxHealth() * RANSOM_RISE_HEALTH);
                }
            }
            event.setNewDamage(dmg);
        }
    }

    /** 受ける傷に掛ける倍率(確定・時止め・盾化・分け合いの守り。0.1 より下げない)。 */
    public static float guard(ServerPlayer p) {
        return (float) Math.max(0.1, 1 - guardCut(p));
    }

    /** 守りの軽減の合計(足し算の補正。DamageSum)。 */
    public static double guardCut(ServerPlayer p) {
        return CERTAIN_GUARD * level(p, Kind.CERTAIN, false) + STOP_GUARD * level(p, Kind.STOP, false)
                + SHIELD_GUARD * level(p, Kind.SHIELD, false) + SHARE * aura(p, Kind.SHARE, false);
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (!ENABLED || !(event.getEntity() instanceof ServerPlayer p)) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0) return;
        float l = level(p, Kind.REVERT, false);
        if (l > 0 && p.isAlive()) p.heal(dmg * REVERT_HEAL * l);
        l = level(p, Kind.EQUAL, false);
        if (l > 0) com.mmmo.loot.GearIds.addMana(p, dmg * l);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!ENABLED || !(event.getSource().getEntity() instanceof ServerPlayer a) || event.getEntity() instanceof Player) return;
        float l = level(a, Kind.INHERIT, false);
        if (l > 0 && a.isAlive()) a.heal(a.getMaxHealth() * INHERIT_HEAL * l);
    }

    /** 等価(攻め): スキルのマナの減りが半分。 */
    @SubscribeEvent
    public static void onMana(io.redspace.ironsspellbooks.api.events.ChangeManaEvent event) {
        if (!ENABLED || !(event.getEntity() instanceof ServerPlayer p) || event.isCanceled()) return;
        float spent = event.getOldMana() - event.getNewMana();
        float l = spent > 0 ? level(p, Kind.EQUAL, true) : 0F;
        if (l > 0) event.setNewMana(event.getOldMana() - spent * Math.max(0.1F, 1F - EQUAL_COST * l));
    }

    /** 隷属(守り): 自分よりレベルの低い敵に狙われない。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (!ENABLED || !(event.getNewAboutToBeSetTarget() instanceof ServerPlayer p) || !(event.getEntity() instanceof MmmoMob mm)) return;
        if (mm.mobLevel() < Progression.get(p).level() && roll(p, level(p, Kind.THRALL, false))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!ENABLED || !(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        long now = p.serverLevel().getGameTime();
        S s = STATES.get(p.getUUID());
        if (s != null) {
            if (s.kind != null && s.form == Form.MORPH) {
                if (now >= s.until && Desarias.get(p).arms().on()) Desarias.toggleOn(p);   // 変身の長さが切れた
                if (!Desarias.get(p).arms().on() || !p.isAlive()) end(p, s);
            }
            if (s.kind != null && now >= s.until) end(p, s);
            if (s.afterUntil > 0 && s.afterUntil <= now) {
                s.afterUntil = 0;
                Progression.applyStats(p, false);
            }
        }
        refresh(p);
        S me0 = STATES.get(p.getUUID());
        if (me0 != null && me0.kind == null && !me0.once.isEmpty() && !inField(p)) me0.once.clear();   // 時止め・隷属・同士討ちの「1 体 1 度」は効き目ごと
        if (p.tickCount % 20 != 0) return;
        // 1 秒ごと
        float l = level(p, Kind.WEIGHTLESS, true);
        if (l > 0) p.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, l >= 1 ? 2 : 1, false, false, false));
        if (level(p, Kind.WEIGHTLESS, false) > 0) p.addEffect(new MobEffectInstance(ModEffects.WEIGHTLESS, 30, 0, false, false, false));
        l = aura(p, Kind.BORROW, true);
        if (l > 0) SkillRunner.hasten(p, Math.round(20 * BORROW * l));   // 待ちが倍の速さで減る(陣は 1.5 倍)
        if (level(p, Kind.BORROW, false) > 0) BreakWishes.copyBuffs(BreakWishes.allies(p, ALLY_RANGE), List.of(p));
        l = aura(p, Kind.OATH, false);
        if (l > 0) p.heal(p.getMaxHealth() * OATH_REGEN * l);
        l = level(p, Kind.DELAY, false);
        if (l > 0)
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SLOW_RANGE), e -> e != p && e.isAlive() && !(e instanceof Player) && SkillEffects.canHit(p, e)))
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, l >= 1 ? 2 : 1, false, true, true));
        l = level(p, Kind.TURN, false);
        if (l > 0) {
            S me = s(p);
            for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(TURN_RANGE), m -> m.isAlive() && m.getTarget() == p && !Breaks.boss(m)))
                if (me.once.add(m.getUUID()) && p.getRandom().nextFloat() < TURN_CHANCE * l) BreakWishes.charm(p, m, TURN_TICKS, false);
        }
    }

    /** 速さ・最大体力・押し返されにくさの付け直し(10 tick ごとと、始まり・終わり)。 */
    static void refresh(ServerPlayer p) {
        put(p.getAttribute(Attributes.ATTACK_SPEED), SPEED_ID, DELAY_SPEED * level(p, Kind.DELAY, true), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        float hp = INVEST_HEALTH * level(p, Kind.INVEST, false);
        put(p.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID, hp, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        put(p.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KNOCK_ID, level(p, Kind.STOP, false) > 0 ? 1.0 : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void put(@Nullable AttributeInstance a, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        if (a == null) return;
        if (amount <= 0) {
            a.removeModifier(id);
            return;
        }
        AttributeModifier m = a.getModifier(id);
        if (m == null || m.amount() != amount) a.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            S s = STATES.remove(p.getUUID());
            if (s != null && s.kind != null && s.form == Form.ARMS) Breaks.glint(p, false);
            NEXT_HALF.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        NEXT_HALF.clear();
    }
}
