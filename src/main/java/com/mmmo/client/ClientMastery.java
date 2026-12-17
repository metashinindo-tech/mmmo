package com.mmmo.client;

import com.mmmo.playerclass.MasteryPayload;

/** サーバーから届いた本人の職の極め。状態の頁が読む。 */
public final class ClientMastery {

    private static volatile MasteryPayload current = MasteryPayload.EMPTY;

    private ClientMastery() {}

    public static void set(MasteryPayload payload) {
        current = payload;
    }

    public static MasteryPayload get() {
        return current;
    }

    /** 世界を出た時。 */
    public static void reset() {
        current = MasteryPayload.EMPTY;
    }
}
