package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** サーバー → 本人: 施設の戸口の場所(入口の上の名前の浮き文字。client/fx/FacilityLabels)。入った時と /reload の時。形を変えたら ModNetwork.VERSION を上げる。 */
public record FacilityFrontsPayload(List<Label> labels) implements CustomPacketPayload {

    /** 浮き文字 1 つ: 役目・NPC・戸口の床 (x, y, z)・外への向き(Direction の 2D の番号)。 */
    public record Label(String role, String npc, int x, int y, int z, int out) {}

    public static final Type<FacilityFrontsPayload> TYPE = new Type<>(Mmmo.id("facility_fronts"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FacilityFrontsPayload> CODEC = new StreamCodec<>() {
        @Override
        public FacilityFrontsPayload decode(RegistryFriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<Label> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) out.add(new Label(buf.readUtf(32), buf.readUtf(64), buf.readInt(), buf.readVarInt(), buf.readInt(), buf.readByte()));
            return new FacilityFrontsPayload(out);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, FacilityFrontsPayload p) {
            buf.writeVarInt(p.labels.size());
            for (Label l : p.labels) {
                buf.writeUtf(l.role(), 32);
                buf.writeUtf(l.npc(), 64);
                buf.writeInt(l.x());
                buf.writeVarInt(l.y());
                buf.writeInt(l.z());
                buf.writeByte(l.out());
            }
        }
    };

    public static FacilityFrontsPayload build() {
        List<Label> out = new ArrayList<>();
        for (FacilityFronts.Front f : FacilityFronts.fronts()) out.add(new Label(f.role(), f.npc(), f.x(), f.y(), f.z(), f.out().get2DDataValue()));
        return new FacilityFrontsPayload(out);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
