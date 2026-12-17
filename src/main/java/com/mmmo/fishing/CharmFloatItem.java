package com.mmmo.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 本作の浮き(依頼者の決定 2026-12-13)。Hands-On Fishing の竿の浮きの枠に付ける(札 handson_fishing:floats)。
 * 竿の数値は付かない代わりに、本作の効き目({@link Tackle.Charm})を持つ。効き目は Fishing(運)と HandsOn.landed(経験・木箱)が掛ける。
 */
public class CharmFloatItem extends Item {

    public CharmFloatItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Tackle.Charm c = Tackle.charm(stack);
        if (c == null) return;
        if (c.luck() > 0) tooltip.add(Component.translatable("mmmo.tackle.luck", num(c.luck())).withStyle(ChatFormatting.GREEN));
        if (c.exp() > 0) tooltip.add(Component.translatable("mmmo.tackle.exp", pct(c.exp())).withStyle(ChatFormatting.GREEN));
        if (c.crate() > 0) tooltip.add(Component.translatable("mmmo.tackle.crate", pct(c.crate())).withStyle(ChatFormatting.GREEN));
        if (c.vel() > 0) tooltip.add(Component.translatable("mmmo.tackle.vel", pct(c.vel())).withStyle(ChatFormatting.GREEN));
        if (c.bossCut() > 0) tooltip.add(Component.translatable("mmmo.tackle.boss", pct(c.bossCut())).withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("mmmo.tackle.charm.where").withStyle(ChatFormatting.DARK_GRAY));
    }

    static String num(double v) {
        return v == Math.floor(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    static String pct(double v) {
        return String.valueOf(Math.round(v * 100));
    }
}
