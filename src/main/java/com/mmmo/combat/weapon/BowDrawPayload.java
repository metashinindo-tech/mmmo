package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 弓の溜め射ちの合図(クライアント → サーバー)。down = 押した / 離した。判定はサーバー(BowCharge)。 */
public record BowDrawPayload(boolean down) implements CustomPacketPayload {

    public static final Type<BowDrawPayload> TYPE = new Type<>(Mmmo.id("bow_draw"));
    public static final StreamCodec<FriendlyByteBuf, BowDrawPayload> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, BowDrawPayload::down, BowDrawPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
