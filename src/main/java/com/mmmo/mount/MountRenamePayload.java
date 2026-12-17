package com.mmmo.mount;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 馬の画面で名前を付けた(クライアント → サーバー)。判定はサーバー(Mounts.rename: 開いている馬の画面の馬だけ。長さは MountRules.NAME_MAX まで)。 */
public record MountRenamePayload(String name) implements CustomPacketPayload {

    public static final Type<MountRenamePayload> TYPE = new Type<>(Mmmo.id("mount_rename"));
    public static final StreamCodec<FriendlyByteBuf, MountRenamePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), MountRenamePayload::name, MountRenamePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
