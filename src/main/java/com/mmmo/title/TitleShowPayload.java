package com.mmmo.title;

import com.mmmo.Mmmo;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** あるプレイヤーの頭上の称号(サーバー → 全員。空 = 出さない)。頭上の名札の上に描く(client/TitleNameTag)。 */
public record TitleShowPayload(UUID player, String id) implements CustomPacketPayload {

    public static final Type<TitleShowPayload> TYPE = new Type<>(Mmmo.id("title_show"));
    public static final StreamCodec<FriendlyByteBuf, TitleShowPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TitleShowPayload::player,
            ByteBufCodecs.STRING_UTF8, TitleShowPayload::id,
            TitleShowPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
