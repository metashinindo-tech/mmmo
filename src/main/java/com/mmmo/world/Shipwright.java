package com.mmmo.world;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.Progression;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 舟大工(依頼者の決定 2026-11-15: 渡し場の町ミオクリでしかできないこと)。朽ちた舟の木片 PLANKS 個と料金で、朽ち舟の小舟を 1 艘継いでくれる。
 * 料金は転移の巻物と同じ(その人のレベル。Baseline.scrollPrice)。会話の行い skiff:quote / skiff:build。
 */
public final class Shipwright {

    public static final int PLANKS = 8;

    private Shipwright() {}

    public static long fee(ServerPlayer p) {
        return Baseline.scrollPrice(Baseline.data(), Progression.get(p).level());
    }

    public static void act(ServerPlayer p, String what) {
        long fee = fee(p);
        if (what.equals("quote")) {
            p.sendSystemMessage(Component.translatable("mmmo.skiff.quote", PLANKS, fee));
            return;
        }
        if (com.mmmo.pouch.PouchStore.count(p, ModItems.BOAT_SPLINTER.get()) < PLANKS) {   // ポーチの中も(2026-12-07)
            p.sendSystemMessage(Component.translatable("mmmo.skiff.planks", PLANKS));
            return;
        }
        if (!Money.spend(p, fee)) {
            p.sendSystemMessage(Component.translatable("mmmo.skiff.poor", fee));
            return;
        }
        com.mmmo.pouch.PouchStore.take(p, ModItems.BOAT_SPLINTER.get(), PLANKS);
        ItemStack skiff = new ItemStack(ModItems.NOCT_SKIFF.get());
        if (!p.getInventory().add(skiff)) p.drop(skiff, false);
        p.sendSystemMessage(Component.translatable("mmmo.skiff.done", fee));
    }
}
