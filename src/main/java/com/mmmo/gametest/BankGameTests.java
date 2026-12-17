package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Crafting;
import com.mmmo.economy.Bank;
import com.mmmo.economy.BankStatePayload;
import com.mmmo.economy.MaterialBank;
import com.mmmo.economy.Money;
import com.mmmo.economy.StoragePages;
import com.mmmo.ui.MaterialList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 銀行(2026-11-15): 倉庫の頁を買う、素材倉庫(買う・全部預ける・★ごとに取り出す)、一覧の並べ替え・絞り込み・名前探し。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BankGameTests {

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bankPagesAndMaterials(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "banker");
        p.getInventory().clearContent();
        p.setData(ModAttachments.STORAGE_PAGES, new StoragePages());
        p.setData(ModAttachments.MATERIAL_BANK, MaterialBank.NEW);
        Money.set(p, 0);
        Bank.open(p);
        // 頁: 買っていない頁は開かない。お金が無いと買えない。買うと値段が上がり、上限で止まる
        T.check(!Bank.openPage(p, 1), "買っていない頁が開いた");
        T.check(!Bank.buyPage(p) && Bank.pages(p).bought() == 0, "お金なしで頁を買えた");
        long total = 0;
        for (int k = 0; k < StoragePages.MAX; k++) total += Bank.pagePrice(k);
        T.check(Bank.pagePrice(1) > Bank.pagePrice(0) && Bank.pagePrice(StoragePages.MAX) < 0, "頁の値段");
        Money.set(p, total + 5);
        for (int k = 0; k < StoragePages.MAX; k++) T.check(Bank.buyPage(p), "頁 " + (k + 2) + " を買えない");
        T.check(!Bank.buyPage(p) && Bank.pages(p).bought() == StoragePages.MAX && Money.get(p) == 5, "頁の上限か代金: " + Money.get(p));
        T.check(Bank.openPage(p, StoragePages.MAX), "買った頁が開かない");
        p.closeContainer();
        // 素材倉庫: 買う前は預けられない
        p.getInventory().add(new ItemStack(ModItems.MOSS_PELT.get(), 5));
        p.getInventory().add(Crafting.withTier(new ItemStack(ModItems.MOSS_PELT.get(), 3), 2));
        p.getInventory().add(new ItemStack(ModItems.SPIDER_SILK.get(), 2));
        p.getInventory().add(new ItemStack(ModItems.SWORD.get()));
        T.check(Bank.depositAll(p) == 0, "買う前に預けられた");
        Money.set(p, Bank.matsPrice());
        T.check(Bank.buyMats(p) && Money.get(p) == 0 && Bank.mats(p).owned(), "素材倉庫を買えない");
        T.check(Bank.depositAll(p) == 10, "預けた数");
        T.check(p.getInventory().countItem(ModItems.MOSS_PELT.get()) == 0 && p.getInventory().countItem(ModItems.SWORD.get()) == 1, "素材だけ預ける");
        String pelt = BuiltInRegistries.ITEM.getKey(ModItems.MOSS_PELT.get()).toString();
        T.check(Bank.mats(p).count(pelt, 1) == 5 && Bank.mats(p).count(pelt, 2) == 3, "★ごとの数");
        // 取り出す: ★を保ったまま
        T.check(Bank.withdraw(p, pelt, 2, 64) == 3 && Bank.mats(p).count(pelt, 2) == 0, "★2 を取り出せない");
        int star2 = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.MOSS_PELT.get()) && Crafting.tierOf(s) == 2) star2 += s.getCount();
        T.check(star2 == 3, "取り出した★: " + star2);
        T.check(Bank.withdraw(p, pelt, 1, 2) == 2 && Bank.mats(p).count(pelt, 1) == 3, "数を決めて取り出せない");
        // 状態: 役目と効き目つき
        BankStatePayload st = Bank.state(p);
        T.check(st.pages() == 1 + StoragePages.MAX && st.pagePrice() < 0 && st.matOwned() && st.mats().size() == 2, "状態: " + st);
        T.check(st.mats().stream().anyMatch(m -> m.item().equals(pelt) && m.role().equals("supplement") && m.effect().equals("affix:agi")), "効き目: " + st.mats());
        // 受付の時間(2026-12-09): 開いたまま 5 分を過ぎると合図は効かず、時間切れと分かる。話し直すと戻る
        T.check(Bank.inSession(p) && !Bank.expired(p), "開いた直後の受付");
        int held = p.getInventory().countItem(ModItems.MOSS_PELT.get());
        Bank.openAt(p, p.serverLevel().getGameTime() - Bank.SESSION_TICKS - 1);
        T.check(!Bank.inSession(p) && Bank.expired(p), "時間切れが分からない");
        Bank.act(p, new com.mmmo.economy.BankActionPayload(com.mmmo.economy.BankActionPayload.DEPOSIT_ALL, 0, "", 0));
        T.check(held > 0 && p.getInventory().countItem(ModItems.MOSS_PELT.get()) == held, "時間切れの後に預けられた");
        Bank.open(p);
        T.check(Bank.inSession(p) && !Bank.expired(p), "話し直しても戻らない");
        p.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void materialListSortsAndFilters(GameTestHelper helper) {
        List<MaterialList.Row> rows = List.of(
                new MaterialList.Row("mmmo:b", 1, 5, "supplement", "affix:agi", "苔の毛皮"),
                new MaterialList.Row("mmmo:a", 3, 2, "catalyst", "", "風の核"),
                new MaterialList.Row("mmmo:c", 2, 9, "supplement", "affix:dex", "蜘蛛の糸"));
        T.check(MaterialList.view(rows, "", "", MaterialList.Sort.COUNT).get(0).count() == 9, "数の順");
        T.check(MaterialList.view(rows, "", "", MaterialList.Sort.TIER).get(0).tier() == 3, "★の順");
        T.check(MaterialList.view(rows, "", "role:supplement", MaterialList.Sort.NAME).size() == 2, "役目で絞る");
        T.check(MaterialList.view(rows, "", "effect:affix:dex", MaterialList.Sort.NAME).size() == 1, "効き目で絞る");
        T.check(MaterialList.view(rows, "糸", "", MaterialList.Sort.NAME).size() == 1, "名前で探す");
        List<String> fs = MaterialList.filters(rows);
        T.check(fs.get(0).isEmpty() && fs.contains("role:catalyst") && fs.contains("effect:affix:agi") && !fs.contains("role:main"), "絞り込みの候補: " + fs);
        helper.succeed();
    }
}
