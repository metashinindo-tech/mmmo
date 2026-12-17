package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.economy.Money;
import com.mmmo.economy.PeddlerRecords;
import com.mmmo.economy.Peddlers;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 露天商(3 日ごとに場所と品が変わる・品は一点もの)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PeddlerGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void peddlerSellsOneOfEach(GameTestHelper helper) {
        var level = helper.getLevel();
        PeddlerRecords.get(level.getServer()).clear();
        long now = Peddlers.period(level);
        for (String r : List.of("riefe", "elda")) {
            List<ShopDef.Entry> stock = Peddlers.stock(r, now);
            T.check(stock.size() == 6 && stock.stream().distinct().count() == 6, r + " の品: " + stock);
            T.check(stock.equals(Peddlers.stock(r, now)) && Peddlers.spot(r, now) != null, r + " の品や場所が同じ期間で変わる");
            for (ShopDef.Entry e : stock) T.check(Shops.price(Baseline.data(), e) > 0, r + " の品に値段が無い: " + e);
        }
        // 期間が変わると場所か品が変わる(いくつかの期間で)
        boolean changed = false;
        for (int k = 1; k <= 5 && !changed; k++) changed = !Peddlers.stock("riefe", now + k).equals(Peddlers.stock("riefe", now)) || !Peddlers.spot("riefe", now + k).equals(Peddlers.spot("riefe", now));
        T.check(changed, "期間が変わっても同じ");
        // 一点もの: 1 人が買うと、他の人の店からも消える
        ServerPlayer a = T.fakePlayer(helper, "peddler_a"), b = T.fakePlayer(helper, "peddler_b");
        ShopDef.Entry first = Peddlers.stock("riefe", now).get(0);
        long price = Shops.price(Baseline.data(), first);
        Money.set(a, price);
        Money.set(b, price);
        T.check(Peddlers.open(a, "riefe") && Peddlers.open(b, "riefe"), "露天商の店が開かない");
        Shops.act(a, ShopActionPayload.BUY, 0);
        T.check(Money.get(a) == 0, "買えない");
        Shops.act(b, ShopActionPayload.BUY, 0);
        T.check(Money.get(b) == price, "売れた品をもう一度買えた");
        T.check(PeddlerRecords.get(level.getServer()).sold("riefe", now).contains(0), "売れた印が残らない");
        T.check(PeddlerRecords.get(level.getServer()).sold("riefe", now + 1).isEmpty(), "次の期間に売れた印が残る");
        PeddlerRecords.get(level.getServer()).clear();
        Shops.close(a);
        Shops.close(b);
        helper.succeed();
    }
}
