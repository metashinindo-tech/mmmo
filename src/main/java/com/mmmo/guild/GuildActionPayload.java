package com.mmmo.guild;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 掲示板での合図(クライアント → サーバー)。kind は Guild.ACCEPT など。ACCEPT = 掲示板の番号、REPORT・ABANDON = 受けた依頼の番号、EXCHANGE = 交換の品の番号。 */
public record GuildActionPayload(int kind, int index) implements CustomPacketPayload {

    public static final Type<GuildActionPayload> TYPE = new Type<>(Mmmo.id("guild_action"));
    public static final StreamCodec<FriendlyByteBuf, GuildActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GuildActionPayload::kind,
            ByteBufCodecs.VAR_INT, GuildActionPayload::index,
            GuildActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
