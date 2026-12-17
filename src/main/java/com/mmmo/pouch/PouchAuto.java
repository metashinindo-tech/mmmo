package com.mmmo.pouch;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * ポーチの「素材を自動でしまう」(依頼者 2026-12-07「モード切り替えで素材を自動で収納してくれるモード」)。しゃがんで右クリックで切り替える(PouchItem)。
 * 入れてあるポーチがあれば、持ち物の生産素材(MaterialBank.isMaterial)を EVERY tick ごとにポーチへ移す(手に持っている枠と左手は動かさない。入るだけ)。
 * 印は minecraft:custom_data の AUTO。ヴェルを自動でしまうモードは、ヴェルをアイテムにするかが決まってから(依頼者は迷っている)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class PouchAuto {

    public static final String AUTO = "mmmo_auto";
    public static final int EVERY = 20;

    private PouchAuto() {}

    public static boolean on(ItemStack pouch) {
        return pouch.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(AUTO);
    }

    public static void set(ItemStack pouch, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, pouch, t -> {
            if (on) t.putBoolean(AUTO, true);
            else t.remove(AUTO);
        });
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % EVERY != 0 || p.containerMenu != p.inventoryMenu) return;
        sweep(p);
    }

    /** 持ち物の素材を、入れてあるポーチへ移す(テストからも呼ぶ)。移した数を返す。 */
    public static int sweep(ServerPlayer p) {
        int moved = 0;
        for (ItemStack pouch : PouchStore.pouches(p)) {
            if (!on(pouch)) continue;
            List<ItemStack> items = Pouches.contents(pouch);
            boolean changed = false;
            for (int slot = 0; slot < p.getInventory().items.size(); slot++) {
                if (slot == p.getInventory().selected) continue;
                ItemStack s = p.getInventory().items.get(slot);
                if (s.isEmpty() || Pouches.refused(s) || !com.mmmo.economy.MaterialBank.isMaterial(s)) continue;
                int before = s.getCount();
                insert(items, s);
                if (s.getCount() != before) {
                    moved += before - s.getCount();
                    changed = true;
                }
            }
            if (changed) Pouches.store(pouch, items);
        }
        return moved;
    }

    /** s をポーチの中身へ入れる(同じ物へ重ね、残りは空いた枠へ)。s は入った分だけ減る。 */
    static void insert(List<ItemStack> items, ItemStack s) {
        for (ItemStack in : items) {
            if (s.isEmpty()) return;
            if (in.isEmpty() || !ItemStack.isSameItemSameComponents(in, s)) continue;
            int k = Math.min(s.getCount(), in.getMaxStackSize() - in.getCount());
            if (k > 0) {
                in.grow(k);
                s.shrink(k);
            }
        }
        for (int i = 0; i < items.size() && !s.isEmpty(); i++) {
            if (!items.get(i).isEmpty()) continue;
            items.set(i, s.split(s.getMaxStackSize()));
        }
    }
}
