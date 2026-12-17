package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * カードの効き目(P2c)。武器と防具 4 部位に付けたカード 5 枚の効果の合計と、役(一番強い 1 つ)。
 * 合計は Progression.applyStats が付け直すたびに refresh で決め、メモリに持つ(保存しない。装備の記録から毎回出る)。
 * 能力値で済む物(攻撃力・呪文の強さ・クリティカル・最大体力・軽減・最大マナ・マナの回復・回避・移動速度)は Progression が補正を付け、
 * 回復量・クールタイム・役の固有効果はここの関数とイベントで掛ける。
 * 役でカードの数値が増えるのはワンペアとツーペアだけ(依頼者の決定 2026-11-12)。スリーカード以上は固有効果だけ。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Cards {

    /** クールタイムの下限(元の長さに対する割合。私の判断の初期値)。 */
    public static final double MIN_COOLDOWN = 0.4;

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public enum Result { OK, NO_GEAR, CLOSED, OCCUPIED, NO_CARD, EMPTY, POOR, FULL }

    /**
     * 今効いているカード。
     *
     * @param hand  役
     * @param suit  フラッシュの系統のスート(それ以外は JOKER = なし)
     * @param stats 効果の合計(CardStat の並び。ワンペア・ツーペアの上乗せ込み)
     */
    public record Active(Hand hand, CardSuit suit, double[] stats) {
        public static final Active NONE = new Active(Hand.NONE, CardSuit.JOKER, new double[CardStat.values().length]);

        public double stat(CardStat s) {
            return stats[s.ordinal()];
        }
    }

    /** ストレートの「同じ敵に当て続ける」の数え(target = 相手の ID、hits = これまでに当てた数、last = 最後に当てた時刻)。 */
    private record Streak(int target, int hits, long last) {}

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static final Map<UUID, Streak> STREAK = new HashMap<>();
    /** ロイヤルストレートフラッシュ: 必殺技の後、傷を受けない時刻の終わり。 */
    private static final Map<UUID, Long> GUARD_UNTIL = new HashMap<>();

    private Cards() {}

    // ---- 合計と役(純関数)

    public static Active compute(BaselineData d, List<CardData> cards) {
        if (cards.isEmpty()) return Active.NONE;
        Hands.Result r = Hands.evaluate(cards);
        double[] stats = new double[CardStat.values().length];
        for (CardData c : cards) for (CardStat s : c.lines()) stats[s.ordinal()] += c.value(d, s);
        BaselineData.Hands h = d.cards().hands();
        double k = r.hand() == Hand.ONE_PAIR ? 1 + h.pair() : r.hand() == Hand.TWO_PAIR ? 1 + h.twoPair() : 1;
        if (k != 1) for (int i = 0; i < stats.length; i++) stats[i] *= k;
        return new Active(r.hand(), r.suit(), stats);
    }

    /** フラッシュの固有効果の量(その系統でなければ 0。ストレートフラッシュ以上は倍)。 */
    public static double flush(BaselineData d, Active a, CardSuit suit) {
        if (!a.hand().flush() || a.suit() != suit) return 0;
        BaselineData.Hands h = d.cards().hands();
        return h.flushOf(suit) * (a.hand().straightFlush() ? h.sfFlushScale() : 1);
    }

    /** クールタイムに掛ける倍率(行の合計 + ダイヤのフラッシュ)。 */
    public static double cooldownScale(BaselineData d, Active a) {
        return Math.max(MIN_COOLDOWN, 1 - cooldownCut(d, a));
    }

    /** 待ちの短縮(足し算の補正。SkillRunner がほかの短縮と足す。2026-11-25)。 */
    public static double cooldownCut(BaselineData d, Active a) {
        return a.stat(CardStat.COOLDOWN) + flush(d, a, CardSuit.DIAMOND);
    }

    public static double cooldownCut(ServerPlayer p) {
        return cooldownCut(Baseline.data(), of(p));
    }

    /** フルハウス: 確率で待ちなし(決まり)。 */
    public static boolean freeCooldown(ServerPlayer p) {
        BaselineData d = Baseline.data();
        return of(p).hand() == Hand.FULL_HOUSE && p.getRandom().nextDouble() < d.cards().hands().fullHouseChance();
    }

    /**
     * 必殺ゲージの増える量に掛ける倍率。スリーカード = +gaugeThree。
     * ストレートフラッシュ以上の「必要ゲージ -sfGauge」は、増える量を 1 ÷(1 - sfGauge)倍にして同じ結果にする(ゲージの上限と表示は変えない)。
     */
    public static double gaugeScale(BaselineData d, Active a) {
        BaselineData.Hands h = d.cards().hands();
        double k = a.hand() == Hand.THREE ? 1 + h.gaugeThree() : 1;
        if (a.hand().straightFlush()) k /= Math.max(0.01, 1 - h.sfGauge());
        return k;
    }

    /** 回復量に掛ける倍率(行の合計 + ハートのフラッシュ)。 */
    public static double healScale(BaselineData d, Active a) {
        return 1 + a.stat(CardStat.HEAL) + flush(d, a, CardSuit.HEART);
    }

    /** ストレート: 同じ敵にこれまで hitsBefore 回当てている時の上乗せ(最大 straightMax)。 */
    public static double streakBonus(BaselineData.Hands h, int hitsBefore) {
        return Math.min(h.straightMax(), h.straightStep() * Math.max(0, hitsBefore));
    }

    // ---- プレイヤー

    /** 効くカード(利き手の武器 + 防具 4 部位。装備のレベルが本人より高い物と、枠が閉じている物は数えない)。 */
    public static List<CardData> equipped(BaselineData d, Player p, int playerLevel) {
        List<CardData> out = new ArrayList<>(5);
        ItemStack main = p.getMainHandItem();
        if (Gear.slotOf(main) == GearSlot.WEAPON) add(d, out, main, playerLevel);
        for (EquipmentSlot s : ARMOR) {
            ItemStack worn = p.getItemBySlot(s);
            if (Gear.slotOf(worn) != GearSlot.WEAPON) add(d, out, worn, playerLevel);
        }
        return out;
    }

    private static void add(BaselineData d, List<CardData> out, ItemStack stack, int playerLevel) {
        if (!Enhance.can(stack)) return;
        GearData g = Gear.data(stack);
        if (g.level() > playerLevel || !Baseline.cardSlotOpen(d, g.enhance())) return;
        g.card().ifPresent(out::add);
    }

    /** 着けている物から決め直す(Progression.applyStats から)。役が変わったら本人へ知らせる。 */
    public static Active refresh(ServerPlayer p) {
        BaselineData d = Baseline.data();
        List<CardData> cards = equipped(d, p, Progression.get(p).level());
        Active now = compute(d, cards);
        BossCards.refresh(p, cards);
        Active old = ACTIVE.put(p.getUUID(), now);
        Hand before = old == null ? Hand.NONE : old.hand();
        if (now.hand() != before && now.hand() != Hand.NONE) p.displayClientMessage(Component.translatable("mmmo.hand.active", Component.translatable(now.hand().nameKey())), true);
        return now;
    }

    public static Active of(Player p) {
        return ACTIVE.getOrDefault(p.getUUID(), Active.NONE);
    }

    /** スキルのクールタイム(フルハウスは確率で 0)。 */
    public static int cooldown(ServerPlayer p, int base) {
        BaselineData d = Baseline.data();
        Active a = of(p);
        if (a.hand() == Hand.FULL_HOUSE && p.getRandom().nextDouble() < d.cards().hands().fullHouseChance()) return 0;
        return (int) Math.round(base * cooldownScale(d, a));
    }

    /** 必殺技の威力に掛ける倍率(フォーカード)。 */
    public static float ultimateScale(LivingEntity caster) {
        return caster instanceof Player p && of(p).hand() == Hand.FOUR ? (float) (1 + Baseline.data().cards().hands().fourUltimate()) : 1F;
    }

    /** 必殺技を使った時(ロイヤルストレートフラッシュ: しばらく傷を受けない)。 */
    public static void onUltimate(ServerPlayer p) {
        if (of(p).hand() == Hand.ROYAL) GUARD_UNTIL.put(p.getUUID(), p.serverLevel().getGameTime() + Baseline.data().cards().hands().royalTicks());
    }

    public static boolean guarded(ServerPlayer p) {
        Long until = GUARD_UNTIL.get(p.getUUID());
        if (until == null) return false;
        if (p.serverLevel().getGameTime() < until) return true;
        GUARD_UNTIL.remove(p.getUUID());
        return false;
    }

    /** ストレート: 当てた時の上乗せを返し、数えを進める(別の相手・間が空いた時は数え直し)。 */
    public static double hitStreak(BaselineData d, ServerPlayer attacker, LivingEntity victim) {
        BaselineData.Hands h = d.cards().hands();
        long now = attacker.serverLevel().getGameTime();
        Streak s = STREAK.get(attacker.getUUID());
        int before = s != null && s.target() == victim.getId() && now - s.last() <= h.straightTicks() ? s.hits() : 0;
        STREAK.put(attacker.getUUID(), new Streak(victim.getId(), before + 1, now));
        return streakBonus(h, before);
    }

    // ---- 付いていたカードを返す(依頼者の指示 2026-11-20: カードを付ける仕組みを消す。付いていたカードは外して持ち物へ)

    /** 持ち物(防具の枠・左手を含む)の装備に付いているカードを外して、持ち物へ返す(入らなければ郵便)。返した枚数。 */
    public static int returnAttached(ServerPlayer p) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack gear = inv.getItem(i);
            if (gear.isEmpty() || !gear.has(ModDataComponents.GEAR)) continue;
            GearData g = Gear.data(gear);
            if (g.card().isEmpty()) continue;
            gear.set(ModDataComponents.GEAR, g.withCard(Optional.empty()));
            com.mmmo.house.Mail.give(p, CardItem.of(g.card().get()));
            n++;
        }
        if (n > 0) {
            p.displayClientMessage(Component.translatable("mmmo.cards.returned", n), false);
            Progression.applyStats(p, false);
            Progression.sync(p);
        }
        return n;
    }

    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) returnAttached(p);
    }

    /** 倉庫・郵便・交易場から持ち物へ来た装備の分も、少しずつ見て返す。 */
    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % RETURN_EVERY == 0) returnAttached(p);
    }

    /** 付いていたカードを見る間(tick)。 */
    public static final int RETURN_EVERY = 40;

    // ---- イベント

    /** 与える傷(スペードのフラッシュ、ストレート)と受ける傷(クラブのフラッシュ)。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        BaselineData d = Baseline.data();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && victim != attacker) {
            Active a = of(attacker);
            double k = 1 + flush(d, a, CardSuit.SPADE);
            if (a.hand() == Hand.STRAIGHT) k += hitStreak(d, attacker, victim);
            if (k != 1.0) com.mmmo.combat.DamageSum.outMult(victim, event.getSource(), k);   // 足し算(2026-11-25)
        }
        if (victim instanceof ServerPlayer hurt && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            double cut = flush(d, of(hurt), CardSuit.CLUB);
            if (cut > 0) com.mmmo.combat.DamageSum.cut(hurt, event.getSource(), cut);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && guarded(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        double k = healScale(Baseline.data(), of(p));
        if (k != 1.0) com.mmmo.combat.DamageSum.heal(p, k - 1);   // 足し算(2026-11-25)
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ACTIVE.remove(id);
        STREAK.remove(id);
        GUARD_UNTIL.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        STREAK.clear();
        GUARD_UNTIL.clear();
    }
}
