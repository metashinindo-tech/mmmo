package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 魔物の図録を開く(サーバー → 本人のクライアント)。中身は文の行だけで、組み立てはサーバー(world/Bestiary)。 */
public record BestiaryPayload(Component title, List<Entry> entries) implements CustomPacketPayload {

    /** 項目: 頁(0 = 魔物、1 = 装備の落とし物)・名前・本文の行。 */
    public record Entry(int tab, Component name, List<Component> lines) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Entry::tab,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Entry::name,
                ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list()), Entry::lines,
                Entry::new);
    }

    public static final Type<BestiaryPayload> TYPE = new Type<>(Mmmo.id("bestiary"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BestiaryPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, BestiaryPayload::title,
            Entry.CODEC.apply(ByteBufCodecs.list()), BestiaryPayload::entries,
            BestiaryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
