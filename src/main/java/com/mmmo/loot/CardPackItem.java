package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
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

/** カードパック(1 種類だけ: 依頼者の決定 2026-11-12)。使うと、4 つのスートとジョーカーからランダムにカードを得る。 */
public class CardPackItem extends Item {

    public CardPackItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.card_pack.desc", Baseline.data().cards().packSize()).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            open(sp);
            stack.consume(1, sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** 中身を渡す(持ち物がいっぱいなら足元へ落とす)。渡したカードを返す。 */
    public static List<CardData> open(ServerPlayer p) {
        BaselineData d = Baseline.data();
        List<CardData> out = new java.util.ArrayList<>();
        for (int k = 0; k < d.cards().packSize(); k++) {
            CardData card = CardGen.random(d, p.getRandom());
            out.add(card);
            ItemStack item = CardItem.of(card);
            if (!p.getInventory().add(item)) p.drop(item, false);
            p.sendSystemMessage(Component.translatable("mmmo.card.got", card.name()));
        }
        return out;
    }
}
