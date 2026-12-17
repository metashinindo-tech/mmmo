package com.mmmo.client;

import com.mmmo.Mmmo;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** 世界を出た時に、サーバーから届いた写しを空に戻す(次に入った時の最初の同期で知らせを出さないため)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ClientSession {

    private ClientSession() {}

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientQuests.reset();
        com.mmmo.client.fx.SlotReels.reset();
        com.mmmo.client.casino.CasinoFx.reset();
        com.mmmo.client.casino.TableRender.reset();
        com.mmmo.client.casino.PachinkoRender.reset();
        ClientGuild.reset();
        ClientPlayerRpg.reset();
        ClientMastery.reset();
        ClientPassives.reset();
        ClientParty.reset();
        ClientClan.reset();
        ClientDesaria.reset();
        ClientSkillLoadout.reset();
        ClientMapInfo.reset();
        ClientExplore.reset();
        com.mmmo.client.ui.hud.TownTitleHud.reset();
        com.mmmo.client.ui.menu.MenuScreen.clearWaypoint();
        ClientWallet.set(0L);
    }
}
