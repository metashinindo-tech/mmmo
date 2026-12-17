package com.mmmo.mob.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** サーバー → 近くの人: 敵の技のエフェクトを 1 つ出す(client/fx/MobFxClient)。形を変えたら ModNetwork.VERSION を上げる。 */
public record MobFxPayload(MobFx.Kind kind, double x, double y, double z, float yaw, float size, int color) implements CustomPacketPayload {

    public static final Type<MobFxPayload> TYPE = new Type<>(Mmmo.id("mob_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MobFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public MobFxPayload decode(RegistryFriendlyByteBuf buf) {
            return new MobFxPayload(MobFx.Kind.byOrdinal(buf.readByte()), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, MobFxPayload p) {
            buf.writeByte(p.kind.ordinal());
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.size);
            buf.writeInt(p.color);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
