package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 地域の記録の画面を開く(サーバー → クライアント)。頁ごとに題と行。敵の情報と落とし物の情報(Records が作る)。目録(Catalog)も同じ画面。
 * tabs = 分類のタブの名前(空なら出さない)。頁の tab = どのタブの頁か(2026-11-25 に足した。通信の版 108)。
 */
public record RecordPayload(Component title, List<Page> pages, List<Component> tabs) implements CustomPacketPayload {

    public RecordPayload(Component title, List<Page> pages) {
        this(title, pages, List.of());
    }

    public record Page(Component title, List<Component> lines, int tab) {
        public Page(Component title, List<Component> lines) {
            this(title, lines, 0);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, Page::title,
                ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(256)), Page::lines,
                ByteBufCodecs.VAR_INT, Page::tab, Page::new);
    }

    public static final Type<RecordPayload> TYPE = new Type<>(Mmmo.id("record"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RecordPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, RecordPayload::title,
            Page.CODEC.apply(ByteBufCodecs.list(128)), RecordPayload::pages,
            ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(16)), RecordPayload::tabs, RecordPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
