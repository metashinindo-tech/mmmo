package com.mmmo.quest;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** メニューの依頼の頁のボタン(クライアント → サーバー)。ACCEPT = 勧められた依頼を受ける、ABANDON = 受けている依頼をやめる。判定はサーバー(QuestRunner)。 */
public record QuestActionPayload(int action, String id) implements CustomPacketPayload {

    public static final int ACCEPT = 0, ABANDON = 1;

    public static final Type<QuestActionPayload> TYPE = new Type<>(Mmmo.id("quest_action"));
    public static final StreamCodec<FriendlyByteBuf, QuestActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QuestActionPayload::action, ByteBufCodecs.STRING_UTF8, QuestActionPayload::id, QuestActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
