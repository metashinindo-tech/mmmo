package com.mmmo.world;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 転移の合図(クライアント → サーバー)。行き先の転移地点の名前だけ。判定はサーバー(Travel.travel)。 */
public record TravelPayload(String target) implements CustomPacketPayload {

    public static final Type<TravelPayload> TYPE = new Type<>(Mmmo.id("travel"));
    public static final StreamCodec<FriendlyByteBuf, TravelPayload> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, TravelPayload::target, TravelPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
