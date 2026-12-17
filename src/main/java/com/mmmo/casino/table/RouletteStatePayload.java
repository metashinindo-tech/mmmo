package com.mmmo.casino.table;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * ルーレットの机の様子(サーバー → 机の周りのクライアント)。
 *
 * @param table  机の番号(CasinoTables.ALL)
 * @param phase  RouletteTable.IDLE・BETTING・SPINNING・RESULT
 * @param timer  その段の残り(tick)
 * @param result 出た数字(まだなら -1)
 * @param bets   この回の賭け(全員)
 * @param chip   受け取る人のチップ
 * @param coins  受け取る人のコイン(回っている間は払い戻しの前)
 * @param win    受け取る人の払い戻し(結果の段だけ)
 */
public record RouletteStatePayload(int table, int phase, int timer, int result, List<Bet> bets, int chip, long coins, long win) implements CustomPacketPayload {

    public record Bet(String name, int zone, int amount) {}

    public static final Type<RouletteStatePayload> TYPE = new Type<>(Mmmo.id("roulette_state"));

    public static final StreamCodec<FriendlyByteBuf, RouletteStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public RouletteStatePayload decode(FriendlyByteBuf b) {
            int table = b.readVarInt(), phase = b.readVarInt(), timer = b.readVarInt(), result = b.readByte();
            List<Bet> bets = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) bets.add(new Bet(b.readUtf(), b.readVarInt(), b.readVarInt()));
            return new RouletteStatePayload(table, phase, timer, result, List.copyOf(bets), b.readVarInt(), b.readVarLong(), b.readVarLong());
        }

        @Override
        public void encode(FriendlyByteBuf b, RouletteStatePayload p) {
            b.writeVarInt(p.table());
            b.writeVarInt(p.phase());
            b.writeVarInt(p.timer());
            b.writeByte(p.result());
            b.writeVarInt(p.bets().size());
            for (Bet x : p.bets()) {
                b.writeUtf(x.name());
                b.writeVarInt(x.zone());
                b.writeVarInt(x.amount());
            }
            b.writeVarInt(p.chip());
            b.writeVarLong(p.coins());
            b.writeVarLong(p.win());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
