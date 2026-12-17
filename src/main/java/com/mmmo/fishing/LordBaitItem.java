package com.mmmo.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 主の餌(依頼者の決定 2026-12-13)。Hands-On の竿の餌の枠に付ける(札 handson_fishing:baits)。効き目は {@link LordBait}。 */
public class LordBaitItem extends Item {

    private final String region;

    public LordBaitItem(Properties properties, String region) {
        super(properties.stacksTo(16));
        this.region = region;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("mmmo.lord_bait.where", Component.translatable("site.mmmo." + pond()), Component.translatable("mmmo.fishing.when." + region))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("mmmo.lord_bait.use").withStyle(ChatFormatting.DARK_GRAY));
    }

    private String pond() {
        for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL) if (Fishing.key(p.region()).equals(region)) return p.id();
        return "";
    }
}
