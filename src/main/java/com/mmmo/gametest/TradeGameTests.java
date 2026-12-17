package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.economy.trade.Trade;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** プレイヤーどうしの取引(依頼者の指示 2026-11-15): 申し込みと承諾、両方の確定で交換、ヴェルの税 1 割、中身を変えると確定が外れる、取りやめで戻る、投げた物は本人しか拾えない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TradeGameTests {

    @GameTest(template = "empty")
    public static void tradeSwapsWithTax(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "trade_a"), b = T.fakePlayer(helper, "trade_b");
        for (ServerPlayer p : new ServerPlayer[] {a, b}) {
            p.getInventory().clearContent();
            p.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
            Money.add(p, 1000);
        }
        long a0 = Money.get(a), b0 = Money.get(b);
        // 申し込み → 相手も申し込むと始まる
        T.check(!Trade.request(a, b) && Trade.session(a) == null, "申し込みだけで始まった");
        T.check(Trade.request(b, a) && Trade.session(a) != null && Trade.session(a) == Trade.session(b), "承諾で始まらない");
        Trade.Session s = Trade.session(a);
        s.of(a).offer.setItem(0, new ItemStack(ModItems.IRON_ORE.get(), 5));
        Trade.setMoney(b, 100);
        Trade.toggleReady(a);
        T.check(s.of(a).ready && !s.done(), "確定");
        // 中身を変えると確定が外れる
        Trade.setMoney(b, 200);
        T.check(!s.of(a).ready, "変えても確定が残る");
        Trade.toggleReady(a);
        Trade.toggleReady(b);
        T.check(s.done() && Trade.session(a) == null, "交換されない");
        T.check(b.getInventory().countItem(ModItems.IRON_ORE.get()) == 5 && a.getInventory().countItem(ModItems.IRON_ORE.get()) == 0, "物が渡らない");
        T.check(Money.get(b) == b0 - 200 && Money.get(a) == a0 + Trade.afterTax(200) && Trade.afterTax(200) == 180, "ヴェルと税: " + Money.get(a));
        // 取りやめ: 出した物は戻る
        Trade.Session s2 = Trade.begin(a, b);
        s2.of(b).offer.setItem(0, b.getInventory().removeItem(b.getInventory().findSlotMatchingItem(new ItemStack(ModItems.IRON_ORE.get())), 5));
        T.check(b.getInventory().countItem(ModItems.IRON_ORE.get()) == 0, "出した物が持ち物に残る");
        Trade.cancel(s2, "mmmo.trade.cancelled");
        T.check(b.getInventory().countItem(ModItems.IRON_ORE.get()) == 5 && s2.done(), "取りやめで戻らない");
        // 投げた物は本人しか拾えない
        ItemEntity thrown = net.neoforged.neoforge.common.CommonHooks.onPlayerTossEvent(b, new ItemStack(ModItems.WOLF_FANG.get(), 2), true);
        T.check(thrown != null, "投げられない");
        thrown.setNoPickUpDelay();
        thrown.playerTouch(a);
        T.check(a.getInventory().countItem(ModItems.WOLF_FANG.get()) == 0 && thrown.isAlive(), "他の人が拾えた");
        thrown.playerTouch(b);
        T.check(b.getInventory().countItem(ModItems.WOLF_FANG.get()) == 2, "本人が拾えない");
        // 画面の枠で操作(2026-11-26: 確定を押すと相手の確定が外れる): 置いてから両方が確定すると交換。相手の枠からは取れない
        a.getInventory().clearContent();
        b.getInventory().clearContent();
        a.getInventory().add(new ItemStack(ModItems.IRON_ORE.get(), 3));
        Trade.Session s3 = Trade.begin(a, b);
        com.mmmo.economy.trade.TradeMenu ma = new com.mmmo.economy.trade.TradeMenu(1, a.getInventory(), s3, a), mb = new com.mmmo.economy.trade.TradeMenu(1, b.getInventory(), s3, b);
        int invSlot = 18 + 27 + a.getInventory().findSlotMatchingItem(new ItemStack(ModItems.IRON_ORE.get()));   // ホットバー
        ma.clicked(invSlot, 0, net.minecraft.world.inventory.ClickType.PICKUP, a);
        ma.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, a);
        ma.broadcastChanges();
        mb.broadcastChanges();
        T.check(s3.of(a).offer.getItem(0).getCount() == 3, "枠に置けない");
        // 相手の枠(見るだけ)から取れない
        mb.clicked(9, 0, net.minecraft.world.inventory.ClickType.PICKUP, b);
        mb.broadcastChanges();
        T.check(mb.getCarried().isEmpty() && s3.of(a).offer.getItem(0).getCount() == 3, "相手の出した物を取れた");
        Trade.toggleReady(a);
        ma.broadcastChanges();
        mb.broadcastChanges();
        T.check(s3.of(a).ready && !s3.of(b).ready, "A の確定: " + s3.of(a).ready + " / " + s3.of(b).ready);
        Trade.toggleReady(b);
        T.check(s3.done() && b.getInventory().countItem(ModItems.IRON_ORE.get()) == 3, "両方の確定で交換されない: done=" + s3.done() + " A=" + s3.of(a).ready + " B=" + s3.of(b).ready);
        // 距離の制限は無い(2026-11-26): 離れていても申し込めて、続けられる
        b.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)).add(200, 0, 0));
        T.check(!Trade.request(a, b) && Trade.request(b, a) && Trade.session(a) != null, "離れていると取引できない");
        Trade.Session s4 = Trade.session(a);
        com.mmmo.economy.trade.TradeMenu far = new com.mmmo.economy.trade.TradeMenu(1, a.getInventory(), s4, a);
        T.check(far.stillValid(a), "離れると取りやめになる");
        // 受け取る枠: 同じ物の山へ重ねられる分は空きの枠が要らない
        a.getInventory().clearContent();
        for (int i = 0; i < a.getInventory().items.size(); i++) a.getInventory().items.set(i, new ItemStack(ModItems.WOLF_FANG.get(), 1));
        s4.of(b).offer.setItem(0, new ItemStack(ModItems.WOLF_FANG.get(), 10));
        T.check(Trade.room(s4.of(a), s4.of(b)), "重ねられるのに空きが足りない扱い");
        s4.of(b).offer.setItem(1, new ItemStack(ModItems.IRON_ORE.get(), 1));
        T.check(!Trade.room(s4.of(a), s4.of(b)), "入らないのに足りる扱い");
        s4.of(b).offer.clearContent();
        Trade.cancel(s4, "mmmo.trade.cancelled");
        a.getInventory().clearContent();
        b.getInventory().clearContent();
        helper.succeed();
    }
}
