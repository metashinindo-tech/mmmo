package com.mmmo.world;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 舟の上の人 → サーバー: 舵と灯(world/AshFerry。変わった時に送る)。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param steer −1 右・0 まっすぐ・1 左(A/D)
 * @param lantern 灯を掲げている(右クリックを押している)
 */
public record FerryInputPayload(int steer, boolean lantern) implements CustomPacketPayload {

    public static final Type<FerryInputPayload> TYPE = new Type<>(Mmmo.id("ferry_input"));

    public static final StreamCodec<ByteBuf, FerryInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FerryInputPayload::steer, ByteBufCodecs.BOOL, FerryInputPayload::lantern, FerryInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
