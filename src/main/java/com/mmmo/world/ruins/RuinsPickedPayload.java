package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 遺跡で選んだ物の番号(クライアント → サーバー。判定はサーバー: Ruins.picked)。 */
public record RuinsPickedPayload(int index) implements CustomPacketPayload {

    public static final Type<RuinsPickedPayload> TYPE = new Type<>(Mmmo.id("ruins_picked"));
    public static final StreamCodec<ByteBuf, RuinsPickedPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RuinsPickedPayload::index, RuinsPickedPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
