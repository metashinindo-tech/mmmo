package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** キャラを選ぶ画面で選んだ枠(クライアント → サーバー。判定はサーバー: Characters.select。2026-11-29)。 */
public record CharacterSelectPayload(int slot) implements CustomPacketPayload {

    public static final Type<CharacterSelectPayload> TYPE = new Type<>(Mmmo.id("character_select"));
    public static final StreamCodec<ByteBuf, CharacterSelectPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CharacterSelectPayload::slot, CharacterSelectPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
