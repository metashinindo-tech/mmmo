package com.mmmo.casino;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** カジノでの合図(クライアント → サーバー)。kind は Casino.BUY(value = 買うコインの枚数)・PRIZE(景品の番号)・SPIN(賭けの枚数)・CLOSE。判定はサーバー。 */
public record CasinoActionPayload(int kind, int value) implements CustomPacketPayload {

    public static final Type<CasinoActionPayload> TYPE = new Type<>(Mmmo.id("casino_action"));
    public static final StreamCodec<FriendlyByteBuf, CasinoActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CasinoActionPayload::kind,
            ByteBufCodecs.VAR_INT, CasinoActionPayload::value,
            CasinoActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
