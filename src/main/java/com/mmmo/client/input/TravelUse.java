package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientTravel;
import com.mmmo.client.ui.menu.MenuScreen;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.TravelPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 転移地点のロードストーンを「使う」と、全体地図が開く(行き先は地図の青い印を押して選ぶ)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class TravelUse {

    private TravelUse() {}

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() || event.getLevel().dimension() != ModDimensions.WORLD) return;
        BlockPos pos = event.getPos();
        if (!event.getLevel().getBlockState(pos).is(Blocks.LODESTONE)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != event.getEntity() || mc.screen != null) return;
        for (TravelPoints.Point pt : TravelPoints.ALL) {
            if (pt.x() == pos.getX() && pt.z() == pos.getZ() && pt.y() == pos.getY() && ClientTravel.visited(pt.id())) {
                mc.setScreen(new MenuScreen(MenuScreen.Tab.MAP));
                return;
            }
        }
    }
}
