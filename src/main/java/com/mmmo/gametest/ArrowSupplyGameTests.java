package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.Arrows;
import com.mmmo.core.balance.Baseline;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 矢の入手(依頼者の決定 2026-11-22: 最初に 2 スタック貰える + 買える。前はどこにも無かった)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ArrowSupplyGameTests {

    @GameTest(template = "empty")
    public static void arrowsSupplied(GameTestHelper helper) {
        // 最初の矢: 1 人 1 回だけ 2 スタック
        ServerPlayer p = T.fakePlayer(helper, "arrow_kit");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.ARROW_KIT, false);
        T.check(Arrows.starter(p) && p.getInventory().countItem(Items.ARROW) == 2 * 64, "最初の矢: " + p.getInventory().countItem(Items.ARROW));
        T.check(!Arrows.starter(p) && p.getInventory().countItem(Items.ARROW) == 128, "最初の矢を 2 回渡した");
        // 全部の雑貨屋に矢の束(64 本)があり、値段が付く。雑貨屋でない店には無い
        int generals = 0;
        for (ResourceLocation key : Shops.LOADER.all().keySet()) {
            ShopDef def = Shops.def(key);
            boolean has = false;
            for (ShopDef.Entry e : def.items()) {
                if (!Arrows.ARROW.equals(e.item())) continue;
                has = true;
                T.check(Shops.price(Baseline.data(), e) > 0, key + " の矢の値段");
                ItemStack s = ShopDef.goods(e.item(), e.level(), e.skill(), e.target());
                T.check(s.is(Items.ARROW) && s.getCount() == 64, key + " の矢の束");
            }
            boolean general = key.getPath().contains("general");
            T.check(has == general, key + " の矢の有無");
            if (general) generals++;
        }
        T.check(generals >= 40, "雑貨屋の数: " + generals);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
