package com.mmmo.world;

import com.mmmo.Mmmo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 「燃える前の都」の今(サーバー → 中に居る人。world/Memory。右上の札 client/ui/hud/MemoryHud)。
 * step = 何番目の出来事か(0 = 入った所・LAST = 主・−1 = 出た)、goal = 目標の文の鍵、have・need = 進み、stars = 守れた出来事の数。
 */
public record MemoryStatePayload(int step, String goal, int have, int need, int stars) implements CustomPacketPayload {

    public static final MemoryStatePayload OUT = new MemoryStatePayload(-1, "", 0, 0, 0);
    public static final Type<MemoryStatePayload> TYPE = new Type<>(Mmmo.id("memory_state"));
    public static final StreamCodec<FriendlyByteBuf, MemoryStatePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, MemoryStatePayload::step, ByteBufCodecs.STRING_UTF8, MemoryStatePayload::goal,
            ByteBufCodecs.VAR_INT, MemoryStatePayload::have, ByteBufCodecs.VAR_INT, MemoryStatePayload::need, ByteBufCodecs.VAR_INT, MemoryStatePayload::stars, MemoryStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
