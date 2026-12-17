package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftLog;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.Crafting;
import com.mmmo.fishing.Fishing;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 熟練で良い物(2026-11-22): 素材のレベルまで熟練が無いと使えない・熟練で上乗せ。釣った魚の★。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CraftSkillGameTests {

    @GameTest(template = "empty")
    public static void craftSkillGatesAndBonus(GameTestHelper helper) {
        // 上乗せ: 熟練 1 で 0、熟練 50 で最大
        T.check(CraftPlan.skillBonus(1) == 0 && Math.abs(CraftPlan.skillBonus(CraftLog.MAX_LEVEL) - CraftPlan.SKILL_BONUS_MAX) < 1e-9, "上乗せの幅");
        // 森鉄(Lv10〜20)は熟練 10 から
        ServerPlayer p = T.fakePlayer(helper, "craft_skill");
        p.getInventory().clearContent();
        p.setData(ModAttachments.CRAFT, CraftLog.NEW.withSub(CraftLine.SMITH));
        com.mmmo.playerclass.Progression.setLevel(p, 20);
        p.getInventory().add(new ItemStack(com.mmmo.core.registry.ModItems.SYLVAN_ORE.get(), 8));
        p.getInventory().add(new ItemStack(com.mmmo.core.registry.ModItems.IRON_ORE.get(), 8));
        CraftGameTests.giveSeconds(p);
        T.check(Crafting.evaluate(p, Mmmo.id("smith_sword"), board("sylvan_ore"), 0, null).problem() == CraftPlan.Problem.SKILL, "熟練 1 で森鉄が使えた");
        Crafting.Outcome low = Crafting.evaluate(p, Mmmo.id("smith_sword"), board("iron_ore"), 0, null);
        T.check(low.problem() == CraftPlan.Problem.OK, "熟練 1 で鉄が使えない: " + low.problem());
        float bonus1 = com.mmmo.loot.Gear.data(low.result()).bonus();
        p.setData(ModAttachments.CRAFT, CraftLog.NEW.withSub(CraftLine.SMITH).plus(CraftLine.SMITH, (int) CraftLog.total(CraftLog.MAX_LEVEL)));
        T.check(Crafting.levelOf(p, CraftLine.SMITH) == CraftLog.MAX_LEVEL, "熟練 50 にならない");
        T.check(Crafting.evaluate(p, Mmmo.id("smith_sword"), board("sylvan_ore"), 0, null).problem() == CraftPlan.Problem.OK, "熟練 50 で森鉄が使えない");
        float bonus50 = com.mmmo.loot.Gear.data(Crafting.evaluate(p, Mmmo.id("smith_sword"), board("iron_ore"), 0, null).result()).bonus();
        T.check(Math.abs(bonus50 - bonus1 - CraftPlan.SKILL_BONUS_MAX) < 1e-4, "熟練の上乗せ: " + bonus1 + " → " + bonus50);
        p.setData(ModAttachments.CRAFT, CraftLog.NEW);
        p.getInventory().clearContent();
        // 魚の★: 正確さで決まり、主は★3
        T.check(com.mmmo.fishing.HandsOn.tier(1, false) == 1 && com.mmmo.fishing.HandsOn.tier(3, false) == 2 && com.mmmo.fishing.HandsOn.tier(5, false) == 3 && com.mmmo.fishing.HandsOn.tier(0, true) == 3, "魚の★");   // Hands-On の★から(2026-12-13)
        helper.succeed();
    }

    private static Crafting.Board board(String main) {
        List<ResourceLocation> out = new ArrayList<>();
        out.add(Mmmo.id(main));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) out.add(null);
        return new Crafting.Board(out, 1, CraftGameTests.second(main), 1, 0);
    }
}
