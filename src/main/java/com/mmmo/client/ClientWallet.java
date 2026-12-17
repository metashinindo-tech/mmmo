package com.mmmo.client;

/** サーバーから届いた本人の所持金(表示用)。 */
public final class ClientWallet {

    private static volatile long vel;

    private ClientWallet() {}

    public static void set(long value) {
        vel = value;
    }

    public static long get() {
        return vel;
    }
}
