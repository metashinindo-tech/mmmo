package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Apothecary;
import com.mmmo.economy.Money;
import com.mmmo.mob.status.Statuses;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 調薬所と澱薬(薬と泥炭の町ニガヨモ。依頼者の決定 2026-11-15)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctWardGameTests {

    /** 材料と料金で澱薬を 1 本。飲むと、その状態異常だけが付かない(ほかの状態異常は付く)。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "noct_extra")
    public static void wardBrewBlocksOneStatus(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "ward");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Money.add(p, Apothecary.fee(p));
        Apothecary.act(p, "poison");
        T.check(p.getInventory().countItem(ModItems.WARD_POISON.get()) == 0, "材料なしで煎じた");
        p.getInventory().add(new ItemStack(ModItems.TOAD_EYE.get(), Apothecary.EYES));
        p.getInventory().add(new ItemStack(ModItems.DROWNED_WEED.get(), Apothecary.WEEDS));
        Apothecary.act(p, "poison");
        T.check(p.getInventory().countItem(ModItems.WARD_POISON.get()) == 1, "澱薬が無い");
        T.check(p.getInventory().countItem(ModItems.TOAD_EYE.get()) == 0 && p.getInventory().countItem(ModItems.DROWNED_WEED.get()) == 0, "材料を取っていない");
        ItemStack brew = new ItemStack(ModItems.WARD_POISON.get());
        brew.finishUsingItem(helper.getLevel(), p);
        T.check(p.hasEffect(ModEffects.WARD_POISON), "飲んでも毒除けが付かない");
        T.check(!Statuses.apply(p, ModEffects.POISON, 100) && !p.hasEffect(ModEffects.POISON), "毒除けで毒が付いた");
        T.check(Statuses.apply(p, ModEffects.BLEED, 100), "毒除けで出血まで防いだ");
        helper.succeed();
    }
}
