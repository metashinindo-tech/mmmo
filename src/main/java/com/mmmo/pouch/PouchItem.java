package com.mmmo.pouch;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** ポーチ(Pouches)。手に持って右クリックで開く。 */
public class PouchItem extends Item {

    /** 吹き出しに名前を出す中身の数。 */
    public static final int TOOLTIP_LINES = 5;

    private final int tier;

    public PouchItem(Properties props, int tier) {
        super(props.stacksTo(1));
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }

    public int slots() {
        return Pouches.SLOTS[tier];
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer p) {
            if (p.isShiftKeyDown()) {   // しゃがんで右クリック: 素材を自動でしまうのを切り替える(依頼者 2026-12-07)
                boolean on = !PouchAuto.on(stack);
                PouchAuto.set(stack, on);
                p.displayClientMessage(Component.translatable(on ? "mmmo.pouch.auto_on" : "mmmo.pouch.auto_off"), true);
            } else PouchMenu.open(p, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        List<ItemStack> items = Pouches.contents(stack);
        long used = items.stream().filter(s -> !s.isEmpty()).count();
        tooltip.add(Component.translatable("mmmo.pouch.slots", used, slots()).withStyle(ChatFormatting.GRAY));
        int shown = 0;
        for (ItemStack s : items) {
            if (s.isEmpty()) continue;
            if (shown++ >= TOOLTIP_LINES) break;
            tooltip.add(Component.translatable("mmmo.pouch.line", s.getHoverName(), s.getCount()).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (used > TOOLTIP_LINES) tooltip.add(Component.translatable("mmmo.pouch.more", used - TOOLTIP_LINES).withStyle(ChatFormatting.DARK_GRAY));
        if (PouchAuto.on(stack)) tooltip.add(Component.translatable("mmmo.pouch.auto").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("mmmo.pouch.hint").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("mmmo.pouch.hint_auto").withStyle(ChatFormatting.DARK_GRAY));
    }
}
