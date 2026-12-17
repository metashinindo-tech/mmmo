package com.mmmo.house;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** 組み替え台の中身(サーバー → クライアント。開く・着替えた時)。items = 3 組 × SET_SIZE。 */
public record LoadoutStatePayload(BlockPos pos, List<ItemStack> items) implements CustomPacketPayload {

    public static final Type<LoadoutStatePayload> TYPE = new Type<>(Mmmo.id("loadout_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LoadoutStatePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LoadoutStatePayload::pos,
            ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(Loadouts.SETS * Loadouts.SET_SIZE)), LoadoutStatePayload::items,
            LoadoutStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
