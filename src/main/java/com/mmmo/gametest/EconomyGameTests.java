package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.economy.Respec;
import com.mmmo.economy.ShopActionPayload;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.economy.Storage;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.npc.Dialogues;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 経済: 通貨の式、所持金、店(買う・売る・修理)、耐久、倉庫、振り直し。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class EconomyGameTests {

    /** 値段と報酬は「1レベル分の稼ぎ」の倍率。一式の値段の割合は合計 1。修理は死亡 1 回(全部位 -10)で一式の 5%。 */
    @GameTest(template = "empty")
    public static void economyFormulas(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        BaselineData.Economy e = d.economy();
        // 1 レベルに要る雑魚の数 12 + 2×レベル(2026-12-01 に 3 → 2。1 レベル分の稼ぎも同じ割合で減る)
        T.near(Baseline.levelIncome(d, 1), 70, 1e-9, "Lv1 の 1レベル分の稼ぎ");
        T.near(Baseline.levelIncome(d, 4), 160, 1e-9, "Lv4 の 1レベル分の稼ぎ");
        T.near(Baseline.levelIncome(d, 10), 448, 1e-9, "Lv10 の 1レベル分の稼ぎ");
        double shares = 0;
        for (GearSlot slot : GearSlot.values()) shares += e.share(slot) * slot.count();
        T.near(shares, 1.0, 1e-9, "値段の割合の合計");
        for (int lv = 1; lv <= d.levelCap(); lv++) {
            long set = 0, repair = 0;
            for (GearSlot slot : GearSlot.values()) {
                set += Baseline.gearPrice(d, slot, lv) * slot.count();
                repair += Baseline.repairCost(d, slot, lv, e.durabilityLoss()) * slot.count();
                T.check(Baseline.gearSellPrice(d, slot, lv, GearRarity.NORMAL) < Baseline.gearPrice(d, slot, lv), "Lv" + lv + " 売値が買値以上");
                T.check(Baseline.gearSellPrice(d, slot, lv, GearRarity.LEGEND) >= Baseline.gearSellPrice(d, slot, lv, GearRarity.NORMAL), "Lv" + lv + " レア度で売値が下がる");
            }
            T.between(set / (Baseline.levelIncome(d, lv) * e.setPrice()), 0.9, 1.1, "Lv" + lv + " 一式の値段");
            T.between(repair / (double) set, 0.03, 0.12, "Lv" + lv + " 死亡 1 回の修理費の割合");
            if (lv > 1) T.check(Baseline.levelIncome(d, lv) > Baseline.levelIncome(d, lv - 1), "Lv" + lv + " で稼ぎが伸びていない");
        }
        T.check(Baseline.repairCost(d, GearSlot.CHEST, 5, 0) == 0, "減っていない装備の修理費");
        T.check(Baseline.respecCost(d, 10, 0) == 0 && Baseline.respecCost(d, 10, 1) == Math.round(448 * e.respec()), "振り直しの費用");
        T.check(Baseline.questVel(d, 1, 0.8) == 56, "依頼の報酬のヴェル");
        helper.succeed();
    }

    /** 全体地図の情報: 地域の推奨レベル、狩場の敵のレベル(出現表から)、役目のある NPC の場所。通信の往復で変わらない。 */
    @GameTest(template = "empty")
    public static void mapInfoListsRegionsZonesAndFacilities(GameTestHelper helper) {
        com.mmmo.world.MapInfoPayload info = com.mmmo.world.MapInfo.build();
        T.check(info.regions().contains(new com.mmmo.world.MapInfoPayload.Region("riefe_plains", 1, 10)), "地域: " + info.regions());
        int zones = 0;
        java.util.Set<String> roles = new java.util.HashSet<>();
        for (com.mmmo.world.MapInfoPayload.Poi poi : info.pois()) {
            if (com.mmmo.world.MapInfoPayload.ZONE.equals(poi.kind())) {
                zones++;
                // 狩場のレベルは、その地域の推奨レベルの幅の中(リーフェ 1〜10、エルダ 10〜20)
                com.mmmo.world.RegionDef reg = com.mmmo.world.Regions.of(com.mmmo.world.Continent.regionAt(poi.x(), poi.z()).id);
                T.check(poi.levelMin() >= reg.levelMin() && poi.levelMax() >= poi.levelMin() && poi.levelMax() <= reg.levelMax(), "狩場 " + poi.id() + " のレベル: " + poi.levelMin() + "〜" + poi.levelMax());
            } else {
                if (poi.kind().startsWith(com.mmmo.world.MapInfo.CRAFT)) {
                    T.check(java.util.Arrays.stream(com.mmmo.craft.CraftLine.values()).anyMatch(l -> l.getSerializedName().equals(poi.id())) && poi.kind().equals(com.mmmo.world.MapInfo.CRAFT + poi.id()), "生産台の印: " + poi);
                    roles.add("craft");
                    continue;
                }
                T.check(com.mmmo.npc.NpcDef.ROLES.contains(poi.kind()) && NpcDefs.LOADER.get(Mmmo.id(poi.id())) != null, "施設の印: " + poi);
                roles.add(poi.kind());
            }
        }
        T.check(zones == com.mmmo.world.WorldLayout.ZONES.size(), "狩場の数: " + zones);
        T.check(roles.containsAll(java.util.Set.of("guild", "merchant", "smith", "bank", "quest", "craft")), "施設の種類: " + roles);
        var mira = NpcDefs.LOADER.get(Mmmo.id("mira"));
        T.check(info.pois().contains(new com.mmmo.world.MapInfoPayload.Poi("merchant", "mira", mira.x(), mira.z(), 0, 0)), "ミラの店の印が無い");
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.mmmo.world.MapInfoPayload.CODEC.encode(buf, info);
        T.check(com.mmmo.world.MapInfoPayload.CODEC.decode(buf).equals(info), "通信の往復で変わった");
        helper.succeed();
    }

    /** 店と NPC の定義: 売り物は全部、値段の付く登録済みの品。雑貨はスキルブックとカードパック、鍛冶屋は買い取り・鑑定・修理・強化(Wynncraft の店)。商人・鍛冶屋・銀行員が居て、会話から店が開く。 */
    @GameTest(template = "empty")
    public static void shopsAndNpcsLoad(GameTestHelper helper) {
        ShopDef general = Shops.LOADER.get(Mmmo.id("general")), smith = Shops.LOADER.get(Mmmo.id("smith"));
        T.check(general != null && smith != null, "店の定義が無い");
        T.check(general.items().size() == 5 && !general.sell() && !general.repair(), "ミラの雑貨: " + general.items().size());   // 5 = 安息の歌の本を足した(2026-11-17)
        T.check(smith.items().isEmpty() && smith.repair() && smith.enhance() && smith.sell() && smith.identify() && !general.enhance(), "鍛冶場は買い取り・鑑定・修理・ジェム(売り物は無い。強化と強化石は無くした: 2026-11-21)");
        for (var en : Shops.LOADER.all().entrySet()) {
            for (ShopDef.Entry e : en.getValue().items())
                T.check(BuiltInRegistries.ITEM.containsKey(e.item()) && Shops.price(Baseline.data(), e) > 0, en.getKey() + " の売り物 " + e.item() + " " + e.target() + " に値段が付かない");
        }
        for (String npc : new String[] {"mira", "dolg", "selma"}) {
            T.check(NpcDefs.LOADER.get(Mmmo.id(npc)) != null, "NPC " + npc + " が無い");
            T.check(Dialogues.of(npc) != null, "会話 " + npc + " が無い");
        }
        helper.succeed();
    }

    /** 所持金と店: 足りないと買えない。買うと減り、ノーマル・個体差なしの装備が入る。売ると増える(手の物は売れない)。離れると受け付けない。 */
    @GameTest(template = "empty")
    public static void walletAndShop(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = T.fakePlayer(helper, "shopper");
        p.getInventory().clearContent();
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        Money.set(p, 0);
        T.check(!Money.spend(p, 1) && Money.get(p) == 0, "無いお金を払えた");
        Money.add(p, 50);
        Money.add(p, -9);
        T.check(Money.spend(p, 20) && Money.get(p) == 30, "所持金: " + Money.get(p));

        T.check(!Shops.open(p, "no_such") && Shops.open(p, "town_armor"), "店が開かない");
        ShopDef general = Shops.LOADER.get(Mmmo.id("town_armor"));
        int index = -1;
        for (int k = 0; k < general.items().size(); k++) {
            if (general.items().get(k).item().equals(Mmmo.id("armor")) && general.items().get(k).level() == 4) index = k;
        }
        T.check(index >= 0, "Lv4 の鎧が売り物に無い");
        long price = Baseline.gearPrice(d, GearSlot.CHEST, 4);
        Money.set(p, price - 1);
        Shops.act(p, ShopActionPayload.BUY, index);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 0 && Money.get(p) == price - 1, "足りないのに買えた");
        Money.set(p, price + 7);
        Shops.act(p, ShopActionPayload.BUY, index);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 1 && Money.get(p) == 7, "買えない: 所持金 " + Money.get(p));
        int slot = p.getInventory().findSlotMatchingItem(new ItemStack(ModItems.ARMOR.get()));
        if (slot < 0) for (int k = 0; k < p.getInventory().items.size(); k++) if (p.getInventory().items.get(k).is(ModItems.ARMOR.get())) slot = k;
        GearData bought = Gear.data(p.getInventory().items.get(slot));
        T.check(bought.level() == 4 && bought.rarity() == GearRarity.NORMAL && bought.affixes().isEmpty(), "買った品: " + bought);
        // 買い取りは鍛冶屋だけ(Wynncraft の Blacksmith)
        Shops.act(p, ShopActionPayload.SELL, slot);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 1, "防具屋で売れた");
        Shops.open(p, "smith");
        // 手の物は売れない
        p.getInventory().selected = slot;
        Shops.act(p, ShopActionPayload.SELL, slot);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 1, "手の物を売れた");
        p.getInventory().selected = slot == 0 ? 1 : 0;
        Shops.act(p, ShopActionPayload.SELL, slot);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 0 && Money.get(p) == 7 + Baseline.gearSellPrice(d, GearSlot.CHEST, 4, GearRarity.NORMAL), "売れない: 所持金 " + Money.get(p));
        // 離れると受け付けない
        Shops.open(p, "town_armor");
        Money.set(p, price * 2);
        p.moveTo(p.getX() + Shops.RANGE + 2, p.getY(), p.getZ());
        Shops.act(p, ShopActionPayload.BUY, index);
        T.check(p.getInventory().countItem(ModItems.ARMOR.get()) == 0 && Money.get(p) == price * 2, "離れても買えた");
        helper.succeed();
    }

    /** 耐久と修理: 町へ帰還すると着けている装備が 10 減る。0 で性能が半分(壊れない)。鍛冶場で全部直すと費用が引かれ、耐久が戻る。 */
    @GameTest(template = "empty")
    public static void durabilityAndRepair(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = T.fakePlayer(helper, "durable");
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.WARRIOR);  // 体力の倍率が 1.0 のクラスで確かめる(騎士は 1.15。P2b)
        Progression.setLevel(p, 10);
        p.getInventory().clearContent();
        ItemStack chest = GearGen.plain(ModItems.ARMOR.get(), 10);
        chest.set(com.mmmo.core.registry.ModDataComponents.CRAFTED.get(), true);   // 耐久は作った装備だけ(依頼者の決定 2026-11-16)
        p.setItemSlot(EquipmentSlot.CHEST, chest);
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        Progression.applyStats(p, false);
        double full = Gear.hp(d, chest);
        T.near(p.getMaxHealth(), d.growth().bodyHp() + full, 1e-3, "鎧だけの最大体力");
        T.check(Progression.wearEquipped(p) == 1 && Gear.data(chest).durability() == GearData.MAX_DURABILITY - d.economy().durabilityLoss(), "帰還で耐久が減らない: " + Gear.data(chest));
        Progression.applyStats(p, false);
        T.near(p.getMaxHealth(), d.growth().bodyHp() + full, 1e-3, "耐久が残っていれば性能はそのまま");
        for (int k = 0; k < 20; k++) Progression.wearEquipped(p);
        T.check(Gear.data(chest).durability() == 0 && !chest.isEmpty(), "耐久は 0 で止まり、壊れない: " + Gear.data(chest));
        T.check(Progression.wearEquipped(p) == 0, "耐久 0 からさらに減った");
        Progression.applyStats(p, false);
        T.near(p.getMaxHealth(), d.growth().bodyHp() + full * d.economy().brokenFactor(), 1e-3, "耐久 0 で性能が半分");

        long cost = Baseline.repairCost(d, GearSlot.CHEST, 10, GearData.MAX_DURABILITY);
        T.check(Shops.repairCost(p) == cost && cost > 0, "修理費: " + Shops.repairCost(p) + " (期待 " + cost + ")");
        p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        T.check(Shops.open(p, "smith"), "鍛冶場が開かない");
        Money.set(p, cost - 1);
        Shops.act(p, ShopActionPayload.REPAIR, 0);
        T.check(Gear.data(chest).durability() == 0, "足りないのに直った");
        Money.set(p, cost + 3);
        Shops.act(p, ShopActionPayload.REPAIR, 0);
        T.check(Gear.data(chest).durability() == GearData.MAX_DURABILITY && Money.get(p) == 3, "直らない: " + Gear.data(chest) + " 所持金 " + Money.get(p));
        T.near(p.getMaxHealth(), d.growth().bodyHp() + full, 1e-3, "直すと性能が戻る");
        // 買い取りの店では修理できず、鍛冶場では売れない
        Gear.wear(chest, 10);
        Shops.open(p, "general");
        Shops.act(p, ShopActionPayload.REPAIR, 0);
        T.check(Gear.data(chest).durability() == GearData.MAX_DURABILITY - 10, "修理をしない店で直った");
        helper.succeed();
    }

    /** 倉庫: 54 枠。保存して読むと、同じ枠に同じ品(装備の個体の記録も)。 */
    @GameTest(template = "empty")
    public static void storageKeepsItems(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "banker");
        Storage storage = p.getData(ModAttachments.STORAGE);
        T.check(storage.getContainerSize() == Storage.SIZE && Storage.SIZE == 54, "倉庫の枠の数");
        storage.clearContent();
        var provider = helper.getLevel().registryAccess();
        T.check(Storage.SERIALIZER.write(storage, provider) == null, "空の倉庫は保存しない");
        ItemStack gear = GearGen.create(Baseline.data(), ModItems.RING.get(), 7, GearRarity.EPIC, helper.getLevel().getRandom());
        storage.setItem(0, new ItemStack(ModItems.WOLF_FANG.get(), 5));
        storage.setItem(53, gear.copy());
        ListTag saved = Storage.SERIALIZER.write(storage, provider);
        Storage loaded = Storage.SERIALIZER.read(p, saved, provider);
        T.check(loaded.getItem(0).is(ModItems.WOLF_FANG.get()) && loaded.getItem(0).getCount() == 5, "枠 0: " + loaded.getItem(0));
        T.check(ItemStack.isSameItemSameComponents(loaded.getItem(53), gear) && Gear.data(loaded.getItem(53)).equals(gear.get(ModDataComponents.GEAR)), "枠 53: " + loaded.getItem(53));
        T.check(loaded.getItem(1).isEmpty(), "空の枠に品がある");
        storage.clearContent();
        helper.succeed();
    }

    /** 振り直し: 初回は無料、2 回目から費用。振り分けていない時と足りない時はできない。 */
    @GameTest(template = "empty")
    public static void respecCostsAfterFirst(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        ServerPlayer p = T.fakePlayer(helper, "respec");
        Progression.set(p, PlayerRpg.NEW);
        Progression.setLevel(p, 10);
        Money.set(p, 0);
        T.check(!Respec.run(p), "振り分けていないのに振り直せた");
        Progression.allocate(p, Stat.STRENGTH, 18);
        T.check(Respec.cost(p) == 0 && Respec.run(p), "初回が無料でない");
        T.check(Progression.get(p).spent() == 0 && Progression.get(p).respecs() == 1 && Progression.unspent(d, Progression.get(p)) == 18, "振り直しの後: " + Progression.get(p));
        Progression.allocate(p, Stat.AGILITY, 5);
        long cost = Baseline.respecCost(d, 10, 1);
        T.check(Respec.cost(p) == cost && cost > 0 && !Respec.run(p) && Progression.get(p).spent() == 5, "足りないのに振り直せた");
        Money.set(p, cost + 1);
        T.check(Respec.run(p) && Money.get(p) == 1 && Progression.get(p).respecs() == 2 && Progression.get(p).spent() == 0, "2 回目: 所持金 " + Money.get(p) + " " + Progression.get(p));
        helper.succeed();
    }

    /** 最初の依頼(ギルド登録)と 2 件目(草原の異変)を受けている間も、リナの会話で振り直せる。 */
    @GameTest(template = "empty")
    public static void rinaRespecsDuringFirstQuest(GameTestHelper helper) {
        com.mmmo.npc.Dialogue d = com.mmmo.npc.Dialogues.of("rina");
        T.check(d != null, "リナの会話が無い");
        for (String q : List.of("guild_register", "slime_trouble")) {
            String node = d.entries().stream().filter(e -> e.when().contains("quest_active:" + q)).findFirst().orElseThrow().node();
            T.check(d.nodes().get(node).choices().stream().anyMatch(c -> c.actions().contains("respec")), q + " の間の節 " + node + " に振り直しが無い");
        }
        helper.succeed();
    }
}
