package com.mmmo.client;

import com.mmmo.party.PartyStatePayload;
import com.mmmo.party.PartyVitalsPayload;
import java.util.UUID;

/** サーバーから届いたパーティの写し(顔ぶれと、仲間の動く値)。HUD の仲間の枠・仲間の頁・全体地図が読む。 */
public final class ClientParty {

    private static volatile PartyStatePayload state = PartyStatePayload.EMPTY;
    private static volatile PartyVitalsPayload vitals = PartyVitalsPayload.EMPTY;
    /** 顔ぶれが変わるたびに増える(開いている画面が作り直しに使う)。 */
    private static volatile int stamp;

    private ClientParty() {}

    public static void set(PartyStatePayload payload) {
        state = payload;
        if (!payload.inParty()) vitals = PartyVitalsPayload.EMPTY;
        stamp++;
    }

    public static void setVitals(PartyVitalsPayload payload) {
        boolean was = selfDownedTicks() >= 0;
        vitals = payload;
        // 自分の戦闘不能が変わったら、開いている仲間の頁を作り直す(「町へ帰還」のボタン)
        if (was != (selfDownedTicks() >= 0)) stamp++;
    }

    /** 自分の戦闘不能の残り(tick)。戦闘不能でなければ -1。 */
    public static int selfDownedTicks() {
        net.minecraft.client.player.LocalPlayer me = net.minecraft.client.Minecraft.getInstance().player;
        PartyVitalsPayload.Vital v = me == null ? null : vital(me.getUUID());
        return v == null ? -1 : v.downedTicks();
    }

    public static PartyStatePayload get() {
        return state;
    }

    public static int stamp() {
        return stamp;
    }

    /** 仲間の動く値。届いていない(居ない)仲間は null。 */
    public static PartyVitalsPayload.Vital vital(UUID id) {
        for (PartyVitalsPayload.Vital v : vitals.vitals()) if (v.id().equals(id)) return v;
        return null;
    }

    /** 世界を出た時。 */
    public static void reset() {
        state = PartyStatePayload.EMPTY;
        vitals = PartyVitalsPayload.EMPTY;
        stamp++;
    }
}
