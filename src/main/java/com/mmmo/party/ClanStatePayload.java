package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * クランの状態(サーバー → 本人)。変わった時と、入った時に送る。
 *
 * @param name    クランの名前。入っていない時は ""
 * @param leader  リーダー。入っていない時は PartyStatePayload.NONE
 * @param members 全員(入った順。本人を含む)
 * @param invites 届いている招待
 * @param officers 副リーダー
 * @param emblemShape 紋章の形 / emblemColor 色 / exp クランの経験値の合計 / weekly 週の依頼の進み(Clans.Weekly の順)
 */
public record ClanStatePayload(String name, UUID leader, List<Member> members, List<Invite> invites, List<UUID> officers, int emblemShape, int emblemColor, long exp,
                               int[] weekly) implements CustomPacketPayload {

    public record Member(UUID id, String name, boolean online) {}

    public record Invite(UUID clan, String name) {}

    public static final ClanStatePayload EMPTY = new ClanStatePayload("", PartyStatePayload.NONE, List.of(), List.of(), List.of(), 0, 0, 0, new int[Clans.Weekly.values().length]);

    public int level() {
        return Clans.levelOf(exp);
    }

    public static final Type<ClanStatePayload> TYPE = new Type<>(Mmmo.id("clan_state"));

    public static final StreamCodec<FriendlyByteBuf, ClanStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public ClanStatePayload decode(FriendlyByteBuf buf) {
            String name = buf.readUtf(64);
            UUID leader = buf.readUUID();
            int n = Math.min(buf.readVarInt(), Clans.MAX);
            List<Member> members = new ArrayList<>(n);
            for (int k = 0; k < n; k++) members.add(new Member(buf.readUUID(), buf.readUtf(64), buf.readBoolean()));
            int m = Math.min(buf.readVarInt(), 32);
            List<Invite> invites = new ArrayList<>(m);
            for (int k = 0; k < m; k++) invites.add(new Invite(buf.readUUID(), buf.readUtf(64)));
            int o = Math.min(buf.readVarInt(), Clans.MAX);
            List<UUID> officers = new ArrayList<>(o);
            for (int k = 0; k < o; k++) officers.add(buf.readUUID());
            int shape = buf.readVarInt(), color = buf.readVarInt();
            long exp = buf.readVarLong();
            int[] weekly = new int[Clans.Weekly.values().length];
            int wn = buf.readVarInt();
            for (int k = 0; k < wn; k++) {
                int v = buf.readVarInt();
                if (k < weekly.length) weekly[k] = v;
            }
            return new ClanStatePayload(name, leader, List.copyOf(members), List.copyOf(invites), List.copyOf(officers), shape, color, exp, weekly);
        }

        @Override
        public void encode(FriendlyByteBuf buf, ClanStatePayload p) {
            buf.writeUtf(p.name(), 64);
            buf.writeUUID(p.leader());
            int n = Math.min(p.members().size(), Clans.MAX);
            buf.writeVarInt(n);
            for (int k = 0; k < n; k++) {
                buf.writeUUID(p.members().get(k).id());
                buf.writeUtf(p.members().get(k).name(), 64);
                buf.writeBoolean(p.members().get(k).online());
            }
            int m = Math.min(p.invites().size(), 32);
            buf.writeVarInt(m);
            for (int k = 0; k < m; k++) {
                buf.writeUUID(p.invites().get(k).clan());
                buf.writeUtf(p.invites().get(k).name(), 64);
            }
            int o = Math.min(p.officers().size(), Clans.MAX);
            buf.writeVarInt(o);
            for (int k = 0; k < o; k++) buf.writeUUID(p.officers().get(k));
            buf.writeVarInt(p.emblemShape());
            buf.writeVarInt(p.emblemColor());
            buf.writeVarLong(p.exp());
            buf.writeVarInt(p.weekly().length);
            for (int v : p.weekly()) buf.writeVarInt(v);
        }
    };

    public boolean inClan() {
        return !members.isEmpty();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
