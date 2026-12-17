package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 上級職の固有パッシブ(依頼者の決定 2026-11-17。前の特性(2026-11-14)は置き換え。JobDef.trait = 職の名前。説明は job.mmmo.&lt;職&gt;.trait.desc)。
 * <ul>
 *   <li>竜槍士 竜の滞空: 空中で当てると落ちるのが止まる。空中の攻撃 +40%。空中で当てた傷の半分が当てた敵の周り(半径 2.5)へ広がる</li>
 *   <li>重槍兵 止まらぬ者: 押し返し・怯みを受けない。傷を受けるたび攻撃 +4%(5 段。5 秒受けなければ戻る)</li>
 *   <li>城塞騎士 身代わり: 近く(8 ブロック)の仲間が受ける傷の 30% を肩代わり。自分の受ける傷 −15%</li>
 *   <li>聖騎士 戦う癒し手: 与えた傷の 10% で近く(8 ブロック)の一番弱っている仲間(自分を含む)を回復</li>
 *   <li>大魔導 満ちる魔力: マナが満タンの時のスキルは 1.5 倍。最大マナ 100 ごとに呪文の強さ +5%</li>
 *   <li>賢者 導き: 回復と守りの効き +50%。回復した仲間の次の攻撃 +20%</li>
 *   <li>狩人 罠の名手(依頼者の決定 2026-11-25。前の「獲物の印」は置き換え): 罠を同時に 3 個。罠にかかった敵への自分の傷 +20%(skill/JobSkills)</li>
 *   <li>狂戦士・投刃士・吟遊詩人・魔剣士(2026-11-25): skill/JobSkills の outgoing・incoming・onHit</li>
 *   <li>狙撃手 間合い: 5 ブロックごとに傷 +10%(最大 +50%)。止まっている間クリティカル率 +15%</li>
 *   <li>影刃 必殺の影: 精鋭とボスへのクリティカル率 +30%(依頼者の指示。背後は必ずクリティカルは消した: 2026-11-17)</li>
 *   <li>双剣士 刃の嵐: 当てるたび攻撃の速さ +3%(10 段)。2 秒当てないと戻る</li>
 *   <li>毒術師 蝕み: 毒が 5 段まで重なる(周りへ移る効果は依頼者の指示で消した)</li>
 * </ul>
 * 数値は依頼者の承認した案(2026-11-17)。秒数の一部は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class JobTraits {

    public static final String DUAL_BLADE = "dual_blade";
    public static final String PALADIN = "paladin", BASTION = "bastion", DRAGOON = "dragoon", HEAVY_LANCER = "heavy_lancer", SHADOW_BLADE = "shadow_blade",
            VENOMANCER = "venomancer", SNIPER = "sniper", HUNTER = "hunter", SAGE = "sage", ARCHMAGE = "archmage";
    /** 2026-11-25 に足した上級職(中身は skill/JobSkills)。 */
    public static final String BERSERKER = "berserker", BLADE_THROWER = "blade_thrower", BARD = "bard", SPELLBLADE = "spellblade";

    // 竜槍士
    public static final double DRAGOON_BONUS = 0.4, DRAGOON_SPLASH = 0.5, DRAGOON_SPLASH_RADIUS = 2.5;
    // 重槍兵
    public static final double LANCER_STEP = 0.04;
    public static final int LANCER_MAX = 15, LANCER_TICKS = 100;   // 5 → 15(最大 +60%。依頼者 2026-12-08)
    /** 重槍兵の必殺(15 秒): この間、待ちが無いスキル。 */
    public static final Set<String> LANCER_FREE = Set.of("lancer_charge", "lancer_brace", "spear_pierce");
    public static final int LANCER_ULT_TICKS = 300;
    // 城塞騎士
    public static final double BASTION_RANGE = 8, BASTION_SHARE = 0.3;
    // 聖騎士
    public static final double PALADIN_RANGE = 8, PALADIN_HEAL = 0.10;
    // 大魔導
    public static final double ARCHMAGE_FULL = 1.5, ARCHMAGE_PER_100 = 0.05;
    public static final int ARCHMAGE_FULL_TICKS = 40;
    public static final ResourceLocation ARCHMAGE_ID = Mmmo.id("job_trait_archmage");
    // 賢者
    public static final double SAGE_SCALE = 1.5, SAGE_NEXT = 0.2;
    public static final int SAGE_NEXT_TICKS = 200;
    /** 毒術師: 状態異常の敵への傷 +20%(依頼者の指示 2026-11-23)。 */
    public static final double VENOM_AFFLICTED = 0.2;
    // 狙撃手
    public static final double SNIPER_STEP_RANGE = 5, SNIPER_STEP = 0.10, SNIPER_MAX = 0.5, SNIPER_STILL_CRIT = 0.10, SNIPER_STILL = 0.003;
    // 影刃
    public static final double BEHIND_DOT = -0.3, SHADOW_STRONG_CRIT = 0.2;   // 0.3 → 0.2(依頼者 2026-12-08)
    // 双剣士
    public static final double DUAL_STEP = 0.03;
    /** 双剣士の重ね 1 つで与える傷 +2%(10 重ねで +20%。騎士の ×0.8 を埋める。依頼者 2026-12-08)。 */
    public static final double DUAL_POWER_STEP = 0.02;
    public static final int DUAL_MAX = 10, DUAL_TICKS = 40;
    public static final ResourceLocation DUAL_ID = Mmmo.id("job_trait_dual_blade");
    // 毒術師
    public static final int VENOM_MAX_AMP = 4;
    /** 熟練(Mastery)が使う量(前の特性の値。熟練は止めてある)。 */
    public static final double BLESS_RANGE = 6, SAGE_RANGE = 8, SAGE_MANA = 0.03;

    private static final class State {
        int lancer;
        long lancerUntil;
        long lancerFreeUntil;
        long fullUntil;
        long nextUntil;
        int dual;
        long dualUntil;
        long coatUntil;
        float coatChance;
        com.mmmo.skill.SkillDef coat;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** 肩代わり・広がりの傷を与えている最中(また配らないように)。 */
    private static boolean inner;

    private JobTraits() {}

    /** その特性を持っているか(就いている上級職の特性)。 */
    public static boolean has(ServerPlayer p, String trait) {
        String job = Progression.get(p).job();
        if (job.isEmpty()) return false;
        return trait.equals(JobDefs.of(job).trait());
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    private static long now(ServerPlayer p) {
        return p.serverLevel().getGameTime();
    }

    static boolean behind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = target.getLookAngle();
        Vec3 toAttacker = attacker.position().subtract(target.position()).normalize();
        return facing.dot(toAttacker) < BEHIND_DOT;
    }

    /** 与える傷の倍率(攻める側の特性)。 */
    public static double outgoing(ServerPlayer p, LivingEntity target) {
        double k = 1;
        State s = STATES.get(p.getUUID());
        long now = now(p);
        if (has(p, DRAGOON) && !p.onGround()) k += DRAGOON_BONUS;
        if (has(p, DUAL_BLADE) && s != null && now < s.dualUntil) k += DUAL_POWER_STEP * s.dual;
        if (has(p, HEAVY_LANCER) && s != null && now < s.lancerUntil) k += LANCER_STEP * s.lancer;
        if (has(p, ARCHMAGE) && s != null && now < s.fullUntil && com.mmmo.skill.SkillEffects.applying()) k += ARCHMAGE_FULL - 1;   // 足し算(2026-11-25)
        if (s != null && now < s.nextUntil) {
            k += SAGE_NEXT;   // 賢者に回復された次の攻撃
            s.nextUntil = 0;
        }
        if (has(p, VENOMANCER) && com.mmmo.mob.status.Statuses.afflicted(target)) k += VENOM_AFFLICTED;   // 毒術師: 状態異常の敵へ(2026-11-23)
        if (has(p, SNIPER)) k += Math.min(SNIPER_MAX, Math.floor(p.distanceTo(target) / SNIPER_STEP_RANGE) * SNIPER_STEP);
        return k;
    }

    /** クリティカル率の上乗せ(Crit から)。 */
    public static double critBonus(LivingEntity attacker, LivingEntity target) {
        if (!(attacker instanceof ServerPlayer p)) return 0;
        double b = 0;
        if (has(p, SHADOW_BLADE) && ClassTraits.strong(target)) b += SHADOW_STRONG_CRIT;
        if (has(p, SNIPER) && p.getDeltaMovement().horizontalDistanceSqr() < SNIPER_STILL) b += SNIPER_STILL_CRIT;
        return b;
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        // 補正は足し算(依頼者の決定 2026-11-25。DamageSum)
        // 城塞騎士の「自分の受ける傷 −15%」は外した(依頼者の指示 2026-11-27)
        if (event.getSource().getEntity() instanceof ServerPlayer p && target != p) {
            double k = (outgoing(p, target) - 1) + (com.mmmo.skill.JobSkills.outgoing(p, target, event.getSource()) - 1);
            if (k != 0) com.mmmo.combat.DamageSum.out(target, event.getSource(), k);
        }
        if (target instanceof ServerPlayer p) {
            double more = com.mmmo.skill.JobSkills.takenBonus(p);   // 狂戦士: 捨て身の連撃の間は受ける傷が増える
            if (more != 0) com.mmmo.combat.DamageSum.cut(p, event.getSource(), -more);
        }
    }

    /** 補正の後の傷で決まる物: 城塞騎士の肩代わり(仲間の傷の 30%)と、狂乱の間は倒れない(最後に見る)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDamageLast(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer ally) event.setNewDamage(shareToBastion(ally, event.getNewDamage()));
        if (target instanceof ServerPlayer p) event.setNewDamage(com.mmmo.skill.JobSkills.incoming(p, event.getNewDamage()));
    }

    /** 城塞騎士: 仲間の傷の 30% を肩代わりする。仲間が受ける残りを返す。 */
    public static float shareToBastion(ServerPlayer ally, float amount) {
        if (inner || amount <= 0) return amount;
        ServerPlayer guard = bastionFor(ally);
        if (guard == null) return amount;
        float moved = (float) (amount * BASTION_SHARE);
        inner = true;
        try {
            com.mmmo.combat.EnvHurt.own(guard, guard.damageSources().magic(), moved);
        } finally {
            inner = false;
        }
        return amount - moved;
    }

    /** 近くの城塞騎士(自分以外の仲間。一番近い人)。 */
    public static ServerPlayer bastionFor(ServerPlayer ally) {
        ServerPlayer best = null;
        for (ServerPlayer m : com.mmmo.party.Parties.online(ally)) {
            if (m == ally || !m.isAlive() || com.mmmo.party.Downed.is(m) || !has(m, BASTION) || m.level() != ally.level()) continue;
            if (m.distanceTo(ally) <= BASTION_RANGE && (best == null || m.distanceTo(ally) < best.distanceTo(ally))) best = m;
        }
        return best;
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        float dealt = event.getNewDamage();
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer p && dealt > 0) onHurt(p);
        if (inner || dealt <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer p) || target == p) return;
        // 竜槍士: 空中で当てると落ちるのが止まり、傷の半分が周りへ
        if (has(p, DRAGOON) && !p.onGround()) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, Math.max(0, v.y), v.z);
            p.fallDistance = 0;
            p.hurtMarked = true;
            inner = true;
            try {
                for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(DRAGOON_SPLASH_RADIUS),
                        e -> e != target && e != p && e.isAlive() && !(e instanceof Player) && com.mmmo.skill.SkillEffects.canHit(p, e)))
                    e.hurt(p.damageSources().playerAttack(p), (float) (dealt * DRAGOON_SPLASH));
            } finally {
                inner = false;
            }
        }
        com.mmmo.skill.JobSkills.onHit(p, target, event.getSource());   // 魔剣士: 斬撃に属性の状態異常
        // 聖騎士: 与えた傷の 10% で一番弱っている仲間を回復
        if (has(p, PALADIN)) {
            ServerPlayer weak = weakest(p, PALADIN_RANGE);
            if (weak != null) weak.heal((float) (dealt * PALADIN_HEAL));
        }
        // 毒術師の毒塗り: 通常攻撃(スキルでない)が当たると確率で毒が 1 段重なる
        State cs = STATES.get(p.getUUID());
        if (cs != null && cs.coat != null && now(p) < cs.coatUntil && !com.mmmo.skill.SkillEffects.applying() && target.isAlive()
                && p.getRandom().nextFloat() < cs.coatChance)
            com.mmmo.skill.SkillEffects.applyStatus(target, cs.coat, p);
        // 双剣士: 当てるたび攻撃の速さ
        if (has(p, DUAL_BLADE)) {
            State s = state(p);
            long now = now(p);
            s.dual = now < s.dualUntil ? Math.min(DUAL_MAX + (int) com.mmmo.passive.Passives.special(p, "dual_cap"), s.dual + 1) : 1;   // 連撃の極意(パッシブ)
            s.dualUntil = now + DUAL_TICKS;
            dualSpeed(p, s.dual);
        }
    }

    /** 傷を受けた(重槍兵の段)。 */
    public static void onHurt(ServerPlayer p) {
        if (!has(p, HEAVY_LANCER)) return;
        State s = state(p);
        long now = now(p);
        s.lancer = now < s.lancerUntil ? Math.min(LANCER_MAX, s.lancer + 1) : 1;
        s.lancerUntil = now + LANCER_TICKS;
    }

    /** 近くで一番体力の割合が低い仲間(自分を含む)。 */
    public static ServerPlayer weakest(ServerPlayer p, double range) {
        ServerPlayer best = null;
        for (ServerPlayer m : com.mmmo.party.Parties.sharing(p)) {
            if (!m.isAlive() || com.mmmo.party.Downed.is(m) || m.level() != p.level() || m.distanceTo(p) > range) continue;
            if (best == null || m.getHealth() / m.getMaxHealth() < best.getHealth() / best.getMaxHealth()) best = m;
        }
        return best;
    }

    private static void dualSpeed(ServerPlayer p, int stacks) {
        AttributeInstance a = p.getAttribute(Attributes.ATTACK_SPEED);
        if (a == null) return;
        a.removeModifier(DUAL_ID);
        if (stacks > 0) a.addTransientModifier(new AttributeModifier(DUAL_ID, DUAL_STEP * stacks, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** 双剣士の今の段(テスト用)。 */
    public static int dualStacks(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null || now(p) >= s.dualUntil ? 0 : s.dual;
    }

    /** 重槍兵の今の段(テスト用)。 */
    public static int lancerStacks(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null || now(p) >= s.lancerUntil ? 0 : s.lancer;
    }

    /** 前の狩人の印(2026-11-25 に罠の名手へ置き換えた。パッシブ「獲物の弱み」が呼ぶので残す: いつも null)。 */
    public static UUID mark(ServerPlayer p) {
        return null;
    }

    /** 毒術師の毒塗り(Tricks から): ticks の間、通常攻撃が当たると chance で def の状態(毒)を重ねる。 */
    public static void coat(ServerPlayer p, int ticks, float chance, com.mmmo.skill.SkillDef def) {
        State s = state(p);
        s.coatUntil = now(p) + ticks;
        s.coatChance = chance;
        s.coat = def;
    }

    /** 毒塗りの最中か(テスト用)。 */
    public static boolean coated(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && s.coat != null && now(p) < s.coatUntil;
    }

    /** 重槍兵: 押し返されない。 */
    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && has(p, HEAVY_LANCER)) event.setCanceled(true);
    }

    /** 重槍兵: 怯まない(Epic Fight の怯み)。 */
    public static boolean noStun(LivingEntity e) {
        return e instanceof ServerPlayer p && has(p, HEAVY_LANCER);
    }

    /** スキルを使う前(マナを払う前)。大魔導: 満タンなら次のスキルが 1.5 倍。 */
    public static void beforeSkill(ServerPlayer p, boolean fullMana) {
        if (has(p, ARCHMAGE) && fullMana) state(p).fullUntil = now(p) + ARCHMAGE_FULL_TICKS;
    }

    /** スキルを使った(SkillRunner から)。 */
    public static void onSkill(ServerPlayer p) {
        Mastery.onSkill(p);
    }

    /** スキルの待ちの倍率(重槍兵の必殺の間、突進と貫きは 0)。 */
    public static double cooldownScale(ServerPlayer p, String skill) {
        State s = STATES.get(p.getUUID());
        return s != null && now(p) < s.lancerFreeUntil && LANCER_FREE.contains(skill) ? 0 : 1;
    }

    /** 重槍兵の必殺: 15 秒の間、突進と貫きの待ちが無い。 */
    public static void lancerUltimate(ServerPlayer p, int ticks) {
        state(p).lancerFreeUntil = now(p) + ticks;
        com.mmmo.skill.SkillRunner.clearCooldowns(p, LANCER_FREE);
    }

    /** 賢者: 回復と守りの倍率。 */
    public static double healScale(LivingEntity caster) {
        return caster instanceof ServerPlayer p && has(p, SAGE) ? SAGE_SCALE : 1;
    }

    /** 賢者が仲間を回復した: その仲間の次の攻撃 +20%。 */
    public static void onHealed(LivingEntity caster, ServerPlayer target) {
        if (caster instanceof ServerPlayer p && has(p, SAGE)) state(target).nextUntil = now(target) + SAGE_NEXT_TICKS;
    }

    /** 毒術師: 毒の段(今の毒 +1、5 段まで)。毒術師でなければ 0。 */
    public static int poisonAmp(LivingEntity caster, LivingEntity target, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        if (!(caster instanceof ServerPlayer p) || !has(p, VENOMANCER) || !effect.is(ModEffects.POISON.getKey())) return 0;
        MobEffectInstance now = target.getEffect(ModEffects.POISON);
        return now == null ? 0 : Math.min(VENOM_MAX_AMP, now.getAmplifier() + 1);
    }

    /** 大魔導: 最大マナ 100 ごとに呪文の強さ +5%。双剣士: 段が切れたら外す。 */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        AttributeInstance spell = p.getAttribute(AttributeRegistry.SPELL_POWER);
        if (spell != null) {
            double want = has(p, ARCHMAGE) ? Math.floor(p.getAttributeValue(AttributeRegistry.MAX_MANA) / 100.0) * ARCHMAGE_PER_100 : 0;
            AttributeModifier old = spell.getModifier(ARCHMAGE_ID);
            if (want <= 0 && old != null) spell.removeModifier(ARCHMAGE_ID);
            else if (want > 0 && (old == null || old.amount() != want))
                spell.addOrUpdateTransientModifier(new AttributeModifier(ARCHMAGE_ID, want, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        State s = STATES.get(p.getUUID());
        if (s != null && s.dual > 0 && now(p) >= s.dualUntil) {
            s.dual = 0;
            dualSpeed(p, 0);
        }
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
