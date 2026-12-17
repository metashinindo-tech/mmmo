package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * キャラを選ぶ画面を開く(サーバー → クライアント。ユラとの会話の chara:menu から。2026-11-29)。
 *
 * @param active 今使っている枠(0 から)
 * @param slots  枠ごとの中身(開いている枠の数だけ)
 */
public record CharacterStatePayload(int active, List<Slot> slots) implements CustomPacketPayload {

    /** 枠の中身。classId が空なら新しいキャラ(クラス無し)。 */
    public record Slot(String classId, String job, int level) {
        public static final StreamCodec<ByteBuf, Slot> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Slot::classId, ByteBufCodecs.stringUtf8(32), Slot::job, ByteBufCodecs.VAR_INT, Slot::level, Slot::new);
    }

    public static final Type<CharacterStatePayload> TYPE = new Type<>(Mmmo.id("character_state"));
    public static final StreamCodec<ByteBuf, CharacterStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CharacterStatePayload::active, Slot.CODEC.apply(ByteBufCodecs.list(Characters.MAX)), CharacterStatePayload::slots, CharacterStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
