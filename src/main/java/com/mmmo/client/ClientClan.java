package com.mmmo.client;

import com.mmmo.party.ClanStatePayload;

/** サーバーから届いたクランの写し(メニューのクランの頁が読む)。 */
public final class ClientClan {

    private static volatile ClanStatePayload state = ClanStatePayload.EMPTY;
    /** 変わるたびに増える(開いている画面が作り直しに使う)。 */
    private static volatile int stamp;

    private ClientClan() {}

    public static void set(ClanStatePayload payload) {
        state = payload;
        stamp++;
    }

    public static ClanStatePayload get() {
        return state;
    }

    public static int stamp() {
        return stamp;
    }

    /** 世界を出た時。 */
    public static void reset() {
        state = ClanStatePayload.EMPTY;
        stamp++;
    }
}
