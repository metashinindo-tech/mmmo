package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 見つけた発見地点(サーバー → 本人のクライアント)。入った時と、増えた時。 */
public record ExplorePayload(List<String> found) implements CustomPacketPayload {

    public static final Type<ExplorePayload> TYPE = new Type<>(Mmmo.id("explore"));
    public static final StreamCodec<FriendlyByteBuf, ExplorePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ExplorePayload::found, ExplorePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
