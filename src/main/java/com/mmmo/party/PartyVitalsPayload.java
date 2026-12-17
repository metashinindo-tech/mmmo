package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 仲間の動く値(サーバー → 本人。Parties.VITALS_INTERVAL tick ごと、組んでいる時だけ)。HUD の仲間の枠と全体地図が読む。
 * 居ない(オフラインの)仲間は入らない。
 */
public record PartyVitalsPayload(List<Vital> vitals) implements CustomPacketPayload {

    /**
     * @param downedTicks 戦闘不能の残り(tick)。戦闘不能でなければ -1
     * @param sameWorld   受け取る本人と同じ次元に居るか(違う時、x・z は使わない)
     * @param marks       かかっている害のある効果の色(0xRRGGBB、MARKS まで。2026-11-24 の仲間の枠の情報)
     */
    public record Vital(UUID id, float hp, float maxHp, float mana, float maxMana, int downedTicks, boolean sameWorld, int x, int z, List<Integer> marks) {}

    /** 送る害のある効果の数の上限。 */
    public static final int MARKS = 4;

    public static final PartyVitalsPayload EMPTY = new PartyVitalsPayload(List.of());

    public static final Type<PartyVitalsPayload> TYPE = new Type<>(Mmmo.id("party_vitals"));

    public static final StreamCodec<FriendlyByteBuf, PartyVitalsPayload> CODEC = new StreamCodec<>() {
        @Override
        public PartyVitalsPayload decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), PartyBook.MAX);
            List<Vital> out = new ArrayList<>(n);
            for (int k = 0; k < n; k++) {
                UUID id = buf.readUUID();
                float hp = buf.readFloat(), maxHp = buf.readFloat(), mana = buf.readFloat(), maxMana = buf.readFloat();
                int downed = buf.readVarInt();
                boolean same = buf.readBoolean();
                int x = buf.readVarInt(), z = buf.readVarInt();
                int m = Math.min(buf.readVarInt(), MARKS);
                List<Integer> marks = new ArrayList<>(m);
                for (int j = 0; j < m; j++) marks.add(buf.readInt());
                out.add(new Vital(id, hp, maxHp, mana, maxMana, downed, same, x, z, List.copyOf(marks)));
            }
            return new PartyVitalsPayload(List.copyOf(out));
        }

        @Override
        public void encode(FriendlyByteBuf buf, PartyVitalsPayload p) {
            int n = Math.min(p.vitals().size(), PartyBook.MAX);
            buf.writeVarInt(n);
            for (int k = 0; k < n; k++) {
                Vital v = p.vitals().get(k);
                buf.writeUUID(v.id());
                buf.writeFloat(v.hp());
                buf.writeFloat(v.maxHp());
                buf.writeFloat(v.mana());
                buf.writeFloat(v.maxMana());
                buf.writeVarInt(v.downedTicks());
                buf.writeBoolean(v.sameWorld());
                buf.writeVarInt(v.x());
                buf.writeVarInt(v.z());
                int m = Math.min(v.marks().size(), MARKS);
                buf.writeVarInt(m);
                for (int j = 0; j < m; j++) buf.writeInt(v.marks().get(j));
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
