package com.mmmo.client;

import com.mmmo.world.MapInfoPayload;

/** サーバーから届いた、全体地図に出す情報の写し(地域・狩場のレベル・施設)。 */
public final class ClientMapInfo {

    private static volatile MapInfoPayload info = MapInfoPayload.EMPTY;

    private ClientMapInfo() {}

    public static void set(MapInfoPayload payload) {
        info = payload;
    }

    public static MapInfoPayload get() {
        return info;
    }

    /** 世界を出た時。 */
    public static void reset() {
        info = MapInfoPayload.EMPTY;
    }
}
