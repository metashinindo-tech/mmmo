package com.mmmo.loot;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 持ち物の画面の装飾品の枠を押した合図(クライアント → サーバー: AccessorySlots.click)。
 * slot・index = Curios の枠の名前と番号、quick = Shift(持ち物へ外す)。from が 0 以上なら、バニラの枠 from の装飾品を空いている枠へ着ける(slot・index は使わない)。
 */
public record AccessoryClickPayload(String slot, int index, boolean quick, int from) implements CustomPacketPayload {

    public static final Type<AccessoryClickPayload> TYPE = new Type<>(Mmmo.id("accessory_click"));
    public static final StreamCodec<ByteBuf, AccessoryClickPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), AccessoryClickPayload::slot, ByteBufCodecs.VAR_INT, AccessoryClickPayload::index,
            ByteBufCodecs.BOOL, AccessoryClickPayload::quick, ByteBufCodecs.VAR_INT, AccessoryClickPayload::from, AccessoryClickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
