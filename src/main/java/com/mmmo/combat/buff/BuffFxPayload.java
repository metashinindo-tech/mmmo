package com.mmmo.combat.buff;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * サーバー → 見えている人: プレイヤーの強化の演出(client/fx/BuffFxClient)。形を変えたら ModNetwork.VERSION を上げる。
 *
 * @param entity 強化を受けた人
 * @param burst  受けた瞬間に光らせる見た目(BuffFx.Look の番号。LOOKS = 色だけの光、−1 = 光らせない)
 * @param color  色だけの光の色
 * @param left   見た目ごとの、オーラの残り(tick。0 = 無い)
 */
public record BuffFxPayload(int entity, int burst, int color, short[] left) implements CustomPacketPayload {

    public static final Type<BuffFxPayload> TYPE = new Type<>(Mmmo.id("buff_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BuffFxPayload> CODEC = new StreamCodec<>() {
        @Override
        public BuffFxPayload decode(RegistryFriendlyByteBuf buf) {
            int entity = buf.readVarInt(), burst = buf.readByte(), color = buf.readInt();
            short[] left = new short[BuffFx.LOOKS];
            for (int i = 0; i < left.length; i++) left[i] = buf.readShort();
            return new BuffFxPayload(entity, burst, color, left);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, BuffFxPayload p) {
            buf.writeVarInt(p.entity);
            buf.writeByte(p.burst);
            buf.writeInt(p.color);
            for (int i = 0; i < BuffFx.LOOKS; i++) buf.writeShort(i < p.left.length ? p.left[i] : 0);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
