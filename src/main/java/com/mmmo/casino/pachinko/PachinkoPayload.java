package com.mmmo.casino.pachinko;

import com.mmmo.Mmmo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * ピンボール台の知らせ(サーバー → 台の周りのクライアント。依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。名前はパチンコのまま)。
 *
 * @param pos     台の場所(左下のブロック)
 * @param kind    START = 始まった、SYNC = 途中から見に来た人へ(それまでの入力の全部)、COMMIT = サーバーが upTo まで進めた(この間の入力)、END = 終わった
 * @param seed    その回の種(PinballBoard.start)
 * @param upTo    サーバーが進めた刻み
 * @param changes 入力の変わり目(刻み, ビット の組)
 * @param user    遊んでいる人の名前
 * @param score   点数(END は最後の点数)
 * @param coins   END: 払い戻したコイン
 * @param myCoins 受け取る人が遊んでいる本人なら持っているコイン。ほかの人には -1
 */
public record PachinkoPayload(BlockPos pos, int kind, long seed, int upTo, int[] changes, String user, long score, long coins, long myCoins) implements CustomPacketPayload {

    public static final int START = 0, SYNC = 1, COMMIT = 2, END = 3;
    /** 1 つの知らせに入れる入力の変わり目の上限(送る側は超えないように送る。受ける側は超えた知らせを壊れた物として弾く。2026-11-26 の総点検)。 */
    public static final int MAX_CHANGES = 8192;

    public static final Type<PachinkoPayload> TYPE = new Type<>(Mmmo.id("pachinko"));

    public static final StreamCodec<FriendlyByteBuf, PachinkoPayload> CODEC = new StreamCodec<>() {
        @Override
        public PachinkoPayload decode(FriendlyByteBuf b) {
            BlockPos pos = b.readBlockPos();
            int kind = b.readByte(), upTo;
            long seed = b.readLong();
            upTo = b.readVarInt();
            int n = b.readVarInt();
            if (n < 0 || n > MAX_CHANGES) throw new io.netty.handler.codec.DecoderException("pinball changes: " + n);
            int[] changes = new int[n * 2];
            for (int i = 0; i < n; i++) {
                changes[i * 2] = b.readVarInt();
                changes[i * 2 + 1] = b.readByte();
            }
            return new PachinkoPayload(pos, kind, seed, upTo, changes, b.readUtf(), b.readVarLong(), b.readVarLong(), b.readLong());
        }

        @Override
        public void encode(FriendlyByteBuf b, PachinkoPayload p) {
            b.writeBlockPos(p.pos());
            b.writeByte(p.kind());
            b.writeLong(p.seed());
            b.writeVarInt(p.upTo());
            int n = p.changes().length / 2;
            if (n > MAX_CHANGES) throw new IllegalArgumentException("pinball changes: " + n);
            b.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                b.writeVarInt(p.changes()[i * 2]);
                b.writeByte(p.changes()[i * 2 + 1]);
            }
            b.writeUtf(p.user());
            b.writeVarLong(p.score());
            b.writeVarLong(p.coins());
            b.writeLong(p.myCoins());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
