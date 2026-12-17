package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** ステータスへ点を振る合図(クライアント → サーバー)。判定はサーバー(Progression.allocate)。stat は Stat の番号。 */
public record AllocateStatPayload(int stat, int amount) implements CustomPacketPayload {

    public static final Type<AllocateStatPayload> TYPE = new Type<>(Mmmo.id("allocate_stat"));
    public static final StreamCodec<FriendlyByteBuf, AllocateStatPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AllocateStatPayload::stat,
            ByteBufCodecs.VAR_INT, AllocateStatPayload::amount,
            AllocateStatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
