package com.mmmo.casino.table;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 宝箱とミミックの机の様子(サーバー → 机の周りのクライアント)。
 *
 * @param table   机の番号(CasinoTables.ALL)
 * @param phase   MimicTable.IDLE・OPENING・PICK・RESULT
 * @param timer   その段の残り(tick)
 * @param owner   遊んでいる人の名前(居なければ空)
 * @param bet     賭け
 * @param mimics  ミミックの数(待っている間は次の回の数)
 * @param opened  開けた宝箱(ビット)
 * @param picking 溜めの途中の箱(無ければ -1)
 * @param sign    溜めの演出(MimicChests.sign。溜めの段だけ)
 * @param mask    ミミックの場所(ビット。結果の段だけ)
 * @param bitten  開けてしまったミミック(無ければ -1)
 * @param win     払い戻し(結果の段だけ)
 * @param chip    受け取る人のチップ
 * @param coins   受け取る人のコイン
 */
public record MimicStatePayload(int table, int phase, int timer, String owner, long bet, int mimics, int opened, int picking, int sign, int mask, int bitten, long win,
        int chip, long coins) implements CustomPacketPayload {

    public static final Type<MimicStatePayload> TYPE = new Type<>(Mmmo.id("mimic_state"));

    public static final StreamCodec<FriendlyByteBuf, MimicStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public MimicStatePayload decode(FriendlyByteBuf b) {
            return new MimicStatePayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readByte(), b.readVarInt(),
                    b.readVarInt(), b.readByte(), b.readVarLong(), b.readVarInt(), b.readVarLong());
        }

        @Override
        public void encode(FriendlyByteBuf b, MimicStatePayload p) {
            b.writeVarInt(p.table());
            b.writeVarInt(p.phase());
            b.writeVarInt(p.timer());
            b.writeUtf(p.owner());
            b.writeVarLong(p.bet());
            b.writeVarInt(p.mimics());
            b.writeVarInt(p.opened());
            b.writeByte(p.picking());
            b.writeVarInt(p.sign());
            b.writeVarInt(p.mask());
            b.writeByte(p.bitten());
            b.writeVarLong(p.win());
            b.writeVarInt(p.chip());
            b.writeVarLong(p.coins());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
