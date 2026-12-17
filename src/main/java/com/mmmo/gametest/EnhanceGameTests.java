package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.loot.Enhance;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 装備強化(P2c): 成功率の表、失敗の積み重ね、枠の開閉、鍛冶場での強化、強化石。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class EnhanceGameTests {

    /**
     * 強化は無くした(依頼者の指示 2026-11-21): 鍛冶場で強化の合図を送っても強化値は変わらず、強化石もヴェルも減らない。
     * 鍛冶場は強化石を売らない。強化石は売るだけの素材として残る(買い取りの値段がある)。
     */
    @GameTest(template = "empty")
    public static void enhanceRemoved(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "enhancer");
        p.getInventory().clearContent();
        ItemStack sword = GearGen.plain(ModItems.SWORD.get(), 5);
        p.getInventory().setItem(0, sword);
        p.getInventory().setItem(1, new ItemStack(ModItems.ENHANCE_STONE.get(), 10));
        Money.set(p, 1_000_000);
        T.check(Shops.open(p, "smith"), "鍛冶場が開かない");
        Shops.act(p, ShopActionPayload.ENHANCE, 0);
        T.check(Gear.data(sword).enhance() == 0 && p.getInventory().countItem(ModItems.ENHANCE_STONE.get()) == 10 && Money.get(p) == 1_000_000, "強化できた");
        for (String shop : new String[] {"smith", "elda_smith", "calm_smith", "glacie_smith", "noct_smith"})
            for (ShopDef.Entry e : Shops.LOADER.get(Mmmo.id(shop)).items())
                T.check(!ShopDef.Entry.STONE.equals(e.item()), shop + " が強化石を売っている");
        Shops.close(p);
        helper.succeed();
    }

    /** 表の無い所の敵は装飾品を落とさない(装飾品は洞窟の表だけ。依頼者の指示 2026-11-17)。 */
    @GameTest(template = "empty")
    public static void noAccessoriesOutsideCaves(GameTestHelper helper) {
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(5);
        for (int k = 0; k < 400; k++) {
            net.minecraft.world.item.ItemStack s = com.mmmo.loot.GearGen.drop(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.balance.MobRole.BOSS, 10, "warrior", 100.0, rnd);
            if (s.isEmpty()) continue;
            T.check(!s.is(com.mmmo.core.registry.ModItems.RING.get()) && !s.is(com.mmmo.core.registry.ModItems.NECKLACE.get()) && !s.is(com.mmmo.core.registry.ModItems.BRACELET.get()), "表の外で装飾品が落ちた");
        }
        helper.succeed();
    }
}
