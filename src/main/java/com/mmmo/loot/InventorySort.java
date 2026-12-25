package com.mmmo.loot;

import com.mmmo.core.balance.GearSlot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 持ち物の並べ替え(依頼者の指示 2026-11-24。持ち物(E)のボタン → 合図 inventory_sort → サーバー)。
 * 範囲は持ち物の 27 枚だけ(ホットバーは動かさない)。重ねられる物はまとめる。
 * 順: 種類(武器 → 防具 → 装飾品 → 未鑑定 → 生産素材 → その他)→ レア度の高い順 → レベルの高い順 → 部位 → アイテムの名前(ID)。
 */
public final class InventorySort {

    /** 持ち物の 27 枚(Inventory.items の番号)。 */
    public static final int FIRST = 9, END = 36;

    private InventorySort() {}

    /** 種類の順(小さいほど前)。 */
    public static int category(ItemStack s) {
        GearSlot slot = Gear.slotOf(s);
        if (slot != null) {
            if (Gear.unidentified(s)) return 3;
            return switch (slot) {
                case WEAPON -> 0;
                case HEAD, CHEST, LEGS, FEET -> 1;
                default -> 2;
            };
        }
        if (com.mmmo.economy.MaterialBank.isMaterial(s)) return 4;
        return 5;
    }

    private static int rarity(ItemStack s) {
        return Gear.slotOf(s) == null || Gear.unidentified(s) ? 0 : Gear.data(s).rarity().ordinal();
    }

    private static int level(ItemStack s) {
        return Gear.slotOf(s) == null ? 0 : Gear.data(s).level();
    }

    public static final Comparator<ItemStack> ORDER = Comparator.comparingInt(InventorySort::category)
            .thenComparing(Comparator.comparingInt(InventorySort::rarity).reversed())
            .thenComparing(Comparator.comparingInt(InventorySort::level).reversed())
            .thenComparingInt(s -> Gear.slotOf(s) == null ? 99 : Gear.slotOf(s).ordinal())
            .thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
            .thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());

    /** 並べた結果(長さは入れた数と同じ。空きは後ろ)。重ねられる物はまとめる。 */
    public static List<ItemStack> sorted(List<ItemStack> in) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack s : in) {
            if (s.isEmpty()) continue;
            ItemStack left = s.copy();
            for (ItemStack m : merged) {
                if (left.isEmpty()) break;
                if (!m.isStackable() || m.getCount() >= m.getMaxStackSize() || !ItemStack.isSameItemSameComponents(m, left)) continue;
                int move = Math.min(left.getCount(), m.getMaxStackSize() - m.getCount());
                m.grow(move);
                left.shrink(move);
            }
            if (!left.isEmpty()) merged.add(left);
        }
        merged.sort(ORDER);
        List<ItemStack> out = new ArrayList<>(merged);
        while (out.size() < in.size()) out.add(ItemStack.EMPTY);
        return out;
    }

    /** 本人の持ち物を並べ替える(持ち物の画面か、箱の画面を開いている時だけ)。 */
    public static void sort(ServerPlayer p) {
        if (p.containerMenu != p.inventoryMenu && !BoxStack.isBox(p.containerMenu) || !p.isAlive()) return;
        List<ItemStack> now = new ArrayList<>();
        for (int i = FIRST; i < END; i++) now.add(p.getInventory().items.get(i));
        List<ItemStack> out = sorted(now);
        for (int i = FIRST; i < END; i++) p.getInventory().items.set(i, out.get(i - FIRST));
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
    }
}
