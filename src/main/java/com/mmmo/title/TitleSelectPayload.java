package com.mmmo.title;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 頭上に出す称号を選ぶ合図(クライアント → サーバー。空 = 外す)。判定はサーバー(Titles.select)。 */
public record TitleSelectPayload(String id) implements CustomPacketPayload {

    public static final Type<TitleSelectPayload> TYPE = new Type<>(Mmmo.id("title_select"));
    public static final StreamCodec<FriendlyByteBuf, TitleSelectPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, TitleSelectPayload::id, TitleSelectPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
