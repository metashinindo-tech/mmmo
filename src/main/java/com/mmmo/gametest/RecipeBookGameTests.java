package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponDefs;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewData;
import com.mmmo.craft.BrewItem;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftLog;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.CraftedGear;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.RecipeBookItem;
import com.mmmo.craft.RecipeBooks;
import com.mmmo.craft.RecipeDef;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.loot.GearArmorItem;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.Continent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 製作のレシピ書と地域の装備・料理・薬(依頼者の指示 2026-11-15)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RecipeBookGameTests {

    private static Crafting.Board board(String main, int tier, String... ings) {
        List<ResourceLocation> out = new ArrayList<>();
        out.add(Mmmo.id(main));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) out.add(k < ings.length ? Mmmo.id(ings[k]) : null);
        return new Crafting.Board(out, tier, CraftGameTests.second(main), 1, 0);
    }

    private static boolean listed(ServerPlayer p, CraftLine line, String recipe) {
        return Crafting.state(p, line).recipes().stream().anyMatch(r -> r.id().equals(recipe));
    }

    /** 地域のレシピは本を読むまで作れない。読むと一覧に出て、地域の素材でだけ作れる。武器の種類・防具の見た目・霊薬・回復量。 */
    @GameTest(template = "empty")
    public static void recipeBooksUnlockRegionalCrafts(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "recipe_book");
        p.getInventory().clearContent();
        p.setData(ModAttachments.CRAFT, CraftGameTests.skilled());   // 素材の段は熟練で開く(2026-11-22)
        Progression.setLevel(p, 15);
        int all = 0;
        for (String r : CraftedGear.REGIONS) for (var d : ModItems.CRAFTED.entrySet()) if (d.getKey().startsWith(r + "_")) all++;
        T.check(all == 95 && Crafting.RECIPES.all().keySet().stream().filter(k -> Crafting.RECIPES.get(k).book()).count() == 95, "地域のレシピの数: " + all);   // 主の料理 5(2026-12-13)
        String sword = RecipeBooks.recipe("elda", "sword");
        T.check(!listed(p, CraftLine.SMITH, sword) && listed(p, CraftLine.SMITH, "mmmo:smith_sword"), "本の前に一覧に出る");
        T.check(Crafting.evaluate(p, Mmmo.id("elda_sword"), board("sylvan_ore", 1), 0, null).problem() != CraftPlan.Problem.OK, "本の前に作れた");
        // 本を読む(2 冊目は覚えている)
        p.setItemInHand(InteractionHand.MAIN_HAND, RecipeBookItem.of(sword));
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        T.check(Crafting.log(p).knows(sword) && p.getMainHandItem().isEmpty() && listed(p, CraftLine.SMITH, sword), "読んでも覚えない");
        T.check(Crafting.learn(p, sword) == Crafting.Learn.KNOWN && Crafting.learn(p, "mmmo:nothing") == Crafting.Learn.UNKNOWN, "読んだ結果");
        // 地域の素材でだけ作れる
        p.getInventory().add(new ItemStack(ModItems.SYLVAN_ORE.get(), 3));
        p.getInventory().add(new ItemStack(ModItems.IRON_ORE.get(), 3));
        CraftGameTests.giveSeconds(p);   // 2 つ目の素材(2026-11-16)
        T.check(Crafting.evaluate(p, Mmmo.id("elda_sword"), board("iron_ore", 1), 0, null).problem() == CraftPlan.Problem.WRONG_MAIN, "鉄鉱石で森鉄の剣ができた");
        Crafting.Outcome o = Crafting.craft(p, Mmmo.id("elda_sword"), board("sylvan_ore", 1), 0);
        T.check(o.problem() == CraftPlan.Problem.OK && o.result().is(ModItems.CRAFTED.get("elda_sword").get()) && o.result().get(ModDataComponents.GEAR.get()).level() == 15, "森鉄の剣: " + o.problem());
        T.check(com.mmmo.combat.element.Elements.shares(o.result()).equals(java.util.Map.of(com.mmmo.combat.element.Element.EARTH, com.mmmo.combat.element.Elements.CRAFTED_SHARE)), "森鉄の剣の属性");
        // 種類は基礎の武器と同じ(動き・速さ・定義)
        ItemStack bow = new ItemStack(ModItems.CRAFTED.get("calm_bow").get()), staff = new ItemStack(ModItems.CRAFTED.get("nocte_staff").get());
        T.check(WeaponItem.is(bow, WeaponItem.Kind.BOW) && WeaponItem.is(staff, WeaponItem.Kind.STAFF) && ((WeaponItem) staff.getItem()).spell(), "武器の種類");
        T.check(WeaponDefs.of(staff) == WeaponDefs.of(new ItemStack(ModItems.STAFF.get())), "杖の定義が基礎と違う");
        T.check(ModItems.CRAFTED.get("glacie_armor").get() instanceof GearArmorItem a && "diamond".equals(a.look()), "防具の仮の見た目");
        // 霊薬と回復薬
        p.getInventory().add(new ItemStack(ModItems.FOREST_HERB.get(), 4));
        Crafting.learn(p, RecipeBooks.recipe("elda", "elixir"));
        Crafting.learn(p, RecipeBooks.recipe("elda", "heal"));
        Crafting.Outcome ex = Crafting.evaluate(p, Mmmo.id("elda_elixir"), board("forest_herb", 1), 0, null);
        BrewData e = ex.result().isEmpty() ? null : BrewItem.data(ex.result());
        T.check(ex.problem() == CraftPlan.Problem.OK && e != null && e.duration() == CraftPlan.ELIXIR_TICKS && e.boons().size() == 1 && e.boons().get(0).stat() == CardStat.SPELL
                && ((BrewItem) ex.result().getItem()).kind() == RecipeDef.Kind.ELIXIR, "叡智の霊薬: " + e);
        Crafting.Outcome heal = Crafting.evaluate(p, Mmmo.id("elda_heal"), board("forest_herb", 1), 0, null);
        T.check(heal.problem() == CraftPlan.Problem.OK && Math.abs(BrewItem.data(heal.result()).power() - 0.40F * (1 + CraftPlan.skillBonus(Crafting.levelOf(p, com.mmmo.craft.CraftLine.ALCHEMY)))) < 1e-4, "森の傷薬の回復量");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 手に入れ方: 地域の鍛冶屋 = 武器と防具、雑貨屋 = 料理と回復薬・マナ薬。神秘の宝箱はその地域の装飾品か霊薬のレシピ書を必ず 1 冊。 */
    @GameTest(template = "empty")
    public static void recipeBooksFromShopsAndChests(GameTestHelper helper) {
        ShopDef smith = Shops.def(Mmmo.id("elda_smith")), general = Shops.def(Mmmo.id("noct_general"));
        long books = smith.items().stream().filter(x -> RecipeBooks.BOOK.equals(x.item())).count();
        T.check(books == 9 && smith.items().stream().anyMatch(x -> x.target().equals(RecipeBooks.recipe("elda", "bow"))), "森の鍛冶屋のレシピ書: " + books);
        T.check(general.items().stream().anyMatch(x -> x.target().equals(RecipeBooks.recipe("nocte", "mana"))) && general.items().stream().noneMatch(x -> x.target().contains("elixir")), "沼地の雑貨屋");
        ShopDef.Entry entry = smith.items().stream().filter(x -> RecipeBooks.BOOK.equals(x.item())).findFirst().orElseThrow();
        T.check(entry.level() == 10, "レシピ書の値段のレベル(森鉄 Lv10〜): " + entry.level());
        T.check(Shops.price(com.mmmo.core.balance.Baseline.data(), entry) > 0 && RecipeBookItem.recipeOf(ShopDef.goods(entry.item(), entry.level(), entry.skill(), entry.target())).equals(entry.target()), "値段と品");
        ServerPlayer p = T.fakePlayer(helper, "recipe_chest");
        p.getInventory().clearContent();
        Vec3 elda = new Vec3(Continent.Region.ELDA.labelX, 80, Continent.Region.ELDA.labelZ);
        T.check(Continent.regionAt(elda.x, elda.z) == Continent.Region.ELDA, "エルダの場所");
        RecipeBooks.onChest(p, elda);
        String got = "";
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.RECIPE_BOOK.get())) got = RecipeBookItem.recipeOf(s);
        T.check(RecipeBooks.rareRecipes("elda").contains(got), "宝箱のレシピ書: " + got);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
