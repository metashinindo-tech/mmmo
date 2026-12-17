package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 防壁系のスキルの膜(サーバー → 見ている人と本人。2026-12-08)。entity = 膜を纏う実体、style = Wards.Style、event = Wards の合図(SET など)、
 * ticks = 残りの長さ(SET)、count = 残りの枚数・牙の数、(dx, dy, dz) = 体の中心から見た向き(被弾・反射の相手)。
 */
public record WardPayload(int entity, int style, int event, int color, int ticks, int count, float dx, float dy, float dz) implements CustomPacketPayload {

    public static final Type<WardPayload> TYPE = new Type<>(Mmmo.id("ward"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WardPayload> CODEC = new StreamCodec<>() {
        @Override
        public WardPayload decode(RegistryFriendlyByteBuf buf) {
            return new WardPayload(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readInt(), buf.readVarInt(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, WardPayload p) {
            buf.writeVarInt(p.entity);
            buf.writeByte(p.style);
            buf.writeByte(p.event);
            buf.writeInt(p.color);
            buf.writeVarInt(p.ticks);
            buf.writeByte(p.count);
            buf.writeFloat(p.dx);
            buf.writeFloat(p.dy);
            buf.writeFloat(p.dz);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
