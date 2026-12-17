package com.mmmo.playerclass;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** 転職の巻物(ClassScroll)。使うと基本クラスを選ぶ画面を開く(どこでも)。巻物が消えるのは決めた時(サーバー)。 */
public class ClassScrollItem extends Item {

    public ClassScrollItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) com.mmmo.client.ClientHooks.openClassScroll();
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.class_scroll.desc", ClassScroll.LEVEL_DOWN).withStyle(ChatFormatting.GRAY));
    }
}
