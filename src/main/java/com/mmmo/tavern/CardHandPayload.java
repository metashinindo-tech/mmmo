package com.mmmo.tavern;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** 卓の自分の手札(サーバー → 持ち主だけ)。slots = 卓の札の番号、cards = その札。 */
public record CardHandPayload(BlockPos pos, List<Integer> slots, List<ItemStack> cards) implements CustomPacketPayload {

    public static final Type<CardHandPayload> TYPE = new Type<>(Mmmo.id("card_hand"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardHandPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CardHandPayload::pos,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), CardHandPayload::slots,
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list()), CardHandPayload::cards,
            CardHandPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
