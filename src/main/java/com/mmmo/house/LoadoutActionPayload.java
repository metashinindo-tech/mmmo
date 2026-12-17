package com.mmmo.house;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 組み替え台の合図(クライアント → サーバー): set 番目の組と着替える。判定はサーバー(Loadouts.act)。 */
public record LoadoutActionPayload(BlockPos pos, int set) implements CustomPacketPayload {

    public static final Type<LoadoutActionPayload> TYPE = new Type<>(Mmmo.id("loadout_action"));
    public static final StreamCodec<ByteBuf, LoadoutActionPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LoadoutActionPayload::pos,
            ByteBufCodecs.VAR_INT, LoadoutActionPayload::set,
            LoadoutActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
