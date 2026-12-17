package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * 暗殺者の専用スキル「裂け目刺し」の裂け目(サーバー → 近くの人。依頼者の指示 2026-11-19)。見た目は client/fx/ArmsRiftRender。
 * stack = 裂け目から突き出る武器(空 = 裂け目だけ)、color = スキルの色、yaw・pitch = 刃の向き、(x, y, z) = 裂け目の真ん中、size = 裂け目と刃の大きさ、
 * reach = 裂け目から刺す所(敵の背中)までの間(ブロック)。
 */
public record RiftStrikePayload(ItemStack stack, int color, float yaw, float pitch, double x, double y, double z, float size, float reach) implements CustomPacketPayload {

    public static final Type<RiftStrikePayload> TYPE = new Type<>(Mmmo.id("rift_strike"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RiftStrikePayload> CODEC = StreamCodec.of(RiftStrikePayload::write, RiftStrikePayload::read);

    private static void write(RegistryFriendlyByteBuf b, RiftStrikePayload p) {
        ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.stack);
        b.writeInt(p.color);
        b.writeFloat(p.yaw);
        b.writeFloat(p.pitch);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.size);
        b.writeFloat(p.reach);
    }

    private static RiftStrikePayload read(RegistryFriendlyByteBuf b) {
        return new RiftStrikePayload(ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readInt(), b.readFloat(), b.readFloat(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(),
                b.readFloat());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
