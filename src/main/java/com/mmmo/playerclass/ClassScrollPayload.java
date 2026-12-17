package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 転職の巻物で選んだ基本クラス(クライアント → サーバー。判定はサーバー: ClassScroll.change)。 */
public record ClassScrollPayload(String classId) implements CustomPacketPayload {

    public static final Type<ClassScrollPayload> TYPE = new Type<>(Mmmo.id("class_scroll"));
    public static final StreamCodec<ByteBuf, ClassScrollPayload> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), ClassScrollPayload::classId, ClassScrollPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
