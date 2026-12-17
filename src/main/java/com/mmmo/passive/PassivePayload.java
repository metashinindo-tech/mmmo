package com.mmmo.passive;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 本人のパッシブ(サーバー → 本人)。quirks = 覚えた奇行(隠れの枠に付けられる)。normalSlots = 今使える通常の枠の数(依頼で 6 → 8。2026-11-23)。 */
public record PassivePayload(List<String> learned, List<String> equipped, List<String> quirks, int normalSlots) implements CustomPacketPayload {

    public static final PassivePayload EMPTY = new PassivePayload(List.of(), List.of(), List.of(), Passives.NORMAL_BASE);
    public static final Type<PassivePayload> TYPE = new Type<>(Mmmo.id("passives"));

    private static List<String> read(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 512);
        List<String> out = new ArrayList<>(n);
        for (int k = 0; k < n; k++) out.add(buf.readUtf(64));
        return List.copyOf(out);
    }

    private static void write(FriendlyByteBuf buf, List<String> list) {
        buf.writeVarInt(list.size());
        for (String s : list) buf.writeUtf(s, 64);
    }

    public static final StreamCodec<FriendlyByteBuf, PassivePayload> CODEC = new StreamCodec<>() {
        @Override
        public PassivePayload decode(FriendlyByteBuf buf) {
            return new PassivePayload(read(buf), read(buf), read(buf), Math.max(0, Math.min(buf.readVarInt(), 64)));
        }

        @Override
        public void encode(FriendlyByteBuf buf, PassivePayload p) {
            write(buf, p.learned());
            write(buf, p.equipped());
            write(buf, p.quirks());
            buf.writeVarInt(p.normalSlots());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
