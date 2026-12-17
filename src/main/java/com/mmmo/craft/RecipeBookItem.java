package com.mmmo.craft;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 製作のレシピ書(依頼者の指示 2026-11-15)。使うと中のレシピ(データ部品 mmmo:recipe_book = レシピの名前)を覚えて 1 冊なくなる。
 * 地域のレシピの名前は、できる物のアイテムの名前と同じ(名前の表示に使う)。手に入れ方は craft/RecipeBooks。
 */
public class RecipeBookItem extends Item {

    public RecipeBookItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String recipe) {
        ItemStack stack = new ItemStack(ModItems.RECIPE_BOOK.get());
        stack.set(ModDataComponents.RECIPE_BOOK.get(), recipe);
        return stack;
    }

    public static String recipeOf(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.RECIPE_BOOK.get(), "");
    }

    /** できる物の名前(レシピの名前 = アイテムの名前)。 */
    private static Component resultName(String recipe) {
        ResourceLocation id = ResourceLocation.tryParse(recipe);
        return Component.translatable(id == null ? "" : "item." + id.getNamespace() + "." + id.getPath());
    }

    @Override
    public Component getName(ItemStack stack) {
        String r = recipeOf(stack);
        return r.isEmpty() ? super.getName(stack) : Component.translatable("item.mmmo.recipe_book.named", resultName(r));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.recipe_book.desc").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            Crafting.Learn r = Crafting.learn(sp, recipeOf(stack));
            sp.displayClientMessage(Component.translatable("mmmo.recipe_book." + r.name().toLowerCase(java.util.Locale.ROOT), resultName(recipeOf(stack))), true);
            if (r != Crafting.Learn.OK) return InteractionResultHolder.fail(stack);
            stack.consume(1, sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
