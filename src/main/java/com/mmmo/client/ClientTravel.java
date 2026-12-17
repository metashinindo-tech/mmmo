package com.mmmo.client;

import com.mmmo.world.ModDimensions;
import com.mmmo.world.TravelPoints;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.world.entity.player.Player;

/** 訪れた転移地点の写し(表示と、押せるかの目安。判定はサーバー)。 */
public final class ClientTravel {

    private static Set<String> visited = Set.of();

    private ClientTravel() {}

    public static void set(java.util.List<String> ids) {
        visited = Set.copyOf(ids);
    }

    public static boolean visited(String id) {
        return visited.contains(id);
    }

    /** 今そばに居る、訪れた転移地点(転移の出発点)。無ければ null。 */
    @Nullable
    public static TravelPoints.Point here(@Nullable Player p) {
        if (p == null || p.level().dimension() != ModDimensions.WORLD) return null;
        TravelPoints.Point pt = TravelPoints.near(p.getX(), p.getY(), p.getZ(), TravelPoints.USE_RANGE);
        return pt != null && visited(pt.id()) ? pt : null;
    }
}
