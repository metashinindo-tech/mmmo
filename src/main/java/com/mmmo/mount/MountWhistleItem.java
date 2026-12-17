package com.mmmo.mount;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 馬の笛(リーフェの貸し馬屋で買う)。笛 1 本 = 馬 1 頭(記録は MountRecord)。吹くとその馬が来て、もう一度吹くと帰る。初めて吹いた時に馬が決まる。
 * 持ち物にある間、餌を食べ進める(現実の時間)。
 */
public class MountWhistleItem extends Item {

    /** 続けて吹ける間・餌を食べ進める間(刻み)。 */
    private static final int COOLDOWN = 20, FEED_TICK = 20;

    public MountWhistleItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1F, 1.6F);
            Mounts.whistle(p, stack);
            p.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && entity instanceof ServerPlayer p && entity.tickCount % FEED_TICK == 0) Mounts.tickWhistle(p, stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        MountRecord r = Mounts.record(stack);
        if (r == null) {
            lines.add(Component.translatable("item.mmmo.mount_whistle.new").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Mounts.name(r).copy().append(" ").append(Component.literal("★".repeat(MountRules.clampStar(r.star()))).withStyle(ChatFormatting.GOLD)));
        lines.add(Component.translatable("item.mmmo.mount_whistle.level", r.level(), MountRules.maxLevel(r.star())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mmmo.mount_whistle.desc").withStyle(ChatFormatting.DARK_GRAY));
    }
}
