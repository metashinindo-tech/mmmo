package com.mmmo.loot;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 持ち物を並べ替える合図(持ち物(E)の「並べ替え」のボタン。クライアント → サーバー: InventorySort.sort)。 */
public record InventorySortPayload() implements CustomPacketPayload {

    public static final InventorySortPayload INSTANCE = new InventorySortPayload();
    public static final Type<InventorySortPayload> TYPE = new Type<>(Mmmo.id("inventory_sort"));
    public static final StreamCodec<ByteBuf, InventorySortPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
