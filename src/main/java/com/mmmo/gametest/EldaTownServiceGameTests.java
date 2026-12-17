package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEffects;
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
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** エルダでしかできないこと(依頼者の決定 2026-11-14): シルヴァラの精霊の加護、ハナミヤの再鑑定、マイセラとワディアの魔物の図録、村の限定のレシピ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class EldaTownServiceGameTests {

    private static ItemStack gear(RandomSource rnd) {
        ItemStack s = ItemStack.EMPTY;
        for (int k = 0; k < 200 && (s.isEmpty() || Gear.data(s).affixes().size() < 2); k++) s = GearGen.create(Baseline.data(), ModItems.SWORD.get(), 15, GearRarity.RARE, rnd);
        return s;
    }

    /** 加護: 祈ると 20 分の間、倍率 1.2 と状態効果の印。1 時間たつまで祈れない。20 分を過ぎると倍率は 1。 */
    @GameTest(template = "empty")
    public static void silvaraBlessingHourly(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "town_bless");
        long now = p.server.overworld().getGameTime();
        p.setData(ModAttachments.SPIRIT_BLESS, TownServices.NEVER);
        T.check(TownServices.blessScale(p) == 1.0, "祈る前から加護がある");
        T.check(TownServices.bless(p) == TownServices.Result.OK, "祈れない");
        T.check(TownServices.blessScale(p) == TownServices.BLESS_SCALE && p.hasEffect(ModEffects.SPIRIT_BLESSING), "加護が付かない");
        T.check(TownServices.blessLeft(p) == TownServices.BLESS_TICKS, "加護の長さ: " + TownServices.blessLeft(p));
        T.check(TownServices.bless(p) == TownServices.Result.COOLDOWN, "続けて祈れた");
        p.setData(ModAttachments.SPIRIT_BLESS, now - TownServices.BLESS_TICKS - 1);
        T.check(TownServices.blessScale(p) == 1.0, "20 分を過ぎても加護がある");
        T.check(TownServices.bless(p) == TownServices.Result.COOLDOWN, "1 時間たつ前に祈れた");
        p.setData(ModAttachments.SPIRIT_BLESS, now - TownServices.BLESS_COOLDOWN);
        T.check(TownServices.bless(p) == TownServices.Result.OK, "1 時間たっても祈れない");
        helper.succeed();
    }

    /** 再鑑定: 補正値の種類とマイナスかはそのまま、値だけ変わる。何度でもできて、料金は 1 回ごとに 3 倍。未鑑定は断る。 */
    @GameTest(template = "empty")
    public static void hanamiyaReidentifiesOnce(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "town_reid");
        Progression.assignClass(p, "knight");
        p.getInventory().clearContent();
        RandomSource rnd = helper.getLevel().getRandom();
        ItemStack sword = gear(rnd);
        GearData before = Gear.data(sword);
        p.setItemInHand(InteractionHand.MAIN_HAND, sword);
        long fee = TownServices.reidentifyFee(sword);
        T.check(fee > 0, "お代が 0");
        Money.set(p, fee - 1);
        T.check(TownServices.reidentify(p, true, rnd) == TownServices.Result.POOR, "お代が足りないのに映し直した");
        Money.set(p, fee);
        T.check(TownServices.reidentify(p, false, rnd) == TownServices.Result.CONFIRM && Gear.data(sword).equals(before), "確かめで変わった");
        T.check(TownServices.reidentify(p, true, rnd) == TownServices.Result.OK, "映し直せない");
        GearData after = Gear.data(p.getMainHandItem());
        T.check(after.affixes().size() == before.affixes().size() && Money.get(p) == 0, "行の数かお代");
        boolean changed = false;
        for (int i = 0; i < after.affixes().size(); i++) {
            GearData.Affix a = before.affixes().get(i), b = after.affixes().get(i);
            T.check(a.type() == b.type() && a.negative() == b.negative(), "種類かマイナスが変わった");
            changed |= a.roll() != b.roll();
        }
        T.check(changed, "値が変わらない");
        T.check(after.level() == before.level() && after.rarity() == before.rarity() && after.rolls().equals(before.rolls()), "補正値の外が変わった");
        T.check(p.getMainHandItem().get(ModDataComponents.REIDENTIFIED.get()) == 1, "回数の印が無い");
        long second = TownServices.reidentifyFee(p.getMainHandItem());
        T.check(Math.abs(second - fee * com.mmmo.economy.TownServices.REIDENTIFY_GROWTH) <= 5, "2 回目の料金が " + com.mmmo.economy.TownServices.REIDENTIFY_GROWTH + " 倍でない: " + fee + " → " + second);
        Money.set(p, second);
        T.check(TownServices.reidentify(p, true, rnd) == TownServices.Result.OK && Money.get(p) == 0, "2 回目を映し直せない");
        T.check(p.getMainHandItem().get(ModDataComponents.REIDENTIFIED.get()) == 2 && Math.abs(TownServices.reidentifyFee(p.getMainHandItem()) - fee * TownServices.REIDENTIFY_GROWTH * TownServices.REIDENTIFY_GROWTH) <= 25, "3 回目の料金が 2 乗倍でない");
        p.setItemInHand(InteractionHand.MAIN_HAND, Gear.markUnidentified(gear(rnd)));
        T.check(TownServices.reidentify(p, true, rnd) == TownServices.Result.UNIDENTIFIED, "未鑑定を映し直した");
        helper.succeed();
    }

    /** 魔物の図録(マイセラとワディア): その地域の狩場・ダンジョン・祭壇の魔物が全部あり、素材の確率が戦利品の表と同じ。場所の表も全部ある。 */
    @GameTest(template = "empty")
    public static void bestiaryListsRegion(GameTestHelper helper) {
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        for (String region : List.of("elda", "calm")) {
            com.mmmo.world.Continent.Region r = com.mmmo.world.Bestiary.region(region);
            List<com.mmmo.world.BestiaryPayload.Entry> book = com.mmmo.world.Bestiary.build(server, r);
            java.util.Set<String> names = new java.util.HashSet<>();
            for (var e : book) names.add(((net.minecraft.network.chat.contents.TranslatableContents) e.name().getContents()).getKey());
            java.util.Set<String> want = new java.util.HashSet<>();
            for (com.mmmo.world.WorldLayout.Zone z : com.mmmo.world.WorldLayout.ZONES) {
                if (com.mmmo.world.Continent.regionAt(z.x(), z.z()) != r) continue;
                for (var e : com.mmmo.world.Spawner.LOADER.get(Mmmo.id(z.id())).entries()) want.add("entity.mmmo." + e.mob().getPath());
            }
            for (com.mmmo.world.EldaAltars.Altar a : com.mmmo.world.EldaAltars.EVERY)
                if (com.mmmo.world.Continent.regionAt(a.x(), a.z()) == r) want.add("entity.mmmo." + a.boss());
            for (var t : com.mmmo.loot.DropTable.LOADER.all().entrySet())
                if (com.mmmo.world.Continent.regionAt(t.getValue().x(), t.getValue().z()) == r) want.add(com.mmmo.world.Bestiary.placeKey(t.getKey().getPath()));
            for (String w : want) T.check(names.contains(w), region + " の図録に " + w + " が無い");
            T.check(names.contains(region.equals("elda") ? "entity.mmmo.beetle_queen" : "entity.mmmo.gold_lion"), region + " のダンジョンの主が無い");
            for (var e : book) {
                String key = ((net.minecraft.network.chat.contents.TranslatableContents) e.name().getContents()).getKey();
                T.check(key.startsWith("entity.mmmo.") || e.tab() == com.mmmo.world.Bestiary.PLACES, key + " の頁");
                T.check(!e.lines().isEmpty(), key + " の中身が無い");
                for (net.minecraft.network.chat.Component line : e.lines())
                    if (line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc) T.check(!tc.getKey().isEmpty(), key + " の行の鍵が空");
            }
        }
        // 素材の確率は戦利品の表のとおり(角鹿: 鹿の角 50%。古樹の種は捧げ物の廃止で無くなった 2026-11-28)
        List<net.minecraft.network.chat.Component> deer = com.mmmo.world.Bestiary.materials(server, "horned_deer");
        T.check(deer.size() == 2 && "50".equals(((net.minecraft.network.chat.contents.TranslatableContents) deer.get(0).getContents()).getArgs()[2]), "角鹿の素材の確率");
        helper.succeed();
    }

    /** エルダの村の限定のレシピ 4 つ: 依頼を終えるまで作れず、終えると作れる。 */
    @GameTest(template = "empty")
    public static void eldaVillageRecipesUnlockByQuest(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "elda_recipe");
        Progression.assignClass(p, "knight");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        String[][] rows = {{"cooking_canopia_glaze", "recipe_canopia"}, {"cooking_noll_stew", "recipe_noll"}, {"cooking_ashibe_smoked", "recipe_ashibe"},
                {"cooking_sumika_skewer", "recipe_sumika"}};
        java.util.Set<CardStat> buffs = new java.util.HashSet<>();
        for (String[] r : rows) {
            RecipeDef def = Crafting.RECIPES.get(Mmmo.id(r[0]));
            T.check(def != null && def.unlock().isPresent() && def.unlock().get().equals(r[1]) && def.buff().isPresent(), r[0] + " の定義");
            T.check(QuestDefs.of(r[1]) != null, r[1] + " の依頼が無い");
            buffs.add(def.buff().get());
            T.check(!Crafting.known(p, def), r[0] + " を依頼の前に作れる");
        }
        T.check(buffs.size() == 4, "効き目が重なっている: " + buffs);
        p.setData(ModAttachments.QUESTS, QuestRunner.log(p).with("recipe_noll", new QuestLog.Entry(QuestLog.DONE, List.of())));
        T.check(Crafting.known(p, Crafting.RECIPES.get(Mmmo.id("cooking_noll_stew"))) && !Crafting.known(p, Crafting.RECIPES.get(Mmmo.id("cooking_sumika_skewer"))), "終えた依頼のレシピだけ作れる");
        T.check(Crafting.state(p, CraftLine.COOKING).recipes().stream().anyMatch(x -> x.id().equals("mmmo:cooking_noll_stew")), "終えた後に一覧に出ない");
        helper.succeed();
    }
}
