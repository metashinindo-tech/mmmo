package com.mmmo.loot;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 自分だけが拾える落とし物が出た(サーバー → 拾える本人のクライアント)。落とし物の実体の番号。光らせるのは client/fx/OwnDropGlow。 */
public record OwnDropPayload(int entityId) implements CustomPacketPayload {

    public static final Type<OwnDropPayload> TYPE = new Type<>(Mmmo.id("own_drop"));
    public static final StreamCodec<ByteBuf, OwnDropPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, OwnDropPayload::entityId, OwnDropPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
