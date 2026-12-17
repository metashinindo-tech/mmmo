package com.mmmo.desaria;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * 武具型の顕現の「異次元の裂け目」の演出(サーバー → 近くの人。依頼者の指示 2026-11-19)。見た目は client/fx/ArmsRiftRender。
 * owner = 持ち主の実体の番号、summon = 呼び出す(false = しまう)、stack = 出てくる武器、color = 願いの色、yaw = 裂け目の向き(持ち主の向き)、
 * (x, y, z) = 裂け目の真ん中。
 */
public record ArmsRiftPayload(int owner, boolean summon, ItemStack stack, int color, float yaw, double x, double y, double z) implements CustomPacketPayload {

    public static final Type<ArmsRiftPayload> TYPE = new Type<>(Mmmo.id("arms_rift"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArmsRiftPayload> CODEC = StreamCodec.of(ArmsRiftPayload::write, ArmsRiftPayload::read);

    private static void write(RegistryFriendlyByteBuf b, ArmsRiftPayload p) {
        b.writeVarInt(p.owner);
        b.writeBoolean(p.summon);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.stack);
        b.writeInt(p.color);
        b.writeFloat(p.yaw);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
    }

    private static ArmsRiftPayload read(RegistryFriendlyByteBuf b) {
        return new ArmsRiftPayload(b.readVarInt(), b.readBoolean(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readInt(), b.readFloat(), b.readDouble(), b.readDouble(),
                b.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
