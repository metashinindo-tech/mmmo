package com.mmmo.desaria.morph;

import com.mmmo.Mmmo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 誰が何に変身しているか(kind = MorphKind の番号、-1 = 解けた。color = 願いの色)。本人と見ている人へ送る。 */
public record MorphPayload(int entity, int kind, int color) implements CustomPacketPayload {
    /** kind に足すと「神獣化」(最終スキル。大きく描く)。 */
    public static final int GIANT = 100;
    public static final Type<MorphPayload> TYPE = new Type<>(Mmmo.id("morph"));
    public static final StreamCodec<ByteBuf, MorphPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MorphPayload::entity,
            ByteBufCodecs.VAR_INT, MorphPayload::kind,
            ByteBufCodecs.INT, MorphPayload::color,
            MorphPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
