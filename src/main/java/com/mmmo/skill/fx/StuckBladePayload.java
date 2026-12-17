package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;

/**
 * 投刃士の刺さった刃の見た目(2026-11-25)。entity に owner の刃が刺さった(add)・抜けた(!add)。seed = 刺さる高さと向きの種。
 * ticks = 自然に抜けるまで(届かなかった時もクライアントで消える)。描くのは client/fx/StuckBlades。
 */
public record StuckBladePayload(int entity, int owner, boolean add, int seed, int ticks) implements CustomPacketPayload {
    public static final Type<StuckBladePayload> TYPE = new Type<>(Mmmo.id("stuck_blade"));
    public static final StreamCodec<ByteBuf, StuckBladePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StuckBladePayload::entity,
            ByteBufCodecs.VAR_INT, StuckBladePayload::owner,
            ByteBufCodecs.BOOL, StuckBladePayload::add,
            ByteBufCodecs.VAR_INT, StuckBladePayload::seed,
            ByteBufCodecs.VAR_INT, StuckBladePayload::ticks,
            StuckBladePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
