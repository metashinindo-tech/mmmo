package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewData;
import com.mmmo.craft.BrewItem;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.RecipeDef;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.economy.TownServices;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** その町でしかできないこと(P4 カルム): ミルハの塩の清め、ザハラの限定の薬と食事、村の限定のレシピ(ワディアの魔物の図録は EldaTownServiceGameTests)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownServiceGameTests {

    private static ItemStack gear(RandomSource rnd) {
        ItemStack s = ItemStack.EMPTY;
        // 補正値が 2 行以上ある装備が出るまで引く
        for (int k = 0; k < 200 && (s.isEmpty() || Gear.data(s).affixes().size() < 2); k++) s = GearGen.create(Baseline.data(), ModItems.SWORD.get(), 24, GearRarity.RARE, rnd);
        return s;
    }

    /** ザハラの薬屋だけに限定の薬と食事 3 品があり、中身が決まっていて、値段はふつうの薬の 3 倍。ほかの町の薬屋には無い。 */
    @GameTest(template = "empty")
    public static void zahraSellsLimitedBrews(GameTestHelper helper) {
        ShopDef zahra = Shops.LOADER.get(Mmmo.id("zahra_potion"));
        int found = 0;
        for (ShopDef.Entry e : zahra.items()) {
            BrewData special = TownServices.specialBrew(e.item().getPath(), e.level());
            if (special == null) continue;
            found++;
            ItemStack s = ShopDef.goods(e.item(), e.level(), "", "");
            T.check(s.getItem() instanceof BrewItem && !BrewItem.data(s).boons().isEmpty() && BrewItem.data(s).duration() > 0, e.item() + " の中身が無い");
            T.check(Shops.price(Baseline.data(), e) == Baseline.potionPrice(Baseline.data(), e.level()) * TownServices.specialPrice(e.item().getPath()), e.item() + " の値段");
        }
        T.check(found == 3, "ザハラの限定の品の数: " + found);
        BrewData stew = TownServices.specialBrew("caravan_stew", 20);
        T.check(stew.boons().size() == 2 && stew.boons().get(0).stat() == CardStat.ATTACK, "香辛料煮込みの効き目");
        T.check(TownServices.specialBrew("spring_elixir", 20).power() > 0.3F && TownServices.specialBrew("spring_elixir", 20).power() < 0.4F, "湧き水の霊薬の回復");
        T.check(TownServices.specialPrice("spring_elixir") > TownServices.SPECIAL_PRICE, "湧き水の霊薬が安い");
        for (String t : List.of("calmard", "milha", "wadia", "silvara", "town"))
            for (ShopDef.Entry e : Shops.LOADER.get(Mmmo.id(t + "_potion")).items()) T.check(TownServices.specialBrew(e.item().getPath(), e.level()) == null, t + " に限定の品がある");
        helper.succeed();
    }

    /** 村の限定のレシピ 5 つ: 依頼を終えるまで作れず、調理台の一覧にも出ない。終えると出る。依頼は村の人から受ける。 */
    @GameTest(template = "empty")
    public static void villageRecipesUnlockByQuest(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "town_recipe");
        Progression.assignClass(p, "knight");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        String[][] rows = {{"cooking_hufra_roast", "recipe_hufra"}, {"cooking_garfa_cake", "recipe_garfa"}, {"cooking_azal_jerky", "recipe_azal"},
                {"cooking_hawa_tea", "recipe_hawa"}, {"cooking_selka_tonic", "recipe_selka"}};
        java.util.Set<CardStat> buffs = new java.util.HashSet<>();
        for (String[] r : rows) {
            RecipeDef def = Crafting.RECIPES.get(Mmmo.id(r[0]));
            T.check(def != null && def.unlock().isPresent() && def.unlock().get().equals(r[1]) && def.buff().isPresent(), r[0] + " の定義");
            T.check(QuestDefs.of(r[1]) != null, r[1] + " の依頼が無い");
            buffs.add(def.buff().get());
            T.check(!Crafting.known(p, def), r[0] + " を依頼の前に作れる");
            T.check(Crafting.state(p, CraftLine.COOKING).recipes().stream().noneMatch(x -> x.id().equals("mmmo:" + r[0])), r[0] + " が依頼の前に一覧に出る");
        }
        T.check(buffs.size() == 5, "効き目が重なっている: " + buffs);
        RecipeDef porridge = Crafting.RECIPES.get(Mmmo.id("cooking_porridge"));
        T.check(porridge.unlock().isEmpty() && Crafting.known(p, porridge), "ふつうのレシピが作れない");
        p.setData(ModAttachments.QUESTS, QuestRunner.log(p).with("recipe_hawa", new QuestLog.Entry(QuestLog.DONE, List.of())));
        T.check(Crafting.known(p, Crafting.RECIPES.get(Mmmo.id("cooking_hawa_tea"))) && !Crafting.known(p, Crafting.RECIPES.get(Mmmo.id("cooking_azal_jerky"))), "終えた依頼のレシピだけ作れる");
        T.check(Crafting.state(p, CraftLine.COOKING).recipes().stream().anyMatch(x -> x.id().equals("mmmo:cooking_hawa_tea")), "終えた後に一覧に出ない");
        helper.succeed();
    }

    /** 魔物の図録(依頼者の指示 2026-11-21): リーフェ(ホリス)とノクト(フミ)にも図録の人が居て、話すと図録が開く。 */
    @GameTest(template = "empty")
    public static void bestiaryInEveryRegion(GameTestHelper helper) {
        for (String[] nr : new String[][] {{"hollis", "riefe"}, {"fumi", "noct"}, {"miko", "elda"}, {"farid", "calm"}}) {
            T.check(com.mmmo.world.Bestiary.region(nr[1]) != null, nr[1] + " の図録が無い");
            var d = com.mmmo.npc.Dialogues.of(nr[0]);
            T.check(d != null && d.nodes().values().stream().anyMatch(n -> n.choices().stream().anyMatch(c -> c.actions().contains("town:bestiary:" + nr[1]))), nr[0] + " と話しても図録が開かない");
        }
        helper.succeed();
    }
}
