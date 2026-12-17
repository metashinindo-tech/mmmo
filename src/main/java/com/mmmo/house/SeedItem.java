package com.mmmo.house;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 草の種(家の植木鉢 HerbPlanterBlock に植える)。node = 育つ草の採集ポイント(rpg/gathering の名前)。その採集ポイントから時々出る。 */
public class SeedItem extends Item {

    public final String node;

    public SeedItem(String node) {
        super(new Properties());
        this.node = node;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("mmmo.seed.desc", Component.translatable("block.mmmo." + node)).withStyle(s -> s.withColor(0x9A9AA8)));
    }
}
