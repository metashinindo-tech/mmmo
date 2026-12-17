package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.economy.market.Market;
import com.mmmo.economy.trade.Trade;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 交易場(依頼者の指示 2026-11-15): 出品で物を預かる、買うと物が届き代金の 9 割が売り手へ(抜けていれば預かって次に渡す)、自分の物は買えない、取り下げで戻る、件数の上限。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MarketGameTests {

    @GameTest(template = "empty")
    public static void marketListBuyCollect(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "market_a"), b = T.fakePlayer(helper, "market_b");
        Market m = Market.get(helper.getLevel().getServer());
        for (ServerPlayer p : new ServerPlayer[] {a, b}) {
            p.getInventory().clearContent();
            for (Market.Listing l : m.all()) if (l.seller().equals(p.getUUID())) Market.cancel(p, l.id());
            p.getInventory().clearContent();
        }
        Money.add(b, 1000);
        long a0 = Money.get(a), b0 = Money.get(b);
        a.getInventory().setItem(0, new ItemStack(ModItems.IRON_ORE.get(), 7));
        T.check(Market.list(a, 0, 100).equals("mmmo.market.listed.ok") && a.getInventory().countItem(ModItems.IRON_ORE.get()) == 0 && m.countOf(a.getUUID()) == 1, "出品できない");
        Market.Listing l = m.all().stream().filter(x -> x.seller().equals(a.getUUID())).findFirst().orElseThrow();
        T.check(Market.buy(a, l.id()).equals("mmmo.market.own"), "自分の出品が買えた");
        T.check(Market.buy(b, l.id()).equals("mmmo.market.bought.ok") && b.getInventory().countItem(ModItems.IRON_ORE.get()) == 7 && Money.get(b) == b0 - 100, "買えない");
        T.check(m.listing(l.id()) == null && Market.buy(b, l.id()).equals("mmmo.market.gone"), "売れた出品が残る");
        // 売り手(仮のプレイヤーはサーバーの一覧に居ない = 抜けている)の代金は預かり、次に渡す
        T.check(Money.get(a) == a0, "抜けている売り手へ直に渡った");
        Market.collect(a);
        T.check(Money.get(a) == a0 + Trade.afterTax(100) && Trade.afterTax(100) == 90, "売上の受け取り: " + (Money.get(a) - a0));
        // 取り下げ・上限
        a.getInventory().setItem(0, new ItemStack(ModItems.WOLF_FANG.get(), 3));
        Market.list(a, 0, 50);
        Market.Listing l2 = m.all().stream().filter(x -> x.seller().equals(a.getUUID())).findFirst().orElseThrow();
        T.check(Market.cancel(b, l2.id()).equals("mmmo.market.bad") && Market.cancel(a, l2.id()).equals("mmmo.market.cancelled.ok")
                && a.getInventory().countItem(ModItems.WOLF_FANG.get()) == 3, "取り下げ");
        for (int k = 0; k < Market.MAX_LISTINGS; k++) {
            a.getInventory().setItem(0, new ItemStack(ModItems.WOLF_FANG.get(), 1));
            Market.list(a, 0, 10);
        }
        a.getInventory().setItem(0, new ItemStack(ModItems.WOLF_FANG.get(), 1));
        T.check(Market.list(a, 0, 10).equals("mmmo.market.limit") && Market.list(a, 1, 10).equals("mmmo.market.untradable"), "件数の上限・空の枠");
        for (Market.Listing x : m.all()) if (x.seller().equals(a.getUUID())) Market.cancel(a, x.id());
        a.getInventory().clearContent();
        b.getInventory().clearContent();
        helper.succeed();
    }

    /**
     * 交易場の係(依頼者の決定 2026-11-20: 係は最初の町の取引所と大都市 6 つ、銀行員からは開けない)。
     * 係は 7 人で、話すと交易場を開く選ぶ物がある。係と話す前と銀行員と話した後は使えず、係と話した後は使える。
     */
    @GameTest(template = "empty")
    public static void marketClerks(GameTestHelper helper) {
        java.util.Set<String> clerks = new java.util.TreeSet<>();
        for (var e : com.mmmo.npc.NpcDefs.LOADER.all().entrySet()) if ("market".equals(e.getValue().role())) clerks.add(e.getKey().getPath());
        T.check(clerks.equals(new java.util.TreeSet<>(java.util.List.of("bertram", "harold", "fenna", "karim", "leif", "ylva", "akiho"))), "交易場の係: " + clerks);
        for (String c : clerks) {
            var d = com.mmmo.npc.Dialogues.of(c);
            T.check(d != null && d.nodes().values().stream().anyMatch(n -> n.choices().stream().anyMatch(ch -> ch.actions().contains("market"))), c + " と話しても交易場が開かない");
        }
        ServerPlayer p = T.fakePlayer(helper, "market_clerk");
        T.check(!Market.inSession(p), "係と話す前に使えた");
        com.mmmo.economy.Bank.open(p);
        T.check(!Market.inSession(p), "銀行員から使えた");
        T.check(!Market.expired(p), "開いていないのに時間切れ");
        Market.open(p);
        T.check(Market.inSession(p), "係と話しても使えない");
        // 受付の時間(2026-12-09): 開いたまま 5 分を過ぎると合図は効かず、時間切れと分かる。話し直すと戻る
        Market.openAt(p, p.serverLevel().getGameTime() - Market.SESSION_TICKS - 1);
        T.check(!Market.inSession(p) && Market.expired(p), "時間切れが分からない");
        p.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.MOSS_PELT.get(), 3));
        Market.act(p, new com.mmmo.economy.market.MarketActionPayload(com.mmmo.economy.market.MarketActionPayload.LIST, 0, 0, 10));
        T.check(p.getInventory().getItem(0).getCount() == 3, "時間切れの後に出品できた");
        p.getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
        Market.open(p);
        T.check(Market.inSession(p) && !Market.expired(p), "話し直しても戻らない");
        helper.succeed();
    }
}
