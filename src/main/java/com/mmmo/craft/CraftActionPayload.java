package com.mmmo.craft;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 生産盤での合図(クライアント → サーバー)。判定はサーバー(Crafting.act)。
 * kind: PREVIEW = 盤を見せて、できる物を尋ねる。CRAFT = 作る。CLOSE = 閉じた。board は 7 枠(枠 0 = 「素材の ID@★」、1〜6 = 材料の ID。空き = "")。
 * level = 作る物のレベル(0 = 自分のレベル。素材の幅へ丸める)。
 */
public record CraftActionPayload(int kind, String recipe, List<String> board, int level) implements CustomPacketPayload {

    public CraftActionPayload(int kind, String recipe, List<String> board) {
        this(kind, recipe, board, 0);
    }

    public static final int PREVIEW = 0, CRAFT = 1, CLOSE = 2, SUBJOB = 3;

    public static final Type<CraftActionPayload> TYPE = new Type<>(Mmmo.id("craft_action"));
    public static final StreamCodec<FriendlyByteBuf, CraftActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CraftActionPayload::kind,
            ByteBufCodecs.STRING_UTF8, CraftActionPayload::recipe,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(CraftPlan.SIZE)), CraftActionPayload::board,
            ByteBufCodecs.VAR_INT, CraftActionPayload::level,
            CraftActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
