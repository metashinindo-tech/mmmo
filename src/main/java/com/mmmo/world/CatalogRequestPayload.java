package com.mmmo.world;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 目録を開く合図(メニューの「目録」のボタン。クライアント → サーバー)。サーバーは Catalog.build を RecordPayload で返す。 */
public record CatalogRequestPayload() implements CustomPacketPayload {

    public static final CatalogRequestPayload INSTANCE = new CatalogRequestPayload();
    public static final Type<CatalogRequestPayload> TYPE = new Type<>(Mmmo.id("catalog_request"));
    public static final StreamCodec<ByteBuf, CatalogRequestPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
