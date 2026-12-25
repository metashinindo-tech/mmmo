package com.mmmo.loot;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** 箱の画面(倉庫・銀行・ポーチ・宝箱。バニラのチェストの型)の「まとめて入れる」: 箱の中に同じ物がある持ち物を、まとめて箱へ移す(依頼者の選び 2026-12-24)。 */
public final class BoxStack {

    /** 持ち物の 27 枚(手元の 9 枚は動かさない)。 */
    private static final int BAG = 27, HOTBAR = 9;

    private BoxStack() {}

    /** バニラのチェストの型の画面か。 */
    public static boolean isBox(AbstractContainerMenu menu) {
        try {
            MenuType<?> t = menu.getType();
            return Set.<MenuType<?>>of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6).contains(t);
        } catch (UnsupportedOperationException ex) {   // 型の無い画面(持ち物)
            return false;
        }
    }

    /** 箱の枠の数。 */
    public static int boxSlots(AbstractContainerMenu menu) {
        return menu.slots.size() - BAG - HOTBAR;
    }

    /** 移した枠の数を返す。入るかどうかの判定は、その画面の Shift クリックと同じ。 */
    public static int stack(ServerPlayer p) {
        AbstractContainerMenu menu = p.containerMenu;
        if (!isBox(menu) || !p.isAlive() || p.isSpectator() || !menu.stillValid(p)) return 0;
        int box = boxSlots(menu), moved = 0;
        for (int i = box; i < box + BAG; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (s.isEmpty() || !menu.getSlot(i).mayPickup(p) || !contains(menu, box, s)) continue;
            int before = s.getCount();
            menu.quickMoveStack(p, i);
            if (menu.getSlot(i).getItem().getCount() < before || menu.getSlot(i).getItem().isEmpty()) moved++;
        }
        menu.broadcastChanges();
        return moved;
    }

    private static boolean contains(AbstractContainerMenu menu, int box, ItemStack s) {
        for (int i = 0; i < box; i++) if (ItemStack.isSameItemSameComponents(menu.getSlot(i).getItem(), s)) return true;
        return false;
    }
}
