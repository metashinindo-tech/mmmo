package com.mmmo.title;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 本人の称号(サーバー → クライアント。称号の画面で出す)。total = 称号の全部の数(手に入れていない物は名前も出さない)。 */
public record TitleStatePayload(List<String> earned, String selected, int total) implements CustomPacketPayload {

    public static final TitleStatePayload EMPTY = new TitleStatePayload(List.of(), "", 0);
    public static final Type<TitleStatePayload> TYPE = new Type<>(Mmmo.id("title_state"));
    public static final StreamCodec<FriendlyByteBuf, TitleStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), TitleStatePayload::earned,
            ByteBufCodecs.STRING_UTF8, TitleStatePayload::selected,
            ByteBufCodecs.VAR_INT, TitleStatePayload::total,
            TitleStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
