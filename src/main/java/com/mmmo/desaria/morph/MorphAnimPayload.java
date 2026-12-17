package com.mmmo.desaria.morph;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 変身した人の獣が技の動きを始める合図(move = 技の名前。通常攻撃は "attack")。本人と見ている人へ送る。 */
public record MorphAnimPayload(int entity, String move) implements CustomPacketPayload {
    public static final Type<MorphAnimPayload> TYPE = new Type<>(Mmmo.id("morph_anim"));
    public static final StreamCodec<ByteBuf, MorphAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MorphAnimPayload::entity,
            ByteBufCodecs.stringUtf8(32), MorphAnimPayload::move,
            MorphAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
