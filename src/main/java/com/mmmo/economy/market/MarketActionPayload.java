package com.mmmo.economy.market;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 交易場の合図(クライアント → サーバー)。OPEN = 開く・更新、LIST = 持ち物の枠 slot を price で出品、BUY・CANCEL = 出品 id を買う・取り下げる。判定はサーバー(Market)。 */
public record MarketActionPayload(int kind, long id, int slot, long price) implements CustomPacketPayload {

    public static final int OPEN = 0, LIST = 1, BUY = 2, CANCEL = 3;

    public static final Type<MarketActionPayload> TYPE = new Type<>(Mmmo.id("market_action"));
    public static final StreamCodec<ByteBuf, MarketActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MarketActionPayload::kind,
            ByteBufCodecs.VAR_LONG, MarketActionPayload::id,
            ByteBufCodecs.VAR_INT, MarketActionPayload::slot,
            ByteBufCodecs.VAR_LONG, MarketActionPayload::price,
            MarketActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
