package com.mmmo.fishing;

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

/** 釣りの木箱(Tide の釣りの落とし物 data/mmmo/fishing/loot/crate_&lt;地域&gt;.json から出る)。使うと開く(fishing/Fishing.open)。 */
public class FishingCrateItem extends Item {

    public FishingCrateItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String region = Fishing.crateRegion(stack);
        FishRegionDef d = Fishing.region(region);
        if (d != null) tooltip.add(Component.translatable("item.mmmo.fishing_crate.region", Component.translatable("region.mmmo." + d.biome().replace("mmmo:", ""))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mmmo.fishing_crate.desc").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) Fishing.open(sp, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
