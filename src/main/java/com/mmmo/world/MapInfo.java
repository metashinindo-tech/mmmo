package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 全体地図に出す情報を定義から集めて、本人へ送る(地域の推奨レベル、狩場の敵のレベル、役目のある NPC の場所)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class MapInfo {

    /** 生産台の印の種類の頭。 */
    public static final String CRAFT = "craft_";

    private MapInfo() {}

    public static MapInfoPayload build() {
        List<MapInfoPayload.Region> regions = new ArrayList<>();
        new TreeMap<>(Regions.LOADER.all()).forEach((id, r) -> regions.add(new MapInfoPayload.Region(id.getPath(), r.levelMin(), r.levelMax())));
        List<MapInfoPayload.Poi> pois = new ArrayList<>();
        for (WorldLayout.Zone zone : WorldLayout.ZONES) {
            SpawnTable table = Spawner.LOADER.get(Mmmo.id(zone.id()));
            int min = 0, max = 0;
            if (table != null) {
                for (SpawnTable.Entry e : table.entries()) {
                    min = min == 0 ? e.levelMin() : Math.min(min, e.levelMin());
                    max = Math.max(max, e.levelMax());
                }
            }
            pois.add(new MapInfoPayload.Poi(MapInfoPayload.ZONE, zone.id(), zone.x(), zone.z(), min, max));
        }
        new TreeMap<ResourceLocation, NpcDef>(NpcDefs.LOADER.all()).forEach((id, npc) -> {
            if (!npc.role().isEmpty()) pois.add(new MapInfoPayload.Poi(npc.role(), id.getPath(), npc.x(), npc.z(), 0, 0));
        });
        // 生産台(依頼者の指示 2026-11-25「地図で確認できるように」)。種類 = craft_<系統>、id = 系統
        for (CraftSites.Station s : CraftSites.all()) pois.add(new MapInfoPayload.Poi(CRAFT + s.line().getSerializedName(), s.line().getSerializedName(), s.x(), s.z(), 0, 0));
        return new MapInfoPayload(regions, pois);
    }

    /** 入った時(player あり)と /reload の時(全員)。 */
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        MapInfoPayload payload = build();
        FacilityFrontsPayload fronts = FacilityFrontsPayload.build();      // 施設の入口の浮き文字(2026-11-25)
        if (event.getPlayer() != null) {
            PacketDistributor.sendToPlayer(event.getPlayer(), payload);
            PacketDistributor.sendToPlayer(event.getPlayer(), fronts);
        } else for (ServerPlayer p : event.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(p, payload);
            PacketDistributor.sendToPlayer(p, fronts);
        }
    }
}
