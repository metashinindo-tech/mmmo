package com.mmmo.npc;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 会話の1場面(サーバー → クライアント)。text が空なら会話を閉じる。choices は見せる選択肢の文のキー(選ぶと番号を送り返す)。
 * 選択肢が無い場面は「次へ」で閉じる。reward = 受ける選択肢がある時の依頼の報酬「経験値,ヴェル」(無ければ空。受ける前に見せる: 依頼者の指示 2026-11-21)。
 */
public record DialoguePayload(String npc, String text, List<String> choices, String reward) implements CustomPacketPayload {

    public static final Type<DialoguePayload> TYPE = new Type<>(Mmmo.id("dialogue"));
    public static final StreamCodec<FriendlyByteBuf, DialoguePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, DialoguePayload::npc, ByteBufCodecs.STRING_UTF8, DialoguePayload::text,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(8)), DialoguePayload::choices, ByteBufCodecs.STRING_UTF8, DialoguePayload::reward, DialoguePayload::new);

    public static DialoguePayload close() {
        return new DialoguePayload("", "", List.of(), "");
    }

    public boolean closing() {
        return text.isEmpty();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
