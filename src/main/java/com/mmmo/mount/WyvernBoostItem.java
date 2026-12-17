package com.mmmo.mount;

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

/**
 * ワイバーンの強化の品(隠れ里の竜乗りエイナルの店。依頼者の選択 2026-11-22): 使うと自分のワイバーンのスタミナか速さが 1 段上がる(Wyverns.boost)。
 * 竜の滋養餌 = スタミナ、風切りの羽飾り = 速さ。名前と上がり幅は私の判断。
 */
public class WyvernBoostItem extends Item {

    public static final int STAMINA = 0, SPEED = 1;

    private final int kind;

    public WyvernBoostItem(int kind, Properties props) {
        super(props);
        this.kind = kind;
    }

    public int kind() {
        return kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            if (!Wyverns.boost(p, kind)) return InteractionResultHolder.fail(stack);
            stack.consume(1, p);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        String key = kind == STAMINA ? "item.mmmo.wyvern_stamina_feed.desc" : "item.mmmo.wyvern_speed_charm.desc";
        double v = kind == STAMINA ? WyvernRules.STAMINA_STEP : WyvernRules.SPEED_STEP;
        lines.add(Component.translatable(key, Math.round(v * 100), WyvernRules.MAX_LV).withStyle(ChatFormatting.GRAY));
    }
}
