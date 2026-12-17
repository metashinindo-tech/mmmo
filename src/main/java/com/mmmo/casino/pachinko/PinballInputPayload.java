package com.mmmo.casino.pachinko;

import com.mmmo.Mmmo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * ピンボールのフリッパーの入力(クライアント → サーバー。依頼者の指示 2026-11-26)。遊んでいる本人だけが送る。
 *
 * @param pos     台の場所(左下のブロック)
 * @param changes 入力の変わり目(刻み, ビット の組。左 = 1、右 = 2)
 * @param ack     ここまでの刻みの入力は全部送った
 */
public record PinballInputPayload(BlockPos pos, int[] changes, int ack) implements CustomPacketPayload {

    public static final Type<PinballInputPayload> TYPE = new Type<>(Mmmo.id("pinball_input"));

    public static final StreamCodec<FriendlyByteBuf, PinballInputPayload> CODEC = new StreamCodec<>() {
        @Override
        public PinballInputPayload decode(FriendlyByteBuf b) {
            BlockPos pos = b.readBlockPos();
            int n = Math.min(b.readVarInt(), 256);
            int[] changes = new int[n * 2];
            for (int i = 0; i < n; i++) {
                changes[i * 2] = b.readVarInt();
                changes[i * 2 + 1] = b.readByte();
            }
            return new PinballInputPayload(pos, changes, b.readVarInt());
        }

        @Override
        public void encode(FriendlyByteBuf b, PinballInputPayload p) {
            b.writeBlockPos(p.pos());
            int n = Math.min(p.changes().length / 2, 256);
            b.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                b.writeVarInt(p.changes()[i * 2]);
                b.writeByte(p.changes()[i * 2 + 1]);
            }
            b.writeVarInt(p.ack());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
