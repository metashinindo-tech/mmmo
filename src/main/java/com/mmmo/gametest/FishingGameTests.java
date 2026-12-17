package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.fishing.FishLog;
import com.mmmo.fishing.FishRegionDef;
import com.mmmo.fishing.Fishing;
import com.mmmo.fishing.LordFishItem;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.Continent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 釣り(依頼者の決定 2026-11-17。fishing/Fishing)。Tide が無い時は魚を使う所を飛ばす。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FishingGameTests {

    @GameTest(template = "empty")
    public static void regionsHaveFishAndLords(GameTestHelper helper) {
        Set<String> seen = new HashSet<>();
        int regions = 0;
        for (Continent.Region r : Continent.Region.values()) {
            FishRegionDef d = Fishing.region(Fishing.key(r));
            if (r == Continent.Region.ASHVEL) {
                T.check(d == null, "灰都に釣りがある");
                continue;
            }
            T.check(d != null, "地域の釣りが無い: " + r);
            regions++;
            T.check(d.fish().size() >= 6 && !d.lord().isEmpty(), r + " の魚が少ないか主が無い");
            T.check(d.fish().containsAll(d.rare()), r + " の珍しい魚が地域の魚に無い");
            for (String f : d.all()) {
                T.check(seen.add(f), "魚が 2 つの地域にある: " + f);
                T.check(Fishing.key(r).equals(Fishing.regionOf(f)), "魚の地域が引けない: " + f);
            }
            for (String m : d.materials()) T.check(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(m)), "木箱の素材が無い: " + m);
        }
        T.check(regions == 5, "釣りの地域が 5 つでない");
        // 魚を釣る見返り(2026-12-13): 地域の魚 = 地域のレベル幅の素材(よく釣れる魚のタグ)、主 = 主の料理の素材、珍しい魚 = 補助
        String[] regs = {"riefe", "elda", "calm", "glacie", "nocte"};
        for (int i = 0; i < regs.length; i++) {
            com.mmmo.craft.MaterialDef m = com.mmmo.craft.Crafting.MATERIALS.get(Mmmo.id("fish_" + regs[i])), lord = com.mmmo.craft.Crafting.MATERIALS.get(Mmmo.id("fish_lord_" + regs[i]));
            T.check(m != null && m.group().equals("fish") && m.levelMax() == (i + 1) * 10 && m.item().equals("#mmmo:fish_" + regs[i]), "地域の魚の素材: " + regs[i]);
            FishRegionDef d = Fishing.region(regs[i]);
            T.check(lord != null && lord.item().equals(d.lord()) && lord.levelMax() == m.levelMax(), "主の素材: " + regs[i]);
            for (String r : d.rare()) T.check(com.mmmo.craft.Crafting.MATERIALS.all().values().stream().anyMatch(x -> x.item().equals(r) && x.role() == com.mmmo.craft.MaterialDef.Role.SUPPLEMENT), "珍しい魚の補助が無い: " + r);
            com.mmmo.craft.RecipeDef dish = com.mmmo.craft.Crafting.RECIPES.get(Mmmo.id(regs[i] + "_meal_fish"));
            T.check(dish != null && Mmmo.id("fish_lord_" + regs[i]).equals(dish.material().orElse(null)) && dish.power().orElse(1.0) > 1.0, "主の料理: " + regs[i]);
        }
        T.check(com.mmmo.craft.Crafting.MATERIALS.get(Mmmo.id("fish")).levelMax() == 10, "バニラの魚が 1〜10 でない");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void levelRaisesLuck(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "fishluck");
        Fishing.set(p, FishLog.NEW);
        Fishing.applyLuck(p);
        T.check(FishLog.NEW.level() == 1 && FishLog.levelOf(FishLog.need(1)) == 2, "レベルの式");
        double before = p.getAttributeValue(Attributes.LUCK);
        int need = 0;
        for (int l = 1; l < 10; l++) need += FishLog.need(l);
        Fishing.addExp(p, need);
        T.check(Fishing.get(p).level() == 10, "経験でレベル 10 にならない: " + Fishing.get(p).level());
        T.check(Math.abs(p.getAttributeValue(Attributes.LUCK) - before - 10 * Fishing.LUCK_PER_LEVEL + Fishing.LUCK_PER_LEVEL) < 1e-6, "運が上がらない: " + p.getAttributeValue(Attributes.LUCK));
        T.check(FishLog.levelOf(Integer.MAX_VALUE) == FishLog.MAX_LEVEL, "上限");
        Fishing.set(p, FishLog.NEW);
        Fishing.applyLuck(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crateGivesRegionLoot(GameTestHelper helper) {
        RandomSource rnd = RandomSource.create(17);
        FishRegionDef d = Fishing.region("elda");
        int rare = 0, n = 2000;
        for (int k = 0; k < n; k++) {
            Fishing.CrateLoot loot = Fishing.roll("elda", rnd);
            T.check(loot.vel() > 0, "お金が出ない");
            if (loot.rare()) rare++;
            for (ItemStack s : loot.items()) {
                String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
                boolean ok = d.materials().contains(id) || s.is(ModItems.CARD_PACK.get()) || s.is(ModItems.ENHANCE_STONE.get());
                T.check(ok, "木箱から地域の外の物: " + id);
            }
        }
        T.check(rare > n * 0.02 && rare < n * 0.09, "珍しい品の出る割合: " + rare + " / " + n);
        // 開ける: 1 つ減り、お金と物が入る
        ServerPlayer p = T.fakePlayer(helper, "fishcrate");
        p.getInventory().clearContent();
        ItemStack crate = Fishing.crate("glacie");
        T.check("glacie".equals(Fishing.crateRegion(crate)) && "riefe".equals(Fishing.crateRegion(new ItemStack(ModItems.FISHING_CRATE.get()))), "木箱の地域");
        crate.setCount(2);
        p.getInventory().add(crate);
        long money = com.mmmo.economy.Money.get(p);
        Fishing.open(p, p.getInventory().getItem(0));
        T.check(p.getInventory().getItem(0).getCount() == 1, "木箱が減らない");
        T.check(com.mmmo.economy.Money.get(p) > money, "お金が入らない");
        int exp = Fishing.get(p).exp();
        Fishing.onCatch(p, Fishing.crate("nocte"));
        T.check(Fishing.get(p).exp() == exp + Fishing.CRATE_EXP * 5, "木箱の経験");
        p.getInventory().clearContent();
        Fishing.set(p, FishLog.NEW);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void catchingRecordsFishAndAwardsTrophy(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "fishcatch");
        Fishing.set(p, FishLog.NEW);
        p.setData(ModAttachments.TROPHIES, com.mmmo.trophy.Trophies.Data.NEW);
        if (!ModList.get().isLoaded(Fishing.TIDE)) {
            // Tide が無い: Tide の釣具は店に並ばず、魚の依頼は受けられない
            T.check(com.mmmo.fishing.Tackle.price(com.mmmo.core.balance.Baseline.data(), ResourceLocation.parse("tide:iron_line"), 25) < 0, "Tide が無いのに釣具の値段がある");
            p.setData(ModAttachments.QUESTS, QuestLog.NEW.with("shiosaki_gel", new QuestLog.Entry(QuestLog.DONE, List.of())));
            T.check(!QuestRunner.canAccept(p, "fish_lord_riefe"), "Tide が無いのに主の依頼を受けられる");
            p.setData(ModAttachments.QUESTS, QuestLog.NEW);
            helper.succeed();
            return;
        }
        FishRegionDef d = Fishing.region("riefe");
        ItemStack carp = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("tide:carp")));
        int got = Fishing.onCatch(p, carp);
        T.check(got == Fishing.COMMON_EXP && Fishing.get(p).has("tide:carp"), "魚を釣っても記録されない");
        T.check(Fishing.onCatch(p, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("mmmo:lord_silt_ancient")))) == Fishing.LORD_EXP * 5, "主の経験");
        T.check(Fishing.onCatch(p, new ItemStack(net.minecraft.world.item.Items.COD)) == 0, "地域の外の魚に経験");
        for (String f : d.all()) Fishing.onCatch(p, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(f))));
        T.check(com.mmmo.trophy.Trophies.get(p).has("fish_riefe"), "地域の魚を全部釣っても記念品が無い");
        T.check(!com.mmmo.trophy.Trophies.get(p).has("fish_elda"), "釣っていない地域の記念品");
        // 記録の画面: 全体 + 5 地域
        T.check(Fishing.logEntries(p).size() == 6, "記録の項目の数");
        Fishing.set(p, FishLog.NEW);
        Fishing.applyLuck(p);
        p.setData(ModAttachments.TROPHIES, com.mmmo.trophy.Trophies.Data.NEW);
        helper.succeed();
    }

    /** 漁師カイ: 依頼の話の途中でも釣具の店と釣りの記録を選べる(依頼者の指示 2026-11-17。竿の店は釣具の店へ: 2026-12-13)。 */
    @GameTest(template = "empty")
    public static void kaiAlwaysOffersRodsAndLog(GameTestHelper helper) {
        com.mmmo.npc.Dialogue dlg = com.mmmo.npc.Dialogues.LOADER.get(Mmmo.id("kai"));
        T.check(dlg != null, "カイの会話が無い");
        for (com.mmmo.npc.Dialogue.Entry e : dlg.entries()) {
            List<com.mmmo.npc.Dialogue.Choice> cs = dlg.nodes().get(e.node()).choices();
            T.check(cs.stream().anyMatch(c -> c.actions().contains("shop:fisher_tackle_riefe")), e.node() + " に釣具の店が無い");
            T.check(cs.stream().anyMatch(c -> c.actions().contains("fishlog")), e.node() + " に釣りの記録が無い");
            T.check(cs.stream().anyMatch(c -> c.actions().contains("board:fisher_riefe")), e.node() + " に魚の依頼が無い");
        }
        // 主の納品(依頼者の選択 2026-12-14「漁師の掲示板に主の納品」): 報酬は地域の推奨レベルの上限のボス 1 体のヴェル、貢献点なし
        var bd = com.mmmo.core.balance.Baseline.data();
        long riefe = LordFishItem.rewardVel("lord_moon_eye"), nocte = LordFishItem.rewardVel("lord_silt_ancient");
        T.check(riefe == Math.round(com.mmmo.core.balance.Baseline.mobVel(bd, com.mmmo.core.balance.MobRole.BOSS, 10)) && nocte == Math.round(com.mmmo.core.balance.Baseline.mobVel(bd, com.mmmo.core.balance.MobRole.BOSS, 50)) && nocte > riefe,
                "主の納品の報酬: " + riefe + " / " + nocte);
        var lordReq = new com.mmmo.guild.Guild.Request(0, "deliver", Mmmo.id("lord_moon_eye"), 1, 10, 0, "", "fisher_riefe");
        T.check(lordReq.vel() == riefe && lordReq.points() == 0, "主の納品の報酬と貢献点: " + lordReq.vel() + " / " + lordReq.points());
        ServerPlayer angler = T.fakePlayer(helper, "lordboard");
        T.check(com.mmmo.guild.Guild.board(angler, "fisher_riefe").stream().anyMatch(r -> r.target().equals(Mmmo.id("lord_moon_eye"))), "漁師の掲示板に主の納品が並ばない");
        // 地域の漁師(2026-12-13): 魚の納品の依頼(掲示板 fisher_<地域>。地域の魚だけ)。新しい漁師は建物の中に立ち、転移地点から歩いて行ける
        T.check(com.mmmo.guild.Guild.fishDelivery("deliver", ResourceLocation.parse("minecraft:cod")) && !com.mmmo.guild.Guild.fishDelivery("deliver", Mmmo.id("game_meat"))
                && new com.mmmo.guild.Guild.Request(0, "deliver", Mmmo.id("game_meat"), 3, 5, 1, "", "riefe").points() > 0, "魚でない納品の貢献点");
        String[][] fishers = {{"riefe", "kai", ""}, {"elda", "sora", "ashibe"}, {"calm", "tamuz", "zahra"}, {"glacie", "oddvar", "seelinde"}, {"nocte", "mio", ""}};
        for (String[] f : fishers) {
            com.mmmo.npc.Dialogue fd = com.mmmo.npc.Dialogues.LOADER.get(Mmmo.id(f[1]));
            T.check(fd != null && fd.nodes().get("idle").choices().stream().anyMatch(c -> c.actions().contains("board:fisher_" + f[0])), f[1] + " に魚の依頼が無い");
            // 釣具の店(依頼者の決定 2026-12-13: 釣りの依頼を受けられる人の店)
            T.check(fd.nodes().get("idle").choices().stream().anyMatch(c -> c.actions().contains("shop:fisher_tackle_" + f[0])), f[1] + " に釣具の店が無い");
            com.mmmo.guild.GuildBoardDef b = com.mmmo.guild.Guild.LOADER.get(Mmmo.id("fisher_" + f[0]));
            FishRegionDef d = Fishing.region(f[0]);
            T.check(b != null && b.requests().size() >= 5 && b.requests().stream().allMatch(t -> t.type().equals("deliver") && (d.fish().contains(t.target().toString()) || com.mmmo.guild.Guild.lordDelivery(t.type(), t.target()))), "魚の依頼の掲示板: " + f[0]);
            T.check(b.requests().stream().anyMatch(t -> t.target().toString().equals(d.lord())), "主の納品の依頼が無い: " + f[0]);
            // 釣りの納品は貢献点なし(2026-12-13)
            var t0 = b.requests().get(0);
            T.check(new com.mmmo.guild.Guild.Request(0, t0.type(), t0.target(), 3, t0.level(), t0.rank(), "", "fisher_" + f[0]).points() == 0, "魚の納品に貢献点が付く: " + f[0]);
            if (f[2].isEmpty()) continue;
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + f[1] + ".json").getAsJsonObject();
            int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
            boolean roof = false;
            for (int k = 2; k <= 7; k++) roof |= com.mmmo.world.WorldShape.blockAt(x, y + k, z).blocksMotion();
            T.check(com.mmmo.world.WorldShape.open(x, y, z) && roof, f[1] + " が屋根の下に立てない");
            com.mmmo.world.TravelPoints.Point tp = com.mmmo.world.TravelPoints.plaza(f[2]);
            T.check(com.mmmo.world.Paths.walk(new net.minecraft.core.BlockPos(tp.x(), tp.y(), tp.z() + 1), x, y, z, 0) >= 0, f[1] + " へ転移地点から行けない");
        }
        helper.succeed();
    }

    /**
     * Hands-On Fishing(依頼者の決定 2026-12-13): Hands-On の★1〜5 を本作の★1〜3 に読み替え、主は★3。釣具の値段は部位 × 武器の値段で、先の地域ほど高い。
     * 本作の浮きを付けた竿で釣ると、経験の上乗せ・木箱のヴェルの上乗せ・手に持つと運。Hands-On の竿でない時は何もしない。
     */
    @GameTest(template = "empty")
    public static void handsOnStarsTackleAndCharms(GameTestHelper helper) {
        T.check(com.mmmo.fishing.HandsOn.tier(1, false) == 1 && com.mmmo.fishing.HandsOn.tier(2, false) == 1 && com.mmmo.fishing.HandsOn.tier(3, false) == 2
                && com.mmmo.fishing.HandsOn.tier(4, false) == 2 && com.mmmo.fishing.HandsOn.tier(5, false) == 3 && com.mmmo.fishing.HandsOn.tier(0, true) == 3, "★の読み替え");
        ItemStack starred = new ItemStack(net.minecraft.world.item.Items.COD);
        net.minecraft.nbt.CompoundTag own = new net.minecraft.nbt.CompoundTag();
        own.putInt("stars", 4);
        net.minecraft.nbt.CompoundTag root = new net.minecraft.nbt.CompoundTag();
        root.put(com.mmmo.fishing.HandsOn.MOD, own);
        starred.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(root));
        T.check(com.mmmo.fishing.HandsOn.stars(starred) == 4 && com.mmmo.fishing.HandsOn.stars(new ItemStack(net.minecraft.world.item.Items.COD)) == 0, "Hands-On の★が読めない");
        // 釣具の部位と値段(本作の浮きはいつも並ぶ。Hands-On・Tide の品は入っている時だけ)
        var bd = com.mmmo.core.balance.Baseline.data();
        T.check(com.mmmo.fishing.Tackle.kind(Mmmo.id("straw_float")) == com.mmmo.fishing.Tackle.Kind.CHARM
                && com.mmmo.fishing.Tackle.kind(ResourceLocation.parse("tide:iron_line")) == com.mmmo.fishing.Tackle.Kind.LINE
                && com.mmmo.fishing.Tackle.kind(ResourceLocation.parse("handson_fishing:rod")) == com.mmmo.fishing.Tackle.Kind.ROD
                && com.mmmo.fishing.Tackle.kind(ResourceLocation.parse("tide:carp")) == null, "釣具の部位");
        long straw = com.mmmo.fishing.Tackle.price(bd, Mmmo.id("straw_float"), 5), wisp = com.mmmo.fishing.Tackle.price(bd, Mmmo.id("wisp_float"), 45);
        T.check(straw == Math.round(com.mmmo.core.balance.Baseline.gearPrice(bd, com.mmmo.core.balance.GearSlot.WEAPON, 5) * 0.45) && wisp > straw * 10, "本作の浮きの値段: " + straw + " " + wisp);
        for (String r : new String[] {"riefe", "elda", "calm", "glacie", "nocte"}) {
            var shop = com.mmmo.economy.Shops.LOADER.get(Mmmo.id("fisher_tackle_" + r));
            T.check(shop != null && !shop.items().isEmpty() && shop.items().stream().anyMatch(e -> e.item().getNamespace().equals("mmmo")), "釣具の店が無い: " + r);
        }
        // 本作の浮きの効き目: Hands-On の竿の浮きの枠に付いている時だけ(竿が無い時は何も起きない)
        ServerPlayer p = T.fakePlayer(helper, "fish_charm");
        Fishing.set(p, FishLog.NEW);
        ItemStack plainRod = new ItemStack(net.minecraft.world.item.Items.FISHING_ROD);
        T.check(com.mmmo.fishing.Tackle.charmOn(plainRod) == null, "バニラの竿に浮きの効き目");
        com.mmmo.fishing.HandsOn.landed(p, plainRod, List.of(Fishing.crate("riefe")));
        T.check(Fishing.get(p).exp() == 0, "Hands-On の竿でないのに釣果を数えた");
        T.check(Math.abs(Fishing.crateBonus(Fishing.crate("riefe"))) < 1e-9, "木箱に上乗せが付いている");
        ItemStack bonusCrate = Fishing.crate("riefe");
        Fishing.setCrateBonus(bonusCrate, 0.5);
        T.check(Math.abs(Fishing.crateBonus(bonusCrate) - 0.5) < 1e-9, "木箱のヴェルの上乗せ");
        if (ModList.get().isLoaded(com.mmmo.fishing.HandsOn.MOD)) {
            ItemStack rod = new ItemStack(BuiltInRegistries.ITEM.get(com.mmmo.fishing.HandsOn.ROD));
            var type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(com.mmmo.fishing.HandsOn.TACKLE);
            @SuppressWarnings("unchecked")
            var t = (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>) type;
            rod.set(t, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(ModItems.WISP_FLOAT.get()))));
            T.check(com.mmmo.fishing.Tackle.charmOn(rod) != null && com.mmmo.fishing.Tackle.charmOn(rod).id().equals("wisp_float"), "竿の浮きの枠が読めない");
            ItemStack crate = Fishing.crate("nocte");
            com.mmmo.fishing.HandsOn.landed(p, rod, List.of(crate));
            int base = Fishing.CRATE_EXP * 5;
            T.check(Fishing.get(p).exp() >= base + Math.round(base * 0.30) - 1, "浮きの経験の上乗せ: " + Fishing.get(p).exp());
            // 手に持つと運
            double before = p.getAttributeValue(Attributes.LUCK);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rod);
            Fishing.applyFloatLuck(p);
            T.check(Math.abs(p.getAttributeValue(Attributes.LUCK) - before - 2.5) < 1e-6, "浮きの運: " + (p.getAttributeValue(Attributes.LUCK) - before));
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Fishing.applyFloatLuck(p);
            T.check(Math.abs(p.getAttributeValue(Attributes.LUCK) - before) < 1e-6, "竿を離しても浮きの運が残る");
            var mat = BuiltInRegistries.DATA_COMPONENT_TYPE.get(com.mmmo.fishing.HandsOn.MATERIAL);
            T.check("iron".equals(com.mmmo.fishing.Tackle.stack(com.mmmo.fishing.HandsOn.ROD, "iron").get(mat)), "竿の素体の材が付かない");
        }
        Fishing.set(p, FishLog.NEW);
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 主の依頼を終えると浮きがもらえる(2026-11-22)。 */
    @GameTest(template = "empty")
    public static void fishLordQuestGivesBobber(GameTestHelper helper) {
        String[] quests = {"fish_lord_riefe", "fish_lord_elda", "fish_lord_calm", "fish_lord_glacie", "fish_lord_nocte"};
        for (String q : quests) T.check(com.mmmo.quest.QuestDefs.of(q).items().size() == 1 && com.mmmo.quest.QuestDefs.of(q).items().get(0).endsWith("_float"), q + " に浮きが無い");
        ServerPlayer p = T.fakePlayer(helper, "fish_bobber");
        p.getInventory().clearContent();
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        T.check(QuestRunner.complete(p, "fish_lord_riefe", true), "依頼を終えられない");
        ItemStack bobber = new ItemStack(ModItems.STRAW_FLOAT.get());   // 本作の浮き(2026-12-13。前は Stardew Fishing の浮き)
        T.check(p.getInventory().hasAnyMatching(st -> st.is(bobber.getItem())), "浮きがもらえない");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
