package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 遺跡で 1 つ選ぶ(サーバー → 選ぶ人。client/ui/RuinsPickScreen)。boss = 主の褒美か(違えば泉)、
 * options = 選べる物(0 = 体力の回復、ほかは Boon の番号 + 1)、to = 選んだ後の段。
 */
public record RuinsPickPayload(boolean boss, List<Integer> options, List<Integer> to) implements CustomPacketPayload {

    public static final int HEAL = 0;
    public static final Type<RuinsPickPayload> TYPE = new Type<>(Mmmo.id("ruins_pick"));
    public static final StreamCodec<FriendlyByteBuf, RuinsPickPayload> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, RuinsPickPayload::boss,
            ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(8)), RuinsPickPayload::options, ByteBufCodecs.VAR_INT.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(8)), RuinsPickPayload::to, RuinsPickPayload::new);

    /** 選べる物 i の加護(体力の回復なら null)。 */
    @javax.annotation.Nullable
    public static Boon boon(int option) {
        return option <= HEAL || option > Boon.values().length ? null : Boon.values()[option - 1];
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
