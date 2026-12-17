package com.mmmo.casino;

import com.mmmo.Mmmo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * スロット台の今の様子(サーバー → 台の周りのクライアント。依頼者の指示 2026-11-21: 画面を開かず、その場で遊ぶ)。
 *
 * @param pos   台の場所
 * @param user  使っている人の名前
 * @param bet   賭け
 * @param r0    出目(絵柄の番号 3 つ)。-1 = 回していない(台を取った・賭けを変えた)
 * @param win   その出目の払い戻し(コイン)
 * @param coins 受け取る人が使っている本人なら、持っているコイン(払い戻しを足した後)。ほかの人には -1
 * @param show  その回の演出の脚本(SlotShow.plan の詰めた値。回していない時は 0。2026-11-27)
 */
public record SlotStatePayload(BlockPos pos, String user, int bet, int r0, int r1, int r2, long win, long coins, int show) implements CustomPacketPayload {

    public static final Type<SlotStatePayload> TYPE = new Type<>(Mmmo.id("slot_state"));

    public static final StreamCodec<FriendlyByteBuf, SlotStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public SlotStatePayload decode(FriendlyByteBuf b) {
            return new SlotStatePayload(b.readBlockPos(), b.readUtf(), b.readVarInt(), b.readByte(), b.readByte(), b.readByte(), b.readVarLong(), b.readLong(), b.readVarInt());
        }

        @Override
        public void encode(FriendlyByteBuf b, SlotStatePayload p) {
            b.writeBlockPos(p.pos());
            b.writeUtf(p.user());
            b.writeVarInt(p.bet());
            b.writeByte(p.r0());
            b.writeByte(p.r1());
            b.writeByte(p.r2());
            b.writeVarLong(p.win());
            b.writeLong(p.coins());
            b.writeVarInt(p.show());
        }
    };

    public boolean spun() {
        return r0 >= 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
