package com.mmmo.quirk;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 覚えた奇行スキルと、奇行スキルの全部の数(サーバー → クライアント。メニューのスキルの頁の「奇行」で出す)。 */
public record QuirkPayload(List<String> learned, int total) implements CustomPacketPayload {

    public static final QuirkPayload EMPTY = new QuirkPayload(List.of(), 0);
    public static final Type<QuirkPayload> TYPE = new Type<>(Mmmo.id("quirks"));
    public static final StreamCodec<FriendlyByteBuf, QuirkPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), QuirkPayload::learned,
            ByteBufCodecs.VAR_INT, QuirkPayload::total,
            QuirkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
