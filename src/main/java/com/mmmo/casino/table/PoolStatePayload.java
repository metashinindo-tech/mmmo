package com.mmmo.casino.table;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 魔物レース・魔物の闘技の机の様子(サーバー → 机の周りのクライアント)。
 *
 * @param table    机の番号(CasinoTables.ALL)
 * @param phase    PoolTable.OPEN・BETTING・RUNNING・RESULT
 * @param timer    その段の残り(tick)
 * @param entrants 出る魔物(PoolTable.ROSTER の番号。賭ける枠の順)
 * @param odds10   倍率 × 10
 * @param power    強さ(見せる数)
 * @param winner   勝った枠(走っている段から。まだなら -1)
 * @param script   進み方(レース: 着順の枠 6 つ + 揺れの種。闘技: 当たり 1 回ごとに 攻める側 × 1000 + 傷)。走っている段から
 * @param bets     この回の賭け(全員)
 * @param chip     受け取る人のチップ
 * @param coins    受け取る人のコイン(走っている間は払い戻しの前)
 * @param win      受け取る人の払い戻し(結果の段だけ)
 */
public record PoolStatePayload(int table, int phase, int timer, int[] entrants, int[] odds10, int[] power, int winner, int[] script, List<Bet> bets, int chip, long coins, long win)
        implements CustomPacketPayload {

    public record Bet(String name, int option, int amount) {}

    public static final Type<PoolStatePayload> TYPE = new Type<>(Mmmo.id("pool_state"));

    public static final StreamCodec<FriendlyByteBuf, PoolStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public PoolStatePayload decode(FriendlyByteBuf b) {
            int table = b.readVarInt(), phase = b.readVarInt(), timer = b.readVarInt();
            int[] entrants = b.readVarIntArray(), odds = b.readVarIntArray(), power = b.readVarIntArray();
            int winner = b.readByte();
            int[] script = b.readVarIntArray();
            List<Bet> bets = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) bets.add(new Bet(b.readUtf(), b.readVarInt(), b.readVarInt()));
            return new PoolStatePayload(table, phase, timer, entrants, odds, power, winner, script, List.copyOf(bets), b.readVarInt(), b.readVarLong(), b.readVarLong());
        }

        @Override
        public void encode(FriendlyByteBuf b, PoolStatePayload p) {
            b.writeVarInt(p.table());
            b.writeVarInt(p.phase());
            b.writeVarInt(p.timer());
            b.writeVarIntArray(p.entrants());
            b.writeVarIntArray(p.odds10());
            b.writeVarIntArray(p.power());
            b.writeByte(p.winner());
            b.writeVarIntArray(p.script());
            b.writeVarInt(p.bets().size());
            for (Bet x : p.bets()) {
                b.writeUtf(x.name());
                b.writeVarInt(x.option());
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
