package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * クランの合図(クライアント → サーバー)。判定はサーバー(Clans.act)。
 *
 * @param kind   行い(下の定数)
 * @param target 相手のプレイヤー(招待・追放・譲渡)か、クランの ID(承諾・拒否)。要らない行いでは自分
 * @param name   作る時のクランの名前(他の行いでは "")
 */
public record ClanActionPayload(int kind, UUID target, String name) implements CustomPacketPayload {

    public static final int CREATE = 0, INVITE = 1, ACCEPT = 2, DECLINE = 3, LEAVE = 4, KICK = 5, DISBAND = 6, PROMOTE = 7, OFFICER = 8, EMBLEM = 9;   // OFFICER: 副リーダーにする / 外す。EMBLEM: name = "形,色"(2026-11-23)

    public static final Type<ClanActionPayload> TYPE = new Type<>(Mmmo.id("clan_action"));

    public static final StreamCodec<FriendlyByteBuf, ClanActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClanActionPayload::kind,
            UUIDUtil.STREAM_CODEC, ClanActionPayload::target,
            ByteBufCodecs.stringUtf8(64), ClanActionPayload::name,
            ClanActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
