package com.mmmo.desaria;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 陣の見た目(client/fx/DomainRender)。serial = 陣の番号、owner = 持ち主の実体の番号(ルールは持ち主に付いて動く)、
 * ticksLeft = 残り(0 = 消えた)、wish = Wish の番号。近く(SEND_RANGE)の人へ、張った時と FX_EVERY ごとに送る。
 */
public record DomainFxPayload(int serial, int owner, double x, double y, double z, float radius, int wish, int color, int ticksLeft, boolean rule)
        implements CustomPacketPayload {

    public static final Type<DomainFxPayload> TYPE = new Type<>(Mmmo.id("domain_fx"));
    public static final StreamCodec<FriendlyByteBuf, DomainFxPayload> CODEC = StreamCodec.of(DomainFxPayload::write, DomainFxPayload::read);

    private static void write(FriendlyByteBuf b, DomainFxPayload p) {
        b.writeVarInt(p.serial);
        b.writeVarInt(p.owner);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.radius);
        b.writeVarInt(p.wish);
        b.writeInt(p.color);
        b.writeVarInt(p.ticksLeft);
        b.writeBoolean(p.rule);
    }

    private static DomainFxPayload read(FriendlyByteBuf b) {
        return new DomainFxPayload(b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readVarInt(), b.readInt(), b.readVarInt(), b.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
