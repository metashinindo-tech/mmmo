package com.mmmo.economy;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** 鑑定でレア以上が出た(サーバー → 本人のクライアント)。鑑定した後の装備。演出は client/fx/IdentifyReveal。 */
public record IdentifyRevealPayload(ItemStack stack) implements CustomPacketPayload {

    public static final Type<IdentifyRevealPayload> TYPE = new Type<>(Mmmo.id("identify_reveal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, IdentifyRevealPayload> CODEC = StreamCodec.composite(ItemStack.STREAM_CODEC, IdentifyRevealPayload::stack, IdentifyRevealPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
