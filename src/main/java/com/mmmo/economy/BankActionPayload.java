package com.mmmo.economy;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 銀行での合図(クライアント → サーバー)。判定はサーバー(Bank)。
 * kind: OPEN_PAGE = index の頁(0 = 1 頁目)を開く、BUY_PAGE・BUY_MATS = 買う、DEPOSIT_ALL = 持ち物の素材を全部預ける、
 * WITHDRAW = item の★ tier を index 個(1 重なりまで)取り出す。
 */
public record BankActionPayload(int kind, int index, String item, int tier) implements CustomPacketPayload {

    public static final int OPEN_PAGE = 0, BUY_PAGE = 1, BUY_MATS = 2, DEPOSIT_ALL = 3, WITHDRAW = 4;

    public static final Type<BankActionPayload> TYPE = new Type<>(Mmmo.id("bank_action"));
    public static final StreamCodec<FriendlyByteBuf, BankActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BankActionPayload::kind,
            ByteBufCodecs.VAR_INT, BankActionPayload::index,
            ByteBufCodecs.STRING_UTF8, BankActionPayload::item,
            ByteBufCodecs.VAR_INT, BankActionPayload::tier,
            BankActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
