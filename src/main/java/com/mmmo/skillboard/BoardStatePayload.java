package com.mmmo.skillboard;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 本人のスキルボード(サーバー → 本人)。盤そのもの(マス)も送る(盤のデータはサーバーにしか無い)。
 * openRing = 開いている一番外の輪(1〜3)。points = 残りのレベルの点。stones = 持っている強化石。classId = 出発点を決める職。
 * lordStones = 持っているレイドボスの魂石の数(LordStones.LORDS の並び。2026-12-07)。
 */
public record BoardStatePayload(List<BoardDef.Node> nodes, List<String> taken, int openRing, int points, int stones, String classId, List<Integer> lordStones)
        implements CustomPacketPayload {

    public static final BoardStatePayload EMPTY = new BoardStatePayload(List.of(), List.of(), 1, 0, 0, "", List.of());
    public static final Type<BoardStatePayload> TYPE = new Type<>(Mmmo.id("board_state"));
    private static final int MAX_NODES = 4096;

    public static final StreamCodec<FriendlyByteBuf, BoardStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public BoardStatePayload decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), MAX_NODES);
            List<BoardDef.Node> nodes = new ArrayList<>(n);
            for (int k = 0; k < n; k++) {
                int q = buf.readVarInt(), r = buf.readVarInt(), ring = buf.readVarInt();
                String kind = buf.readUtf(16), value = buf.readUtf(64);
                int cost = buf.readVarInt();
                String stone = buf.readUtf(32);
                nodes.add(new BoardDef.Node(BoardDef.idOf(q, r), q, r, ring, kind, value, cost, stone));
            }
            int t = Math.min(buf.readVarInt(), MAX_NODES);
            List<String> taken = new ArrayList<>(t);
            for (int k = 0; k < t; k++) taken.add(buf.readUtf(16));
            int open = buf.readVarInt(), points = buf.readVarInt(), stones = buf.readVarInt();
            String cls = buf.readUtf(32);
            int ls = Math.min(buf.readVarInt(), 16);
            List<Integer> lord = new ArrayList<>(ls);
            for (int k = 0; k < ls; k++) lord.add(buf.readVarInt());
            return new BoardStatePayload(List.copyOf(nodes), List.copyOf(taken), open, points, stones, cls, List.copyOf(lord));
        }

        @Override
        public void encode(FriendlyByteBuf buf, BoardStatePayload p) {
            buf.writeVarInt(p.nodes().size());
            for (BoardDef.Node n : p.nodes()) {
                buf.writeVarInt(n.q());
                buf.writeVarInt(n.r());
                buf.writeVarInt(n.ring());
                buf.writeUtf(n.kind(), 16);
                buf.writeUtf(n.value(), 64);
                buf.writeVarInt(n.cost());
                buf.writeUtf(n.stone(), 32);
            }
            buf.writeVarInt(p.taken().size());
            for (String s : p.taken()) buf.writeUtf(s, 16);
            buf.writeVarInt(p.openRing());
            buf.writeVarInt(p.points());
            buf.writeVarInt(p.stones());
            buf.writeUtf(p.classId(), 32);
            buf.writeVarInt(p.lordStones().size());
            for (int v : p.lordStones()) buf.writeVarInt(v);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
