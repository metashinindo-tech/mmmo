package com.mmmo.craft;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.Progression;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 調薬所(依頼者の決定 2026-11-15: 薬と泥炭の町ニガヨモでしかできないこと)。薬師ヨモギが、蛙の目玉 1 つ・水草の束 1 つと料金で、澱薬を 1 本煎じる。
 * 料金は薬と同じ(その人のレベル。Baseline.potionPrice)。会話の行い ward:quote / ward:poison / ward:bleed / ward:stun。
 */
public final class Apothecary {

    public static final int EYES = 1, WEEDS = 1;

    static final Map<String, Supplier<? extends Item>> BREWS = Map.of(
            "poison", ModItems.WARD_POISON, "bleed", ModItems.WARD_BLEED, "stun", ModItems.WARD_STUN);

    private Apothecary() {}

    public static long fee(ServerPlayer p) {
        return Baseline.potionPrice(Baseline.data(), Progression.get(p).level());
    }

    public static void act(ServerPlayer p, String what) {
        long fee = fee(p);
        if (what.equals("quote")) {
            p.sendSystemMessage(Component.translatable("mmmo.ward.quote", EYES, WEEDS, fee));
            return;
        }
        Supplier<? extends Item> brew = BREWS.get(what);
        if (brew == null) return;
        if (com.mmmo.pouch.PouchStore.count(p, ModItems.TOAD_EYE.get()) < EYES || com.mmmo.pouch.PouchStore.count(p, ModItems.DROWNED_WEED.get()) < WEEDS) {   // ポーチの中も(2026-12-07)
            p.sendSystemMessage(Component.translatable("mmmo.ward.materials", EYES, WEEDS));
            return;
        }
        if (!Money.spend(p, fee)) {
            p.sendSystemMessage(Component.translatable("mmmo.ward.poor", fee));
            return;
        }
        take(p, ModItems.TOAD_EYE.get(), EYES);
        take(p, ModItems.DROWNED_WEED.get(), WEEDS);
        ItemStack out = new ItemStack(brew.get());
        if (!p.getInventory().add(out)) p.drop(out, false);
        p.sendSystemMessage(Component.translatable("mmmo.ward.done", out.getHoverName(), fee));
    }

    private static void take(ServerPlayer p, Item item, int n) {
        com.mmmo.pouch.PouchStore.take(p, item, n);
    }
}
