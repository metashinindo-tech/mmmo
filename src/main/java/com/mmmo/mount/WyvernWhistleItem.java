package com.mmmo.mount;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** 飛竜の角笛: 吹くと騎乗用のワイバーンが来て、もう一度吹くと帰る(Wyverns)。 */
public class WyvernWhistleItem extends Item {

    /** 続けて吹ける間(刻み)。 */
    private static final int COOLDOWN = 20;

    public WyvernWhistleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            level.playSound(null, p.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), SoundSource.PLAYERS, 0.6F, 1.4F);
            Wyverns.whistle(p);
            p.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.mmmo.wyvern_whistle.desc").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mmmo.wyvern_whistle.keys").withStyle(ChatFormatting.DARK_GRAY));
    }
}
