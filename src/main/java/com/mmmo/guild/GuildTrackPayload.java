package com.mmmo.guild;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 受けているギルドの依頼と進み(サーバー → クライアント。依頼者の指示 2026-11-17: ギルドの依頼も追跡に出す)。
 * 中身が変わった時だけ送る(Guild.onPlayerTick)。mine の value = 進み。描くのは client/ui/hud/QuestTrackerHud。
 */
public record GuildTrackPayload(List<GuildStatePayload.Req> mine) implements CustomPacketPayload {

    public static final Type<GuildTrackPayload> TYPE = new Type<>(Mmmo.id("guild_track"));

    public static final StreamCodec<FriendlyByteBuf, GuildTrackPayload> CODEC = new StreamCodec<>() {
        @Override
        public GuildTrackPayload decode(FriendlyByteBuf b) {
            List<GuildStatePayload.Req> mine = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) mine.add(GuildStatePayload.readReq(b));
            return new GuildTrackPayload(mine);
        }

        @Override
        public void encode(FriendlyByteBuf b, GuildTrackPayload p) {
            b.writeVarInt(p.mine().size());
            for (GuildStatePayload.Req r : p.mine()) GuildStatePayload.writeReq(b, r);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
