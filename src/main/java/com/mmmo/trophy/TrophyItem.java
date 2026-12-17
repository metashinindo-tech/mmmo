package com.mmmo.trophy;

import com.mmmo.core.registry.ModDataComponents;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

/** 記念品(trophy/Trophies)。家の飾り台(TrophyShelfBlock)に飾る。 */
public class TrophyItem extends Item {

    public final String id;

    public TrophyItem(String id) {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
        this.id = id;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.trophy_" + id + ".desc").withStyle(s -> s.withColor(0xC8C0A8)));
        String owner = stack.get(ModDataComponents.TROPHY_OWNER.get());
        if (owner != null) tooltip.add(Component.translatable("mmmo.trophy.owner", owner).withStyle(s -> s.withColor(0x9A9AA8)));
        tooltip.add(Component.translatable("mmmo.trophy.hint").withStyle(s -> s.withColor(0x9A9AA8)));
    }
}
