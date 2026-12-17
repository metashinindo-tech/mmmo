package com.mmmo.client;

import com.mmmo.guild.GuildStatePayload;
import com.mmmo.guild.GuildTrackPayload;
import java.util.List;

/** 受けているギルドの依頼と進み(サーバーから届いた物。追跡に出す。依頼者の指示 2026-11-17)。 */
public final class ClientGuild {

    private static volatile List<GuildStatePayload.Req> mine = List.of();

    private ClientGuild() {}

    public static void set(GuildTrackPayload p) {
        mine = List.copyOf(p.mine());
    }

    public static List<GuildStatePayload.Req> mine() {
        return mine;
    }

    /** 世界を出た時。 */
    public static void reset() {
        mine = List.of();
    }
}
