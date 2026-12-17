package com.mmmo.client;

import com.mmmo.world.FortStatePayload;
import com.mmmo.world.Forts;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldLayout;
import javax.annotation.Nullable;
import net.minecraft.world.entity.player.Player;

/** 砦と攻城戦の写し(砦の画面・地図・転移の目安。判定はサーバー)。 */
public final class ClientForts {

    private static FortStatePayload state = FortStatePayload.EMPTY;
    private static int stamp;

    private ClientForts() {}

    public static void set(FortStatePayload p) {
        state = p;
        stamp++;
    }

    public static FortStatePayload get() {
        return state;
    }

    /** 変わるたびに増える(画面の作り直しの目安)。 */
    public static int stamp() {
        return stamp;
    }

    @Nullable
    public static FortStatePayload.Entry of(String fort) {
        for (FortStatePayload.Entry e : state.forts()) if (e.id().equals(fort)) return e;
        return null;
    }

    /** 自分のクランの砦(無ければ null)。 */
    @Nullable
    public static WorldLayout.Fort home() {
        return state.home().isEmpty() ? null : Forts.byId(state.home());
    }

    /** 自分のクランの砦の中庭に居るか(そこから転移できる)。 */
    public static boolean atHome(@Nullable Player p) {
        WorldLayout.Fort f = home();
        return p != null && f != null && p.level().dimension() == ModDimensions.WORLD && Forts.inYard(f, p.getX(), p.getY(), p.getZ());
    }
}
