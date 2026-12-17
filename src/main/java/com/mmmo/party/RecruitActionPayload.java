package com.mmmo.party;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 募集の掲示板の合図(クライアント → サーバー: Recruits.act)。OPEN = 一覧を求める、POST = a 目的・b 場所で掲げる、CANCEL = 取り下げる、JOIN = a の人の募集に入る。 */
public record RecruitActionPayload(int action, String a, String b) implements CustomPacketPayload {

    public static final int OPEN = 0, POST = 1, CANCEL = 2, JOIN = 3, REFRESH = 4;
    public static final Type<RecruitActionPayload> TYPE = new Type<>(Mmmo.id("recruit_action"));
    public static final StreamCodec<ByteBuf, RecruitActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RecruitActionPayload::action, ByteBufCodecs.stringUtf8(64), RecruitActionPayload::a, ByteBufCodecs.stringUtf8(64), RecruitActionPayload::b, RecruitActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
