package com.mmmo.world;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 砦の破壊モード(world/FortBuild)。クライアント → サーバー: 切り替えの合図(on は見ない)。サーバー → 本人: 今入っているか。
 * 形を変えたら ModNetwork.VERSION を上げる。
 */
public record FortBuildPayload(boolean on) implements CustomPacketPayload {

    public static final Type<FortBuildPayload> TYPE = new Type<>(Mmmo.id("fort_build"));
    public static final StreamCodec<ByteBuf, FortBuildPayload> CODEC = ByteBufCodecs.BOOL.map(FortBuildPayload::new, FortBuildPayload::on);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
