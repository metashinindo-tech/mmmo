package com.mmmo.pouch;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 持ち物とポーチをまとめて数える・使う(依頼者 2026-12-07「ポーチはインベントリと同じように、持っていればその中身の素材で取引できるし矢も撃てる」)。
 * 使う時は持ち物から先に減らし、足りない分をポーチから減らす。ポーチの画面を開いていたら閉じてから(中身の写しと食い違わないように)。
 */
public final class PouchStore {

    private PouchStore() {}

    /** 持ち物(手・鎧を除く 36 枠と左手)にあるポーチ。 */
    public static List<ItemStack> pouches(Player p) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof PouchItem) out.add(s);
        for (ItemStack s : p.getInventory().offhand) if (s.getItem() instanceof PouchItem) out.add(s);
        return out;
    }

    /** ポーチの中だけの数。 */
    public static int inPouches(Player p, Predicate<ItemStack> f) {
        int n = 0;
        for (ItemStack pouch : pouches(p)) for (ItemStack s : Pouches.contents(pouch)) if (!s.isEmpty() && f.test(s)) n += s.getCount();
        return n;
    }

    /** 持ち物とポーチの数。 */
    public static int count(Player p, Predicate<ItemStack> f) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (!s.isEmpty() && f.test(s)) n += s.getCount();
        for (ItemStack s : p.getInventory().offhand) if (!s.isEmpty() && f.test(s)) n += s.getCount();
        return n + inPouches(p, f);
    }

    public static int count(Player p, Item item) {
        return count(p, s -> s.is(item));
    }

    /** n 個減らす(持ち物 → ポーチの順)。足りなければ何もせず false。 */
    public static boolean take(Player p, Predicate<ItemStack> f, int n) {
        if (n <= 0) return true;
        if (count(p, f) < n) return false;
        int left = n;
        for (var list : List.of(p.getInventory().offhand, p.getInventory().items)) {
            for (ItemStack s : list) {
                if (left <= 0) break;
                if (s.isEmpty() || !f.test(s)) continue;
                int k = Math.min(left, s.getCount());
                s.shrink(k);
                left -= k;
            }
        }
        if (left <= 0) return true;
        if (p instanceof ServerPlayer sp && sp.containerMenu instanceof PouchMenu) sp.closeContainer();
        for (ItemStack pouch : pouches(p)) {
            if (left <= 0) break;
            List<ItemStack> items = Pouches.contents(pouch);
            boolean changed = false;
            for (ItemStack s : items) {
                if (left <= 0) break;
                if (s.isEmpty() || !f.test(s)) continue;
                int k = Math.min(left, s.getCount());
                s.shrink(k);
                left -= k;
                changed = true;
            }
            if (changed) Pouches.store(pouch, items);
        }
        return true;
    }

    public static boolean take(Player p, Item item, int n) {
        return take(p, s -> s.is(item), n);
    }
}
