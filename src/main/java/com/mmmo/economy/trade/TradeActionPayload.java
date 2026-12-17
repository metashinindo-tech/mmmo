package com.mmmo.economy.trade;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 取引の画面の合図(クライアント → サーバー)。MONEY = 出すヴェルを amount に、READY = 確定を切り替える。判定はサーバー(Trade)。 */
public record TradeActionPayload(int kind, long amount) implements CustomPacketPayload {

    public static final int MONEY = 0, READY = 1;

    public static final Type<TradeActionPayload> TYPE = new Type<>(Mmmo.id("trade_action"));
    public static final StreamCodec<ByteBuf, TradeActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TradeActionPayload::kind,
            ByteBufCodecs.VAR_LONG, TradeActionPayload::amount,
            TradeActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
