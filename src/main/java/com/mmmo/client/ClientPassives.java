package com.mmmo.client;

import com.mmmo.passive.PassivePayload;

/** サーバーから届いた本人のパッシブ。パッシブの画面が読む。 */
public final class ClientPassives {

    private static volatile PassivePayload current = PassivePayload.EMPTY;

    private ClientPassives() {}

    public static void set(PassivePayload payload) {
        current = payload;
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof com.mmmo.client.ui.PassiveScreen s) s.refresh();
    }

    public static PassivePayload get() {
        return current;
    }

    public static void reset() {
        current = PassivePayload.EMPTY;
    }
}
