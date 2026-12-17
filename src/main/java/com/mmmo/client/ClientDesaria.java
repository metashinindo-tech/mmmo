package com.mmmo.client;

import com.mmmo.desaria.DesariaPayload;

/** サーバーから届いたデザリアの写し(メニューのデザリアの頁が読む)。 */
public final class ClientDesaria {

    private static volatile DesariaPayload state = DesariaPayload.EMPTY;
    /** 変わるたびに増える(開いている画面が作り直しに使う)。 */
    private static volatile int stamp;

    private ClientDesaria() {}

    public static void set(DesariaPayload payload) {
        state = payload;
        stamp++;
    }

    public static DesariaPayload get() {
        return state;
    }

    public static int stamp() {
        return stamp;
    }

    /** 世界を出た時。 */
    public static void reset() {
        state = DesariaPayload.EMPTY;
        stamp++;
    }
}
