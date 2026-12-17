package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewData;
import com.mmmo.craft.CraftPlan;
import com.mmmo.loot.CardData;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * その町でしかできないこと(P4。依頼者の決定 2026-11-14。まずカルム)。町の人の会話の行い town:&lt;名前&gt; から呼ぶ。
 * ミルハ「塩の清め」= 手に持った装備のカードを外して返す(手数料 + 塩の結晶)。
 * ワディアとマイセラ「魔物の図録」= その地域の魔物と落とし物の全部を画面で見せる(world/Bestiary。依頼者の決定 2026-11-15: ワディアの付け直しとマイセラの茸の特産品を置き換え)。
 * どちらも、同じ行いを CONFIRM_TICKS の間にもう一度選ぶと行う(1 回目は費用を知らせるだけ)。
 * ザハラ「限定の薬と食事」= 店の品の中身が決まっている薬と食事(specialBrew)。数値は私の判断の初期値。
 * エルダ(依頼者の決定 2026-11-14): シルヴァラ「精霊の加護」= 1 時間に 1 回、20 分の間、倒した敵の経験値と装備の落とし物の確率が 1.2 倍(bless)。
 * トルヴァ「武器の作り変え」(オスウィン)は外した(依頼者の指示 2026-11-27「オスウィンの施設を消す」)。
 * ハナミヤ「再鑑定」= 鑑定の済んだ装備の補正値の値を全部引き直す(種類とマイナスかはそのまま)。何度でもできるが、料金は 1 回ごとに 3 倍(reidentify。依頼者の決定 2026-11-15)。
 */
public final class TownServices {

    public enum Result { OK, CONFIRM, NO_GEAR, NO_CARD, NO_LINE, UNIDENTIFIED, POOR, NO_ITEM, FULL, COOLDOWN, SAME, FAILED, DONE }

    /** 塩の清めに要る塩の結晶、確かめの時間(tick)。 */
    public static final int CONFIRM_TICKS = 200;
    /** 限定の薬と食事の値段(ふつうの薬の何倍か)。 */
    public static final int SPECIAL_PRICE = 3;
    /** 湧き水の霊薬だけの値段の倍率(依頼者の指摘 2026-11-27「秘蔵品(湧き水の霊薬)が強すぎて安すぎる」。前は SPECIAL_PRICE)。 */
    public static final int SPRING_PRICE = 10;

    /** 限定の品の値段の倍率。 */
    public static int specialPrice(String item) {
        return "spring_elixir".equals(item) ? SPRING_PRICE : SPECIAL_PRICE;
    }
    /** 精霊の加護: 長さ 20 分・間隔 1 時間(tick)・経験値と落とし物の倍率(依頼者の決定 2026-11-14)。 */
    public static final int BLESS_TICKS = 20 * 60 * 20, BLESS_COOLDOWN = 60 * 60 * 20;
    public static final double BLESS_SCALE = 1.2;
    /** まだ祈っていない印(ModAttachments.SPIRIT_BLESS の初めの値)。 */
    public static final long NEVER = Long.MIN_VALUE;
    /** 再鑑定の初めの料金 = 鑑定の費用の何倍か(私の判断の初期値)と、1 回ごとに掛ける倍率(依頼者の決定 2026-11-15)。 */
    public static final double REIDENTIFY_FEE = 2.0, REIDENTIFY_GROWTH = 5.0;   // 振り直すたびに 5 倍(Wynncraft と同じ。依頼者の決定 2026-11-15。元は 3 倍)

    /** 確かめを待っている行い(プレイヤー → 行いの名前と時刻)。 */
    private record Pending(String what, long at) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private TownServices() {}

    /** 会話の行い(town:bless・town:reidentify・town:bestiary:&lt;地域&gt;)。 */
    public static void act(ServerPlayer p, String what) {
        long now = p.serverLevel().getGameTime();
        Pending before = PENDING.get(p.getUUID());
        boolean confirmed = before != null && before.what().equals(what) && now - before.at() <= CONFIRM_TICKS;
        Result r;
        Component quote;
        ItemStack held = p.getMainHandItem();
        if (what.startsWith("bestiary:")) {
            com.mmmo.world.Bestiary.open(p, what.substring(9));
            return;
        } else if (what.equals("bless")) {
            r = bless(p);
            if (r == Result.COOLDOWN) {
                p.displayClientMessage(Component.translatable("mmmo.town.bless.cooldown", (blessWait(p) + 20 * 60 - 1) / (20 * 60)), false);
                return;
            }
            quote = Component.empty();
        } else if (what.equals("reidentify")) {
            r = reidentify(p, confirmed, p.getRandom());
            quote = Component.translatable("mmmo.town.reidentify_quote", reidentifyFee(held));
        } else {
            Mmmo.LOGGER.error("町の行い {} は無い", what);
            return;
        }
        if (r == Result.CONFIRM) {
            PENDING.put(p.getUUID(), new Pending(what, now));
            p.displayClientMessage(quote, false);
            return;
        }
        PENDING.remove(p.getUUID());
        String kind = what.contains(":") ? what.substring(0, what.indexOf(':')) : what;
        p.displayClientMessage(Component.translatable("mmmo.town." + kind + "." + r.name().toLowerCase(java.util.Locale.ROOT)), false);
    }

    private static int count(ServerPlayer p, Item item) {
        return com.mmmo.pouch.PouchStore.count(p, item);   // ポーチの中も(2026-12-07)
    }

    private static void take(ServerPlayer p, Item item, int n) {
        com.mmmo.pouch.PouchStore.take(p, item, Math.min(n, count(p, item)));
    }

    // ---- ミルハ: 塩の清め(カードを外す)は無くした(依頼者の指示 2026-11-20: カードを付ける仕組みを消す)

    // ---- シルヴァラ: 精霊の加護

    private static long now(ServerPlayer p) {
        return p.server.overworld().getGameTime();
    }

    /** 次に祈れるまでの tick(祈れるなら 0)。 */
    public static long blessWait(ServerPlayer p) {
        long last = p.getData(com.mmmo.core.registry.ModAttachments.SPIRIT_BLESS);
        return last == NEVER ? 0L : Math.max(0L, last + BLESS_COOLDOWN - now(p));
    }

    /** 加護の残りの tick(無ければ 0)。 */
    public static long blessLeft(ServerPlayer p) {
        long last = p.getData(com.mmmo.core.registry.ModAttachments.SPIRIT_BLESS);
        return last == NEVER ? 0L : Math.max(0L, last + BLESS_TICKS - now(p));
    }

    /** 巨木に祈る。1 時間に 1 回。 */
    public static Result bless(ServerPlayer p) {
        if (blessWait(p) > 0) return Result.COOLDOWN;
        p.setData(com.mmmo.core.registry.ModAttachments.SPIRIT_BLESS, now(p));
        showBlessing(p);
        return Result.OK;
    }

    /** 加護の印(状態効果の絵と残り時間)を付け直す。祈った時と生き返った時。 */
    public static void showBlessing(ServerPlayer p) {
        long left = blessLeft(p);
        if (left > 0) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.SPIRIT_BLESSING, (int) left, 0, false, false, true));
    }

    /** 倒した敵の経験値と装備の落とし物の確率に掛ける倍率。 */
    public static double blessScale(net.minecraft.world.entity.player.Player p) {
        return p instanceof ServerPlayer sp && blessLeft(sp) > 0 ? BLESS_SCALE : 1.0;
    }

    // ---- ハナミヤ: 再鑑定

    public static long reidentifyFee(ItemStack gear) {
        com.mmmo.core.balance.GearSlot slot = Gear.slotOf(gear);
        if (slot == null) return 0L;
        BaselineData d = Baseline.data();
        GearData g = Gear.data(gear);
        int times = gear.getOrDefault(ModDataComponents.REIDENTIFIED.get(), 0);
        return Math.max(1L, Math.round(Baseline.gearSellPrice(d, slot, g.level(), g.rarity()) * d.economy().identify() * REIDENTIFY_FEE * Math.pow(REIDENTIFY_GROWTH, times)));
    }

    /** 手に持った装備の補正値の値を全部引き直す(種類とマイナスかはそのまま)。料金は 1 回ごとに 3 倍。run = false は確かめ。 */
    public static Result reidentify(ServerPlayer p, boolean run, RandomSource rnd) {
        ItemStack gear = p.getMainHandItem();
        if (Gear.slotOf(gear) == null || gear.has(ModDataComponents.DESARIA_ARMS.get())) return Result.NO_GEAR;
        if (Gear.unidentified(gear)) return Result.UNIDENTIFIED;
        GearData g = Gear.data(gear);
        if (g.affixes().isEmpty()) return Result.NO_LINE;
        long fee = reidentifyFee(gear);
        if (Money.get(p) < fee) return Result.POOR;
        if (!run) return Result.CONFIRM;
        Money.spend(p, fee);
        gear.set(ModDataComponents.GEAR, GearData.of(g.level(), g.rarity(), g.bonus(), g.rolls(), (g.rarity() == com.mmmo.core.balance.GearRarity.MYTHIC ? com.mmmo.loot.Mythic.rerollValues(g.affixes(), rnd) : GearGen.rerollValues(g.affixes(), rnd)), g.durability(), g.enhance(), g.fails(), g.card()));
        gear.set(ModDataComponents.REIDENTIFIED.get(), gear.getOrDefault(ModDataComponents.REIDENTIFIED.get(), 0) + 1);
        Progression.applyStats(p, false);
        return Result.OK;
    }

    // ---- ザハラ: 限定の薬と食事

    /** 店の限定の品の中身(名前がそれでなければ null)。 */
    @Nullable
    public static BrewData specialBrew(String item, int level) {
        return switch (item) {
            // 隊商の香辛料煮込み: 攻撃力と最大体力(作る料理は 1 種類ずつ。これは 2 種類)
            case "caravan_stew" -> new BrewData(level, 0F, List.of(new BrewData.Boon(CardStat.ATTACK, 8), new BrewData.Boon(CardStat.HP, 8)), CraftPlan.MEAL_TICKS, 0F);
            // 砂除けの茶: 回避と移動速度
            case "sandward_tea" -> new BrewData(level, 0F, List.of(new BrewData.Boon(CardStat.EVASION, 6), new BrewData.Boon(CardStat.SPEED, 6)), CraftPlan.MEAL_TICKS, 0F);
            // 湧き水の霊薬: 体力を大きく回復し、しばらくマナの回復が上がる
            // (2026-11-27 依頼者の指摘「強すぎる」: 回復 45% → 35%、マナの回復 10 → 5)
            case "spring_elixir" -> new BrewData(level, 0.35F, List.of(new BrewData.Boon(CardStat.MANA_REGEN, 5)), CraftPlan.POTION_TICKS, 0F);
            default -> null;
        };
    }
}
