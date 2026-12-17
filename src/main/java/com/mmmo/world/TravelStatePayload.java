package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 訪れた転移地点(サーバー → 本人のクライアント)。入った時と、増えた時。 */
public record TravelStatePayload(List<String> visited) implements CustomPacketPayload {

    public static final Type<TravelStatePayload> TYPE = new Type<>(Mmmo.id("travel_state"));
    public static final StreamCodec<FriendlyByteBuf, TravelStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), TravelStatePayload::visited, TravelStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
