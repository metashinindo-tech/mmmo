package com.mmmo.skill.summon;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 召喚士の号令の合図(左クリック。武器を持たない時。クライアント → サーバー)。判定はサーバー(Summons.order)。 */
public record SummonOrderPayload() implements CustomPacketPayload {

    public static final SummonOrderPayload INSTANCE = new SummonOrderPayload();
    public static final Type<SummonOrderPayload> TYPE = new Type<>(Mmmo.id("summon_order"));
    public static final StreamCodec<ByteBuf, SummonOrderPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
