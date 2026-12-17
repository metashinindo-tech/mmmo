package com.mmmo.guild;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 掲示板の状態(サーバー → クライアント)。reqs = 今日の掲示板(value = Guild.OPEN など)、mine = 受けている依頼(value = 進み)、exchange = 交換の品、subs = その地域のサブの依頼。
 */
public record GuildStatePayload(String board, int rank, long merit, long next, long points, List<Req> reqs, List<Req> mine, List<Ex> exchange, List<Sub> subs) implements CustomPacketPayload {

    /** その地域のサブの依頼(依頼者の指示 2026-11-23「クエストボード: ギルドクエストとその地域のサブクエストが一覧で見られる」)。state = Guild.SUB_*。 */
    public record Sub(String id, int level, String giver, int state) {}

    public record Req(String type, String target, int count, int level, int rank, long exp, long vel, int points, int value) {}

    public record Ex(String item, int level, String skill, String target, int points, int rank) {}

    public static final Type<GuildStatePayload> TYPE = new Type<>(Mmmo.id("guild_state"));

    static void writeReq(FriendlyByteBuf b, Req r) {
        b.writeUtf(r.type());
        b.writeUtf(r.target());
        b.writeVarInt(r.count());
        b.writeVarInt(r.level());
        b.writeVarInt(r.rank());
        b.writeVarLong(r.exp());
        b.writeVarLong(r.vel());
        b.writeVarInt(r.points());
        b.writeVarInt(r.value());
    }

    static Req readReq(FriendlyByteBuf b) {
        return new Req(b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readVarInt(), b.readVarInt());
    }

    public static final StreamCodec<FriendlyByteBuf, GuildStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public GuildStatePayload decode(FriendlyByteBuf b) {
            String board = b.readUtf();
            int rank = b.readVarInt();
            long merit = b.readVarLong(), next = b.readLong(), points = b.readVarLong();
            List<Req> reqs = new ArrayList<>(), mine = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) reqs.add(readReq(b));
            for (int n = b.readVarInt(); n > 0; n--) mine.add(readReq(b));
            List<Ex> ex = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) ex.add(new Ex(b.readUtf(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt()));
            List<Sub> subs = new ArrayList<>();
            for (int n = Math.min(b.readVarInt(), 512); n > 0; n--) subs.add(new Sub(b.readUtf(), b.readVarInt(), b.readUtf(), b.readVarInt()));
            return new GuildStatePayload(board, rank, merit, next, points, reqs, mine, ex, subs);
        }

        @Override
        public void encode(FriendlyByteBuf b, GuildStatePayload p) {
            b.writeUtf(p.board());
            b.writeVarInt(p.rank());
            b.writeVarLong(p.merit());
            b.writeLong(p.next());
            b.writeVarLong(p.points());
            b.writeVarInt(p.reqs().size());
            for (Req r : p.reqs()) writeReq(b, r);
            b.writeVarInt(p.mine().size());
            for (Req r : p.mine()) writeReq(b, r);
            b.writeVarInt(p.exchange().size());
            for (Ex e : p.exchange()) {
                b.writeUtf(e.item());
                b.writeVarInt(e.level());
                b.writeUtf(e.skill());
                b.writeUtf(e.target());
                b.writeVarInt(e.points());
                b.writeVarInt(e.rank());
            }
            b.writeVarInt(p.subs().size());
            for (Sub x : p.subs()) {
                b.writeUtf(x.id());
                b.writeVarInt(x.level());
                b.writeUtf(x.giver());
                b.writeVarInt(x.state());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
