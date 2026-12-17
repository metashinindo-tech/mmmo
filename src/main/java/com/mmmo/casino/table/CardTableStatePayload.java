package com.mmmo.casino.table;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 札の机(ブラックジャック・ポーカー)の様子(サーバー → 机の周りのクライアント)。
 *
 * @param table  机の番号(CasinoTables.ALL)
 * @param phase  SeatTable.IDLE・BETTING・PLAYING・DEALER・RESULT
 * @param timer  その段の残り(tick)
 * @param turn   番の席(ブラックジャック。無ければ -1)
 * @param dealer 配り手の札(伏せた札は -1)
 * @param seats  席(いつも SeatZones.SEATS 個。空席は名前が空)
 * @param chip   受け取る人のチップ
 * @param coins  受け取る人のコイン
 */
public record CardTableStatePayload(int table, int phase, int timer, int turn, int[] dealer, List<Seat> seats, int chip, long coins) implements CustomPacketPayload {

    /**
     * @param state   SeatTable.ACTING・STOOD・BUST・NATURAL(ブラックジャック)、ポーカーは替え終えたら STOOD
     * @param outcome SeatTable.NONE・WIN・LOSE・PUSH
     * @param win     払い戻し(コイン。結果の段)
     * @param mask    ポーカー: 捨てる札の印(札の番号のビット)。本人以外には結果の段まで 0
     */
    public record Seat(String name, int bet, int[] cards, int state, int outcome, long win, int mask) {}

    public static final Type<CardTableStatePayload> TYPE = new Type<>(Mmmo.id("card_table_state"));

    public static final StreamCodec<FriendlyByteBuf, CardTableStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public CardTableStatePayload decode(FriendlyByteBuf b) {
            int table = b.readVarInt(), phase = b.readVarInt(), timer = b.readVarInt(), turn = b.readByte();
            int[] dealer = cards(b);
            List<Seat> seats = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) seats.add(new Seat(b.readUtf(), b.readVarInt(), cards(b), b.readByte(), b.readByte(), b.readVarLong(), b.readByte()));
            return new CardTableStatePayload(table, phase, timer, turn, dealer, List.copyOf(seats), b.readVarInt(), b.readVarLong());
        }

        @Override
        public void encode(FriendlyByteBuf b, CardTableStatePayload p) {
            b.writeVarInt(p.table());
            b.writeVarInt(p.phase());
            b.writeVarInt(p.timer());
            b.writeByte(p.turn());
            cards(b, p.dealer());
            b.writeVarInt(p.seats().size());
            for (Seat s : p.seats()) {
                b.writeUtf(s.name());
                b.writeVarInt(s.bet());
                cards(b, s.cards());
                b.writeByte(s.state());
                b.writeByte(s.outcome());
                b.writeVarLong(s.win());
                b.writeByte(s.mask());
            }
            b.writeVarInt(p.chip());
            b.writeVarLong(p.coins());
        }
    };

    private static int[] cards(FriendlyByteBuf b) {
        int[] out = new int[b.readVarInt()];
        for (int i = 0; i < out.length; i++) out[i] = b.readByte();
        return out;
    }

    private static void cards(FriendlyByteBuf b, int[] cards) {
        b.writeVarInt(cards.length);
        for (int c : cards) b.writeByte(c);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
