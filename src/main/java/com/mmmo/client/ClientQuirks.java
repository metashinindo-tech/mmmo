package com.mmmo.client;

import com.mmmo.quirk.QuirkPayload;

/** サーバーから届いた本人の奇行スキル(表示用)。 */
public final class ClientQuirks {

    private static volatile QuirkPayload state = QuirkPayload.EMPTY;

    private ClientQuirks() {}

    public static void set(QuirkPayload p) {
        state = p;
    }

    public static QuirkPayload get() {
        return state;
    }
}
