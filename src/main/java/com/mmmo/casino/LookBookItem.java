package com.mmmo.casino;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.GearLooks;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 見た目の書(カジノの景品の「見た目だけの装備」。依頼者の決定 2026-11-26「1」)。どの見た目かは mmmo:skin。
 * 使うと、身に着けた防具 4 つと、もう片方の手の武器のうち着せられる物の見た目だけが替わる(性能と名前は元のまま。loot/GearLooks.dress)。
 * しゃがんで使うと、同じ所の見た目を元に戻す。書は減らない(何度でも使える。私の判断)。
 */
public class LookBookItem extends Item {

    public LookBookItem(Properties props) {
        super(props);
    }

    /** その見た目の書(景品の品)。 */
    public static ItemStack of(String look) {
        ItemStack s = new ItemStack(ModItems.LOOK_BOOK.get());
        if (look != null && !look.isEmpty()) s.set(ModDataComponents.SKIN.get(), look);
        return s;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player player, InteractionHand hand) {
        ItemStack book = player.getItemInHand(hand);
        String look = book.get(ModDataComponents.SKIN.get());
        if (!level.isClientSide && player instanceof ServerPlayer p) {
            if (look == null || !GearLooks.known(look)) {
                p.displayClientMessage(Component.translatable("mmmo.look_book.unknown"), true);
            } else {
                boolean clear = p.isShiftKeyDown();
                int n = GearLooks.dress(p, hand, look, clear);
                p.displayClientMessage(Component.translatable(n == 0 ? (clear ? "mmmo.look_book.none_clear" : "mmmo.look_book.none")
                        : clear ? "mmmo.look_book.cleared" : "mmmo.look_book.dressed", n), true);
                if (n > 0) level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, clear ? 0.8F : 1.2F);
            }
        }
        return InteractionResultHolder.sidedSuccess(book, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        String look = stack.get(ModDataComponents.SKIN.get());
        if (look == null) return super.getName(stack);
        return Component.translatable("item.mmmo.look_book.named", Component.translatable("look.mmmo." + look + ".armor"));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String look = stack.get(ModDataComponents.SKIN.get());
        if (look != null) {
            Set<String> only = GearLooks.slotsOf(look);
            Component parts = only.isEmpty() ? Component.translatable("mmmo.look_book.parts.all")
                    : GearLooks.isOverlay(look) ? Component.translatable("mmmo.look_book.parts.over")
                    : Component.translatable("gear.mmmo.kind." + only.iterator().next());
            tooltip.add(Component.translatable("mmmo.look_book.parts", parts).withStyle(ChatFormatting.GRAY));
        }
        // 1 行ずつ短く(吹き出しは空白で折る)
        tooltip.add(Component.translatable("item.mmmo.look_book.desc").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.mmmo.look_book.desc2").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.mmmo.look_book.desc3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
