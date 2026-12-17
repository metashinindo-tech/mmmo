package com.mmmo.client;

import java.util.Set;

/** 見つけた発見地点の写し(全体地図の表示用。判定はサーバー)。 */
public final class ClientExplore {

    private static Set<String> found = Set.of();

    private ClientExplore() {}

    public static void set(java.util.List<String> ids) {
        found = Set.copyOf(ids);
    }

    public static boolean found(String id) {
        return found.contains(id);
    }

    public static void reset() {
        found = Set.of();
    }
}
