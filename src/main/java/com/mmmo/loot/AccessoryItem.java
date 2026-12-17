package com.mmmo.loot;

import com.mmmo.core.balance.GearSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 装飾品の基礎アイテム(指輪・首飾り・腕輪。全クラス共通)。Curios の枠に着ける(枠の割り当てはタグ curios:&lt;枠&gt;)。性能は mmmo:gear と基準表。 */
public class AccessoryItem extends Item {

    private final GearSlot slot;

    public AccessoryItem(GearSlot slot, Properties properties) {
        super(properties.stacksTo(1));
        this.slot = slot;
    }

    public GearSlot gearSlot() {
        return slot;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Gear.styledName(stack, super.getName(stack));
    }

    @Override
    public boolean isBarVisible(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barVisible(stack);
    }

    @Override
    public int getBarWidth(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barWidth(stack);
    }

    @Override
    public int getBarColor(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barColor(stack);
    }

}
