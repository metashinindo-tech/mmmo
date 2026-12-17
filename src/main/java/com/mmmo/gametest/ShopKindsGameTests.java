package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewItem;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.npc.Dialogues;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.Travel;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.TravelScrollItem;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Wynncraft の店(依頼者の指示 2026-11-13): 品の種類ごとの店、町ごとのレベル、薬と転移の巻物、未鑑定の装備と鑑定。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShopKindsGameTests {

    /** 町ごとに武器屋・防具屋・薬屋・巻物屋があり(装飾品屋は無い。依頼者の指示 2026-11-16)、品の種類が分かれ、その町のレベルの品だけを売る。商人の会話から全部の店が開ける。 */
    @GameTest(template = "empty")
    public static void marketsSellByKind(GameTestHelper helper) {
        String[] towns = {"town", "silvara", "torva", "hanamiya", "mycela", "noll", "ashibe", "sumika", "canopia", "shizuku"};
        for (String t : towns) {
            ShopDef w = Shops.LOADER.get(Mmmo.id(t + "_weapon")), a = Shops.LOADER.get(Mmmo.id(t + "_armor"));
            ShopDef po = Shops.LOADER.get(Mmmo.id(t + "_potion")), sc = Shops.LOADER.get(Mmmo.id(t + "_scroll"));
            T.check(w != null && a != null && po != null && sc != null, t + " の店が揃っていない");
            T.check(Shops.LOADER.get(Mmmo.id(t + "_accessory")) == null, t + " に装飾品屋が残っている");
            for (ShopDef s : List.of(w, a, po, sc)) T.check(!s.sell() && !s.identify() && !s.repair(), t + " の店が買い取り・鑑定・修理をする");
            for (ShopDef.Entry e : w.items()) T.check(Gear.slotOf(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(e.item()))) == com.mmmo.core.balance.GearSlot.WEAPON, t + " の武器屋に " + e.item());
            T.check(a.items().size() == 4 * w.items().size() / 5, t + " の防具屋の数");
            for (ShopDef.Entry e : po.items()) T.check(e.isBrew(), t + " の薬屋に " + e.item());
            // 巻物屋: 転移の巻物 1 つ + その街のパッシブの書(2026-11-16)
            List<ShopDef.Entry> scrolls = sc.items().stream().filter(e -> !com.mmmo.core.registry.ModItems.PASSIVE_BOOK.getId().equals(e.item())).toList();
            T.check(scrolls.size() == 1 && scrolls.get(0).isScroll() && scrolls.size() < sc.items().size(), t + " の巻物屋の品: " + sc.items());
        }
        // 町ごとにレベルが違う(リーフェ 1〜10、シズク 18〜20)
        T.check(Shops.LOADER.get(Mmmo.id("town_weapon")).items().stream().allMatch(e -> e.level() <= 10), "リーフェの武器屋のレベル");
        T.check(Shops.LOADER.get(Mmmo.id("shizuku_weapon")).items().stream().allMatch(e -> e.level() >= 18), "シズクの武器屋のレベル");
        // 町と村の商人の会話から、品の種類ごとの店と雑貨が開ける
        // 最初の町は施設ごとに人が立つ(2026-11-14): ミラ = 雑貨(巻物とパッシブの書も。2026-11-17)・薬、グレタ = 防具、ハーラン = 武器、エルドウィン = 鑑定
        T.check(Dialogues.of("mira").nodes().get("idle").choices().size() == 3, "mira の店の選択肢");
        T.check(Dialogues.of("greta").nodes().get("idle").choices().size() == 2, "greta の店の選択肢");
        T.check(Shops.LOADER.get(Mmmo.id("town_identify")) != null && Shops.LOADER.get(Mmmo.id("town_identify")).identify(), "リーフェの鑑定所");
        for (String npc : new String[] {"nadia", "mizuho", "lila", "timo", "pip", "yoshi", "suzu", "tove"}) {
            var d = Dialogues.of(npc);
            T.check(d != null && d.nodes().get("idle").choices().size() == 5, npc + " の店の選択肢");   // 巻物屋は雑貨へ(2026-11-17)
        }
        helper.succeed();
    }

    /** 薬屋の薬は、その段のレベルで品質が最低(作った薬より弱い)。転移の巻物は行き先へ飛んで 1 枚減る(本作の世界の外では使えない)。 */
    @GameTest(template = "empty")
    public static void potionsAndScrolls(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = T.fakePlayer(helper, "scroll_buyer");
        p.getInventory().clearContent();
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        T.check(Shops.open(p, "torva_potion"), "薬屋が開かない");
        ShopDef po = Shops.LOADER.get(Mmmo.id("torva_potion"));
        int heal = -1;
        // 薬にレベルは無い(2026-11-27): 同じ薬は店に 1 つだけ(一番低いレベルの値段)
        for (int k = 0; k < po.items().size(); k++) if (po.items().get(k).item().equals(Mmmo.id("heal_tonic"))) {
            T.check(heal < 0, "回復薬が 2 つ並ぶ");
            heal = k;
        }
        T.check(heal >= 0, "回復薬が無い");
        long price = Baseline.potionPrice(d, po.items().get(heal).level());
        Money.set(p, price);
        Shops.act(p, ShopActionPayload.BUY, heal);
        int slot = -1;
        for (int k = 0; k < p.getInventory().items.size(); k++) if (p.getInventory().items.get(k).is(ModItems.HEAL_TONIC.get())) slot = k;
        T.check(slot >= 0 && Money.get(p) == 0, "回復薬を買えない");
        var brew = BrewItem.data(p.getInventory().items.get(slot));
        T.check(brew.level() == com.mmmo.craft.BrewData.NO_LEVEL && brew.quality() == 0F && brew.power() > 0 && brew.power() < com.mmmo.craft.CraftPlan.POTION_POWER, "店の回復薬: " + brew);
        // 買える薬(品質 0)にレベルは無く、レベル違いでも重なる。作った薬(品質あり)はレベルを持つ(2026-11-27)
        T.check(new com.mmmo.craft.BrewData(3, 0.3F, java.util.List.of(), 0, 0F).equals(new com.mmmo.craft.BrewData(40, 0.3F, java.util.List.of(), 0, 0F)), "レベルの違う買った薬が重ならない");
        T.check(new com.mmmo.craft.BrewData(12, 0.3F, java.util.List.of(), 0, 0.75F).level() == 12, "作った薬のレベルが消えた");
        // 巻物
        T.check(Shops.open(p, "torva_scroll"), "巻物屋が開かない");
        ShopDef sc = Shops.LOADER.get(Mmmo.id("torva_scroll"));
        Money.set(p, Baseline.scrollPrice(d, sc.items().get(0).level()));
        Shops.act(p, ShopActionPayload.BUY, 0);
        ItemStack scroll = ItemStack.EMPTY;
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.TRAVEL_SCROLL.get())) scroll = s;
        T.check(!scroll.isEmpty() && Money.get(p) == 0, "巻物を買えない");
        // 一番近い都市へ飛ぶ(トルヴァの近くならシルヴァラ、最初の町の近くならミルフェン。訪れたかは問わない: 依頼者の指示 2026-11-14)
        T.check(TravelScrollItem.nearestCity(-1062, -1582).id().equals("silvara") && TravelScrollItem.nearestCity(0, 420).id().equals("milfen"), "一番近い都市の選び方");
        p.setPos(-1062, 80, -1582);
        T.check(TravelScrollItem.read(p, false) == TravelScrollItem.Result.NOT_WORLD, "本作の世界の外で使えた");
        TravelPoints.Point to = TravelPoints.plaza("silvara");
        T.check(TravelScrollItem.read(p, true) == TravelScrollItem.Result.OK, "巻物が使えない");
        T.check(Math.abs(p.getX() - (to.x() + 0.5)) < 1e-6 && Math.abs(p.getZ() - (to.z() + 1.5)) < 1e-6, "一番近い都市に着かない: " + p.position());
        helper.succeed();
    }

    /**
     * 未鑑定: 敵の落とし物のアンコモン以上は未鑑定で、着けても効かず、強化もできない。ノーマルは鑑定済み。
     * 鑑定士(と鍛冶屋)で費用を払うと鑑定でき、効くようになる。費用 = 売値 × 基準表 economy.identify。鍛冶屋は未鑑定のままでも買い取る。
     */
    @GameTest(template = "empty")
    public static void unidentifiedDropsAndIdentify(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(5);
        int unid = 0, normal = 0;
        for (int k = 0; k < 400; k++) {
            ItemStack s = GearGen.drop(d, MobRole.MINION, 12, "knight", 1000.0, rnd);
            if (s.isEmpty()) continue;
            boolean isNormal = Gear.data(s).rarity() == GearRarity.NORMAL;
            T.check(Gear.unidentified(s) != isNormal, "未鑑定の付き方: " + Gear.data(s).rarity() + " " + Gear.unidentified(s));
            if (isNormal) normal++;
            else unid++;
        }
        T.check(unid > 0 && normal > 0, "落とし物の種類: 未鑑定 " + unid + " ノーマル " + normal);
        T.check(Gear.unidentified(com.mmmo.world.Explore.loot(d, 12, "knight", rnd).get(0)), "洞窟の宝の装備が鑑定済み");

        ServerPlayer p = T.fakePlayer(helper, "appraiser");
        p.getInventory().clearContent();
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 12);
        p.getInventory().clearContent();
        ItemStack helm = Gear.markUnidentified(GearGen.create(d, ModItems.HELM.get(), 12, GearRarity.RARE, rnd));
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        Progression.applyStats(p, false);
        double bare = p.getMaxHealth();
        p.setItemSlot(EquipmentSlot.HEAD, helm);
        Progression.applyStats(p, false);
        T.near(p.getMaxHealth(), bare, 1e-6, "未鑑定の兜が効いた");
        T.check(!com.mmmo.loot.Enhance.can(helm), "未鑑定の装備を強化できる");
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.getInventory().items.set(3, helm);
        p.getInventory().selected = 0;
        long cost = Gear.identifyCost(d, helm);
        T.check(cost > 0 && cost == Math.max(1L, Math.round(Baseline.gearSellPrice(d, com.mmmo.core.balance.GearSlot.HEAD, 12, GearRarity.RARE) * d.economy().identify())), "鑑定の費用: " + cost);
        // 防具屋では鑑定できない
        Shops.open(p, "town_armor");
        Money.set(p, cost);
        Shops.act(p, ShopActionPayload.IDENTIFY, 3);
        T.check(Gear.unidentified(p.getInventory().items.get(3)), "防具屋で鑑定できた");
        T.check(Shops.open(p, "silvara_identify"), "鑑定所が開かない");
        Money.set(p, cost - 1);
        Shops.act(p, ShopActionPayload.IDENTIFY, 3);
        T.check(Gear.unidentified(p.getInventory().items.get(3)), "足りないのに鑑定できた");
        Money.set(p, cost);
        Shops.act(p, ShopActionPayload.IDENTIFY, 3);
        ItemStack done = p.getInventory().items.get(3);
        T.check(!Gear.unidentified(done) && Money.get(p) == 0 && Gear.data(done).rarity() == GearRarity.RARE, "鑑定できない");
        p.setItemSlot(EquipmentSlot.HEAD, done.copy());
        p.getInventory().items.set(3, ItemStack.EMPTY);
        Progression.applyStats(p, false);
        T.check(p.getMaxHealth() > bare, "鑑定した兜が効かない");
        // 鍛冶屋は未鑑定のまま買い取る
        ItemStack ring = Gear.markUnidentified(GearGen.create(d, ModItems.RING.get(), 12, GearRarity.UNCOMMON, rnd));
        p.getInventory().items.set(4, ring);
        long sell = Gear.sellPrice(d, ring);
        Shops.open(p, "smith");
        Shops.act(p, ShopActionPayload.SELL, 4);
        T.check(p.getInventory().items.get(4).isEmpty() && Money.get(p) == sell, "鍛冶屋が未鑑定の品を買い取らない");
        helper.succeed();
    }

    /** 転移の巻物とパッシブの書は町の雑貨で売る(依頼者の指示 2026-11-17)。商人の会話に巻物屋は無く、雑貨は町ごと(地域の雑貨 + 町の巻物屋の品)。 */
    @GameTest(template = "empty")
    public static void scrollsAndPassivesAtGeneral(GameTestHelper helper) {
        com.mmmo.npc.Dialogue petra = Dialogues.LOADER.get(Mmmo.id("petra"));
        T.check(petra != null, "ペトラの会話が無い");
        List<String> acts = petra.nodes().values().stream().flatMap(n -> n.choices().stream()).flatMap(c -> c.actions().stream()).toList();
        T.check(acts.stream().noneMatch(a -> a.endsWith("_scroll")), "商人に巻物屋が残っている: " + acts);
        T.check(acts.contains("shop:general__quarry"), "商人の雑貨が町の雑貨でない: " + acts);
        ShopDef g = Shops.LOADER.get(Mmmo.id("general__quarry")), region = Shops.LOADER.get(Mmmo.id("general"));
        T.check(g != null && region != null, "町の雑貨が無い");
        T.check(g.items().stream().anyMatch(e -> e.item().getPath().equals("travel_scroll")), "町の雑貨に転移の巻物が無い");
        T.check(g.items().stream().anyMatch(e -> e.item().getPath().equals("card_pack")), "町の雑貨にカードパックが無い");
        // スキルブック(アクティブとパッシブ)は町ごとに 2〜3 冊・町ごとに組み合わせが違う・露天商だけの書は無い・蘇生は最初の町だけ(依頼者の指示 2026-11-17)
        java.util.Set<String> peddler = new java.util.HashSet<>();
        for (var pd : com.mmmo.economy.Peddlers.LOADER.all().values()) for (var it : pd.items()) peddler.add(it.goods().skill());
        java.util.Set<java.util.Set<String>> combos = new java.util.HashSet<>();
        int towns = 0;
        for (var e : Shops.LOADER.all().entrySet()) {
            if (!e.getKey().getPath().contains("__")) continue;
            java.util.Set<String> books = new java.util.HashSet<>();
            for (ShopDef.Entry it : e.getValue().items()) {
                String path = it.item().getPath();
                if (!path.equals("skill_book") && !path.equals("passive_book")) continue;
                T.check(!"revive".equals(it.skill()) || e.getKey().getPath().equals("general__town"), "蘇生が最初の町の外で売られている: " + e.getKey());
                if (!"revive".equals(it.skill()) && !com.mmmo.skill.SkillOwners.JOB_ONLY.containsKey(it.skill())) books.add(it.skill());   // 上級職だけの書(グラシエの町の全部。2026-11-25)は数えない
            }
            T.check(books.size() >= 2 && books.size() <= 4, e.getKey() + " の書の数: " + books);   // 書が増えて 4 冊の地域あり(2026-11-18)
            for (String b : books) T.check(!peddler.contains(b) || Shops.LOADER.all().entrySet().stream().anyMatch(x -> !x.getKey().getPath().contains("__") && !x.getKey().getPath().endsWith("_scroll") && x.getValue().items().stream().anyMatch(i -> b.equals(i.skill()))), "露天商だけの書: " + b);
            combos.add(books);
            towns++;
        }
        T.check(towns >= 40 && combos.size() == towns, "町の雑貨の書の組が重なる: " + combos.size() + " / " + towns);
        T.check(com.mmmo.craft.RecipeBooks.shopRecipes("general__quarry").equals(com.mmmo.craft.RecipeBooks.shopRecipes("general")), "町の雑貨のレシピ書が地域の雑貨と違う");
        helper.succeed();
    }

    /** 未鑑定はレア度が分からない(依頼者の指示 2026-11-17): 札・色・鑑定の費用・売値・溶かし直しがレア度で変わらない。演出はレア以上。 */
    @GameTest(template = "empty")
    public static void unidentifiedHidesRarity(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        RandomSource rnd = RandomSource.create(5);
        java.util.Set<Long> costs = new java.util.HashSet<>(), sells = new java.util.HashSet<>();
        for (GearRarity r : new GearRarity[] {GearRarity.UNCOMMON, GearRarity.RARE, GearRarity.EPIC, GearRarity.LEGEND}) {
            ItemStack s = Gear.markUnidentified(GearGen.create(d, ModItems.SWORD.get(), 15, r, rnd));
            T.check(Gear.unidentified(s), "未鑑定にならない " + r);
            T.check(Gear.labelKey(s).equals(Gear.UNKNOWN_KEY) && Gear.color(s) == Gear.UNKNOWN_COLOR, "札か色でレア度が分かる " + r);
            costs.add(Gear.identifyCost(d, s));
            sells.add(Gear.sellPrice(d, s));
        }
        T.check(costs.size() == 1 && sells.size() == 1, "値段でレア度が分かる " + costs + " " + sells);
        T.near(d.economy().identify(), 2.0, 1e-9, "鑑定の倍率");
        T.check(Gear.revealGrade(GearRarity.UNCOMMON) == 0 && Gear.revealGrade(GearRarity.RARE) == 1 && Gear.revealGrade(GearRarity.EPIC) == 2
                && Gear.revealGrade(GearRarity.LEGEND) == 3 && Gear.revealGrade(GearRarity.MYTHIC) == 3, "演出の強さ");
        ServerPlayer p = T.fakePlayer(helper, "unid");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, Gear.markUnidentified(GearGen.create(d, ModItems.SWORD.get(), 15, GearRarity.EPIC, rnd)));
        T.check(com.mmmo.economy.GlacieTownServices.smelt(p, false) == com.mmmo.economy.GlacieTownServices.Result.UNIDENTIFIED, "未鑑定を溶かせる");
        helper.succeed();
    }
}
