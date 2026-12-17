package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.Domain;
import com.mmmo.desaria.Form;
import com.mmmo.desaria.Wish;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearIds;
import com.mmmo.mob.MmmoMob;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 職の極め(依頼者の決定 2026-11-16。数値は私の判断の初期値。docs/notes/p4-balance.md「職の極め」)。
 * 極めは「源(何を積むか)・条件(いつ効くか)・効果・欠点」の 4 つ。職ごとに既定を持つ(基本職は「芽」: 上限が小さく欠点なし)。
 * 極め度 = 源の付与の合計 ÷ 並の当たり 1 行の値 ÷ FULL_LINES(0〜1)。効果 = 上限 × 極め度、欠点 = 欠点の上限 × 極め度。
 * デザリア: 進化(形態 2・4・6)で源・条件・効果のうち 1 つを組み替える(部品 mastery_*)。願いと職が合えば欠点が半分(共鳴)。
 * 型ごと(顕現の間): 武具 = 源 +ARMS_LINES 行、鎧装 = 欠点なし・上限 −ARMOR_CUT、領域 = 陣の中の仲間に効果の半分、召喚 = 呼んだ物にも効く、
 * 変身 = 極め度 100% 扱い・変身のマナの減り ×MORPH_MANA。顕現の間は条件が 1 段ゆるむ。極め度 100% で最終スキルの代償が軽い。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Mastery {

    /** デザリアとの絡み(組み替え・共鳴・型ごとの扱い・顕現のゆるみ・最終スキルの代償・変身のマナ)。依頼者の指示 2026-11-16: 一旦止める(コードは残す)。 */
    public static final boolean DESARIA = false;
    /** 職の極めそのもの。依頼者の指示 2026-12-08「きわめけして」: 止める(効果・欠点・ステータスの行が全部無くなる。背後の判定 facing は他でも使うので残す)。 */
    public static final boolean ON = false;
    /** 極め度 100% に要る、並の当たり(個体差 0)の付与の行の数。 */
    public static final double FULL_LINES = 4.5;
    /** 上限(上級職・芽)と、欠点の上限(最大マナだけ別)。 */
    public static final double CAP = 0.25, SPROUT_CAP = 0.10, DRAWBACK = 0.10, MANA_DRAWBACK = 0.15;
    /** 共鳴で欠点に掛ける倍率。 */
    public static final double RESONANCE = 0.5;
    /** 型ごと: 武具の行・鎧装の上限の減り・領域の仲間の割合・変身のマナの倍率。進化の「源 +」の行。 */
    public static final double ARMS_LINES = 1.0, ARMOR_CUT = 0.05, FIELD_SHARE = 0.5, MORPH_MANA = 1.5, PLUS_LINES = 1.0;
    public static final int PLUS_MAX = 3;
    /** 条件の線(ゆるんだ時は LOOSE)。 */
    public static final double BEHIND_DOT = -0.3, BEHIND_LOOSE = 0.3, FRONT_DOT = 0.3, FAR = 20, FAR_LOOSE = 15, NEAR = 8;
    /** 連撃: 段の上限と、当てないと段が消えるまで(tick)。 */
    public static final int CHAIN_MAX = 5, CHAIN_TICKS = 40;
    /** スキル: ゆるんだ時、スキルの後この間の通常攻撃も数える(tick)。 */
    public static final int SKILL_AFTER = 60;
    /** 吸収 = 効果の量 × LEECH_RATIO を体力へ。守り = 当てた後 SHIELD_TICKS の間、受ける傷を 効果の量 × SHIELD_RATIO 減らす。 */
    public static final double LEECH_RATIO = 0.4, SHIELD_RATIO = 0.6;
    public static final int SHIELD_TICKS = 60;
    /** 最終スキルの代償(極め度 100% の時)。 */
    public static final int FINAL_COST = 3;
    public static final ResourceLocation DRAWBACK_ID = Mmmo.id("mastery_drawback");

    /** 源(付与の種類。どれも並の当たり 1 行で割って数える)。 */
    public enum Source {
        WALK_SPEED("walk_speed", AffixType.WALK_SPEED), DEFENSE("def", AffixType.DEFENSE), DEXTERITY("dex", AffixType.DEXTERITY),
        STRENGTH("str", AffixType.STRENGTH), INTELLECT("int", AffixType.INTELLECT), AGILITY("agi", AffixType.AGILITY),
        CRIT_DAMAGE("crit_damage", AffixType.CRIT_DAMAGE), POISON("poison", AffixType.POISON), ATTACK_SPEED("attack_speed", AffixType.ATTACK_SPEED),
        SPELL_COST("spell_cost", AffixType.SPELL_COST_1, AffixType.SPELL_COST_2, AffixType.SPELL_COST_3, AffixType.SPELL_COST_4),
        MELEE_RAW("melee_raw", AffixType.MELEE_RAW), THORNS("thorns", AffixType.THORNS, AffixType.REFLECTION), MAX_HP("max_hp", AffixType.MAX_HP),
        MANA_REGEN("mana_regen", AffixType.MANA_REGEN), LIFE_STEAL("life_steal", AffixType.LIFE_STEAL), MELEE_PCT("melee_pct", AffixType.MELEE_PCT),
        SPELL_PCT("spell_pct", AffixType.SPELL_PCT);

        public final String id;
        public final AffixType[] types;

        Source(String id, AffixType... types) {
            this.id = id;
            this.types = types;
        }
    }

    /** 条件(当てた時の物。効果が「当てた時」の種類の時だけ使う)。 */
    public enum Cond {
        AIR("air", Drawback.GROUND), BEHIND("behind", Drawback.FRONT), POISONED("poisoned", Drawback.IMMUNE), FAR("far", Drawback.NEAR),
        CHAIN("chain", Drawback.DECAY), SKILL("skill", Drawback.LOW_MANA), ALWAYS("always", Drawback.SLOW), DAGGER("dagger", Drawback.NONE);

        public final String id;
        public final Drawback drawback;

        Cond(String id, Drawback drawback) {
            this.id = id;
            this.drawback = drawback;
        }
    }

    /** 効果。hit = 条件を満たして当てた時、ほか = 支え役(条件は効果に付いている)。 */
    public enum Effect {
        DAMAGE("damage", true, Drawback.NONE), LEECH("leech", true, Drawback.NONE), SHIELD("shield", true, Drawback.NONE),
        THORNS("thorns", false, Drawback.SLOW), HEAL("heal", false, Drawback.WEAK), MANA("mana", false, Drawback.FRAIL);

        public final String id;
        public final boolean hit;
        public final Drawback drawback;

        Effect(String id, boolean hit, Drawback drawback) {
            this.id = id;
            this.hit = hit;
            this.drawback = drawback;
        }
    }

    /** 欠点。GROUND・FRONT・IMMUNE・NEAR・WEAK = 与える傷が減る、SLOW・LOW_MANA・FRAIL = 能力値が減る、DECAY = 連撃の段が消える。 */
    public enum Drawback {
        NONE("none"), GROUND("ground"), FRONT("front"), IMMUNE("immune"), NEAR("near"), DECAY("decay"), LOW_MANA("low_mana"), SLOW("slow"), WEAK("weak"), FRAIL("frail");

        public final String id;

        Drawback(String id) {
            this.id = id;
        }
    }

    /** 極めの形。 */
    public record Spec(Source source, Cond cond, Effect effect) {
        public Drawback drawback() {
            return effect.hit ? cond.drawback : effect.drawback;
        }

        Spec withSource(Source s) {
            return new Spec(s, cond, effect);
        }

        Spec withCond(Cond c) {
            return new Spec(source, c, effect);
        }

        Spec withEffect(Effect e) {
            return new Spec(source, cond, e);
        }
    }

    /** 上級職の既定(依頼者の承認 2026-11-16 の表)。 */
    public static final Map<String, Spec> JOBS = Map.of(
            JobTraits.DRAGOON, new Spec(Source.WALK_SPEED, Cond.AIR, Effect.DAMAGE),
            JobTraits.HEAVY_LANCER, new Spec(Source.DEFENSE, Cond.ALWAYS, Effect.DAMAGE),
            JobTraits.SHADOW_BLADE, new Spec(Source.DEXTERITY, Cond.BEHIND, Effect.DAMAGE),
            JobTraits.VENOMANCER, new Spec(Source.POISON, Cond.POISONED, Effect.DAMAGE),
            JobTraits.SNIPER, new Spec(Source.CRIT_DAMAGE, Cond.FAR, Effect.DAMAGE),
            JobTraits.HUNTER, new Spec(Source.ATTACK_SPEED, Cond.CHAIN, Effect.DAMAGE),
            JobTraits.ARCHMAGE, new Spec(Source.SPELL_COST, Cond.SKILL, Effect.DAMAGE),
            JobTraits.BASTION, new Spec(Source.THORNS, Cond.ALWAYS, Effect.THORNS),
            JobTraits.PALADIN, new Spec(Source.MAX_HP, Cond.ALWAYS, Effect.HEAL),
            JobTraits.SAGE, new Spec(Source.MANA_REGEN, Cond.ALWAYS, Effect.MANA));
    /** 基本職の芽(上限 SPROUT_CAP・欠点なし。暗殺者以外は私の判断の初期値)。 */
    public static final Map<String, Spec> SPROUTS = Map.of(
            ClassDefs.WARRIOR, new Spec(Source.STRENGTH, Cond.ALWAYS, Effect.DAMAGE),
            ClassDefs.KNIGHT, new Spec(Source.DEFENSE, Cond.ALWAYS, Effect.THORNS),
            ClassDefs.MAGE, new Spec(Source.INTELLECT, Cond.SKILL, Effect.DAMAGE),
            ClassDefs.ARCHER, new Spec(Source.DEXTERITY, Cond.FAR, Effect.DAMAGE),
            ClassDefs.ASSASSIN, new Spec(Source.MELEE_RAW, Cond.DAGGER, Effect.DAMAGE));
    /** 願いと職の共鳴(欠点が半分)。 */
    public static final Map<Wish, List<String>> RESONANT = new EnumMap<>(Map.of(
            Wish.FREEDOM, List.of(JobTraits.DRAGOON, JobTraits.HUNTER),
            Wish.TENACITY, List.of(JobTraits.HEAVY_LANCER, JobTraits.BASTION),
            Wish.GUARD, List.of(JobTraits.HEAVY_LANCER, JobTraits.BASTION),
            Wish.STRIKE, List.of(JobTraits.SHADOW_BLADE, JobTraits.SNIPER),
            Wish.DOMINION, List.of(JobTraits.VENOMANCER),
            Wish.INQUIRY, List.of(JobTraits.ARCHMAGE),
            Wish.BOND, List.of(JobTraits.PALADIN, JobTraits.SAGE),
            Wish.WEALTH, List.of(ClassDefs.ASSASSIN)));

    /** 組み替えの部品の名前の頭。 */
    public static final String PART = "mastery_", SRC = PART + "src_", COND = PART + "cond_", EFF = PART + "eff_", PLUS = PART + "plus_";
    /** 組み替えを選べる形態(進化した後の形態)。 */
    public static final List<Integer> REWRITE_TIERS = List.of(2, 4, 6);

    /**
     * 今の極め。
     *
     * @param spec     形(組み替えの後)
     * @param degree   極め度 0〜1
     * @param bonus    効果の量(上限 × 極め度)
     * @param penalty  欠点の量
     * @param sprout   芽(基本職)
     * @param resonant 共鳴
     * @param loose    条件がゆるんでいる(顕現の間)
     * @param form     顕現している型(null = 顕現していない)
     */
    public record View(Spec spec, double degree, double bonus, double penalty, boolean sprout, boolean resonant, boolean loose, @Nullable Form form) {}

    private static final class State {
        UUID chainTarget;
        int chain;
        long chainAt;
        long skillAt = Long.MIN_VALUE / 2;
        long shieldUntil;
        double shield;
        int synced = Integer.MIN_VALUE;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static boolean returning;

    private Mastery() {}

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    // ---- 純関数(テスト用に公開)

    /** 極め度(行の数から)。 */
    public static double degree(double lines) {
        return Math.max(0, Math.min(1, lines / FULL_LINES));
    }

    /** 職か基本職の既定(無ければ null)。 */
    @Nullable
    public static Spec base(String classId, String job) {
        if (!job.isEmpty()) return JOBS.get(job);
        return SPROUTS.get(classId);
    }

    /** 組み替えの部品を順に当てた形(同じ所を 2 回組み替えたら後の物。効果は同じ種類(当てた時・支え)の間だけ)。 */
    public static Spec rewrite(Spec base, java.util.Collection<String> parts) {
        Spec s = base;
        for (String id : parts) {
            if (id.startsWith(SRC)) {
                Source v = source(id.substring(SRC.length()));
                if (v != null) s = s.withSource(v);
            } else if (id.startsWith(COND)) {
                Cond v = cond(id.substring(COND.length()));
                if (v != null && s.effect().hit) s = s.withCond(v);
            } else if (id.startsWith(EFF)) {
                Effect v = effect(id.substring(EFF.length()));
                if (v != null && v.hit == s.effect().hit) s = s.withEffect(v);
            }
        }
        return s;
    }

    /** 「源 +」の部品の数。 */
    public static int plusCount(java.util.Collection<String> parts) {
        int n = 0;
        for (String id : parts) if (id.startsWith(PLUS)) n++;
        return Math.min(PLUS_MAX, n);
    }

    /** 欠点の量(芽・鎧装は 0、共鳴で半分)。 */
    public static double penalty(Drawback d, double degree, boolean sprout, boolean resonant, @Nullable Form form) {
        if (sprout || d == Drawback.NONE || form == Form.ARMOR) return 0;
        return (d == Drawback.LOW_MANA ? MANA_DRAWBACK : DRAWBACK) * degree * (resonant ? RESONANCE : 1);
    }

    /** 効果の量。 */
    public static double bonus(double degree, boolean sprout, @Nullable Form form) {
        double cap = (sprout ? SPROUT_CAP : CAP) - (form == Form.ARMOR ? ARMOR_CUT : 0);
        return Math.max(0, cap) * degree;
    }

    @Nullable
    public static Source source(String id) {
        for (Source s : Source.values()) if (s.id.equals(id)) return s;
        return null;
    }

    @Nullable
    public static Cond cond(String id) {
        for (Cond c : Cond.values()) if (c.id.equals(id)) return c;
        return null;
    }

    @Nullable
    public static Effect effect(String id) {
        for (Effect e : Effect.values()) if (e.id.equals(id)) return e;
        return null;
    }

    // ---- 今の極め

    /** 並の当たり 1 行の値(本人のレベル)。 */
    public static double unit(BaselineData d, AffixType type, int level) {
        double v = type.scale() == AffixType.Scale.STAT ? Baseline.affixStat(d, level, 0) : Gear.affixValue(d, type, level, 0);
        return v > 0 ? v : 1;
    }

    /** 源の行の数(付与だけ)。 */
    public static double lines(ServerPlayer p, Source s) {
        BaselineData d = Baseline.data();
        int level = Progression.get(p).level();
        double unit = unit(d, s.types[0], level), sum = 0;
        for (AffixType t : s.types) sum += GearIds.value(p, t);
        return sum / unit;
    }

    /** 今の極め(極めが無い職なら null)。 */
    @Nullable
    public static View view(ServerPlayer p) {
        if (!ON) return null;
        PlayerRpg r = Progression.get(p);
        Spec base = base(r.classId(), r.job());
        if (base == null) return null;
        boolean sprout = r.job().isEmpty();
        DesariaData data = Desarias.get(p);
        java.util.Collection<String> parts = DESARIA && data.hatched() ? data.parts() : List.of();
        Spec spec = rewrite(base, parts);
        Form form = DESARIA && data.hatched() && Desarias.manifested(p) ? Form.effective(data.form()) : null;
        double lines = lines(p, spec.source()) + plusCount(parts) * PLUS_LINES + (form == Form.ARMS ? ARMS_LINES : 0);
        double degree = form == Form.MORPH ? 1 : degree(lines);
        Wish wish = DESARIA && data.hatched() ? Wish.of(data.wish()) : null;
        String who = sprout ? r.classId() : r.job();
        boolean resonant = wish != null && RESONANT.getOrDefault(wish, List.of()).contains(who);
        return new View(spec, degree, bonus(degree, sprout, form), penalty(spec.drawback(), degree, sprout, resonant, form), sprout, resonant, form != null, form);
    }

    /** 最終スキルの代償(極め度 100% で軽い)。 */
    public static int finalLevelCost(ServerPlayer p, int base) {
        if (!DESARIA) return base;
        View v = view(p);
        return v != null && v.degree() >= 1 ? Math.min(base, FINAL_COST) : base;
    }

    /** 変身の間のマナの減りに掛ける倍率。 */
    public static double morphMana(ServerPlayer p) {
        return DESARIA && base(Progression.get(p).classId(), Progression.get(p).job()) != null ? MORPH_MANA : 1;
    }

    // ---- 条件

    /** 条件を満たす割合(0〜1)。attacker = 当てた物(本人・呼んだ物)。chain = 本人の連撃の段。 */
    public static double factor(Cond c, LivingEntity attacker, LivingEntity target, DamageSource source, boolean loose, int chain, long sinceSkill) {
        return switch (c) {
            case AIR -> !attacker.onGround() && (loose || attacker.fallDistance > 0) ? 1 : 0;
            case BEHIND -> facing(attacker, target) < (loose ? BEHIND_LOOSE : BEHIND_DOT) ? 1 : 0;
            case POISONED -> target.hasEffect(ModEffects.POISON) || loose && harmful(target) ? 1 : 0;
            case FAR -> attacker.distanceTo(target) >= (loose ? FAR_LOOSE : FAR) ? 1 : 0;
            case CHAIN -> chain / (double) CHAIN_MAX;
            case SKILL -> GearIds.isSkill(source) ? 1 : loose && sinceSkill <= SKILL_AFTER ? 1 : 0;
            case ALWAYS -> 1;
            case DAGGER -> {
                WeaponItem.Kind k = WeaponItem.kindOf(attacker.getMainHandItem());
                yield GearIds.isNormal(source) && (k == WeaponItem.Kind.DAGGER || loose && k == WeaponItem.Kind.SWORD) ? 1 : 0;
            }
        };
    }

    /** 敵の向きと、敵から見た当てた物の向きの内積(−1 = 真後ろ)。 */
    public static double facing(LivingEntity attacker, LivingEntity target) {
        // 背後攻撃が確定している最中(裂け目刺し)は真後ろとして扱う
        if (com.mmmo.skill.SkillEffects.forcedBehind()) return -1;
        Vec3 look = target.getLookAngle();
        Vec3 to = attacker.position().subtract(target.position());
        return to.lengthSqr() < 1e-6 ? 1 : look.dot(to.normalize());
    }

    private static boolean harmful(LivingEntity e) {
        for (MobEffectInstance i : e.getActiveEffects()) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) return true;
        return false;
    }

    /** 当てた傷の欠点(与える傷が減る物)。 */
    public static boolean penalized(Drawback d, ServerPlayer p, LivingEntity target) {
        return switch (d) {
            case GROUND -> p.onGround();
            case FRONT -> facing(p, target) > FRONT_DOT;
            case IMMUNE -> target instanceof MmmoMob m && m.def().resistOf("poison") >= 1F;
            case NEAR -> p.distanceTo(target) <= NEAR;
            case WEAK -> true;
            default -> false;
        };
    }

    // ---- 戦闘

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0 || returning) return;
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        Entity by = source.getEntity();
        double k = 1;
        if (by instanceof ServerPlayer p && target != p) {
            k += outgoing(p, target, source, event.getNewDamage());
            k += field(p, target, source);
        }
        if (k != 1) com.mmmo.combat.DamageSum.out(target, source, k - 1);   // 足し算(2026-11-25)
        if (target instanceof ServerPlayer p) incoming(p, event, by);
    }

    /** 本人が当てた時の増減。 */
    public static double outgoing(ServerPlayer p, LivingEntity target, DamageSource source, float damage) {
        View v = view(p);
        if (v == null) return 0;
        Spec s = v.spec();
        double k = 0;
        if (penalized(s.drawback(), p, target)) k -= v.penalty();
        if (!s.effect().hit) return k;
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        if (s.cond() == Cond.CHAIN) {
            long keep = chainTicks(v);
            boolean same = target.getUUID().equals(st.chainTarget) && now - st.chainAt <= keep;
            st.chain = same ? Math.min(CHAIN_MAX, st.chain + 1) : 1;
            st.chainTarget = target.getUUID();
            st.chainAt = now;
        }
        double f = factor(s.cond(), p, target, source, v.loose(), st.chain, now - st.skillAt);
        if (f <= 0 || v.bonus() <= 0) return k;
        switch (s.effect()) {
            case DAMAGE -> k += v.bonus() * f;
            case LEECH -> p.heal((float) (damage * v.bonus() * f * LEECH_RATIO));
            case SHIELD -> {
                st.shield = v.bonus() * f * SHIELD_RATIO;
                st.shieldUntil = now + SHIELD_TICKS;
            }
            default -> { }
        }
        return k;
    }

    /** 連撃の段が消えるまで(共鳴・ゆるみで倍、鎧装は消えない)。 */
    public static long chainTicks(View v) {
        if (v.form() == Form.ARMOR) return Long.MAX_VALUE;
        long t = CHAIN_TICKS;
        if (v.resonant()) t *= 2;
        if (v.loose()) t *= 2;
        return t;
    }

    /** 領域型: 仲間の陣の中で当てた時、持ち主の極めの効果の半分。 */
    private static double field(ServerPlayer p, LivingEntity target, DamageSource source) {
        double best = 0;
        for (Wish w : Wish.values()) {
            Domain.Zone z = Domain.covering(p, w, p);
            if (z == null || z.owner().equals(p.getUUID())) continue;
            ServerPlayer owner = p.server.getPlayerList().getPlayer(z.owner());
            View v = owner == null ? null : view(owner);
            if (v == null || v.form() != Form.FIELD || v.spec().effect() != Effect.DAMAGE) continue;
            best = Math.max(best, FIELD_SHARE * v.bonus() * factor(v.spec().cond(), p, target, source, v.loose(), 0, Long.MAX_VALUE));
        }
        return best;
    }

    /** 本人が受けた時: 守り(効果)と、守り手の返し(挑発の間)。 */
    private static void incoming(ServerPlayer p, LivingDamageEvent.Pre event, @Nullable Entity by) {
        State st = STATES.get(p.getUUID());
        if (st != null && st.shield > 0 && p.serverLevel().getGameTime() < st.shieldUntil)
            com.mmmo.combat.DamageSum.cut(p, event.getSource(), st.shield);
        if (!(by instanceof LivingEntity attacker) || attacker == p || !p.hasEffect(ModEffects.BULWARK)) return;
        View v = view(p);
        if (v == null || v.spec().effect() != Effect.THORNS || v.bonus() <= 0) return;
        float back = (float) (event.getNewDamage() * v.bonus());
        if (back <= 0) return;
        returning = true;
        try {
            attacker.hurt(p.damageSources().thorns(p), back);
        } finally {
            returning = false;
        }
    }

    /** 回復の効果: 自分が回復した量の bonus を近くの仲間へも。 */
    private static boolean sharing;

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (sharing || !(event.getEntity() instanceof ServerPlayer p) || event.getAmount() <= 0) return;
        View v = view(p);
        if (v == null || v.spec().effect() != Effect.HEAL || v.bonus() <= 0) return;
        float share = (float) (event.getAmount() * v.bonus());
        sharing = true;
        try {
            for (ServerPlayer m : com.mmmo.party.Parties.online(p)) {
                if (m != p && m.isAlive() && m.distanceTo(p) <= JobTraits.BLESS_RANGE) m.heal(share);
            }
        } finally {
            sharing = false;
        }
    }

    /** スキルを使った(JobTraits.onSkill から)。マナの効果 = 近くの仲間のマナ(賢者の量 × bonus)。 */
    public static void onSkill(ServerPlayer p) {
        state(p).skillAt = p.serverLevel().getGameTime();
        View v = view(p);
        if (v == null || v.spec().effect() != Effect.MANA || v.bonus() <= 0) return;
        for (ServerPlayer m : com.mmmo.party.Parties.online(p)) {
            if (m == p || !m.isAlive() || m.distanceTo(p) > JobTraits.SAGE_RANGE) continue;
            MagicData magic = MagicData.getPlayerMagicData(m);
            float max = (float) m.getAttributeValue(AttributeRegistry.MAX_MANA);
            magic.setMana(Math.min(max, magic.getMana() + (float) (max * JobTraits.SAGE_MANA * v.bonus())));
            if (m.connection != null) PacketDistributor.sendToPlayer(m, new SyncManaPacket(magic));
        }
    }

    /** 今の連撃の段(テスト用)。 */
    public static int chain(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null ? 0 : s.chain;
    }

    // ---- 能力値の欠点と同期

    /** 能力値の欠点を当て直し、変わっていれば画面へ送る。 */
    public static void refresh(ServerPlayer p) {
        View v = view(p);
        Drawback d = v == null ? Drawback.NONE : v.spec().drawback();
        double pen = v == null ? 0 : v.penalty();
        modify(p, Attributes.MOVEMENT_SPEED, d == Drawback.SLOW ? pen : 0);
        modify(p, Attributes.MAX_HEALTH, d == Drawback.FRAIL ? pen : 0);
        modify(p, AttributeRegistry.MAX_MANA, d == Drawback.LOW_MANA ? pen : 0);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        MasteryPayload pay = MasteryPayload.of(v);
        State st = state(p);
        if (st.synced != pay.hashCode() && p.connection != null) {
            st.synced = pay.hashCode();
            PacketDistributor.sendToPlayer(p, pay);
        }
    }

    private static void modify(ServerPlayer p, Holder<Attribute> attr, double cut) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null) return;
        AttributeModifier old = a.getModifier(DRAWBACK_ID);
        if (cut <= 0) {
            if (old != null) a.removeModifier(DRAWBACK_ID);
            return;
        }
        if (old != null && Math.abs(old.amount() + cut) < 1e-9) return;
        a.removeModifier(DRAWBACK_ID);
        a.addTransientModifier(new AttributeModifier(DRAWBACK_ID, -cut, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 7) refresh(p);
    }

    // ---- 組み替えの候補(進化)

    /** 願いが好む物(候補の重み)。 */
    private static final Map<Wish, List<String>> WISH_LIKES = new EnumMap<>(Map.of(
            Wish.STRIKE, List.of(COND + "behind", COND + "far", SRC + "crit_damage", SRC + "dex", EFF + "damage"),
            Wish.TENACITY, List.of(SRC + "def", SRC + "max_hp", EFF + "shield", COND + "always"),
            Wish.GUARD, List.of(SRC + "def", EFF + "shield", SRC + "thorns", EFF + "thorns"),
            Wish.FREEDOM, List.of(COND + "air", COND + "chain", SRC + "walk_speed", SRC + "attack_speed", SRC + "agi"),
            Wish.BOND, List.of(SRC + "max_hp", SRC + "mana_regen", EFF + "heal", EFF + "mana", EFF + "leech"),
            Wish.INQUIRY, List.of(COND + "skill", SRC + "spell_cost", SRC + "int", SRC + "spell_pct"),
            Wish.WEALTH, List.of(SRC + "melee_raw", EFF + "leech", COND + "dagger", SRC + "life_steal"),
            Wish.DOMINION, List.of(COND + "poisoned", SRC + "poison", EFF + "leech")));
    /** 戦い方の集計 → 好む物。 */
    private static final Map<String, List<String>> RECORD_LIKES = Map.of(
            "hit.dagger", List.of(COND + "dagger", COND + "behind"), "hit.bow", List.of(COND + "far", SRC + "crit_damage"),
            "hit.staff", List.of(COND + "skill", SRC + "spell_pct"), "hit.sword", List.of(SRC + "melee_pct", COND + "chain"),
            "hit.spear", List.of(COND + "air", SRC + "str"), "skill", List.of(COND + "skill", SRC + "spell_cost"),
            "parry", List.of(EFF + "shield", SRC + "def"), "dodge", List.of(COND + "air", SRC + "agi"),
            "hurt", List.of(EFF + "leech", SRC + "max_hp"), "kill", List.of(COND + "chain", SRC + "melee_raw"));

    /**
     * 次の形態で選べる組み替え(5 つまで。源・条件・効果・源 + から 1 つずつ、残りは重みの順)。種 = プレイヤーと形態。
     * 今の形と同じ物・もう持っている「源 +」は出さない。
     */
    public static List<String> options(@Nullable Spec now, DesariaData data, UUID player, int count) {
        List<String> out = new ArrayList<>();
        if (now == null) return out;
        Random rnd = new Random(player.getLeastSignificantBits() ^ 0x5DEECE66DL * (31 + data.tier()));
        Map<String, Double> score = new HashMap<>();
        for (Source s : Source.values()) if (s != now.source()) score.put(SRC + s.id, 1.0);
        if (now.effect().hit) for (Cond c : Cond.values()) if (c != now.cond()) score.put(COND + c.id, 1.0);
        for (Effect e : Effect.values()) if (e != now.effect() && e.hit == now.effect().hit) score.put(EFF + e.id, 1.0);
        int plus = plusCount(data.parts());
        String nextPlus = plus < PLUS_MAX ? PLUS + (plus + 1) : null;
        Wish w = Wish.of(data.wish());
        if (w != null) for (String id : WISH_LIKES.getOrDefault(w, List.of())) score.computeIfPresent(id, (k, v) -> v + 3);
        long sum = 0;
        for (String key : RECORD_LIKES.keySet()) sum += data.record(key);
        final long total = sum;
        if (total > 0) for (Map.Entry<String, List<String>> e : RECORD_LIKES.entrySet())
            for (String id : e.getValue()) score.computeIfPresent(id, (k, v) -> v + 4.0 * data.record(e.getKey()) / total);
        Map<String, Double> jitter = new HashMap<>();
        for (Map.Entry<String, Double> e : new java.util.TreeMap<>(score).entrySet()) jitter.put(e.getKey(), e.getValue() * (1 + 0.5 * rnd.nextDouble()));
        List<String> ranked = new ArrayList<>(jitter.keySet());
        ranked.sort(Comparator.comparingDouble((String id) -> -jitter.get(id)).thenComparing(Comparator.naturalOrder()));
        for (String head : List.of(SRC, COND, EFF)) {
            for (String id : ranked) {
                if (id.startsWith(head)) {
                    out.add(id);
                    break;
                }
            }
        }
        if (nextPlus != null) out.add(nextPlus);
        for (String id : ranked) {
            if (out.size() >= count) break;
            if (!out.contains(id)) out.add(id);
        }
        return out.size() > count ? new ArrayList<>(out.subList(0, count)) : out;
    }

    /** その人の、次の進化での組み替え(形態 2・4・6 になる進化の時だけ)。 */
    public static List<String> options(ServerPlayer p, DesariaData data, int count) {
        if (!DESARIA || !REWRITE_TIERS.contains(data.tier() + 1)) return List.of();
        PlayerRpg r = Progression.get(p);
        Spec base = base(r.classId(), r.job());
        return options(base == null ? null : rewrite(base, data.parts()), data, p.getUUID(), count);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}
