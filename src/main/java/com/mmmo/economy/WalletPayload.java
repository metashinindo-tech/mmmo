package com.mmmo.economy;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 所持金(サーバー → 本人のクライアント)。表示用。 */
public record WalletPayload(long vel) implements CustomPacketPayload {

    public static final Type<WalletPayload> TYPE = new Type<>(Mmmo.id("wallet"));
    public static final StreamCodec<FriendlyByteBuf, WalletPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, WalletPayload::vel, WalletPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
