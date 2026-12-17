package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewData;
import com.mmmo.craft.Brews;
import com.mmmo.craft.MealLog;
import com.mmmo.craft.Meals;
import com.mmmo.craft.RecipeDef;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 食事と健康(料理の効き目は 1 つだけ・直近 10 食の偏りで健康)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MealGameTests {

    private static void eat(ServerPlayer p, Item item, CardStat stat) {
        BrewData d = new BrewData(10, 0F, List.of(new BrewData.Boon(stat, 5)), com.mmmo.craft.CraftPlan.MEAL_TICKS, 0.5F);
        Meals.eat(p, new ItemStack(item), d);
        Brews.apply(p, RecipeDef.Kind.MEAL, d);
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mealsAndHealth(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "meal_health");
        p.setData(ModAttachments.MEALS, MealLog.NEW);
        p.removeAllEffects();
        T.check(Meals.group(new ItemStack(ModItems.HERB_PORRIDGE.get())).equals(RecipeDef.GRAIN) && Meals.group(new ItemStack(ModItems.GRILLED_FISH.get())).equals(RecipeDef.PROTEIN)
                && Meals.group(new ItemStack(ModItems.MUSHROOM_SOUP.get())).equals(RecipeDef.PRODUCE) && Meals.group(new ItemStack(ModItems.HERB_TEA.get())).equals(RecipeDef.TREAT)
                && Meals.group(new ItemStack(ModItems.MUSHROOM_COOKIE.get())).equals(RecipeDef.TREAT), "栄養の群");
        // 効き目は 1 つだけ
        eat(p, ModItems.GRILLED_MEAT.get(), CardStat.ATTACK);
        eat(p, ModItems.MUSHROOM_SOUP.get(), CardStat.MANA_REGEN);
        T.check(p.getEffect(ModEffects.BOONS.get(CardStat.ATTACK)) == null && p.getEffect(ModEffects.BOONS.get(CardStat.MANA_REGEN)) != null, "前の料理の効き目が残る");
        T.check(!Meals.healthy(p), "2 食で健康");
        // 3 群を 2 食ずつで健康
        float hp = p.getMaxHealth();
        eat(p, ModItems.HERB_PORRIDGE.get(), CardStat.HP);
        eat(p, ModItems.HERB_PORRIDGE.get(), CardStat.HP);
        eat(p, ModItems.GRILLED_FISH.get(), CardStat.CRIT_CHANCE);
        T.check(!Meals.healthy(p), "野菜が 1 食で健康");
        eat(p, ModItems.MUSHROOM_SOUP.get(), CardStat.MANA_REGEN);
        T.check(Meals.healthy(p) && Meals.expScale(p) > 1, "3 群 2 食ずつで健康にならない");
        T.near(p.getMaxHealth(), hp * (1 + Meals.HP_BONUS), 1e-3, "健康の最大 HP");
        // 嗜好品の食べ過ぎ・古い食事が押し出されて偏ると消える
        for (int i = 0; i < 4; i++) eat(p, ModItems.HERB_TEA.get(), CardStat.SPEED);
        T.check(!Meals.healthy(p) && Meals.log(p).recent().size() == Meals.RECENT, "嗜好品ばかりでも健康: " + Meals.log(p).recent());
        T.near(p.getMaxHealth(), hp, 1e-3, "健康でなくなっても最大 HP が戻らない");
        p.setData(ModAttachments.MEALS, MealLog.NEW);
        Meals.refresh(p);
        helper.succeed();
    }
}
