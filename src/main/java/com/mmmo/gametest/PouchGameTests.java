package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.playerclass.DeathDrops;
import com.mmmo.pouch.PouchMenu;
import com.mmmo.pouch.Pouches;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ポーチ(依頼者の決定 2026-12-07: 9/18/27 枠、雑貨屋で売る)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PouchGameTests {

    private static boolean sells(String shop, int tier) {
        ShopDef d = Shops.def(ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, shop));
        T.check(d != null, "店が無い " + shop);
        ResourceLocation id = Pouches.id(tier);
        return d.items().stream().anyMatch(e -> id.equals(e.item()));
    }

    @GameTest(template = "empty", timeoutTicks = 20, batch = "pouch")
    public static void pouchShopsAndPrice(GameTestHelper helper) {
        T.check(sells("general__town", 0) && !sells("general__town", 1) && !sells("general__town", 2), "最初の町の雑貨屋");
        T.check(sells("elda_general__noll", 0) && sells("elda_general__noll", 1) && !sells("elda_general__noll", 2), "エルダの雑貨屋");
        T.check(sells("glacie_general__valme", 1) && sells("glacie_general__valme", 2) && sells("noct_general__noctia", 2), "グラシエ・ノクトの雑貨屋");
        T.check(!sells("selka_scroll", 0), "巻物屋で売る");
        long[] p = new long[3];
        for (int t = 0; t < 3; t++) {
            p[t] = Shops.price(Baseline.data(), new ShopDef.Entry(Pouches.id(t), Pouches.LEVELS[t], "", ""));
        }
        T.check(p[0] > 0 && p[0] < p[1] && p[1] < p[2], "値段が段ごとに上がらない " + java.util.Arrays.toString(p));
        T.check(ShopDef.goods(Pouches.id(2), Pouches.LEVELS[2], "", "").is(ModItems.BACKPACK.get()), "買った品がバックパックでない");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20, batch = "pouch")
    public static void pouchKeepsItemsAndBlocksDupes(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "pouch_user");
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        ItemStack pouch = new ItemStack(ModItems.POUCH.get());
        p.getInventory().setItem(0, pouch);
        p.getInventory().setItem(9, new ItemStack(Items.ARROW, 40));
        p.getInventory().setItem(10, new ItemStack(ModItems.POUCH_SMALL.get()));
        PouchMenu m = new PouchMenu(1, p.getInventory(), pouch, InteractionHand.MAIN_HAND);
        int rows = 2, inv0 = rows * 9;
        T.check(m.slots.size() == rows * 9 + 36, "枠の数 " + m.slots.size());
        // 持ち物から入れる → ポーチに書かれる
        m.quickMoveStack(p, inv0);   // 持ち物の 9 番(矢)
        T.check(p.getInventory().getItem(9).isEmpty(), "矢が持ち物に残った");
        List<ItemStack> in = Pouches.contents(pouch);
        T.check(in.size() == 18 && in.get(0).is(Items.ARROW) && in.get(0).getCount() == 40, "ポーチに書かれない " + in.get(0));
        // ポーチの中にポーチは入らない
        m.quickMoveStack(p, inv0 + 1);
        T.check(p.getInventory().getItem(10).is(ModItems.POUCH_SMALL.get()), "ポーチがポーチに入った");
        // 開いているポーチ自身は動かせない(掴む・数字キー・投げる)
        int locked = rows * 9 + 27;
        m.clicked(locked, 0, ClickType.PICKUP, p);
        m.clicked(0, 0, ClickType.SWAP, p);
        m.clicked(locked, 0, ClickType.THROW, p);
        m.quickMoveStack(p, locked);
        T.check(p.getInventory().getItem(0) == pouch && m.getCarried().isEmpty(), "開いているポーチが動いた");
        T.check(m.stillValid(p), "持っているのに閉じた");
        // 中から取り出す
        m.quickMoveStack(p, 0);
        T.check(Pouches.contents(pouch).get(0).isEmpty() && p.getInventory().countItem(Items.ARROW) == 40, "取り出せない");
        // 持ち手から消えたら閉じる
        p.getInventory().setItem(0, ItemStack.EMPTY);
        T.check(!m.stillValid(p), "ポーチが無いのに開いたまま");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20, batch = "pouch")
    public static void pouchUnidentifiedDropOnDeath(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "pouch_death");
        p.getInventory().clearContent();
        ItemStack unid = new ItemStack(ModItems.SWORD.get());
        unid.set(com.mmmo.core.registry.ModDataComponents.UNIDENTIFIED.get(), true);
        ItemStack pouch = new ItemStack(ModItems.POUCH_SMALL.get());
        Pouches.store(pouch, List.of(unid, new ItemStack(Items.ARROW, 5), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        p.getInventory().add(pouch);
        List<ItemStack> lost = DeathDrops.takeUnidentified(p.getInventory(), 1.0, p.getRandom());
        List<ItemStack> left = Pouches.contents(p.getInventory().getItem(0));
        T.check(lost.size() == 1 && lost.get(0).is(ModItems.SWORD.get()), "ポーチの中の未鑑定を落とさない");
        T.check(left.get(0).isEmpty() && left.get(1).is(Items.ARROW), "ポーチの中身の残りが違う");
        // 持ち物とポーチをまとめて使う(依頼者 2026-12-07): ポーチの矢 5 本と持ち物の矢 3 本
        p.getInventory().add(new ItemStack(Items.ARROW, 3));
        T.check(com.mmmo.combat.shot.Arrows.count(p) == 8, "ポーチの矢を数えない " + com.mmmo.combat.shot.Arrows.count(p));
        T.check(com.mmmo.pouch.PouchStore.take(p, st -> st.is(net.minecraft.tags.ItemTags.ARROWS), 6) && p.getInventory().countItem(Items.ARROW) == 0   // 試験の人は矢が要らない扱いなので PouchStore で見る
               
                && Pouches.contents(p.getInventory().getItem(0)).get(1).getCount() == 2, "持ち物 → ポーチの順に使わない");
        // 素材を自動でしまう: 入れたポーチへ持ち物の素材が移る(手の枠は動かさない)
        ItemStack pouch2 = p.getInventory().getItem(0);
        com.mmmo.pouch.PouchAuto.set(pouch2, true);
        net.minecraft.world.item.Item mat = null;
        for (var m : com.mmmo.craft.Crafting.MATERIALS.all().values()) {
            net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(m.item());
            net.minecraft.world.item.Item it = rl == null ? Items.AIR : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl);
            if (it != Items.AIR && com.mmmo.economy.MaterialBank.isMaterial(new ItemStack(it))) {
                mat = it;
                break;
            }
        }
        T.check(mat != null, "素材が無い");
        p.getInventory().selected = 8;
        p.getInventory().setItem(5, new ItemStack(mat, 4));
        int moved = com.mmmo.pouch.PouchAuto.sweep(p);
        T.check(moved == 4 && p.getInventory().getItem(5).isEmpty(), "素材が移らない " + moved);
        com.mmmo.pouch.PouchAuto.set(pouch2, false);
        p.getInventory().setItem(5, new ItemStack(mat, 2));
        T.check(com.mmmo.pouch.PouchAuto.sweep(p) == 0 && p.getInventory().getItem(5).getCount() == 2, "切っても移る");
        T.check(com.mmmo.pouch.PouchStore.count(p, mat) == 6 && com.mmmo.pouch.PouchStore.take(p, mat, 5) && com.mmmo.pouch.PouchStore.count(p, mat) == 1, "まとめて使えない");
        helper.succeed();
    }
}
