package com.mmmo.client.diegesis;

import com.mmmo.Mmmo;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 料理・調合・鍛冶・細工の台の 3D の場面(Diegesis。任意)をクライアントで繋ぐ。Diegesis が無ければ何も読まない。2026-12-12。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CookStationSetup {

    private CookStationSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (ModList.get().isLoaded("diegesis")) event.enqueueWork(CookBehavior::register);
        if (ModList.get().isLoaded("diegesis")) event.enqueueWork(AlchBehavior::register);   // 調合の台も(2026-12-12)
        if (ModList.get().isLoaded("diegesis")) event.enqueueWork(ForgeBehavior::register);   // 鍛冶の台も(2026-12-12)
        if (ModList.get().isLoaded("diegesis")) event.enqueueWork(JewelBehavior::register);   // 細工の台も(2026-12-12)
    }
}
