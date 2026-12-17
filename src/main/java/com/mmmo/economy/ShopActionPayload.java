package com.mmmo.economy;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 店での合図(クライアント → サーバー)。判定はサーバー(Shops)。kind: BUY = 売り物の番号、SELL = 持ち物の枠、ENHANCE・CARD_REMOVE = 持ち物の入れ物の番号(Inventory.getItem。防具枠を含む)、CARD_ATTACH = 装備の番号 × 64 + カードの番号、IDENTIFY = 持ち物の枠、GEM_ATTACH = 装備の番号 × 64 + ジェムの番号、GEM_CLEAR = 装備の番号、GEM_COMBINE = ジェムの持ち物の枠、REPAIR・CLOSE = index は使わない。 */
public record ShopActionPayload(int kind, int index) implements CustomPacketPayload {

    /** CARD_REMOVE は使わない(カードは外せない: 依頼者の指示 2026-11-13)。番号だけ残す。 */
    public static final int BUY = 0, SELL = 1, REPAIR = 2, CLOSE = 3, ENHANCE = 4, CARD_ATTACH = 5, CARD_REMOVE = 6, IDENTIFY = 7;   // 8〜10 はジェム(2026-11-28 に無くした)

    public static final Type<ShopActionPayload> TYPE = new Type<>(Mmmo.id("shop_action"));
    public static final StreamCodec<FriendlyByteBuf, ShopActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShopActionPayload::kind,
            ByteBufCodecs.VAR_INT, ShopActionPayload::index,
            ShopActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
