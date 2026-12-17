package com.mmmo.craft;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * 生産盤の見込み(サーバー → クライアント)。今の盤で作るとできる物(値は真ん中。作るとばらつく)。
 *
 * @param recipe  尋ねたレシピ
 * @param problem CraftPlan.Problem の番号(OK なら 0)
 * @param result  できる物(作れない時は空)
 * @param cost    材料が削る耐久・効く時間の割合(0〜0.9)
 * @param crafted 作った後の知らせか
 */
public record CraftPreviewPayload(String recipe, int problem, ItemStack result, float cost, boolean crafted) implements CustomPacketPayload {

    public static final Type<CraftPreviewPayload> TYPE = new Type<>(Mmmo.id("craft_preview"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftPreviewPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CraftPreviewPayload::recipe,
            ByteBufCodecs.VAR_INT, CraftPreviewPayload::problem,
            ItemStack.OPTIONAL_STREAM_CODEC, CraftPreviewPayload::result,
            ByteBufCodecs.FLOAT, CraftPreviewPayload::cost,
            ByteBufCodecs.BOOL, CraftPreviewPayload::crafted,
            CraftPreviewPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
