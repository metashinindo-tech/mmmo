package com.mmmo.loot;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 箱の画面の「まとめて入れる」の合図(クライアント → サーバー: BoxStack.stack)。 */
public record BoxStackPayload() implements CustomPacketPayload {

    public static final BoxStackPayload INSTANCE = new BoxStackPayload();
    public static final Type<BoxStackPayload> TYPE = new Type<>(Mmmo.id("box_stack"));
    public static final StreamCodec<ByteBuf, BoxStackPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
