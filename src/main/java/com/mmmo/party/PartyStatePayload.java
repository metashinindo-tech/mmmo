package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * パーティの顔ぶれ(サーバー → 本人)。変わった時だけ送る。体力などの動く値は PartyVitalsPayload。
 *
 * @param leader  リーダー。組んでいない時は NONE
 * @param members 全員(入った順。本人を含む)。組んでいない時は空
 * @param invites 届いている招待
 */
public record PartyStatePayload(UUID leader, List<Member> members, List<Invite> invites) implements CustomPacketPayload {

    /** 「いない」を表す ID。 */
    public static final UUID NONE = new UUID(0L, 0L);

    /** @param online 今サーバーに居るか(居ない人のクラスとレベルは最後に見た値) */
    public record Member(UUID id, String name, String classId, int level, boolean online) {}

    public record Invite(UUID from, String name) {}

    public static final PartyStatePayload EMPTY = new PartyStatePayload(NONE, List.of(), List.of());

    public static final Type<PartyStatePayload> TYPE = new Type<>(Mmmo.id("party_state"));

    public static final StreamCodec<FriendlyByteBuf, PartyStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public PartyStatePayload decode(FriendlyByteBuf buf) {
            UUID leader = buf.readUUID();
            int n = Math.min(buf.readVarInt(), PartyBook.MAX);
            List<Member> members = new ArrayList<>(n);
            for (int k = 0; k < n; k++) members.add(new Member(buf.readUUID(), buf.readUtf(64), buf.readUtf(64), buf.readVarInt(), buf.readBoolean()));
            int m = Math.min(buf.readVarInt(), 32);
            List<Invite> invites = new ArrayList<>(m);
            for (int k = 0; k < m; k++) invites.add(new Invite(buf.readUUID(), buf.readUtf(64)));
            return new PartyStatePayload(leader, List.copyOf(members), List.copyOf(invites));
        }

        @Override
        public void encode(FriendlyByteBuf buf, PartyStatePayload p) {
            buf.writeUUID(p.leader());
            int n = Math.min(p.members().size(), PartyBook.MAX);
            buf.writeVarInt(n);
            for (int k = 0; k < n; k++) {
                Member e = p.members().get(k);
                buf.writeUUID(e.id());
                buf.writeUtf(e.name(), 64);
                buf.writeUtf(e.classId(), 64);
                buf.writeVarInt(e.level());
                buf.writeBoolean(e.online());
            }
            int m = Math.min(p.invites().size(), 32);
            buf.writeVarInt(m);
            for (int k = 0; k < m; k++) {
                buf.writeUUID(p.invites().get(k).from());
                buf.writeUtf(p.invites().get(k).name(), 64);
            }
        }
    };

    public boolean inParty() {
        return !members.isEmpty();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
