package com.mmmo.economy.trade;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 取引の画面のヴェルと確定(サーバー → クライアント)。mine = 自分、theirs = 相手。problem = 前の確定が外れた訳(言語のキー。無ければ "")。 */
public record TradeStatePayload(long mine, long theirs, boolean mineReady, boolean theirsReady, String problem) implements CustomPacketPayload {

    public static final Type<TradeStatePayload> TYPE = new Type<>(Mmmo.id("trade_state"));
    public static final StreamCodec<ByteBuf, TradeStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, TradeStatePayload::mine,
            ByteBufCodecs.VAR_LONG, TradeStatePayload::theirs,
            ByteBufCodecs.BOOL, TradeStatePayload::mineReady,
            ByteBufCodecs.BOOL, TradeStatePayload::theirsReady,
            ByteBufCodecs.STRING_UTF8, TradeStatePayload::problem,
            TradeStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
