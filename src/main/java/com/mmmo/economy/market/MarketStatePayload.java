package com.mmmo.economy.market;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** 交易場の出品の一覧(サーバー → クライアント)。届くと交易場の画面を開く(開いていれば更新)。result = 直前の操作の結果の文のキー("" = なし)。 */
public record MarketStatePayload(List<Entry> entries, int max, String result) implements CustomPacketPayload {

    /** 出品 1 件(mine = 自分の出品)。 */
    public record Entry(long id, ItemStack stack, long price, String seller, boolean mine, long created) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, Entry::id,
                ItemStack.STREAM_CODEC, Entry::stack,
                ByteBufCodecs.VAR_LONG, Entry::price,
                ByteBufCodecs.STRING_UTF8, Entry::seller,
                ByteBufCodecs.BOOL, Entry::mine,
                ByteBufCodecs.VAR_LONG, Entry::created,
                Entry::new);
    }

    public static final Type<MarketStatePayload> TYPE = new Type<>(Mmmo.id("market_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarketStatePayload> CODEC = StreamCodec.composite(
            Entry.CODEC.apply(ByteBufCodecs.list(Market.SEND_LIMIT + Market.MAX_LISTINGS)), MarketStatePayload::entries,
            ByteBufCodecs.VAR_INT, MarketStatePayload::max,
            ByteBufCodecs.STRING_UTF8, MarketStatePayload::result,
            MarketStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
