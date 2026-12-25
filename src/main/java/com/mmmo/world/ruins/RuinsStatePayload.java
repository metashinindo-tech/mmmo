package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 変遷する遺跡の今(サーバー → 中に居る人。右上の札 client/ui/hud/RuinsHud)。depth = 深さ(0 = 出た)、kind = 部屋の種類の番号、
 * bag = 袋(ヴェル・装備・強化石・カードパック)、boons = 自分の加護の数(Boon の並び順)、curses = 組が受けた呪い(Curse の番号)、gain = 袋に入る品の割合(%)。
 */
public record RuinsStatePayload(int depth, int kind, List<Integer> bag, List<Integer> boons, List<Integer> curses, int gain) implements CustomPacketPayload {

    public static final RuinsStatePayload OUT = new RuinsStatePayload(0, 0, List.of(0, 0, 0, 0), List.of(), List.of(), 100);
    public static final Type<RuinsStatePayload> TYPE = new Type<>(Mmmo.id("ruins_state"));
    public static final StreamCodec<FriendlyByteBuf, RuinsStatePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RuinsStatePayload::depth, ByteBufCodecs.VAR_INT, RuinsStatePayload::kind,
            ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(8)), RuinsStatePayload::bag, ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(64)), RuinsStatePayload::boons,
            ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(16)), RuinsStatePayload::curses, ByteBufCodecs.VAR_INT, RuinsStatePayload::gain, RuinsStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
