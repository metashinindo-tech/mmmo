package com.mmmo.craft.forge;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * 鍛冶のミニゲームの結果(サーバー → クライアント)。サーバーがやり直して決めた点・出来と、できた物。
 *
 * @param grade 出来(0 並・1 良・2 優・3 極。-1 = 作れなかった)
 * @param score 点(0〜100)
 * @param item  できた物
 */
public record ForgeResultPayload(int session, int grade, int score, ItemStack item) implements CustomPacketPayload {

    public static final Type<ForgeResultPayload> TYPE = new Type<>(Mmmo.id("forge_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ForgeResultPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ForgeResultPayload::session,
            ByteBufCodecs.VAR_INT, ForgeResultPayload::grade,
            ByteBufCodecs.VAR_INT, ForgeResultPayload::score,
            ItemStack.OPTIONAL_STREAM_CODEC, ForgeResultPayload::item,
            ForgeResultPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
