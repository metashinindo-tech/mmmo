package com.mmmo.world;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → 灰に沈む王を倒した時に近くに居た人: 終わりの演出(client/ui/hud/AshEnding。時間割は ui/AshEndingTimeline)。
 * 形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param x 王の足元
 * @param y 王の足元
 * @param z 王の足元
 * @param yaw 王の向き(度)
 */
public record AshEndingPayload(double x, double y, double z, float yaw) implements CustomPacketPayload {

    public static final Type<AshEndingPayload> TYPE = new Type<>(Mmmo.id("ash_ending"));

    public static final StreamCodec<ByteBuf, AshEndingPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, AshEndingPayload::x, ByteBufCodecs.DOUBLE, AshEndingPayload::y, ByteBufCodecs.DOUBLE, AshEndingPayload::z,
            ByteBufCodecs.FLOAT, AshEndingPayload::yaw, AshEndingPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
