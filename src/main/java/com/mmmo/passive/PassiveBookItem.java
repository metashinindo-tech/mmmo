package com.mmmo.passive;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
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

/** パッシブの書。使うと中のパッシブ(データ部品 mmmo:passive_book)を覚えて 1 冊なくなる。付けるのはメニュー。 */
public class PassiveBookItem extends Item {

    public PassiveBookItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String id) {
        ItemStack stack = new ItemStack(ModItems.PASSIVE_BOOK.get());
        stack.set(ModDataComponents.PASSIVE_BOOK.get(), id);
        return stack;
    }

    public static String idOf(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.PASSIVE_BOOK.get(), "");
    }

    @Override
    public Component getName(ItemStack stack) {
        String id = idOf(stack);
        return id.isEmpty() ? super.getName(stack) : Component.translatable("item.mmmo.passive_book.named", Component.translatable(PassiveDef.nameKey(id)));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String id = idOf(stack);
        if (!id.isEmpty()) tooltip.add(Component.translatable(PassiveDef.descKey(id)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mmmo.passive_book.desc").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            // 盤へ移したパッシブの書(前に買った物): そのマスの強化石に替える(2026-12-06。私の判断)
            com.mmmo.skillboard.BoardDef.Node bn = com.mmmo.skillboard.SkillBoard.board().passive(idOf(stack));
            if (bn != null) {
                ItemStack st = new ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get(), com.mmmo.skillboard.SkillBoard.legacyStones(bn));
                if (!sp.getInventory().add(st)) sp.drop(st, false);
                sp.displayClientMessage(Component.translatable("board.mmmo.book_to_stone", com.mmmo.skillboard.SkillBoard.legacyStones(bn)), true);
                stack.consume(1, sp);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            Passives.Result r = Passives.learn(sp, idOf(stack));
            if (r != Passives.Result.OK) {
                sp.displayClientMessage(Component.translatable("mmmo.passive.already"), true);
                return InteractionResultHolder.fail(stack);
            }
            sp.displayClientMessage(Component.translatable("mmmo.passive.learned", Component.translatable(PassiveDef.nameKey(idOf(stack)))), true);
            stack.consume(1, sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
