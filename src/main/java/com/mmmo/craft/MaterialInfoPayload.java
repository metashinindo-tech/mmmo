package com.mmmo.craft;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 生産の素材の説明(サーバー → クライアント。入った時と再読込の時)。製作台の外でも、素材のアイテムの説明に生産での使い道を出すため(依頼者の指示 2026-11-22)。
 * item = 素材のアイテム(「#」で始まればタグ)、mat = 製作台の画面と同じ中身(数 count は使わない、★ tier は手の中の品から読む)。
 */
public record MaterialInfoPayload(List<Entry> entries) implements CustomPacketPayload {

    public record Entry(String item, CraftStatePayload.Mat mat) {}

    public static final Type<MaterialInfoPayload> TYPE = new Type<>(Mmmo.id("material_info"));

    public static final StreamCodec<FriendlyByteBuf, MaterialInfoPayload> CODEC = new StreamCodec<>() {
        @Override
        public MaterialInfoPayload decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), 1024);
            List<Entry> out = new ArrayList<>(n);
            for (int k = 0; k < n; k++) {
                String item = buf.readUtf();
                out.add(new Entry(item, new CraftStatePayload.Mat(buf.readUtf(), buf.readUtf(), 0, buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
                        buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readUtf())));
            }
            return new MaterialInfoPayload(List.copyOf(out));
        }

        @Override
        public void encode(FriendlyByteBuf buf, MaterialInfoPayload p) {
            buf.writeVarInt(p.entries().size());
            for (Entry e : p.entries()) {
                CraftStatePayload.Mat m = e.mat();
                buf.writeUtf(e.item());
                buf.writeUtf(m.id());
                buf.writeUtf(m.icon());
                buf.writeVarInt(m.role());
                buf.writeUtf(m.group());
                buf.writeVarInt(m.min());
                buf.writeVarInt(m.max());
                buf.writeUtf(m.affix());
                buf.writeUtf(m.buff());
                buf.writeFloat(m.mult());
                buf.writeFloat(m.cost());
                buf.writeVarInt(m.tier());
                buf.writeUtf(m.pos());
                buf.writeUtf(m.crafts());
                buf.writeUtf(m.req());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
