package com.mmmo.loot;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** カード(中身はデータコンポーネント mmmo:card)。酒場のカードゲームの札(装備に付ける仕組みは無くした: 2026-11-20)。 */
public class CardItem extends Item {

    public CardItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(CardData card) {
        ItemStack stack = new ItemStack(ModItems.CARD.get());
        stack.set(ModDataComponents.CARD.get(), card);
        return stack;
    }

    /** 中のカード(カードでない物・中身の無い物は null)。 */
    @Nullable
    public static CardData cardOf(ItemStack stack) {
        return stack.getItem() instanceof CardItem ? stack.get(ModDataComponents.CARD.get()) : null;
    }

    @Override
    public Component getName(ItemStack stack) {
        CardData c = cardOf(stack);
        return c == null ? super.getName(stack) : c.name();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CardData c = cardOf(stack);
        // 装備に付ける効き目は無くした(2026-11-20)。ボスカードは酒場での効果を出す(どのボスも同じ: 2026-11-21)
        // 酒場の星取りの効果(地域ごとに 1 種: 2026-11-26)
        if (c != null && !c.boss().isEmpty()) {
            com.mmmo.tavern.CardDuel.Effect e = com.mmmo.tavern.CardDuel.effect(c);
            tooltip.add(Component.translatable("mmmo.cards.boss_rule", Component.translatable(e.key()), Component.translatable(e.key() + ".desc")).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("item.mmmo.card.desc").withStyle(ChatFormatting.DARK_GRAY));
    }
}
