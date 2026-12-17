package com.mmmo.npc;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 会話の選択(クライアント → サーバー)。index = 見せた選択肢の番号、-1 = 閉じた(選択肢の無い場面の「次へ」も -1)。 */
public record DialogueChoicePayload(int index) implements CustomPacketPayload {

    public static final Type<DialogueChoicePayload> TYPE = new Type<>(Mmmo.id("dialogue_choice"));
    public static final StreamCodec<FriendlyByteBuf, DialogueChoicePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, DialogueChoicePayload::index, DialogueChoicePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
