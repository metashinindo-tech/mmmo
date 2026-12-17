package com.mmmo.client;

import com.mmmo.title.TitleStatePayload;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** サーバーから届いた称号: 本人の記録(称号の画面用)と、みんなの頭上の称号(頭上の名札用)。 */
public final class ClientTitles {

    private static volatile TitleStatePayload state = TitleStatePayload.EMPTY;
    private static volatile int stamp;
    private static final Map<UUID, String> SHOWN = new ConcurrentHashMap<>();

    private ClientTitles() {}

    public static void set(TitleStatePayload p) {
        state = p;
        stamp++;
    }

    public static TitleStatePayload get() {
        return state;
    }

    /** 届くたびに変わる数(画面の作り直し用)。 */
    public static int stamp() {
        return stamp;
    }

    public static void show(UUID player, String id) {
        if (id.isEmpty()) SHOWN.remove(player);
        else SHOWN.put(player, id);
    }

    /** そのプレイヤーの頭上の称号(無ければ空)。 */
    public static String of(UUID player) {
        return SHOWN.getOrDefault(player, "");
    }
}
