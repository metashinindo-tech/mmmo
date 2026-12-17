package com.mmmo.combat.hit;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** ダメージ数値(サーバー → クライアント)。位置は受けた実体の頭の上。kind は DamageNumbers.Kind の番号。 */
public record DamageNumberPayload(int target, double x, double y, double z, float amount, int kind) implements CustomPacketPayload {

    public static final Type<DamageNumberPayload> TYPE = new Type<>(Mmmo.id("damage_number"));

    public static final StreamCodec<FriendlyByteBuf, DamageNumberPayload> CODEC = new StreamCodec<>() {
        @Override
        public DamageNumberPayload decode(FriendlyByteBuf buf) {
            return new DamageNumberPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readByte());
        }

        @Override
        public void encode(FriendlyByteBuf buf, DamageNumberPayload p) {
            buf.writeVarInt(p.target());
            buf.writeDouble(p.x());
            buf.writeDouble(p.y());
            buf.writeDouble(p.z());
            buf.writeFloat(p.amount());
            buf.writeByte(p.kind());
        }
    };

    public DamageNumbers.Kind kindEnum() {
        DamageNumbers.Kind[] all = DamageNumbers.Kind.values();
        return kind >= 0 && kind < all.length ? all[kind] : DamageNumbers.Kind.DEALT;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
