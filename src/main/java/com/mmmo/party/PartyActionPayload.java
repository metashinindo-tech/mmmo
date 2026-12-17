package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * パーティの合図(クライアント → サーバー)。ボタンは合図だけを送り、判定はサーバー(Parties.act)。
 *
 * @param kind   行い(下の定数)
 * @param target 相手(招待する人・誘い主・追放する人・次のリーダー)。要らない行いでは自分
 */
public record PartyActionPayload(int kind, UUID target) implements CustomPacketPayload {

    public static final int INVITE = 0, ACCEPT = 1, DECLINE = 2, LEAVE = 3, KICK = 4, PROMOTE = 5;
    /** 戦闘不能の本人が、蘇生を待たずに町へ帰還する。 */
    public static final int GIVE_UP = 6;

    public static final Type<PartyActionPayload> TYPE = new Type<>(Mmmo.id("party_action"));

    public static final StreamCodec<FriendlyByteBuf, PartyActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PartyActionPayload::kind,
            UUIDUtil.STREAM_CODEC, PartyActionPayload::target,
            PartyActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
