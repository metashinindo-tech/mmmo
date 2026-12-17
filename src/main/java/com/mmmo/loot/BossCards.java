package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * ボスカード(P4。祭壇のボスが落とす 1 枚ずつ)。スートはジョーカー(役に入らない)、強さ POWER、効果の行は決まった 2 つ + 固有効果 1 つ。
 * 固有効果: 苔狼の王 = 敵を倒すと高揚 1 段階、歩く古樹 = 体力 3 割以下で受ける傷 −15%、虚ろの騎士 = パリィで必殺ゲージ +6、
 * 風穴の番人 = 飛び道具から受ける傷 −20%(P4 リーフェ。依頼者の決定 2026-11-14: 番人にもボスカード)、
 * ゴブリンの首領 = 崩れた敵へ与える傷 +15%(P4 リーフェの地下砦の主)、
 * リーフェの祭壇の主(P4): 平原狼の主 = 敵を倒すと 3 秒の加速、角猪の主 = 体力が満タンの時に受ける傷 −20%、草原スライムの主 = 受ける回復 +1
 * カルム(2026-11-14): 砂の大蛇 = 体力が満タンの間、与える傷 +8%、金の獅子 = 敵を倒すと体力を 4% 回復、蜃気楼の女王狐 = 受ける攻撃を 1 割で陽炎がかわす。
 * ノクト(2026-11-15): 終わらない葬列 = 敵を倒すと、10 秒の間に次に受ける傷を半分、沈み鐘の大宿借り = 攻撃した相手を 1 割で 1 秒スタン、
 * 恨みの鯨 = 受けた傷の 2 割を相手へ返す。
 * カルムの夜の主(2026-11-19): 灯蛾の群れ = 攻撃した相手を 1 割で、蛾がまとわりついて 3 秒遅くする。
 * エルダの神殿の影の間(2026-11-19): 影絵 = 暗い所(明るさ DARK_LIGHT 以下)にいる間、与える傷 +10%。
 * カルムの沈んだ徴税の中庭(2026-11-19): 天秤の徴税人 = 受けた傷の TAX_BACK を、次に与える傷に上乗せする(1 回で使い切る。上限は自分の最大体力の TAX_CAP)。
 * 灰都の本島の主(2026-11-20): 灰の不死鳥 = 倒れる傷を受けた時、一度だけ最大体力の PHOENIX_RISE で立ち上がる(PHOENIX_COOL tick に 1 回)。
 * エルダ大森林の夜の主(2026-11-20): 仮面の大梟 = しゃがんでいる間の攻撃の傷 +OWL_SNEAK(音を立てずに狩る)。
 * リーフェ平原の夜の主(2026-11-20): 星降りの大角羊 = 夜(空が暗い間)は与える傷 +STAR_NIGHT。
 * ノクトの墓の平原の夜の主(2026-11-19): 呪いの楽団 = ORCH_EVERY 回目ごとの攻撃(拍の頭)の傷 +ORCH_BONUS。
 * 灰都の最後のボス(2026-11-30): 灰に沈む王 = 体力 3 割以下の間、与える傷 +15%。
 * 数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BossCards {

    public static final String KING = "moss_wolf_king", ANCIENT = "walking_ancient", KNIGHT = "hollow_knight", WARDEN = "gale_warden", CHIEF = "goblin_chief",
            WOLF_LORD = "plains_wolf_lord", BOAR_LORD = "horned_boar_lord", SLIME_LORD = "meadow_slime_lord";
    public static final String PROCESSION = "endless_procession", HERMIT = "bell_hermit", WHALE = "grudge_whale";
    /** 葬列: 倒してから半分にする傷の受け付け(tick)と倍率。宿借り: スタンの確率と長さ。鯨: 返す割合。 */
    public static final int PROCESSION_TICKS = 200, HERMIT_STUN_TICKS = 20;
    public static final float PROCESSION_CUT = 0.5F, WHALE_RETURN = 0.2F;
    public static final double HERMIT_STUN = 0.1;
    public static final String SERPENT = "sand_serpent", LION = "gold_lion", QUEEN = "mirage_queen";
    public static final float SERPENT_BONUS = 0.08F, LION_HEAL = 0.04F;
    public static final double QUEEN_DODGE = 0.1;
    public static final String MOTH = "moth_swarm";
    public static final double MOTH_SLOW = 0.1;
    public static final int MOTH_SLOW_TICKS = 60;
    public static final String SHADOW = "shadow_puppet";
    public static final float SHADOW_BONUS = 0.10F;
    public static final int DARK_LIGHT = 7;
    public static final String TAX = "tax_collector";
    public static final float TAX_BACK = 0.5F, TAX_CAP = 0.5F;
    public static final String PHOENIX = "ash_phoenix";
    public static final float PHOENIX_RISE = 0.2F;
    public static final int PHOENIX_COOL = 12000;
    public static final String OWL = "mask_owl";
    public static final float OWL_SNEAK = 0.15F;
    public static final String STAR = "star_ram";
    public static final float STAR_NIGHT = 0.1F;
    public static final String ORCHESTRA = "orchestra_conductor";
    /** 灰に沈む王(最後のボス。2026-11-30): 体力が ASH_KING_HP 以下の間、与える傷 +ASH_KING_BONUS(燃え尽きる前の炉)。 */
    public static final String ASH_KING = "sunken_ash_king";
    public static final double ASH_KING_HP = 0.3;
    public static final float ASH_KING_BONUS = 0.15F;
    public static final int ORCH_EVERY = 4;
    public static final float ORCH_BONUS = 0.3F;
    public static final float POWER = 1.3F;
    /**
     * 札の絵の並び(依頼者の指示 2026-11-21: ボスカードにボスの絵柄。絵は tools/gen_boss_cards.py がこの並びを読んで描く)。
     * 札の模型は mmmo:boss = (番号 + 1) ÷ 100 で切り替える(client/CardModels)。新しいボスは後ろへ足す。
     */
    public static final List<String> ART = List.of(KING, ANCIENT, KNIGHT, WARDEN, CHIEF, WOLF_LORD, BOAR_LORD, SLIME_LORD, PROCESSION, HERMIT, WHALE,
            SERPENT, LION, QUEEN, MOTH, SHADOW, TAX, PHOENIX, OWL, STAR, ORCHESTRA, GlacieBossCards.LEOPARD, GlacieBossCards.APE, GlacieBossCards.AGENT, ASH_KING);
    /** 落とす確率(分け合う距離の中の 1人ずつ別に抽選)。 */
    public static final double DROP_CHANCE = 0.1;
    public static final int KING_FERVOR_TICKS = 80;
    public static final double ANCIENT_HP = 0.3, ANCIENT_CUT = 0.15;
    public static final float KNIGHT_PARRY_GAUGE = 6F;
    public static final double WARDEN_PROJECTILE_CUT = 0.2, CHIEF_BROKEN_BONUS = 0.15, BOAR_LORD_FULL_CUT = 0.2, SLIME_LORD_HEAL = 0.15;
    public static final int WOLF_LORD_SPEED_TICKS = 60;

    public static final Map<String, List<CardStat>> LINES = Map.ofEntries(
            Map.entry(KING, List.of(CardStat.SPEED, CardStat.CRIT_CHANCE)),
            Map.entry(ANCIENT, List.of(CardStat.HP, CardStat.REDUCTION)),
            Map.entry(KNIGHT, List.of(CardStat.ATTACK, CardStat.CRIT_DAMAGE)),
            Map.entry(PROCESSION, List.of(CardStat.SPEED, CardStat.HP)),
            Map.entry(HERMIT, List.of(CardStat.REDUCTION, CardStat.CRIT_CHANCE)),
            Map.entry(WHALE, List.of(CardStat.ATTACK, CardStat.CRIT_DAMAGE)),
            Map.entry(WARDEN, List.of(CardStat.SPEED, CardStat.HP)),
            Map.entry(CHIEF, List.of(CardStat.ATTACK, CardStat.HP)),
            Map.entry(WOLF_LORD, List.of(CardStat.SPEED, CardStat.EVASION)),
            Map.entry(BOAR_LORD, List.of(CardStat.HP, CardStat.ATTACK)),
            Map.entry(SLIME_LORD, List.of(CardStat.HEAL, CardStat.MANA_REGEN)),
            Map.entry(SERPENT, List.of(CardStat.ATTACK, CardStat.EVASION)),
            Map.entry(LION, List.of(CardStat.HP, CardStat.CRIT_CHANCE)),
            Map.entry(QUEEN, List.of(CardStat.SPELL, CardStat.SPEED)),
            Map.entry(MOTH, List.of(CardStat.ATTACK, CardStat.CRIT_CHANCE)),
            Map.entry(SHADOW, List.of(CardStat.ATTACK, CardStat.SPEED)),
            Map.entry(TAX, List.of(CardStat.HP, CardStat.ATTACK)),
            Map.entry(ORCHESTRA, List.of(CardStat.ATTACK, CardStat.REDUCTION)),
            Map.entry(STAR, List.of(CardStat.HP, CardStat.ATTACK)),
            Map.entry(OWL, List.of(CardStat.CRIT_CHANCE, CardStat.SPEED)),
            Map.entry(PHOENIX, List.of(CardStat.HP, CardStat.REDUCTION)),
            Map.entry(ASH_KING, List.of(CardStat.ATTACK, CardStat.CRIT_DAMAGE)));
    /** 葬列のカードで、次に受ける傷を半分にできる期限(ゲーム内の時刻)。メモリだけ。 */
    private static final Map<UUID, Long> PROCESSION_UNTIL = new HashMap<>();
    /** 徴税人のカード: 次に与える傷に上乗せする分(受けた傷から溜める)。 */
    private static final Map<UUID, Float> TAX_DUE = new java.util.concurrent.ConcurrentHashMap<>();
    /** 不死鳥のカード: 次に立ち上がれる時刻。 */
    private static final Map<UUID, Long> PHOENIX_READY = new java.util.concurrent.ConcurrentHashMap<>();
    /** 楽団のカード: 攻撃の数(拍を数える)。 */
    private static final Map<UUID, Integer> ORCH_COUNT = new java.util.concurrent.ConcurrentHashMap<>();

    /** 今効いているボスカード(Cards.refresh で決め直す。メモリだけ)。 */
    private static final Map<UUID, Set<String>> ACTIVE = new HashMap<>();

    private BossCards() {}

    public static boolean known(String boss) {
        return LINES.containsKey(boss) || GlacieBossCards.LINES.containsKey(boss);
    }

    public static CardData create(String boss) {
        return CardData.of(CardSuit.JOKER, 0, LINES.getOrDefault(boss, GlacieBossCards.LINES.getOrDefault(boss, List.of())), POWER, boss);
    }

    public static ItemStack stack(String boss) {
        ItemStack s = new ItemStack(ModItems.CARD.get());
        s.set(com.mmmo.core.registry.ModDataComponents.CARD.get(), create(boss));
        return s;
    }

    /** 効くカードのうちボスカードの元のボス(純関数)。 */
    public static Set<String> of(List<CardData> cards) {
        Set<String> out = new HashSet<>();
        for (CardData c : cards) if (known(c.boss())) out.add(c.boss());
        return out;
    }

    static void refresh(ServerPlayer p, List<CardData> cards) {
        Set<String> s = of(cards);
        if (s.isEmpty()) ACTIVE.remove(p.getUUID());
        else ACTIVE.put(p.getUUID(), s);
    }

    public static boolean has(Player p, String boss) {
        Set<String> s = ACTIVE.get(p.getUUID());
        return s != null && s.contains(boss);
    }

    /** パリィした時の必殺ゲージの上乗せ(SkillRunner)。 */
    public static float parryGauge(ServerPlayer p) {
        return has(p, KNIGHT) ? KNIGHT_PARRY_GAUGE : 0F;
    }

    /** 不死鳥のカード: 倒れる傷を一度だけ打ち消して立ち上がる(純関数: 今立ち上がれるか)。 */
    public static boolean phoenixReady(long now, @org.jetbrains.annotations.Nullable Long readyAt) {
        return readyAt == null || now >= readyAt;
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !has(p, PHOENIX)) return;
        long now = p.level().getGameTime();
        if (!phoenixReady(now, PHOENIX_READY.get(p.getUUID()))) return;
        event.setCanceled(true);
        PHOENIX_READY.put(p.getUUID(), now + PHOENIX_COOL);
        p.setHealth(p.getMaxHealth() * PHOENIX_RISE);
        if (p.level() instanceof net.minecraft.server.level.ServerLevel sl)
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.05);
        p.level().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide || !(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (has(p, KING)) p.addEffect(new MobEffectInstance(ModEffects.FERVOR, KING_FERVOR_TICKS, 0));
        if (has(p, WOLF_LORD)) p.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, WOLF_LORD_SPEED_TICKS, 0));
        if (has(p, PROCESSION)) PROCESSION_UNTIL.put(p.getUUID(), p.level().getGameTime() + PROCESSION_TICKS);
        if (has(p, LION)) p.heal(p.getMaxHealth() * LION_HEAL);
    }

    /** 灰に沈む王のカード: 体力が ASH_KING_HP 以下の間の与える傷の倍率(純関数)。 */
    public static float ashKingMult(float hp, float max) {
        return max > 0 && hp <= max * ASH_KING_HP ? 1 + ASH_KING_BONUS : 1F;
    }

    /** 砂の大蛇のカード: 体力が満タンの間の与える傷の倍率(純関数)。 */
    public static float serpentMult(float hp, float max) {
        return hp >= max ? 1 + SERPENT_BONUS : 1F;
    }

    /** 蜃気楼の女王狐のカード: 抽選 roll(0〜1)で攻撃をかわすか(純関数)。 */
    public static boolean queenDodges(double roll) {
        return roll < QUEEN_DODGE;
    }

    /** 影絵のカード: 明るさ light の所での与える傷の倍率(純関数)。 */
    public static float shadowMult(int light) {
        return light <= DARK_LIGHT ? 1 + SHADOW_BONUS : 1F;
    }

    @SubscribeEvent
    public static void onDeal(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p) return;
        // 補正は足し算(依頼者の決定 2026-11-25。DamageSum)
        net.minecraft.world.entity.LivingEntity v = event.getEntity();
        var src = event.getSource();
        if (has(p, SERPENT)) com.mmmo.combat.DamageSum.outMult(v, src, serpentMult(p.getHealth(), p.getMaxHealth()));
        if (has(p, SHADOW)) com.mmmo.combat.DamageSum.outMult(v, src, shadowMult(p.level().getMaxLocalRawBrightness(p.blockPosition())));
        if (has(p, OWL)) com.mmmo.combat.DamageSum.outMult(v, src, owlMult(p.isCrouching()));
        if (has(p, STAR)) com.mmmo.combat.DamageSum.outMult(v, src, starMult(p.level().isNight()));
        if (has(p, ORCHESTRA)) com.mmmo.combat.DamageSum.outMult(v, src, orchestraMult(ORCH_COUNT.merge(p.getUUID(), 1, Integer::sum)));
        if (has(p, ASH_KING)) com.mmmo.combat.DamageSum.outMult(v, src, ashKingMult(p.getHealth(), p.getMaxHealth()));
        if (has(p, TAX)) {
            Float due = TAX_DUE.remove(p.getUUID());
            if (due != null) event.setNewDamage(event.getNewDamage() + due);
        }
    }

    /** 大梟のカード: しゃがんでいる間の傷の倍率(純関数)。 */
    public static float owlMult(boolean crouching) {
        return crouching ? 1 + OWL_SNEAK : 1F;
    }

    /** 大角羊のカード: 夜の間の傷の倍率(純関数)。 */
    public static float starMult(boolean night) {
        return night ? 1 + STAR_NIGHT : 1F;
    }

    /** 楽団のカード: n 回目の攻撃の傷の倍率(純関数。ORCH_EVERY 回目ごとに上乗せ)。 */
    public static float orchestraMult(int n) {
        return n > 0 && n % ORCH_EVERY == 0 ? 1 + ORCH_BONUS : 1F;
    }

    /** 徴税人のカード: 受けた傷 dmg から溜める上乗せ(純関数。今の溜まり due に足し、最大体力 max の TAX_CAP まで)。 */
    public static float taxDue(float due, float dmg, float max) {
        return Math.min(max * TAX_CAP, due + dmg * TAX_BACK);
    }

    /** 葬列のカード: 倒してから期限の内なら、受ける傷を半分にして使い切る(純粋な判定は until と now)。 */
    public static boolean processionGuards(long until, long now) {
        return until >= now;
    }

    /** 宿借りのカード: 1 割の抽選(roll は 0〜1)。 */
    public static boolean hermitStuns(double roll) {
        return roll < HERMIT_STUN;
    }

    /** 攻撃した後・受けた後(宿借りのスタン、鯨の返し)。返しの傷(棘の傷)からは返さない。 */
    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0) return;
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p && has(p, HERMIT) && hermitStuns(p.getRandom().nextDouble()))
            com.mmmo.mob.status.Statuses.apply(event.getEntity(), ModEffects.STUN, HERMIT_STUN_TICKS);
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p && has(p, MOTH) && p.getRandom().nextDouble() < MOTH_SLOW)
            event.getEntity().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, MOTH_SLOW_TICKS, 1));
        if (event.getEntity() instanceof ServerPlayer p && has(p, TAX) && event.getSource().getEntity() != null && event.getSource().getEntity() != p)
            TAX_DUE.merge(p.getUUID(), taxDue(0F, event.getNewDamage(), p.getMaxHealth()), (a, b) -> taxDue(a, b / TAX_BACK, p.getMaxHealth()));
        if (event.getEntity() instanceof ServerPlayer p && has(p, WHALE) && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.THORNS)
                && event.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity foe && foe != p && foe.isAlive())
            foe.hurt(p.damageSources().thorns(p), event.getNewDamage() * WHALE_RETURN);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof com.mmmo.mob.MmmoMob mob && mob.isBroken() && event.getSource().getEntity() instanceof ServerPlayer attacker && has(attacker, CHIEF))
            com.mmmo.combat.DamageSum.out(mob, event.getSource(), CHIEF_BROKEN_BONUS);
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (has(p, QUEEN) && event.getSource().getEntity() != null && queenDodges(p.getRandom().nextDouble())) {
            event.setNewDamage(0F);
            return;
        }
        if (has(p, ANCIENT) && p.getHealth() <= p.getMaxHealth() * ANCIENT_HP) com.mmmo.combat.DamageSum.cut(p, event.getSource(), ANCIENT_CUT);
        if (has(p, BOAR_LORD) && p.getHealth() >= p.getMaxHealth()) com.mmmo.combat.DamageSum.cut(p, event.getSource(), BOAR_LORD_FULL_CUT);
        if (has(p, WARDEN) && event.getSource().is(DamageTypeTags.IS_PROJECTILE)) com.mmmo.combat.DamageSum.cut(p, event.getSource(), WARDEN_PROJECTILE_CUT);
        Long until = PROCESSION_UNTIL.get(p.getUUID());
        if (until != null && has(p, PROCESSION) && processionGuards(until, p.level().getGameTime())) {
            com.mmmo.combat.DamageSum.cut(p, event.getSource(), 1 - PROCESSION_CUT);
            PROCESSION_UNTIL.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onHeal(net.neoforged.neoforge.event.entity.living.LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && has(p, SLIME_LORD)) com.mmmo.combat.DamageSum.heal(p, SLIME_LORD_HEAL);   // 足し算(2026-11-25)
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
        PROCESSION_UNTIL.remove(event.getEntity().getUUID());
        TAX_DUE.remove(event.getEntity().getUUID());
        ORCH_COUNT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        PROCESSION_UNTIL.clear();
        TAX_DUE.clear();
    }
}
