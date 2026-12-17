package com.mmmo.mob.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** サーバー → 近くの人: 引き寄せる場を始める(mob/fx/Pull。クライアントが自分の体を毎 tick 寄せる)。形を変えたら ModNetwork.VERSION を上げる。 */
public record PullPayload(double x, double y, double z, float radius, float strength, int ticks) implements CustomPacketPayload {

    public static final Type<PullPayload> TYPE = new Type<>(Mmmo.id("pull"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PullPayload> CODEC = new StreamCodec<>() {
        @Override
        public PullPayload decode(RegistryFriendlyByteBuf buf) {
            return new PullPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, PullPayload p) {
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.radius);
            buf.writeFloat(p.strength);
            buf.writeVarInt(p.ticks);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
