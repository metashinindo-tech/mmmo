package com.mmmo.pouch;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.economy.ShopDef;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * ポーチ(依頼者の決定 2026-12-07: 3 段階 9/18/27 枠、雑貨屋で売る。大きいほど後の地域で高い)。
 * 中身はアイテムのデータコンポーネント minecraft:container に持つ。手に持って右クリックで開く(PouchMenu)。
 * 売り場(私の判断): 小 = 全部の雑貨屋、中 = エルダから先、大 = グラシエから先(店の名前の頭の地域で見る)。
 * 値段 = Baseline.mountPrice(段の目安のレベル)× PRICE[段](依頼者 2026-12-07: 小 5 倍・中と大 3 倍。もとは 1)。
 */
public final class Pouches {

    /** 段ごとの枠の数。 */
    public static final int[] SLOTS = {9, 18, 27};
    /** 段ごとの値段の目安のレベル(売り始める地域の雑貨屋の一番低いレベルの辺り)。 */
    public static final int[] LEVELS = {3, 12, 30};
    /** 段ごとに売り始める地域(店の名前の頭。"" = 序章を含む全部)。 */
    private static final List<List<String>> REGIONS = List.of(
            List.of(""), List.of("elda_", "calm_", "glacie_", "noct_"), List.of("glacie_", "noct_"));
    public static final double[] PRICE = {5.0, 3.0, 3.0};

    private Pouches() {}

    public static ResourceLocation id(int tier) {
        return BuiltInRegistries.ITEM.getKey(item(tier));
    }

    public static PouchItem item(int tier) {
        return switch (tier) {
            case 0 -> com.mmmo.core.registry.ModItems.POUCH_SMALL.get();
            case 1 -> com.mmmo.core.registry.ModItems.POUCH.get();
            default -> com.mmmo.core.registry.ModItems.BACKPACK.get();
        };
    }

    /** 品がポーチなら段(0〜2)、でなければ -1。 */
    public static int tierOf(ResourceLocation item) {
        return BuiltInRegistries.ITEM.get(item) instanceof PouchItem p ? p.tier() : -1;
    }

    /** ポーチの値段。 */
    public static long price(BaselineData d, int tier) {
        return Math.max(1L, Math.round(Baseline.mountPrice(d, LEVELS[tier]) * PRICE[tier]));
    }

    /** 雑貨屋なら、その地域で売るポーチを売り物に足す。 */
    public static ShopDef withPouches(ResourceLocation shop, ShopDef def) {
        String path = shop.getPath();
        if (!path.contains("general") || path.endsWith("_scroll")) return def;
        List<ShopDef.Entry> items = new ArrayList<>(def.items());
        boolean added = false;
        for (int t = 0; t < SLOTS.length; t++) {
            ResourceLocation id = id(t);
            boolean sold = false;
            for (String r : REGIONS.get(t)) sold |= path.startsWith(r);
            if (!sold || def.items().stream().anyMatch(e -> id.equals(e.item()))) continue;
            items.add(new ShopDef.Entry(id, LEVELS[t], "", ""));
            added = true;
        }
        return added ? new ShopDef(List.copyOf(items), def.sell(), def.repair(), def.enhance(), def.identify()) : def;
    }

    /** 入れられない物(ポーチの中のポーチ・中身を持つ箱。入れ子で中身が膨らまないように)。 */
    public static boolean refused(ItemStack s) {
        return s.getItem() instanceof PouchItem || s.has(DataComponents.CONTAINER) || s.has(DataComponents.BUNDLE_CONTENTS);
    }

    /** 中身(枠の数ぶん。空きは EMPTY)。 */
    public static List<ItemStack> contents(ItemStack pouch) {
        int n = pouch.getItem() instanceof PouchItem p ? p.slots() : 0;
        net.minecraft.core.NonNullList<ItemStack> out = net.minecraft.core.NonNullList.withSize(n, ItemStack.EMPTY);
        pouch.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(out);
        return out;
    }

    /** 中身を書く。 */
    public static void store(ItemStack pouch, List<ItemStack> items) {
        boolean empty = items.stream().allMatch(ItemStack::isEmpty);
        if (empty) pouch.remove(DataComponents.CONTAINER);
        else pouch.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }
}
